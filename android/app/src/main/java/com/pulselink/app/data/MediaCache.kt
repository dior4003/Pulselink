package com.pulselink.app.data

import android.content.Context
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

class MediaCache(context: Context) {
    private val cacheDir = File(context.filesDir, "pulselink_media").apply { mkdirs() }
    private val client = OkHttpClient()

    private fun hashKey(url: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(28)
    }

    private fun extractExtension(url: String, fallbackName: String): String {
        val cleanUrl = url.substringBefore("?").substringBefore("#")
        val urlExt = cleanUrl.substringAfterLast(".", "").lowercase()
        if (urlExt.length in 2..5 && urlExt.all { it.isLetterOrDigit() }) {
            return ".$urlExt"
        }
        val fbExt = fallbackName.substringAfterLast(".", "").lowercase()
        if (fbExt.length in 2..5 && fbExt.all { it.isLetterOrDigit() }) {
            return ".$fbExt"
        }
        return ".bin"
    }

    fun getLocalFile(url: String, displayName: String = ""): File {
        val key = hashKey(url)
        val ext = extractExtension(url, displayName)
        return File(cacheDir, "$key$ext")
    }

    fun isCached(url: String, displayName: String = ""): Boolean {
        val f = getLocalFile(url, displayName)
        return f.exists() && f.length() > 0L
    }

    suspend fun getOrDownload(url: String, displayName: String = ""): File = withContext(Dispatchers.IO) {
        val target = getLocalFile(url, displayName)
        if (target.exists() && target.length() > 0L) {
            return@withContext target
        }

        val tmpFile = File(cacheDir, "${target.name}.tmp")
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                throw IllegalStateException("Fayl yuklab olinmadi (${res.code})")
            }
            val body = res.body ?: throw IllegalStateException("Bo‘sh javob")
            tmpFile.outputStream().use { out ->
                body.byteStream().use { input -> input.copyTo(out) }
            }
        }
        if (tmpFile.exists() && tmpFile.length() > 0L) {
            if (target.exists()) target.delete()
            if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
        }
        target
    }

    fun getMimeType(file: File): String {
        val ext = file.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "m4a" -> "audio/mp4"
                "webm" -> "audio/webm"
                "ogg" -> "audio/ogg"
                "mp3" -> "audio/mpeg"
                "wav" -> "audio/wav"
                "aac" -> "audio/aac"
                "pdf" -> "application/pdf"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "*/*"
            }
    }

    fun cacheSizeBytes(): Long = cacheDir.listFiles()?.sumOf { it.length() } ?: 0L

    fun clearCache() {
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }
}
