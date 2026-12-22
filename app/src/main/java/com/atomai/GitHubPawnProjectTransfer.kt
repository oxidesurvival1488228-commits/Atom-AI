package com.atomai

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Transfers only Pawn source/include files through SAF and Git's data API.
 * Build artifacts are fetched from the matching GitHub Actions run and extracted
 * back into a dedicated folder under the selected SAF tree.
 */
object GitHubPawnProjectTransfer {
    private const val OWNER_REPO = "oxidesurvival1488228-commits/Atom-AI"
    private const val WORKFLOW = "pawn-build.yml"
    private const val MAX_FILES = 2_000
    private const val MAX_FILE_BYTES = 10 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 100 * 1024 * 1024
    private const val MAX_ARTIFACT_BYTES = 200 * 1024 * 1024
    private const val MAX_DIRECTORY_DEPTH = 32
    private val SOURCE_EXTENSIONS = setOf("pwn", "pawn", "inc")

    data class SourceFile(val path: String, val bytes: ByteArray)

    fun supportedSource(path: String): Boolean {
        val clean = path.replace('\\', '/')
        val segments = clean.split('/')
        val ext = clean.substringAfterLast('.', "").lowercase()
        return clean.length <= 1024 &&
            !clean.startsWith("/") &&
            segments.all { segment ->
                segment.isNotBlank() && segment != "." && segment != ".." &&
                    segment != ".git" && segment != "node_modules" &&
                    segment.length <= 255 && segment.none { it.isISOControl() }
            } &&
            ext in SOURCE_EXTENSIONS
    }

