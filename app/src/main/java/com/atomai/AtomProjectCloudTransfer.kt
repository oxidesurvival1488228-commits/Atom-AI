package com.atomai

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.util.zip.ZipInputStream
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
    private const val MAX_DIRECTORY_DEPTH = 32
    private val IGNORED_DIRS = setOf(
        ".git", ".gradle", ".idea", ".kotlin", "node_modules", ".venv",
        "__pycache__", "build", "dist", "out", ".atom-backups",
        ".ssh", ".aws", ".azure", ".kube", ".gnupg", ".terraform", "secrets"
    )
    private val SENSITIVE_FILE_NAMES = setOf(
        ".npmrc", ".pypirc", ".netrc", "id_rsa", "id_ed25519",
        "local.properties", "keystore.properties", "credentials"
    )
    private val SENSITIVE_EXTENSIONS = setOf("jks", "keystore", "p12", "pfx", "pem", "key")

    private data class SourceFile(val path: String, val bytes: ByteArray)

    /**
     * Uploads an imported Launcher Studio workspace as a source snapshot
     * and starts the generic cloud build workflow.
     */
    suspend fun uploadWorkspaceAndDispatch(
        context: Context,
        workspace: java.io.File,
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
            require(selectedProfile in setOf("auto", "android", "gradle", "maven", "cmake", "node", "godot", "pawn", "samp")) {
                "Неизвестный профиль облачной сборки."
            }
            val token = AtomGitHubBuildClient.readToken(context)
            require(workspace.isDirectory) { "Рабочая папка проекта не найдена." }
            onProgress("Проверяю файлы рабочей копии на секреты и ограничения…")
            val files = readWorkspaceSnapshot(workspace)
            require(files.isNotEmpty()) { "В рабочей папке нет файлов, подходящих для сборки." }
            val branch = "atom-launcher-${System.currentTimeMillis()}"
            onProgress("Загружаю ${files.size} файлов в отдельную ветку $branch…")
            val commitSha = uploadSnapshot(repo, ref, branch, files, token, onProgress)
            onProgress("Запускаю облачную сборку профиля $selectedProfile…")
            dispatch(repo, branch, selectedProfile, token)
            AtomGitHubBuildClient.saveLastProjectBuild(context, repo, branch, selectedProfile)
            Result.success(
                "Рабочая копия отправлена в $repo, ветка $branch (commit ${commitSha.take(10)}). " +
                    "Облачная сборка $selectedProfile запущена. Исходный ZIP и локальная рабочая папка не изменены."
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun readWorkspaceSnapshot(root: java.io.File): List<SourceFile> {
        val canonicalRoot = root.canonicalFile
        val ignoredDirs = IGNORED_DIRS + setOf(".github", ".vscode", ".fleet")
        val sensitiveNames = SENSITIVE_FILE_NAMES + setOf(".env", ".env.local", ".env.production")
        val sensitiveExtensions = SENSITIVE_EXTENSIONS + setOf("secret", "token", "mobileprovision")
        val result = mutableListOf<SourceFile>()
        var totalBytes = 0L
        fun walk(directory: java.io.File, depth: Int) {
            require(depth <= MAX_DIRECTORY_DEPTH) { "Слишком глубокая структура проекта." }
            val children = directory.listFiles()?.sortedBy { it.name }
                ?: error("Не удалось прочитать папку ${directory.name}.")
            for (child in children) {
                if (child.isDirectory) {
                    if (child.name !in ignoredDirs && !child.name.startsWith(".")) walk(child, depth + 1)
                    continue
                }
                if (!child.isFile || child.name in sensitiveNames || child.name.startsWith(".env.")) continue
                if (child.extension.lowercase() in sensitiveExtensions) continue
                val canonical = child.canonicalFile
                require(canonical.path.startsWith(canonicalRoot.path + java.io.File.separator)) {
                    "Обнаружен файл за пределами рабочей папки."
                }
                require(result.size < MAX_FILES) { "Слишком много файлов (лимит $MAX_FILES)." }
                val size = child.length()
                require(size <= MAX_FILE_BYTES) { "Файл ${child.name} превышает лимит 10 МБ." }
                totalBytes += size
                require(totalBytes <= MAX_TOTAL_BYTES) { "Проект превышает лимит 100 МБ." }
                val relative = canonical.relativeTo(canonicalRoot).invariantSeparatorsPath
                require(relative.split('/').none { it == ".." || it.isBlank() }) { "Недопустимый путь файла." }
                result += SourceFile(relative, child.readBytes())
            }
        }
        walk(canonicalRoot, 0)
        return result
    }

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
            require(selectedProfile in setOf("auto", "android", "gradle", "maven", "cmake", "node", "godot", "pawn", "samp")) {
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
            AtomGitHubBuildClient.saveLastProjectBuild(context, repo, branch, selectedProfile)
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


    suspend fun downloadLatestArtifact(
        context: Context,
        treeUri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val lastBuild = AtomGitHubBuildClient.loadLastProjectBuild(context)
                ?: error("Atom ещё не запускал облачную сборку проекта.")
            val token = AtomGitHubBuildClient.readToken(context)
            val repositoryPath = "/repos/$TARGET_REPOSITORY"
            fun apiGet(path: String): JSONObject {
                val connection = (URL("https://api.github.com$path").openConnection() as HttpURLConnection)
                try {
                    connection.connectTimeout = 20_000
                    connection.readTimeout = 45_000
                    connection.setRequestProperty("Accept", "application/vnd.github+json")
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    connection.setRequestProperty("User-Agent", "Atom-AI-Android")
                    val code = connection.responseCode
                    val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                        ?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) error("GitHub API HTTP $code: $body")
                    return JSONObject(body)
                } finally { connection.disconnect() }
            }
            onProgress("Ищу запуск сборки проекта…")
            val runs = apiGet("$repositoryPath/actions/workflows/project-cloud-build.yml/runs?per_page=50")
                .optJSONArray("workflow_runs") ?: JSONArray()
            val expectedTitle = "${lastBuild.first}@${lastBuild.second}"
            val run = (0 until runs.length()).map { runs.getJSONObject(it) }
                .firstOrNull { it.optString("display_title").contains(expectedTitle) }
                ?: error("Запуск для ${lastBuild.first}@${lastBuild.second} пока не найден.")
            if (run.optString("status") != "completed" || run.optString("conclusion") != "success") {
                error("Сборка ещё не завершилась успешно. Статус: ${run.optString("status")}; результат: ${run.optString("conclusion")}.")
            }
            val runId = run.getLong("id")
            val artifacts = apiGet("$repositoryPath/actions/runs/$runId/artifacts?per_page=50")
                .optJSONArray("artifacts") ?: JSONArray()
            val artifact = (0 until artifacts.length()).map { artifacts.getJSONObject(it) }
                .firstOrNull { !it.optBoolean("expired") }
                ?: error("Успешная сборка не содержит доступных артефактов.")
            val artifactId = artifact.getLong("id")
            val artifactName = artifact.optString("name", "build-artifact")
            onProgress("Скачиваю артефакт $artifactName…")
            val downloadUrl = "https://api.github.com$repositoryPath/actions/artifacts/$artifactId/zip"
            val redirectConnection = (URL(downloadUrl).openConnection() as HttpURLConnection)
            val location: String
            try {
                redirectConnection.instanceFollowRedirects = false
                redirectConnection.connectTimeout = 20_000
                redirectConnection.readTimeout = 30_000
                redirectConnection.setRequestProperty("Accept", "application/vnd.github+json")
                redirectConnection.setRequestProperty("Authorization", "Bearer $token")
                redirectConnection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                redirectConnection.setRequestProperty("User-Agent", "Atom-AI-Android")
                val code = redirectConnection.responseCode
                if (code !in 300..399) error("GitHub не выдал ссылку на ZIP артефакта (HTTP $code).")
                location = redirectConnection.getHeaderField("Location")
                    ?: error("GitHub не вернул временную ссылку на артефакт.")
            } finally { redirectConnection.disconnect() }

            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocument = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
            val folderName = "Atom-Build-${lastBuild.second.take(40).replace('/', '-')}-run-$runId"
            val outputFolder = findOrCreateDirectory(context, treeUri, rootDocument, folderName)
            val artifactConnection = (URL(location).openConnection() as HttpURLConnection)
            var downloaded = 0L
            var extracted = 0L
            var entries = 0
            try {
                artifactConnection.connectTimeout = 20_000
                artifactConnection.readTimeout = 60_000
                artifactConnection.setRequestProperty("User-Agent", "Atom-AI-Android")
                if (artifactConnection.responseCode !in 200..299) {
                    error("Не удалось скачать артефакт (HTTP ${artifactConnection.responseCode}).")
                }
                val seenArtifactPaths = mutableSetOf<String>()
                ZipInputStream(BufferedInputStream(artifactConnection.inputStream)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        entries++
                        require(entries <= 500) { "В артефакте больше 500 элементов." }
                        val raw = entry.name.replace('\\', '/')
                        val parts = raw.trimEnd('/').split('/')
                        require(raw.length <= 1024 && !raw.startsWith("/") && parts.all {
                            it.isNotBlank() && it != "." && it != ".." && it.length <= 255 &&
                                it.none { char -> char.isISOControl() }
                        }) {
                            "Артефакт содержит небезопасный путь: ${entry.name}"
                        }
                        val normalizedPath = parts.joinToString("/")
                        if (!entry.isDirectory) {
                            require(seenArtifactPaths.add(normalizedPath)) {
                                "Артефакт содержит повторяющийся путь: $normalizedPath"
                            }
                        }
                        var parent = outputFolder
                        for (segment in parts.dropLast(1)) {
                            parent = findOrCreateDirectory(context, treeUri, parent, segment)
                        }
                        if (entry.isDirectory) {
                            findOrCreateDirectory(context, treeUri, parent, parts.last())
                        } else {
                            val fileUri = DocumentsContract.createDocument(
                                context.contentResolver,
                                parent,
                                "application/octet-stream",
                                parts.last()
                            ) ?: error("Не удалось создать файл ${entry.name} в папке результата.")
                            try {
                                context.contentResolver.openOutputStream(fileUri, "w")?.use { rawOutput ->
                                    BufferedOutputStream(rawOutput).use { output ->
                                        val buffer = ByteArray(16 * 1024)
                                        while (true) {
                                            val count = zip.read(buffer)
                                            if (count < 0) break
                                            downloaded += count
                                            extracted += count
                                            require(downloaded <= 200L * 1024L * 1024L &&
                                                extracted <= 200L * 1024L * 1024L) {
                                                "Артефакт превышает лимит 200 МБ."
                                            }
                                            output.write(buffer, 0, count)
                                        }
                                    }
                                } ?: error("Не удалось записать файл ${entry.name}.")
                            } catch (error: Exception) {
                                runCatching { DocumentsContract.deleteDocument(context.contentResolver, fileUri) }
                                throw error
                            }
                        }
                        zip.closeEntry()
                    }
                }
            } finally { artifactConnection.disconnect() }
            Result.success("Артефакт $artifactName распакован в папку $folderName выбранного каталога. Элементов: $entries; данных: ${downloaded / (1024 * 1024)} МБ.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * Mirrors one already-approved active-project file into the user-selected SAF
     * source folder. Only a single validated relative path is touched.
     */
    fun syncApprovedProjectFile(
        context: Context,
        treeUri: Uri,
        projectRoot: java.io.File,
        relativePath: String,
        expectedPreviousText: String?,
        expectDestinationMissing: Boolean
    ): Result<String> = runCatching {
        val segments = relativePath.replace('\\', '/').split('/')
        require(segments.isNotEmpty() && segments.all {
            it.isNotBlank() && it != "." && it != ".." && !it.startsWith(".") &&
                it !in IGNORED_DIRS && !it.contains(':')
        }) { "Недопустимый путь синхронизации." }
        val root = projectRoot.canonicalFile
        val source = java.io.File(root, segments.joinToString(java.io.File.separator)).canonicalFile
        require(source.path.startsWith(root.path + java.io.File.separator) && source.isFile) {
            "Подтверждённый файл не находится внутри активного проекта."
        }
        require(source.length() <= MAX_FILE_BYTES) { "Файл превышает лимит синхронизации 10 МБ." }

        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        var parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        for (segment in segments.dropLast(1)) {
            parent = findOrCreateDirectory(context, treeUri, parent, segment)
        }

        val fileName = segments.last()
        val parentId = DocumentsContract.getDocumentId(parent)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        var existingFile: Uri? = null
        var existingSize: Long? = null
        var conflictingDirectory = false
        resolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            ),
            null, null, null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == fileName) {
                    val documentUri = DocumentsContract.buildDocumentUriUsingTree(
                        treeUri, cursor.getString(idColumn)
                    )
                    if (cursor.getString(mimeColumn) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        conflictingDirectory = true
                    } else {
                        existingFile = documentUri
                        existingSize = if (cursor.isNull(sizeColumn)) null else cursor.getLong(sizeColumn)
                    }
                }
            }
        } ?: error("Провайдер хранилища не смог просмотреть целевую папку.")
        require(!conflictingDirectory) {
            "В целевой папке уже существует каталог с именем $fileName."
        }
        if (expectDestinationMissing) {
            require(existingFile == null) {
                "В целевой папке уже есть $relativePath. Синхронизация остановлена, чтобы не перезаписать чужой файл."
            }
        } else {
            val current = existingFile ?: error(
                "В выбранной папке не найден исходный файл $relativePath. Выберите папку, из которой был импортирован проект."
            )
            val verifiedExistingSize = existingSize
            require(verifiedExistingSize != null && verifiedExistingSize <= MAX_FILE_BYTES) {
                "Не удалось безопасно проверить размер исходного файла $relativePath."
            }
            val currentText = resolver.openInputStream(current)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: error("Не удалось проверить исходную версию $relativePath.")
            require(currentText == expectedPreviousText) {
                "Содержимое $relativePath в выбранной папке отличается от исходной версии проекта. Перезапись отменена."
            }
        }

        // Write the complete replacement to a temporary document first. The
        // existing file is not touched unless the new contents are fully written.
        val nonce = java.util.UUID.randomUUID().toString()
        val tempName = ".atom-sync-$nonce.tmp"
        val temporary = DocumentsContract.createDocument(
            resolver, parent, "application/octet-stream", tempName
        ) ?: error("Не удалось создать временный файл синхронизации.")
        try {
            source.inputStream().use { input ->
                resolver.openOutputStream(temporary, "w")?.use { output ->
                    input.copyTo(output)
                    output.flush()
                } ?: error("Не удалось записать временный файл синхронизации.")
            }
        } catch (error: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, temporary) }
            throw error
        }

        var previousBackup: Uri? = null
        try {
            existingFile?.let { old ->
                previousBackup = DocumentsContract.renameDocument(
                    resolver, old, ".atom-sync-backup-$nonce"
                ) ?: error("Хранилище не поддерживает безопасную замену существующего файла; оригинал сохранён.")
            }
            DocumentsContract.renameDocument(resolver, temporary, fileName)
                ?: error("Хранилище не поддерживает публикацию временного файла; исходная версия сохранена.")
            val cleanupWarning = previousBackup?.let { backup ->
                if (DocumentsContract.deleteDocument(resolver, backup)) "" else
                    " Временная резервная копия оставлена в целевой папке, поскольку хранилище не позволило её удалить."
            }.orEmpty()
            "Файл $relativePath синхронизирован с выбранной папкой.$cleanupWarning"
        } catch (error: Exception) {
            // If the old document was moved aside but publishing the replacement
            // failed, restore the old name before returning the failure.
            previousBackup?.let { backup ->
                runCatching { DocumentsContract.renameDocument(resolver, backup, fileName) }
            }
            runCatching { DocumentsContract.deleteDocument(resolver, temporary) }
            throw error
        }
    }

    private fun findOrCreateDirectory(
        context: Context,
        treeUri: Uri,
        parentUri: Uri,
        name: String
    ): Uri {
        val parentId = DocumentsContract.getDocumentId(parentUri)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == name &&
                    cursor.getString(mimeColumn) == DocumentsContract.Document.MIME_TYPE_DIR) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idColumn))
                }
            }
        }
        return DocumentsContract.createDocument(
            context.contentResolver, parentUri, DocumentsContract.Document.MIME_TYPE_DIR, name
        ) ?: error("Не удалось создать папку $name.")
    }

    private fun readProject(context: Context, treeUri: Uri): List<SourceFile> {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val result = mutableListOf<SourceFile>()
        val seenPaths = mutableSetOf<String>()
        var total = 0

        fun walk(parentId: String, prefix: String, depth: Int) {
            require(depth <= MAX_DIRECTORY_DEPTH) { "Структура проекта глубже лимита $MAX_DIRECTORY_DEPTH папок." }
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
                    val extension = name.substringAfterLast('.', "").lowercase()
                    if (name in IGNORED_DIRS || name == ".env" || name.startsWith(".env.") ||
                        name.endsWith(".env") || name in SENSITIVE_FILE_NAMES ||
                        extension in SENSITIVE_EXTENSIONS) continue
                    require(name.isNotBlank() && name.length <= 255 && name != "." && name != ".." &&
                        !name.contains('/') && !name.contains('\\') && name.none { it.isISOControl() }) {
                        "В проекте найдено имя файла с недопустимыми символами."
                    }
                    val relative = if (prefix.isEmpty()) name else "$prefix/$name"
                    val mime = cursor.getString(mimeColumn)
                    require(relative.length <= 1024) { "Путь файла проекта слишком длинный: $relative." }
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(id, relative, depth + 1)
                    } else {
                        require(seenPaths.add(relative)) { "Повторяющийся путь файла проекта: $relative." }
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
        walk(rootId, "", 0)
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
        val encodedRef = URLEncoder.encode(baseRef, "UTF-8").replace("+", "%20")
        val baseReference = api("GET", "$repoPath/commits/$encodedRef", token)
        val baseCommitSha = baseReference.getString("sha")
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
