package com.example.letterly

import android.system.Os
import android.util.AtomicFile
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Cache only a successful full check, next to the private, immutable dictionary.
 * This is a startup optimization, not authentication of external files.
 */
internal class DictionaryReceipt(private val file: File, private val expected: String) {
    private val record = AtomicFile(File(file.parentFile, "words.verified"))

    private fun fingerprint(): String {
        val stat = Os.stat(file.path)
        val sample = MessageDigest.getInstance("SHA-256")
        val page = ByteArray(4096)
        RandomAccessFile(file, "r").use { input ->
            val last = input.length() - page.size
            for (i in 0..8) {
                input.seek(last * i / 8)
                input.readFully(page)
                sample.update(page)
            }
        }
        return listOf(expected, stat.st_dev, stat.st_ino, stat.st_size, stat.st_ctime,
            file.lastModified(), android.util.Base64.encodeToString(sample.digest(), android.util.Base64.NO_WRAP))
            .joinToString("|")
    }

    fun current(): Boolean = try {
        val saved = String(record.readFully(), Charsets.UTF_8)
        val age = System.currentTimeMillis() - saved.substringBefore('\n').toLong()
        age in 0 until TimeUnit.DAYS.toMillis(7) && saved.substringAfter('\n') == fingerprint()
    } catch (_: Exception) { false }

    fun remember() {
        try {
            val text = System.currentTimeMillis().toString() + "\n" + fingerprint()
            val stream = record.startWrite()
            try {
                stream.write(text.toByteArray())
                record.finishWrite(stream)
            } catch (_: Exception) { record.failWrite(stream) }
        } catch (_: Exception) {
            // A full verification on the next open is always safe.
        }
    }
}
