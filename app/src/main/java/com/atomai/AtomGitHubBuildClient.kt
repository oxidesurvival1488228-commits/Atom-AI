package com.atomai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object AtomGitHubBuildClient {
    private const val PREFS = "atom-github-build"
    private const val TOKEN_KEY = "encrypted_pat"
    private const val KEY_ALIAS = "atom_github_actions_pat_v1"
    private const val TARGET_REPOSITORY = "oxidesurvival1488228-commits/Atom-AI"
    private const val WORKFLOW = "pawn-build.yml"
    private const val ACTIONS_URL = "https://github.com/$TARGET_REPOSITORY/actions/workflows/$WORKFLOW"

    fun saveSettings(context: Context, repository: String, ref: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("source_repository", repository.trim())
            .putString("source_ref", ref.trim().ifBlank { "main" })
            .apply()
    }

    fun loadRepository(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("source_repository", "") ?: ""

    fun loadRef(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("source_ref", "main") ?: "main"

    fun saveProjectTreeUri(context: Context, uri: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("project_tree_uri", uri)
            .apply()
    }

    fun loadProjectTreeUri(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("project_tree_uri", null)

    fun saveLastProjectBuild(context: Context, repository: String, ref: String, profile: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("last_build_repository", repository)
            .putString("last_build_ref", ref)
            .putString("last_build_profile", profile)
            .apply()
    }

    fun loadLastProjectBuild(context: Context): Triple<String, String, String>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val repository = prefs.getString("last_build_repository", null) ?: return null
        val ref = prefs.getString("last_build_ref", null) ?: return null
        val profile = prefs.getString("last_build_profile", "auto") ?: "auto"
        return Triple(repository, ref, profile)
    }

    fun hasToken(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(TOKEN_KEY)

    fun saveToken(context: Context, token: String) {
        require(token.length in 20..300 && token.none { it.isWhitespace() }) { "GitHub token имеет недопустимый формат." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.iv + cipher.doFinal(token.trim().toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(TOKEN_KEY, encoded)
            .apply()
    }

    fun clearToken(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(TOKEN_KEY).apply()
    }

    internal fun readToken(context: Context): String {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(TOKEN_KEY, null) ?: error("Сначала сохраните GitHub token.")
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > 12) { "Сохранённый token повреждён. Сохраните его заново." }
        val iv = payload.copyOfRange(0, 12)
        val encrypted = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }


    suspend fun dispatchProjectBuild(
        context: Context,
        repository: String,
        ref: String,
        profile: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = repository.trim()
            val branch = ref.trim().ifBlank { "main" }
            val selectedProfile = profile.trim().lowercase()
            require(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(repo)) {
                "Укажите публичный репозиторий в формате owner/repository."
            }
            require(!branch.startsWith("/") && !branch.contains("..") &&
                Regex("^[A-Za-z0-9_./-]{1,200}$").matches(branch)) {
                "Недопустимое имя ветки или тега."
            }
            require(selectedProfile in setOf("auto", "gradle", "android", "maven", "cmake", "node", "godot", "pawn", "samp")) {
                "Неизвестный профиль сборки."
            }
            val token = readToken(context)
            val workflow = "project-cloud-build.yml"
            val connection = (URL("https://api.github.com/repos/$TARGET_REPOSITORY/actions/workflows/$workflow/dispatches")
                .openConnection() as HttpURLConnection)
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.doOutput = true
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                connection.setRequestProperty("User-Agent", "Atom-AI-Android")
                connection.setRequestProperty("Content-Type", "application/json")
                val body = JSONObject()
                    .put("ref", "main")
                    .put("inputs", JSONObject()
                        .put("source_repository", repo)
                        .put("source_ref", branch)
                        .put("build_profile", selectedProfile))
                    .toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                if (status != HttpURLConnection.HTTP_NO_CONTENT) {
                    val details = runCatching {
                        (connection.errorStream ?: connection.inputStream)
                            .bufferedReader().use { it.readText() }
                    }.getOrDefault("GitHub did not return an error description.")
                    throw IOException("GitHub API returned HTTP $status: $details")
                }
                "Запрос облачной сборки принят. Профиль: $selectedProfile; проект: $repo@$branch. Откройте историю Actions, чтобы увидеть результат и скачать артефакт."
            } finally {
                connection.disconnect()
            }
        }
    }


    suspend fun latestProjectBuildStatus(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val token = readToken(context)
            fun get(path: String): String {
                val connection = (URL("https://api.github.com$path").openConnection() as HttpURLConnection)
                try {
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 45_000
                    connection.setRequestProperty("Accept", "application/vnd.github+json")
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    connection.setRequestProperty("User-Agent", "Atom-AI-Android")
                    val code = connection.responseCode
                    val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                        ?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) throw IOException("GitHub API HTTP $code: $response")
                    return response
                } finally {
                    connection.disconnect()
                }
            }

            fun getLogs(path: String): String {
                val connection = (URL("https://api.github.com$path").openConnection() as HttpURLConnection)
                try {
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 45_000
                    connection.setRequestProperty("Accept", "application/vnd.github+json")
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    connection.setRequestProperty("User-Agent", "Atom-AI-Android")
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        val message = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        throw IOException("GitHub logs HTTP $code: $message")
                    }
                    val bytes = connection.inputStream.use { it.readBytes() }
                    if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4b.toByte()) {
                        val output = StringBuilder()
                        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                if (!entry.isDirectory) {
                                    val entryBytes = ByteArrayOutputStream()
                                    zip.copyTo(entryBytes)
                                    output.append("\n--- ").append(entry.name).append(" ---\n")
                                        .append(String(entryBytes.toByteArray(), Charsets.UTF_8))
                                }
                            }
                        }
                        return output.toString()
                    }
                    return String(bytes, Charsets.UTF_8)
                } finally {
                    connection.disconnect()
                }
            }

            val lastBuild = loadLastProjectBuild(context)
                ?: return@runCatching "Atom пока не запускал сборку локального снимка проекта."
            val runs = JSONObject(get(
                "/repos/$TARGET_REPOSITORY/actions/workflows/project-cloud-build.yml/runs?per_page=50"
            )).optJSONArray("workflow_runs") ?: org.json.JSONArray()
            val expectedTitle = "${lastBuild.first}@${lastBuild.second}"
            val run = (0 until runs.length())
                .map { runs.getJSONObject(it) }
                .firstOrNull { it.optString("display_title").contains(expectedTitle) }
                ?: return@runCatching "Запуск для ${lastBuild.first}@${lastBuild.second} ещё не появился в GitHub Actions."
            val runId = run.optLong("id")
            val runStatus = run.optString("status", "unknown")
            val conclusion = run.optString("conclusion").takeIf { it.isNotBlank() && it != "null" } ?: "ещё не определён"
            val title = run.optString("display_title", run.optString("name", "Atom project build"))
            val url = run.optString("html_url")
            val report = StringBuilder()
                .append("Последняя сборка: $title\n")
                .append("Статус: $runStatus\nРезультат: $conclusion\n")
                .append("Run ID: $runId\nСсылка: $url")

            if (runStatus == "completed") {
                val jobs = JSONObject(get(
                    "/repos/$TARGET_REPOSITORY/actions/runs/$runId/jobs?per_page=50"
                )).optJSONArray("jobs") ?: org.json.JSONArray()
                val failedJobs = (0 until jobs.length()).map { jobs.getJSONObject(it) }
                    .filter { it.optString("conclusion") == "failure" }
                failedJobs.forEach { job ->
                    val jobId = job.optLong("id")
                    report.append("\n\nОшибка в задаче: ").append(job.optString("name"))
                    val logs = runCatching {
                        getLogs("/repos/$TARGET_REPOSITORY/actions/jobs/$jobId/logs")
                    }.getOrDefault("Не удалось получить журнал задачи.")
                    val compact = logs.takeLast(12_000)
                    report.append("\nЖурнал (последние символы):\n").append(compact)
                }
                val artifacts = JSONObject(get(
                    "/repos/$TARGET_REPOSITORY/actions/runs/$runId/artifacts?per_page=50"
                )).optJSONArray("artifacts") ?: org.json.JSONArray()
                for (index in 0 until artifacts.length()) {
                    val artifact = artifacts.getJSONObject(index)
                    if (!artifact.optBoolean("expired")) {
                        report.append("\nАртефакт: ")
                            .append(artifact.optString("name"))
                            .append(" (ID ").append(artifact.optLong("id")).append(")")
                    }
                }
            }
            report.toString()
        }
    }


    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    suspend fun dispatchPawnBuild(context: Context, repository: String, ref: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val repo = repository.trim()
                val branch = ref.trim().ifBlank { "main" }
                require(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(repo)) {
                    "Укажите репозиторий в формате owner/repository."
                }
                require(!branch.startsWith("/") && !branch.contains("..") &&
                    Regex("^[A-Za-z0-9_./-]{1,200}$").matches(branch)) {
                    "Недопустимое имя ветки или тега."
                }
                val token = readToken(context)
                val connection = (URL("https://api.github.com/repos/$TARGET_REPOSITORY/actions/workflows/$WORKFLOW/dispatches")
                    .openConnection() as HttpURLConnection)
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 20_000
                    connection.doOutput = true
                    connection.setRequestProperty("Accept", "application/vnd.github+json")
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    connection.setRequestProperty("User-Agent", "Atom-AI-Android")
                    connection.setRequestProperty("Content-Type", "application/json")
                    val body = JSONObject()
                        .put("ref", "main")
                        .put("inputs", JSONObject()
                            .put("source_repository", repo)
                            .put("source_ref", branch))
                        .toString()
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    if (status != HttpURLConnection.HTTP_NO_CONTENT) {
                        val details = runCatching {
                            (connection.errorStream ?: connection.inputStream)
                                .bufferedReader().use { it.readText() }
                        }.getOrDefault("GitHub did not return an error description.")
                        throw IOException("GitHub API returned HTTP $status: $details")
                    }
                    "Запуск принят GitHub Actions. Репозиторий: $repo, ref: $branch. Откройте Actions, дождитесь завершения и скачайте артефакт Pawn (.amx) из результата workflow."
                } finally {
                    connection.disconnect()
                }
            }
        }
}
