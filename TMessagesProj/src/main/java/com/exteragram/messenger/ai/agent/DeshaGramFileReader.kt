/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.agent

import org.telegram.messenger.FileLog
import java.io.File
import java.util.zip.ZipInputStream

object DeshaGramFileReader {

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
    private val mediaExtensions = setOf("mp4", "mkv", "avi", "mov", "mp3", "ogg", "m4a", "opus", "flac", "wav")

    fun isImage(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in imageExtensions

    fun isMedia(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in mediaExtensions

    fun extractText(file: File): String? {
        val name = file.name.lowercase()
        return try {
            when {
                name.endsWith(".docx") -> readDocx(file)
                name.endsWith(".xlsx") || name.endsWith(".pptx") -> readOfficeXml(file)
                name.endsWith(".zip") -> readZipListing(file)
                isImage(name) || isMedia(name) -> null
                name.endsWith(".pdf") -> null
                else -> readPlain(file)
            }
        } catch (e: Exception) {
            FileLog.e(e)
            null
        }
    }

    private fun readPlain(file: File): String? {
        if (file.length() > 20L * 1024 * 1024) return null
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return null
        if (bytes.take(4096).any { it == 0.toByte() }) return null
        return String(bytes, Charsets.UTF_8).take(60_000)
    }

    private fun readDocx(file: File): String? {
        ZipInputStream(file.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xml = zip.readBytes().toString(Charsets.UTF_8)
                    return xml
                        .replace("</w:p>", "\n")
                        .replace("<w:br/>", "\n")
                        .replace("<w:tab/>", "\t")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&quot;", "\"")
                        .replace("&apos;", "'")
                        .trim()
                        .take(60_000)
                }
                entry = zip.nextEntry
            }
        }
        return null
    }

    private fun readOfficeXml(file: File): String? {
        val builder = StringBuilder()
        ZipInputStream(file.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && builder.length < 60_000) {
                if (entry.name.endsWith(".xml") && !entry.name.contains("_rels")) {
                    val xml = zip.readBytes().toString(Charsets.UTF_8)
                    val text = xml.replace(Regex("<[^>]+>"), " ")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .trim()
                    if (text.isNotEmpty()) builder.append(text).append('\n')
                }
                entry = zip.nextEntry
            }
        }
        return builder.toString().trim().take(60_000).ifEmpty { null }
    }

    private fun readZipListing(file: File): String? {
        val builder = StringBuilder("محتوى الأرشيف:\n")
        ZipInputStream(file.inputStream()).use { zip ->
            var entry = zip.nextEntry
            var count = 0
            while (entry != null && count < 200) {
                builder.append("- ").append(entry.name).append('\n')
                count++
                entry = zip.nextEntry
            }
        }
        return builder.toString()
    }
}