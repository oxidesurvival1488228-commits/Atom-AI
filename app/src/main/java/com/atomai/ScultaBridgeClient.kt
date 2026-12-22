package com.atomai

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScultaHealth(
    val version: String,
    val workers: Int
)

data class ScultaGlbExport(
    val bytes: ByteArray,
    val elapsedMs: String,
    val watertight: Boolean,
    val nonManifoldEdges: Int,
    val vertices: Int,
    val faces: Int
)

/**
 * HTTPS client for a privately hosted Sculta HTTP worker.
 *
 * The Sculta server has no built-in authentication. Keep it on a private network/VPN
 * or behind a trusted gateway; never expose it directly to the public internet.
 */
object ScultaBridgeClient {
    private const val MAX_EXPORT_BYTES = 64 * 1024 * 1024

    fun configuredServerUrl(context: android.content.Context): String? =
        context.getSharedPreferences("atom-sculta", android.content.Context.MODE_PRIVATE)
            .getString("serverUrl", null)
            ?.trim()
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

    suspend fun health(baseUrl: String): ScultaHealth = withContext(Dispatchers.IO) {
        val url = endpoint(baseUrl, "/health")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            require(status in 200..299) { "Sculta server вернул HTTP $status: ${body.take(500)}" }
            val json = JSONObject(body)
            require(json.optString("status") == "ok") { "Sculta server не подтвердил готовность." }
            ScultaHealth(
                version = json.optString("version", "unknown"),
                workers = json.optInt("workers", 0)
            )
        } finally {
            connection.disconnect()
        }
    }

    suspend fun exportGlb(baseUrl: String, code: String): ScultaGlbExport = withContext(Dispatchers.IO) {
        require(code.isNotBlank() && code.length <= 64_000) { "Sculta-Pipe сценарий должен содержать от 1 до 64 000 символов." }
        val connection = (URL(endpoint(baseUrl, "/v1/eval")).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "model/gltf-binary, application/json")
        }
        try {
            val payload = JSONObject()
                .put("code", code)
                .put("strict", true)
                .put("format", "glb")
                .toString()
                .toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }

            val status = connection.responseCode
            if (status !in 200..299) {
                val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }.orEmpty()
                val message = runCatching { JSONObject(errorBody).optString("error") }
                    .getOrNull().orEmpty().ifBlank { errorBody.take(800) }
                error("Sculta export завершился с HTTP $status: $message")
            }

            val contentType = connection.contentType.orEmpty().lowercase()
            require(contentType.contains("model/gltf-binary") || contentType.contains("application/octet-stream")) {
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                "Ожидался GLB, сервер вернул другой формат: ${body.take(500)}"
            }
            val length = connection.contentLengthLong
            require(length <= MAX_EXPORT_BYTES || length < 0L) { "GLB превышает лимит 64 МБ." }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_EXPORT_BYTES) { "GLB превышает лимит 64 МБ." }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            require(bytes.size >= 12 && bytes[0] == 0x67.toByte() &&
                bytes[1] == 0x6c.toByte() && bytes[2] == 0x54.toByte() &&
                bytes[3] == 0x46.toByte()) { "Сервер вернул некорректный GLB-файл." }

            val watertight = connection.getHeaderField("X-Sculta-Watertight")
                ?.equals("true", ignoreCase = true) == true
            val nonManifold = connection.getHeaderField("X-Sculta-NonManifold")?.toIntOrNull() ?: -1
            require(watertight && nonManifold == 0) {
                "Геометрия не прошла проверку: watertight=$watertight, non-manifold edges=$nonManifold."
            }

            ScultaGlbExport(
                bytes = bytes,
                elapsedMs = connection.getHeaderField("X-Sculta-Exec-Ms") ?: "unknown",
                watertight = watertight,
                nonManifoldEdges = nonManifold,
                vertices = connection.getHeaderField("X-Sculta-Verts")?.toIntOrNull() ?: 0,
                faces = connection.getHeaderField("X-Sculta-Faces")?.toIntOrNull() ?: 0
            )
        } finally {
            connection.disconnect()
        }
    }


    suspend fun exportPreviewPng(baseUrl: String, code: String): ByteArray = withContext(Dispatchers.IO) {
        require(code.isNotBlank() && code.length <= 64_000) { "Sculta-Pipe сценарий должен содержать от 1 до 64 000 символов." }
        val connection = (URL(endpoint(baseUrl, "/v1/eval")).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "image/png, application/json")
        }
        try {
            val payload = JSONObject()
                .put("code", code)
                .put("strict", true)
                .put("format", "png")
                .put("size", 768)
                .toString()
                .toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
            val status = connection.responseCode
            if (status !in 200..299) {
                val body = connection.errorStream?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }.orEmpty()
                error("Sculta preview завершился с HTTP $status: ${body.take(700)}")
            }
            require(connection.contentType.orEmpty().lowercase().contains("image/png")) {
                "Sculta server вернул не PNG preview."
            }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 16 * 1024 * 1024) { "PNG preview превышает лимит 16 МБ." }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            require(bytes.size >= 8 && bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() && bytes[2] == 0x4e.toByte() &&
                bytes[3] == 0x47.toByte()) { "Sculta server вернул некорректный PNG." }
            bytes
        } finally {
            connection.disconnect()
        }
    }

    private fun endpoint(baseUrl: String, path: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        val parsed = java.net.URI(trimmed)
        require(parsed.scheme?.equals("https", ignoreCase = true) == true) {
            "Для Sculta Bridge требуется HTTPS. Не публикуйте незащищённый HTTP endpoint."
        }
        require(!parsed.host.isNullOrBlank() && parsed.userInfo == null && parsed.query == null && parsed.fragment == null) {
            "Укажите корректный HTTPS URL сервера без логина, пароля, query и fragment."
        }
        return trimmed + path
    }
}