    suspend fun uploadBuildAndDownload(
        context: Context,
        treeUri: Uri,
        repository: String,
        baseRef: String,
        onProgress: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val repo = repository.trim()
            require(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(repo)) {
                "Репозиторий должен иметь формат owner/name."
            }
            val branch = baseRef.trim().ifBlank { "main" }
            require(!branch.startsWith("/") && !branch.contains("..") &&
                Regex("^[A-Za-z0-9_./-]{1,200}$").matches(branch)) { "Недопустимая ветка." }

            val token = AtomGitHubBuildClient.readToken(context)
            onProgress("Читаю Pawn-файлы из выбранной папки…")
            val files = readPawnSources(context, treeUri)
            require(files.isNotEmpty()) { "В выбранной папке не найдены .pwn, .pawn или .inc файлы." }

            onProgress("Создаю отдельную ветку и загружаю ${files.size} исходных файлов…")
            val uploadBranch = createSourceBranch(repo, branch, files, token)

            onProgress("Отправляю задачу в GitHub Actions…")
            val dispatchedAt = System.currentTimeMillis()
            dispatchWorkflow(repo, uploadBranch, token)

            onProgress("Жду завершения облачной компиляции…")
            val run = waitForWorkflow(dispatchedAt, uploadBranch, token, onProgress)
            val conclusion = run.optString("conclusion")
            val runId = run.getLong("id")
            onProgress("Скачиваю результат сборки и журналы…")
            val artifact = findBuildArtifact(runId, token)
                ?: error("GitHub Actions не предоставил артефакт pawn-build для этого запуска.")
            val zip = downloadArtifact(artifact.getLong("id"), token)
            onProgress("Возвращаю .amx и журналы в выбранную папку…")
            val written = extractArtifact(context, treeUri, zip, runId)
            if (conclusion != "success") {
                error("Сборка завершилась со статусом '$conclusion' (run $runId). Журналы и доступные результаты сохранены: $written файлов в Atom-Pawn-Build/run-$runId.")
            }
            Result.success("Готово: загружено исходников — ${files.size}; создана ветка — $uploadBranch; сборка завершилась успешно; файлов результата сохранено — $written. Артефакты находятся в Atom-Pawn-Build/run-$runId.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun readPawnSources(context: Context, treeUri: Uri): List<SourceFile> {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val result = mutableListOf<SourceFile>()
        val seenPaths = mutableSetOf<String>()
        var total = 0

        fun walk(parentId: String, prefix: String, depth: Int) {
            require(depth <= MAX_DIRECTORY_DEPTH) { "Структура папок глубже допустимого лимита $MAX_DIRECTORY_DEPTH." }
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
                    if (name == ".git" || name == "node_modules" || name.startsWith(".")) continue
                    val mime = cursor.getString(mimeColumn)
                    val relative = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(id, relative, depth + 1)
                    } else if (supportedSource(relative)) {
                        require(seenPaths.add(relative)) { "Повторяющийся путь исходного файла: $relative." }
                        require(result.size < MAX_FILES) { "Слишком много исходных файлов (лимит $MAX_FILES)." }
                        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                        val bytes = resolver.openInputStream(uri)?.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                require(output.size() + count <= MAX_FILE_BYTES) {
                                    "Файл $relative превышает лимит 10 МБ."
                                }
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        } ?: error("Не удалось прочитать $relative.")
                        total += bytes.size
                        require(total <= MAX_TOTAL_BYTES) { "Общий размер Pawn-исходников превышает лимит 100 МБ." }
                        result += SourceFile(relative, bytes)
                    }
                }
            } ?: error("Не удалось прочитать содержимое выбранной папки.")
        }
        walk(rootId, "", 0)
        return result.sortedBy { it.path }
    }

    private fun api(
        method: String,
        path: String,
        token: String,
        body: JSONObject? = null
    ): JSONObject {
        val connection = (URL("https://api.github.com$path").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = 20_000
            connection.readTimeout = 45_000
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
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("GitHub API HTTP $code: $text")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun createSourceBranch(
        repository: String,
        baseRef: String,
        files: List<SourceFile>,
        token: String
    ): String {
        val repoPath = "/repos/$repository"
        val encodedRef = URLEncoder.encode("heads/$baseRef", "UTF-8").replace("+", "%20")
        val baseReference = api("GET", "$repoPath/git/ref/$encodedRef", token)
        val baseCommitSha = baseReference.getJSONObject("object").getString("sha")
        val baseCommit = api("GET", "$repoPath/git/commits/$baseCommitSha", token)
        val baseTree = baseCommit.getJSONObject("tree").getString("sha")

        val treeItems = JSONArray()
        files.forEach { file ->
            val blob = api(
                "POST",
                "$repoPath/git/blobs",
                token,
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
        }
        val tree = api(
            "POST",
            "$repoPath/git/trees",
            token,
            JSONObject().put("base_tree", baseTree).put("tree", treeItems)
        )
        val commit = api(
            "POST",
            "$repoPath/git/commits",
            token,
            JSONObject()
                .put("message", "Atom: upload Pawn sources for cloud compile")
                .put("tree", tree.getString("sha"))
                .put("parents", JSONArray().put(baseCommitSha))
        )
        val branch = "atom-pawn-${System.currentTimeMillis()}"
        api(
            "POST",
            "$repoPath/git/refs",
            token,
            JSONObject().put("ref", "refs/heads/$branch").put("sha", commit.getString("sha"))
        )
        return branch
    }

    private fun dispatchWorkflow(repository: String, ref: String, token: String) {
        val body = JSONObject()
            .put("ref", "main")
            .put("inputs", JSONObject()
                .put("source_repository", repository)
                .put("source_ref", ref))
        val connection = (URL("https://api.github.com/repos/$OWNER_REPO/actions/workflows/$WORKFLOW/dispatches")
            .openConnection() as HttpURLConnection)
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
                error("Не удалось запустить GitHub Actions (HTTP $code): $details")
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun waitForWorkflow(
        dispatchedAt: Long,
        expectedBranch: String,
        token: String,
        onProgress: (String) -> Unit
    ): JSONObject {
        repeat(120) { attempt ->
            delay(5_000)
            val response = api(
                "GET",
                "/repos/$OWNER_REPO/actions/workflows/$WORKFLOW/runs?event=workflow_dispatch&per_page=10",
                token
            )
            val runs = response.optJSONArray("workflow_runs") ?: JSONArray()
            var candidate: JSONObject? = null
            for (index in 0 until runs.length()) {
                val run = runs.getJSONObject(index)
                val created = run.optString("created_at")
                val createdAt = runCtime(created)
                if (createdAt >= dispatchedAt - 120_000L && run.optString("display_title").contains(expectedBranch)) {
                    candidate = run
                    break
                }
            }
            if (candidate != null) {
                val status = candidate.optString("status")
                if (status == "completed") return candidate
                if (attempt % 6 == 0) onProgress("Облачная сборка: $status…")
            } else if (attempt % 6 == 0) {
                onProgress("GitHub поставил задачу в очередь…")
            }
        }
        error("Время ожидания GitHub Actions истекло. Проверьте состояние запуска в Actions.")
    }

    private fun runCtime(value: String): Long = runCatching {
        java.time.Instant.parse(value).toEpochMilli()
    }.getOrDefault(0L)

    private fun findBuildArtifact(runId: Long, token: String): JSONObject? {
        val response = api("GET", "/repos/$OWNER_REPO/actions/runs/$runId/artifacts?per_page=100", token)
        val artifacts = response.optJSONArray("artifacts") ?: return null
        for (index in 0 until artifacts.length()) {
            val artifact = artifacts.getJSONObject(index)
            if (!artifact.optBoolean("expired") && artifact.optString("name").startsWith("pawn-build-")) {
                return artifact
            }
        }
        return null
    }

    private fun downloadArtifact(artifactId: Long, token: String): ByteArray {
        val url = "https://api.github.com/repos/$OWNER_REPO/actions/artifacts/$artifactId/zip"
        val first = (URL(url).openConnection() as HttpURLConnection)
        first.instanceFollowRedirects = false
        first.connectTimeout = 20_000
        first.readTimeout = 60_000
        first.setRequestProperty("Authorization", "Bearer $token")
        first.setRequestProperty("Accept", "application/vnd.github+json")
        first.setRequestProperty("User-Agent", "Atom-AI-Android")
        val location: String
        try {
            val code = first.responseCode
            if (code !in 300..399) error("GitHub не выдал ссылку на артефакт (HTTP $code).")
            location = first.getHeaderField("Location") ?: error("GitHub не вернул адрес артефакта.")
        } finally {
            first.disconnect()
        }
        val download = (URL(location).openConnection() as HttpURLConnection)
        try {
            download.connectTimeout = 20_000
            download.readTimeout = 90_000
            if (download.responseCode !in 200..299) error("Не удалось скачать ZIP артефакта.")
            val output = ByteArrayOutputStream()
            download.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= MAX_ARTIFACT_BYTES) { "Артефакт превышает лимит 200 МБ." }
                    output.write(buffer, 0, count)
                }
            }
            return output.toByteArray()
        } finally {
            download.disconnect()
        }
    }

    private fun extractArtifact(context: Context, treeUri: Uri, zipBytes: ByteArray, runId: Long): Int {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        val buildRoot = findOrCreateDirectory(resolver, treeUri, rootUri, "Atom-Pawn-Build")
        // Keep every run isolated: a new build must never delete or overwrite a previous result.
        val outputDir = findOrCreateDirectory(resolver, treeUri, buildRoot, "run-$runId")
        var count = 0
        var totalExtracted = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(count < 500) { "Артефакт содержит слишком много файлов." }
                val path = entry.name.replace('\\', '/')
                val pathSegments = path.trimEnd('/').split('/')
                require(path.length <= 1024 && !path.startsWith("/") && pathSegments.all {
                    it.isNotBlank() && it != "." && it != ".." && it.length <= 255 && it.none { char -> char.isISOControl() }
                }) {
                    "Артефакт содержит недопустимый путь."
                }
                if (entry.isDirectory) {
                    ensureDirectoryPath(resolver, treeUri, outputDir, path.trimEnd('/'))
                    continue
                }
                val parentPath = path.substringBeforeLast('/', "")
                val parent = if (parentPath.isEmpty()) outputDir else ensureDirectoryPath(resolver, treeUri, outputDir, parentPath)
                val name = path.substringAfterLast('/')
                if (name.isBlank()) continue
                val bytes = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = zip.read(buffer)
                    if (n < 0) break
                    require(bytes.size() + n <= MAX_ARTIFACT_BYTES) { "Файл артефакта слишком большой." }
                    totalExtracted += n
                    require(totalExtracted <= MAX_ARTIFACT_BYTES) { "Распакованный артефакт превышает лимит 200 МБ." }
                    bytes.write(buffer, 0, n)
                }
                val existing = findChild(resolver, treeUri, parent, name)
                require(existing == null) { "Артефакт содержит повторяющееся имя файла: $path." }
                val created = DocumentsContract.createDocument(resolver, parent, mimeFor(name), name)
                    ?: error("Не удалось создать файл результата $name.")
                resolver.openOutputStream(created, "w")?.use { it.write(bytes.toByteArray()) }
                    ?: error("Не удалось записать файл результата $name.")
                count++
            }
        }
        return count
    }

    private fun ensureDirectoryPath(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        root: Uri,
        path: String
    ): Uri {
        var current = root
        path.split('/').filter { it.isNotBlank() }.forEach { segment ->
            current = findOrCreateDirectory(resolver, treeUri, current, segment)
        }
        return current
    }

    private fun findOrCreateDirectory(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parent: Uri,
        name: String
    ): Uri {
        findChild(resolver, treeUri, parent, name)?.let { return it }
        return DocumentsContract.createDocument(
            resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name
        ) ?: error("Не удалось создать папку $name.")
    }

    private fun findChild(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        parent: Uri,
        name: String
    ): Uri? {
        val parentId = DocumentsContract.getDocumentId(parent)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        resolver.query(children, projection, null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == name) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idColumn))
                }
            }
        }
        return null
    }

    private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "amx", "pwn", "pawn", "inc", "log", "txt" -> "text/plain"
        else -> "application/octet-stream"
    }
}
