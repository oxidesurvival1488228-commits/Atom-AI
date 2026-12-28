package com.atomai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class CloudProviderSettings(
    val baseUrl: String = "",
    val model: String = "auto",
    val enabled: Boolean = false,
    val hasApiKey: Boolean = false
)

/** Opt-in OpenAI-compatible inference. Local LiteRT-LM remains the offline route. */
object CloudInferenceClient {
    private const val PREFS = "singularity-cloud-provider"
    private const val KEY_ALIAS = "singularity_cloud_api_key_v1"
    private const val API_KEY = "encrypted_api_key"
    private const val BASE_URL = "base_url"
    private const val MODEL = "model"
    private const val ENABLED = "enabled"
    private const val MAX_IMAGE_BYTES = 6L * 1024L * 1024L
    private const val MAX_TOTAL_IMAGE_BYTES = 12L * 1024L * 1024L
    internal const val MAX_RESPONSE_CHARS = 2_000_000

    fun loadSettings(context: Context): CloudProviderSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return CloudProviderSettings(
            baseUrl = prefs.getString(BASE_URL, "") ?: "",
            model = prefs.getString(MODEL, "auto") ?: "auto",
            enabled = prefs.getBoolean(ENABLED, false),
            hasApiKey = prefs.contains(API_KEY)
        )
    }

    fun isEnabled(context: Context): Boolean {
        val settings = loadSettings(context)
        return settings.enabled && settings.hasApiKey &&
            runCatching { normalizeBaseUrl(settings.baseUrl) }.isSuccess
    }

    fun saveSettings(context: Context, baseUrl: String, model: String, apiKey: String, enabled: Boolean) {
        val normalized = normalizeBaseUrl(baseUrl)
        val selectedModel = model.trim().ifBlank { "auto" }
        require(Regex("^[A-Za-z0-9._:/-]{1,120}$").matches(selectedModel)) {
            "Недопустимый идентификатор модели."
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (apiKey.isNotBlank()) saveApiKey(context, apiKey.trim())
        require(!enabled || prefs.contains(API_KEY) || apiKey.isNotBlank()) {
            "Для облачного режима сначала сохраните API key."
        }
        prefs.edit().putString(BASE_URL, normalized).putString(MODEL, selectedModel)
            .putBoolean(ENABLED, enabled).apply()
    }

    fun clearApiKey(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(API_KEY).putBoolean(ENABLED, false).apply()
        runCatching {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (store.containsAlias(KEY_ALIAS)) store.deleteEntry(KEY_ALIAS)
        }
    }

    internal fun normalizeBaseUrl(raw: String): String {
        val input = raw.trim()
        require(input.isNotBlank()) { "Укажите адрес FreeLLMAPI или другого OpenAI-compatible сервера." }
        val uri = runCatching { URI(input) }.getOrElse {
            throw IllegalArgumentException("Адрес сервера имеет неверный формат.")
        }
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Для удалённого подключения требуется HTTPS. Не используйте localhost телефона."
        }
        require(!uri.host.isNullOrBlank() && uri.userInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null) {
            "В адресе сервера не должно быть логина, пароля, query-параметров или fragment."
        }
        val path = (uri.rawPath ?: "").trimEnd('/')
        require(path.isBlank() || path.endsWith("/v1")) {
            "Укажите корневой адрес сервера или адрес, заканчивающийся на /v1."
        }
        val finalPath = if (path.endsWith("/v1")) path else "$path/v1"
        return URI("https", null, uri.host, uri.port, finalPath, null, null).toASCIIString().trimEnd('/')
    }

    internal fun parseModelIds(json: String): List<String> {
        val data = JSONObject(json).optJSONArray("data") ?: JSONArray()
        return buildList {
            for (index in 0 until data.length()) {
                val id = data.optJSONObject(index)?.optString("id")?.trim().orEmpty()
                if (id.isNotBlank()) add(id)
            }
        }.distinct().take(200)
    }

    suspend fun fetchModels(context: Context): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val settings = loadSettings(context)
            require(settings.hasApiKey) { "Сначала сохраните API key." }
            val connection = openConnection(context, settings, "models", "GET")
            try {
                val status = connection.responseCode
                if (status !in 200..299) throw httpError(connection, status, readApiKey(context))
                Result.success(parseModelIds(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }))
            } finally {
                connection.disconnect()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun generate(
        context: Context,
        systemPrompt: String,
        messages: List<Pair<String, String>>,
        imagePaths: List<String> = emptyList(),
        onChunk: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val settings = loadSettings(context)
            require(settings.enabled && settings.hasApiKey) {
                "Облачный режим не включён или API key не сохранён."
            }
            val body = buildRequestBody(settings.model, systemPrompt, messages, imagePaths)
            val connection = openConnection(context, settings, "chat/completions", "POST")
            try {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "text/event-stream")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                if (status !in 200..299) throw httpError(connection, status, readApiKey(context))
                val output = StringBuilder()
                BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val payload = line.substringAfter("data:").trim()
                        if (payload == "[DONE]") break
                        val delta = runCatching {
                            JSONObject(payload).optJSONArray("choices")?.optJSONObject(0)
                                ?.optJSONObject("delta")?.optString("content").orEmpty()
                        }.getOrDefault("")
                        if (delta.isNotEmpty()) {
                            appendResponseDelta(output, delta)
                            onChunk(delta)
                        }
                    }
                }
                require(output.isNotBlank()) {
                    "Сервер завершил запрос без текстового ответа. Проверьте модель и поддержку streaming."
                }
                Result.success(output.toString())
            } finally {
                connection.disconnect()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    internal fun appendResponseDelta(output: StringBuilder, delta: String) {
        require(delta.length <= MAX_RESPONSE_CHARS - output.length) {
            "Ответ облачной модели превысил безопасный лимит в 2 млн символов."
        }
        output.append(delta)
    }

    private fun buildRequestBody(
        model: String,
        systemPrompt: String,
        conversation: List<Pair<String, String>>,
        imagePaths: List<String>
    ): JSONObject {
        val payloadMessages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            payloadMessages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        val safeMessages = conversation.filter { it.first == "user" || it.first == "assistant" }
        require(safeMessages.isNotEmpty()) { "В переписке нет сообщений для отправки." }
        val lastUserIndex = safeMessages.indexOfLast { it.first == "user" }
        safeMessages.forEachIndexed { index, item ->
            if (index != lastUserIndex || imagePaths.isEmpty()) {
                payloadMessages.put(JSONObject().put("role", item.first).put("content", item.second))
            } else {
                var totalBytes = 0L
                val content = JSONArray().put(JSONObject().put("type", "text").put("text", item.second))
                imagePaths.forEach { path ->
                    val file = File(path)
                    require(file.isFile && file.length() in 1L..MAX_IMAGE_BYTES) {
                        "Изображение отсутствует или превышает 6 МБ: ${file.name}"
                    }
                    totalBytes += file.length()
                    require(totalBytes <= MAX_TOTAL_IMAGE_BYTES) { "Общий размер изображений превышает 12 МБ." }
                    val mime = when (file.extension.lowercase()) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        "gif" -> "image/gif"
                        else -> "image/jpeg"
                    }
                    val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                    content.put(JSONObject().put("type", "image_url").put(
                        "image_url", JSONObject().put("url", "data:$mime;base64,$encoded")
                    ))
                }
                payloadMessages.put(JSONObject().put("role", "user").put("content", content))
            }
        }
        return JSONObject().put("model", model).put("messages", payloadMessages).put("stream", true)
    }

    private fun openConnection(context: Context, settings: CloudProviderSettings, path: String, method: String): HttpURLConnection {
        val url = URL("${normalizeBaseUrl(settings.baseUrl)}/$path")
        return (url.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Authorization", "Bearer ${readApiKey(context)}")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SINGULARITY-Android")
        }
    }

    private fun httpError(connection: HttpURLConnection, status: Int, apiKey: String): IOException {
        val message = runCatching {
            val stream = connection.errorStream ?: connection.inputStream
            val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }.take(1000)
            JSONObject(text).optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() } ?: "Сервер отклонил запрос."
        }.getOrDefault("Сервер не вернул описание ошибки.").replace(apiKey, "[скрытый ключ]")
        val reason = when (status) {
            401, 403 -> "Проверьте API key и права доступа."
            404 -> "Проверьте адрес API и путь /v1."
            429 -> "Превышен лимит запросов или квота провайдера."
            in 500..599 -> "Сервис временно недоступен."
            else -> "HTTP $status."
        }
        return IOException("$reason $message")
    }

    private fun saveApiKey(context: Context, apiKey: String) {
        require(apiKey.length in 8..500 && apiKey.none { it.isWhitespace() }) { "API key имеет недопустимый формат." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val payload = cipher.iv + cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(API_KEY, Base64.encodeToString(payload, Base64.NO_WRAP)).apply()
    }

    private fun readApiKey(context: Context): String {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(API_KEY, null) ?: error("Сначала сохраните API key.")
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > 12) { "Сохранённый API key повреждён. Сохраните его заново." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, payload.copyOfRange(0, 12)))
        return String(cipher.doFinal(payload.copyOfRange(12, payload.size)), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): javax.crypto.SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null) as? javax.crypto.SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }
}
