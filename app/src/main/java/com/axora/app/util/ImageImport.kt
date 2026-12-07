package com.axora.app.util

import android.content.Context
import android.net.Uri
import java.io.File

// Выбранное/полученное изображение копируется в filesDir/imported: content-URI живёт недолго.
object ImageImport {

    fun copyToImported(context: Context, uri: Uri, prefix: String = "imported"): File? = runCatching {
        val dir = File(context.filesDir, "imported").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val temp = File(dir, "${prefix}_$stamp.tmp")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { input.copyTo(it) }
        } ?: return null
        if (temp.length() == 0L) {
            temp.delete()
            return null
        }
        // Расширение — по сигнатуре файла, а не всегда ".jpg": иначе PNG/WebP из галереи
        // сохранялись в MediaStore с неверным MIME-типом (и не открывались в некоторых плеерах).
        val target = File(dir, "${prefix}_$stamp.${ImageSpec.imageExtension(readHeader(temp))}")
        if (!temp.renameTo(target)) {
            temp.delete()
            return null
        }
        target
    }.getOrNull()

    private fun readHeader(file: File): ByteArray {
        val header = ByteArray(16)
        file.inputStream().use { input ->
            var read = 0
            while (read < header.size) {
                val chunk = input.read(header, read, header.size - read)
                if (chunk <= 0) break
                read += chunk
            }
            return if (read == header.size) header else header.copyOf(read)
        }
    }
}
