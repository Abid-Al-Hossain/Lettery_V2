package com.example.letterly


import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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

data class Results(val rows: List<String>, val total: Int, val offset: Int, val counting: Boolean = false)

class WordRepository(private val context: Context) {
    private lateinit var db: SQLiteDatabase

    // Validate on cold open, changed files and after repair. Reuse a successful
    // check only within this process, never across app restarts.
    private fun File.hasDigest(expected: String, size: Long): Boolean {
        if (!isFile || length() != size) return false
        if (verified == (absolutePath to lastModified()) && inputStream().use { it.read() } == 83) return true
        val md = MessageDigest.getInstance("SHA-256")
        inputStream().use { file ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val n = file.read(buffer)
                if (n < 0) break
                md.update(buffer, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) } == expected
    }

    private fun connect(target: File) {
        // Keep all user writes in a different file. Never let Android's default
        // corruption handler erase the user's library or any attached databases.
        val user = File(target.parentFile, "personal.sqlite")
        val connection = SQLiteDatabase.openDatabase(user.path, null,
            SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.NO_LOCALIZED_COLLATORS) { _ -> }
        try {
            connection.execSQL("""CREATE TABLE IF NOT EXISTS personal(
                word TEXT PRIMARY KEY, folded TEXT NOT NULL, puzzle TEXT UNIQUE,
                bits INTEGER, signature TEXT, json TEXT NOT NULL)""")
            connection.execSQL("CREATE TABLE IF NOT EXISTS examples(word TEXT PRIMARY KEY, sentence TEXT NOT NULL)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS my_lookup ON personal(folded)")
            connection.execSQL("CREATE TABLE IF NOT EXISTS my_links(src TEXT,kind INTEGER,target TEXT,owner TEXT)")
            connection.execSQL("ATTACH DATABASE ? AS book", arrayOf(target.path))
            connection.execSQL("""CREATE TEMP VIEW personal_words AS
                SELECT puzzle AS word,length(puzzle) AS size,2 AS tier,bits,signature,0 AS pop
                FROM personal WHERE puzzle IS NOT NULL""")
            connection.execSQL("""CREATE TEMP VIEW words AS
                SELECT word,size,tier,bits,signature,pop FROM book.words
                UNION ALL SELECT * FROM personal_words""")
            connection.execSQL("""CREATE TEMP VIEW links AS
                SELECT src,kind,target FROM book.links UNION ALL SELECT src,kind,target FROM my_links""")
            db = connection
        } catch (e: Exception) {
            connection.close()
            throw e
        }
    }

    private fun personalWord(text: String) = db.rawQuery(
        "SELECT word FROM personal WHERE word=? OR puzzle=? LIMIT 1", arrayOf(text,text)
    ).use { if (it.moveToFirst()) it.getString(0) else null }

