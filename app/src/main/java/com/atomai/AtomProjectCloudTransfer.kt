package com.atomai

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Uploads a user-selected SAF project snapshot into an isolated branch of its
 * configured public GitHub repository, then dispatches the generic cloud builder.
 */
object AtomProjectCloudTransfer {
    private const val TARGET_REPOSITORY = "oxidesurvival1488228-commits/Atom-AI"
    private const val MAX_FILES = 2_000
    private const val MAX_FILE_BYTES = 10 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 100 * 1024 * 1024
    private val IGNORED_DIRS = setOf(
        ".git", ".gradle", ".idea", ".kotlin", "node_modules", ".venv",
        "__pycache__", "build", "dist", "out", ".atom-backups"
    )

    private data class SourceFile(val path: String, val bytes: ByteArray)

    suspend fun uploadAndDispatch(
        context: Context,
        treeUri: Uri,
        repository: String,
        baseRef: String,
        profile: String,
        onProgress: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val repo = repository.trim()
            val ref = baseRef.trim().ifBlank { "main" }
            val selectedProfile = profile.trim().lowercase().ifBlank { "auto" }
            require(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(repo)) {
                "Репозиторий должен иметь формат owner/name."
            }
            require(Regex("^[A-Za-z0-9_./-]{1,200}$").matches(ref) &&
                !ref.startsWith("/") && !ref.contains("..")) { "Недопустимая базовая ветка." }
            require(selectedProfile in setOf("auto", "android", "gradle", "maven", "cmake", "node")) {
                "Неизвестный профиль облачной сборки."
            }
            val token = AtomGitHubBuildClient.readToken(context)
            onProgress("Сканирую выбранную папку проекта…")
            val files = readProject(context, treeUri)
            require(files.isNotEmpty()) { "В выбранной папке не найдено файлов проекта." }

            val branch = "atom-project-${System.currentTimeMillis()}"
            onProgress("Загружаю ${files.size} файлов в отдельную ветку $branch…")
            val commitSha = uploadSnapshot(repo, ref, branch, files, token, onProgress)
            onProgress("Отправляю ветку $branch на облачную сборку…")
            dispatch(repo, branch, selectedProfile, token)
            Result.success(
                "Исходники загружены в $repo, ветка $branch (commit ${commitSha.take(10)}). " +
                    "Запущена облачная сборка профиля $selectedProfile. " +
                    "Результат и журналы появятся в GitHub Actions; исходная папка на телефоне не изменялась."
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun readProject(context: Context, treeUri: Uri): List<SourceFile> {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val result = mutableListOf<SourceFile>()
        var total = 0

        fun walk(parentId: String, prefix: String) {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idColumn)
                    val name = cursor.getString(nameColumn) ?: continue
                    if (name in IGNORED_DIRS || name == ".env" || name.startsWith(".env.") ||
                        name in setOf(".npmrc", ".pypirc", ".netrc", "id_rsa", "id_ed25519")) continue
                    require(name != "." && name != ".." && !name.contains('/') && !name.contains('\\')) {
                        "В проекте найдено имя файла с недопустимыми символами."
                    }
                    val relative = if (prefix.isEmpty()) name else "$prefix/$name"
                    val mime = cursor.getString(mimeColumn)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(id, relative)
                    } else {
                        require(result.size < MAX_FILES) { "В проекте больше $MAX_FILES файлов." }
                        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                        val bytes = resolver.openInputStream(documentUri)?.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                require(output.size() + count <= MAX_FILE_BYTES) {
                                    "Файл $relative превышает лимит 10 МБ."
                                }
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        } ?: error("Не удалось прочитать файл $relative.")
                        total += bytes.size
                        require(total <= MAX_TOTAL_BYTES) { "Общий размер проекта превышает 100 МБ." }
                        result += SourceFile(relative, bytes)
                    }
                }
            } ?: error("Не удалось прочитать выбранную папку проекта.")
        }
        walk(rootId, "")
        return result.sortedBy { it.path }
    }

    private fun api(method: String, path: String, token: String, body: JSONObject? = null): JSONObject {
        val connection = (URL("https://api.github.com$path").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Atom-AI-Android")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("GitHub API HTTP $code: $response")
            return if (response.isBlank()) JSONObject() else JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    private fun uploadSnapshot(
        repository: String,
        baseRef: String,
        branch: String,
        files: List<SourceFile>,
        token: String,
        onProgress: (String) -> Unit
    ): String {
        val repoPath = "/repos/$repository"
        val encodedRef = URLEncoder.encode("heads/$baseRef", "UTF-8").replace("+", "%20")
        val baseReference = api("GET", "$repoPath/git/ref/$encodedRef", token)
        val baseCommitSha = baseReference.getJSONObject("object").getString("sha")
        val baseCommit = api("GET", "$repoPath/git/commits/$baseCommitSha", token)
        val treeItems = JSONArray()

        files.forEachIndexed { index, file ->
            val blob = api(
                "POST", "$repoPath/git/blobs", token,
                JSONObject()
                    .put("content", Base64.encodeToString(file.bytes, Base64.NO_WRAP))
                    .put("encoding", "base64")
            )
            treeItems.put(
                JSONObject()
                    .put("path", file.path)
                    .put("mode", "100644")
                    .put("type", "blob")
                    .put("sha", blob.getString("sha"))
            )
            if ((index + 1) % 50 == 0 || index == files.lastIndex) {
                onProgress("Загружено объектов: ${index + 1}/${files.size}…")
            }
        }

        val tree = api(
            "POST", "$repoPath/git/trees", token,
            JSONObject().put("tree", treeItems)
        )
        val commit = api(
            "POST", "$repoPath/git/commits", token,
            JSONObject()
                .put("message", "Atom: snapshot project for cloud build")
                .put("tree", tree.getString("sha"))
                .put("parents", JSONArray().put(baseCommitSha))
        )
        api(
            "POST", "$repoPath/git/refs", token,
            JSONObject().put("ref", "refs/heads/$branch").put("sha", commit.getString("sha"))
        )
        return commit.getString("sha")
    }

    private fun dispatch(repository: String, ref: String, profile: String, token: String) {
        val body = JSONObject()
            .put("ref", "main")
            .put("inputs", JSONObject()
                .put("source_repository", repository)
                .put("source_ref", ref)
                .put("build_profile", profile))
        val connection = (URL(
            "https://api.github.com/repos/$TARGET_REPOSITORY/actions/workflows/project-cloud-build.yml/dispatches"
        ).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Atom-AI-Android")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_NO_CONTENT) {
                val details = runCatching {
                    (connection.errorStream ?: connection.inputStream).bufferedReader().use { it.readText() }
                }.getOrDefault("")
                error("Не удалось запустить облачную сборку (HTTP $code): $details")
            }
        } finally {
            connection.disconnect()
        }
    }
}
