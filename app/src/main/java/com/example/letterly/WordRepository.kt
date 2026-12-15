package com.example.letterly


import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Results(val rows: List<String>, val total: Int, val offset: Int)

class WordRepository(private val context: Context) {
    private lateinit var db: SQLiteDatabase

    suspend fun open(progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val assets = context.assets
        val meta = JSONObject(assets.open("lexicon.meta").bufferedReader().use { it.readText() })
        val hash = meta.getString("sha256")
        val directory = context.noBackupFilesDir
        val target = File(directory, "words-$hash.db")
        synchronized(WordRepository::class.java) {
            if (target.length() != meta.getLong("bytes")) {
                val temp = File(directory, "install.tmp")
                try {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val chunks = meta.getInt("chunks")
                    DigestOutputStream(temp.outputStream().buffered(), digest).use { stream ->
                        repeat(chunks) { index ->
                            val part = index.toString().padStart(3, '0')
                            GZIPInputStream(assets.open("lexicon.$part.ldat"), 65536).use {
                                it.copyTo(stream, 65536)
                            }
                            progress((index + 1) * 100 / chunks)
                        }
                    }
                    check(digest.digest().joinToString("") { "%02x".format(it) } == hash) {
                        "The bundled dictionary failed verification."
                    }
                    check(temp.renameTo(target)) { "Could not install the dictionary." }
                } finally {
                    temp.delete()
                }
            }
            db = SQLiteDatabase.openDatabase(target.path, null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
            directory.listFiles()?.filter { it != target && it.name.matches(Regex("words-[a-f0-9]{64}[.]db")) }
                ?.forEach { it.delete() }
        }
    }

    suspend fun page(plan: Plan, start: Int, knownTotal: Int?): Results =
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                try {
                    val args = plan.args.toTypedArray()
                    val rows = db.rawQuery(plan.select() + " LIMIT $PAGE OFFSET $start", args, signal).use {
                        buildList { while (it.moveToNext()) add(it.getString(0)) }
                    }
                    val total = knownTotal ?: if (rows.size < PAGE) rows.size else {
                        db.rawQuery("SELECT count(*) FROM words WHERE " + plan.where, args, signal)
                            .use { it.moveToFirst(); it.getInt(0) }
                    }
                    continuation.resume(Results(rows, total, start))
                } catch (e: Exception) {
                    continuation.resumeWithException(e)
                }
            }
        }

    suspend fun details(word: String): JSONArray = withContext(Dispatchers.IO) {
        val sql = "SELECT data FROM words JOIN details USING(id) WHERE word=?"
        db.rawQuery(sql, arrayOf(word)).use { cursor ->
            if (!cursor.moveToFirst()) return@withContext JSONArray()
            InflaterInputStream(cursor.getBlob(0).inputStream()).bufferedReader().use { JSONArray(it.readText()) }
        }
    }

    suspend fun export(plan: Plan, output: OutputStream) = withContext(Dispatchers.IO) {
        output.bufferedWriter().use { writer ->
            db.rawQuery(plan.select(), plan.args.toTypedArray()).use {
                while (it.moveToNext()) {
                    writer.write(it.getString(0))
                    writer.newLine()
                }
            }
        }
    }

    fun close() { if (::db.isInitialized) db.close() }

    companion object { const val PAGE = 80 }
}