    suspend fun myWords() = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT word FROM personal ORDER BY folded, word",null).use {
            buildList { while(it.moveToNext()) add(it.getString(0)) }
        }
    }

    suspend fun saveWord(original: String?, title: String, entries: JSONArray) = withContext(Dispatchers.IO) {
        val word = headword(title)
        require(word.length in 1..256 && word.any { it.isLetter() }) { "Enter a word or phrase of up to 256 characters." }
        val puzzle = word.lowercase().takeIf { it.all { c -> c in 'a'..'z' } }
        require(entries.length()>0)
        db.beginTransaction()
        try {
            if (original!=null) {
                removeEntry(original)
                if (word != original) db.execSQL("UPDATE examples SET word=? WHERE word=?", arrayOf(word,original))
            }
            require(lookup(word).isEmpty()) { "This spelling already exists. Use My words to edit your own entries." }
            var bits = 0
            for (i in 0 until entries.length()) {
                val block = entries.getJSONObject(i)
                block.put("title",word)
                val part = personalParts.indexOf(block.getString("pos"))
                if (part in 0..10) bits = bits or (1 shl part)
                val senses = block.getJSONArray("senses")
                for (j in 0 until senses.length()) {
                    val sense = senses.getJSONObject(j)
                    require(sense.getString("meaning").isNotBlank()) { "Each meaning needs a definition." }
                    if (puzzle == null) continue
                    for ((kind,field) in listOf("synonyms","antonyms").withIndex()) {
                        val names=sense.optJSONArray(field) ?: continue
                        for (k in 0 until names.length()) {
                            val other = names.getString(k).lowercase()
                            if (other==puzzle || !other.matches(Regex("[a-z]+"))) continue
                            for ((a,b) in listOf(puzzle to other, other to puzzle))
                                db.execSQL("INSERT INTO my_links VALUES(?,?,?,?)",arrayOf<Any>(a,kind,b,word))
                        }
                    }
                }
            }
            db.execSQL("INSERT INTO personal VALUES(?,?,?,?,?,?)",arrayOf<Any?>(word,lookupKey(word),puzzle,bits,
                puzzle?.toList()?.sorted()?.joinToString(""),entries.toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        word
    }

    private fun removeEntry(word: String) {
        check(db.delete("personal","word=?",arrayOf(word))==1)
        db.delete("my_links","owner=?",arrayOf(word))
    }

    suspend fun removeWord(word: String) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            removeEntry(word)
            db.delete("examples","word=?", arrayOf(word))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private fun lookup(word: String): List<String> {
        val typed = headword(word)
        personalWord(typed)?.let { return listOf(it) }
        val exact = "SELECT word FROM book.words WHERE word=? UNION ALL SELECT word FROM extra WHERE word=?"
        db.rawQuery(exact, arrayOf(typed,typed)).use {
            if (it.moveToFirst()) return listOf(it.getString(0))
        }
        val key = lookupKey(typed)
        val sql = "SELECT word FROM book.words WHERE word=? UNION ALL SELECT word FROM extra WHERE folded=? " +
            "UNION ALL SELECT word FROM personal WHERE folded=?"
        return db.rawQuery(sql, arrayOf(key,key,key)).use {
            buildList { while(it.moveToNext()) add(it.getString(0)) }
        }
    }

    suspend fun suggestions(input: String, correct: Boolean): List<String> = withContext(Dispatchers.IO) {
        val key = lookupKey(input)
        if (key.isEmpty() || key.length > 960) return@withContext emptyList()
        val candidates = linkedMapOf<String,Int>()
        val distances = mutableMapOf<String,Int>()
        fun collect(sql: String, args: Array<String>, distance:Int) {
            db.rawQuery(sql,args).use {
                while (it.moveToNext()) {
                    val word=it.getString(0)
                    candidates[word]=it.getInt(1)
                    distances[word]=minOf(distance, distances[word] ?: 4)
                }
            }
        }
        if (correct) collect("SELECT base,0 FROM variants WHERE form=? LIMIT 6",arrayOf(key),0)
        val range=arrayOf(key,key+"\uFFFF")
        collect("SELECT word,pop FROM book.words WHERE word>=? AND word<? ORDER BY pop+9*length(word),tier,word LIMIT 24",range,3)
        collect("SELECT word,1000 FROM extra WHERE folded>=? AND folded<? ORDER BY folded LIMIT 16",range,3)
        collect("SELECT word,0 FROM personal WHERE folded>=? AND folded<? LIMIT 12",range,3)
        if (correct && key.length in 2..MAX_LETTERS) {
            for (batch in nearSpellings(key).chunked(400)) {
                coroutineContext.ensureActive()
                val marks = batch.joinToString(",") { "?" }
                val args = batch.toTypedArray()
                collect("SELECT word,pop FROM book.words WHERE word IN ($marks)",args,1)
                collect("SELECT word,1000 FROM extra WHERE folded IN ($marks)",args,1)
                collect("SELECT word,0 FROM personal WHERE folded IN ($marks)",args,1)
            }
            if (key.length in 5..24 && distances.values.count { it==1 } < 6) {
                // Bound the second pass to common words and a narrow length range.
                db.rawQuery("SELECT word,pop FROM book.words WHERE tier=0 AND size BETWEEN ? AND ? AND pop<999",
                    arrayOf((key.length-2).toString(),(key.length+2).toString())).use { c ->
                    while (c.moveToNext()) {
                        if (c.position % 128 == 0) coroutineContext.ensureActive()
                        val word=c.getString(0)
                        if (withinTwo(key,word)) {
                            candidates[word]=c.getInt(1)
                            distances[word]=minOf(2, distances[word] ?: 4)
                        }
                    }
                }
            }
        }
        candidates.keys.filter { !correct || it != input }.sortedWith(compareBy<String>(
            { if (it==input) -1 else if (lookupKey(it)==key) 0 else distances[it] ?: 3 },
            { candidates.getValue(it)+9*it.length }, { it.length }, { it }
        )).distinctBy { lookupKey(it) }.take(6)
    }

    data class ContextExample(val text: String, val id: Long, val credit: String, val kind: String)

    suspend fun usage(word:String) = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT example,source_id,credit,kind FROM book.usage WHERE word=?",arrayOf(word)).use {
            if (it.moveToFirst()) ContextExample(it.getString(0),it.getLong(1),it.getString(2),it.getString(3))
            else null
        }
    }

    suspend fun exampleNote(word: String) = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT sentence FROM examples WHERE word=?", arrayOf(word)).use {
            if (it.moveToFirst()) it.getString(0) else ""
        }
    }

    suspend fun saveExample(word: String, sentence: String) = withContext(Dispatchers.IO) {
        if (sentence.isBlank()) db.delete("examples", "word=?", arrayOf(word))
        else db.execSQL("INSERT OR REPLACE INTO examples(word,sentence) VALUES(?,?)", arrayOf(word,sentence.trim()))
        Unit
    }

    suspend fun baseWords(word:String) = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT base FROM variants WHERE form=? ORDER BY base LIMIT 12",arrayOf(word)).use {
            buildList { while(it.moveToNext()) add(it.getString(0)) }
        }
    }

    suspend fun frequency(word: String) = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT pop FROM book.words WHERE word=?", arrayOf(word.lowercase())).use {
            if (!it.moveToFirst()) "" else when (it.getInt(0)) {
                in 0..350 -> "Very common"
                in 351..450 -> "Common"
                in 451..550 -> "Less common"
                else -> "Rare or unranked"
            }
        }
    }

    suspend fun distribution(query: Search) = withContext(Dispatchers.IO) {
        val plan = Matcher.compile(query)
        val counts = Array(Matcher.slots(query.text).size) { IntArray(26) }
        db.rawQuery("SELECT word FROM words WHERE "+plan.where,plan.args.toTypedArray()).use {
            while(it.moveToNext()) {
                if (it.position % 128 == 0) coroutineContext.ensureActive()
                val word=it.getString(0)
                if (word.length==counts.size) word.forEachIndexed { i,c -> counts[i][c-'a']++ }
            }
        }
        counts
    }

    suspend fun open(progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val assets = context.assets
        val meta = JSONObject(assets.open("lexicon.meta").bufferedReader().use { it.readText() })
        val hash = meta.getString("sha256")
        val directory = context.noBackupFilesDir
        val target = File(directory, "words-$hash.db")
        synchronized(WordRepository::class.java) {
            if (!target.hasDigest(hash, meta.getLong("bytes"))) {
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
                    check(temp.length() == meta.getLong("bytes"))
                    check(temp.renameTo(target)) { "Could not install the dictionary." }
                } finally {
                    temp.delete()
                }
            }
            connect(target)
            verified = target.absolutePath to target.lastModified()
            directory.listFiles()?.filter { it != target && it.name.matches(Regex("words-[a-f0-9]{64}[.]db")) }
                ?.forEach { it.delete() }
        }
    }

    private fun count(plan: Plan, signal: CancellationSignal) =
        db.rawQuery("SELECT count(*) FROM words WHERE " + plan.where, plan.args.toTypedArray(), signal)
            .use { it.moveToFirst(); it.getInt(0) }

    suspend fun count(plan: Plan): Int = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                continuation.resume(count(plan,signal))
            } catch (e: Exception) {
                continuation.resumeWithException(e)
            }
        }
    }

    suspend fun page(plan: Plan, start: Int, knownTotal: Int?, deferCount: Boolean = false): Results =
        withContext(Dispatchers.IO) {
            plan.lookup?.let { typed ->
                val matches = lookup(typed)
                return@withContext Results(matches.drop(start).take(PAGE), matches.size, start)
            }
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                try {
                    // Put ORDER BY on the compound query. Ordering an outer view
                    // forces SQLite to materialize and sort all matching rows first.
                    val size = if (knownTotal == null) PAGE + 1 else PAGE
                    val order = if (plan.order == "tier, word") "pop, tier, word" else plan.order
                    val sql = "SELECT word,pop,tier FROM book.words WHERE ${plan.where} " +
                        "UNION ALL SELECT word,pop,tier FROM personal_words WHERE ${plan.where} " +
                        "ORDER BY $order LIMIT $size OFFSET $start"
                    val args = (plan.args + plan.args).toTypedArray()
                    val rows = db.rawQuery(sql, args, signal).use {
                        buildList { while (it.moveToNext()) add(it.getString(0)) }
                    }
                    val pending = knownTotal == null && rows.size > PAGE && deferCount
                    val total = knownTotal ?: when {
                        pending -> PAGE
                        rows.size <= PAGE -> start + rows.size
                        else -> count(plan,signal)
                    }
                    continuation.resume(Results(rows.take(PAGE),total,start,pending))
                } catch (e: Exception) {
                    continuation.resumeWithException(e)
                }
            }
        }

    suspend fun details(word: String): JSONArray = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT json FROM personal WHERE word=? OR puzzle=?",arrayOf(word,word)).use {
            if(it.moveToFirst()) return@withContext JSONArray(it.getString(0))
        }
        val sql = "SELECT data FROM book.words JOIN details USING(id) WHERE word=? " +
            "UNION ALL SELECT data FROM extra WHERE word=?"
        val index = db.rawQuery(sql,arrayOf(word,word)).use {
            if (!it.moveToFirst()) return@withContext JSONArray()
            it.getInt(0)
        }
        db.rawQuery("SELECT payload FROM blocks WHERE id=?",arrayOf((index/128).toString())).use {
            check(it.moveToFirst())
            InflaterInputStream(it.getBlob(0).inputStream()).bufferedReader().use { input ->
                JSONArray(input.readText().split('\u0000')[index%128])
            }
        }
    }

    suspend fun export(plan: Plan, output: OutputStream) = withContext(Dispatchers.IO) {
        output.bufferedWriter().use { writer ->
            plan.lookup?.let { typed ->
                lookup(typed).forEach { writer.write(it); writer.newLine() }
                return@use
            }
            db.rawQuery(plan.ordered(), plan.args.toTypedArray()).use {
                while (it.moveToNext()) {
                    writer.write(it.getString(0))
                    writer.newLine()
                }
            }
        }
    }

    fun close() { if (::db.isInitialized) db.close() }

    companion object {
        const val PAGE = 80
        private var verified: Pair<String, Long>? = null
    }
}
