package com.atomai

import android.content.Context
import android.util.Xml
import com.atomai.data.AttachmentEntity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

object AttachmentContextBuilder {
    @Volatile
    private var pdfResourcesReady = false

    suspend fun build(
        context: Context,
        attachments: List<AttachmentEntity>,
        maxCharacters: Int
    ): String = withContext(Dispatchers.IO) {
        val budget = maxCharacters.coerceAtLeast(2_000)
        val output = StringBuilder()
        for (attachment in attachments.distinctBy { it.localPath }) {
            if (output.length >= budget) break
            val remaining = budget - output.length
            val extracted = runCatching {
                extract(context, attachment, remaining.coerceAtMost(24_000))
            }.getOrElse {
                "[Не удалось прочитать файл: ${it.message ?: "ошибка чтения"}]"
            }
            if (extracted.isNotBlank()) {
                output.append("\n\n--- Файл: ")
                    .append(attachment.displayName)
                    .append(" ---\n")
                    .append(extracted.take(remaining.coerceAtLeast(0)))
            }
        }
        output.toString().take(budget)
    }

    private fun extract(context: Context, attachment: AttachmentEntity, limit: Int): String {
        val file = File(attachment.localPath)
        if (!file.isFile) return "[Файл отсутствует в локальном хранилище.]"
        val extension = attachment.displayName.substringAfterLast('.', "").lowercase()
        return when (extension) {
            "txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm",
            "css", "js", "ts", "jsx", "tsx", "kt", "kts", "java", "py", "pyi",
            "c", "h", "cpp", "hpp", "cs", "go", "rs", "swift", "sh", "bash",
            "yaml", "yml", "toml", "ini", "properties", "gradle", "sql", "log",
            "rb", "php", "dart", "vue", "svelte", "diff", "patch", "gd", "tscn", "tres", "godot", "gdshader", "shader", "import" -> readText(file, limit)
            "pdf" -> readPdf(context, file, limit)
            "docx" -> readOfficeZip(file, limit, listOf("word/document.xml"))
            "pptx" -> readOfficeZip(file, limit, listOf("ppt/slides/slide"))
            "xlsx" -> readOfficeZip(file, limit, listOf("xl/sharedStrings.xml", "xl/worksheets/sheet"))
            "odt" -> readOfficeZip(file, limit, listOf("content.xml"))
            "zip" -> readTextFilesFromZip(file, limit)
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "heic" ->
                "[Изображение сохранено локально. Чтобы модель проанализировала его, прикрепите изображение к текущему сообщению и выберите Atom Max 4.0.]"
            else -> "[Файл сохранён локально. Автоматическое извлечение текста для этого формата пока не поддерживается.]"
        }
    }

    private fun readText(file: File, limit: Int): String = buildString {
        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            val iterator = lines.iterator()
            while (iterator.hasNext() && length < limit) {
                append(iterator.next())
                append('\n')
            }
        }
    }.take(limit)

    private fun readPdf(context: Context, file: File, limit: Int): String {
        if (!pdfResourcesReady) {
            synchronized(this) {
                if (!pdfResourcesReady) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    pdfResourcesReady = true
                }
            }
        }
        return PDDocument.load(file).use { document ->
            PDFTextStripper().getText(document).take(limit)
        }
    }

    private fun readOfficeZip(file: File, limit: Int, prefixes: List<String>): String =
        buildString {
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence()
                    .filter { entry -> !entry.isDirectory && prefixes.any { entry.name.startsWith(it) } }
                    .sortedBy { it.name }
                for (entry in entries) {
                    if (length >= limit) break
                    append("\n[")
                    append(entry.name)
                    append("]\n")
                    zip.getInputStream(entry).use { input ->
                        append(readXmlText(input, (limit - length).coerceAtLeast(0)))
                    }
                }
            }
        }.take(limit)

    private fun readXmlText(input: java.io.InputStream, limit: Int): String {
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        val output = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && output.length < limit) {
            if (event == XmlPullParser.TEXT) {
                output.append(parser.text).append(' ')
            }
            event = parser.next()
        }
        return output.toString().take(limit)
    }

    private fun readTextFilesFromZip(file: File, limit: Int): String = buildString {
        ZipInputStream(file.inputStream().buffered()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            val allowed = setOf(
                "txt", "md", "csv", "json", "xml", "html", "css", "js", "ts",
                "kt", "java", "py", "c", "h", "cpp", "go", "rs", "yaml", "yml",
                "toml", "sql", "gradle", "properties", "sh"
            )
            val buffer = ByteArray(8192)
            while (entry != null && length < limit) {
                val extension = entry.name.substringAfterLast('.', "").lowercase()
                if (!entry.isDirectory && extension in allowed) {
                    append("\n[")
                    append(entry.name)
                    append("]\n")
                    while (length < limit) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        val remaining = limit - length
                        append(String(buffer, 0, count.coerceAtMost(remaining), Charsets.UTF_8))
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }.take(limit)
}
