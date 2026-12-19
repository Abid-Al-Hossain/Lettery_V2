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
import java.io.ByteArrayOutputStream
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

    private fun File.hasDigest(expected: String, size: Long): Boolean {
        if (!isFile || length() != size) return false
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
                SELECT puzzle AS word,length(puzzle) AS size,2 AS tier,bits,signature,0 AS pop,rowid AS id,
                coalesce((SELECT flags FROM personal_meta WHERE title=personal.word),0) AS flags
                FROM personal WHERE puzzle IS NOT NULL""")
            connection.execSQL("""CREATE TEMP VIEW words AS
                SELECT word,size,tier,bits,signature,pop FROM book.words
                UNION ALL SELECT word,size,tier,bits,signature,pop FROM personal_words""")
            connection.execSQL("""CREATE TEMP VIEW links AS
                SELECT src,kind,target FROM book.links UNION ALL SELECT src,kind,target FROM my_links""")
            connection.execSQL("""CREATE TEMP TABLE personal_meta(id INTEGER, title TEXT PRIMARY KEY, flags INTEGER,
                word TEXT, size INTEGER, bits INTEGER, repeated INTEGER, grid TEXT, grid_size INTEGER, pop INTEGER, tier INTEGER)""")
            connection.execSQL("CREATE TEMP VIEW personal_extra AS SELECT * FROM personal_meta WHERE title IN (SELECT word FROM personal WHERE puzzle IS NULL)")
            connection.execSQL("CREATE TEMP TABLE personal_clues(term TEXT,doc INTEGER,sense INTEGER)")
            connection.rawQuery("SELECT rowid,word,bits,json FROM personal",null).use {
                while (it.moveToNext()) indexPersonal(connection,it.getLong(0),it.getString(1),it.getInt(2),JSONArray(it.getString(3)))
            }
            db = connection
        } catch (e: Exception) {
            connection.close()
            throw e
        }
    }

    private fun indexPersonal(connection: SQLiteDatabase, id:Long, title: String, bits: Int, blocks:JSONArray) {
        val key = patternKey(title)
        val grid = gridKey(key)
        val letters = key.filter { it.isLetter() }
        var flags = 0
        var number = 0
        val words = Regex("[\\p{L}\\p{N}]+")
        for (i in 0 until blocks.length()) {
            val entry = blocks.getJSONObject(i)
            if (entry.optString("pos")=="name") flags = flags or 1
            val senses = entry.getJSONArray("senses")
            for (j in 0 until senses.length()) {
                number++
                val sense=senses.getJSONObject(j)
                val tokens=words.findAll(sense.getString("meaning").lowercase()).map { it.value }.toMutableSet()
                sense.optJSONArray("labels")?.let { labels ->
                    for(k in 0 until labels.length()) when(labels.getString(k).lowercase()) {
                        "place","toponym" -> flags=flags or 2
                        "abbreviation","initialism","acronym" -> flags=flags or 4
                        "archaic","obsolete","dated","historical" -> flags=flags or 256
                    }
                }
                sense.optJSONArray("topics")?.let { topics ->
                    flags = flags or 512
                    for (k in 0 until topics.length()) {
                        val topic=topics.getString(k).lowercase()
                        if(topic in setOf("geography","places","cities","countries","rivers","towns","villages","geographical")) flags=flags or 2
                        words.findAll(topic).forEach { tokens.add("#"+it.value) }
                    }
                }
                for (token in tokens) connection.execSQL("INSERT INTO personal_clues VALUES(?,?,?)",arrayOf<Any>(token,id,number))
            }
        }
        val attrs = listOf(title.length>1 && title.all { it.isUpperCase() }, '-' in key, '\'' in key, ' ' in key,
            key.any { it.isDigit() }, lookupKey(key)!=key, false, false,
            letters==key && key.length>1 && key==key.reversed(),
            key.zipWithNext().any { (a,b) -> a.isLetter() && a==b },
            key.zipWithNext().any { (a,b) -> a in 'a'..'z' && b in 'a'..'z' && kotlin.math.abs(a-b)==1 })
        attrs.forEachIndexed { i, match -> if (match) flags=flags or (1 shl (i+2)) }
        connection.execSQL("INSERT INTO personal_meta VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any>(id,title,flags,key,key.codePointCount(0,key.length),bits,
                if (letters.toSet().size < letters.length) 1 else 0,grid,grid.codePointCount(0,grid.length),0,2))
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
        val result=transaction { storeWord(original,title,entries) }
        invalidateCards()
        result
    }

    private fun <T> transaction(action:()->T):T {
        db.beginTransaction()
        try {
            val result=action()
            db.setTransactionSuccessful()
            return result
        } finally { db.endTransaction() }
    }

    internal fun snapshot():JSONObject = transaction {
        val words=JSONObject()
        val notes=JSONObject()
        db.rawQuery("SELECT word,json FROM personal",null).use {
            while(it.moveToNext()) words.put(it.getString(0),JSONArray(it.getString(1)))
        }
        db.rawQuery("SELECT word,sentence FROM examples",null).use {
            while(it.moveToNext()) notes.put(it.getString(0),it.getString(1))
        }
        JSONObject().put("words",words).put("notes",notes)
    }

    internal fun importPersonal(snapshot:JSONObject,overwrite:Boolean):Int {
        val skipped=transaction {
            var skippedCount=0
            val words=snapshot.getJSONObject("words")
            for(title in words.keys()) {
                val entries=words.getJSONArray(title)
                val old=personalWord(title)
                if((old!=null && !overwrite) || (old==null && lookup(title).isNotEmpty())) {
                    skippedCount++
                    continue
                }
                require(title==headword(title))
                for(i in 0 until entries.length()) {
                    val block=entries.getJSONObject(i)
                    require(block.getString("source")=="personal" && block.getString("pos") in personalParts)
                    require(block.getJSONArray("senses").length()==1)
                }
                storeWord(old,title,entries)
            }
            val notes=snapshot.getJSONObject("notes")
            val strategy=if(overwrite) "REPLACE" else "IGNORE"
            for(title in notes.keys()) db.execSQL("INSERT OR $strategy INTO examples VALUES(?,?)",arrayOf(title,notes.getString(title)))
            skippedCount
        }
        invalidateCards()
        return skipped
    }

    private fun storeWord(original:String?, title:String, entries:JSONArray):String {
        val word = headword(title)
        require(word.length in 1..256 && word.any { it.isLetter() }) { "Enter a word or phrase of up to 256 characters." }
        val puzzle = word.lowercase().takeIf { it.all { c -> c in 'a'..'z' } }
        require(entries.length()>0)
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
            val rowId = db.rawQuery("SELECT rowid FROM personal WHERE word=?",arrayOf(word)).use { it.moveToFirst(); it.getLong(0) }
            indexPersonal(db,rowId,word,bits,entries)
        return word
    }

    private fun removeEntry(word: String) {
        check(db.delete("personal","word=?",arrayOf(word))==1)
        db.delete("personal_clues","doc IN (SELECT id FROM personal_meta WHERE title=?)",arrayOf(word))
        db.delete("personal_meta","title=?",arrayOf(word))
        db.delete("my_links","owner=?",arrayOf(word))
    }

    suspend fun removeWord(word: String) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            removeEntry(word)
            db.delete("examples","word=?", arrayOf(word))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        invalidateCards()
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
        invalidateCards()
    }

    suspend fun baseWords(word:String) = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT base FROM variants WHERE form=? ORDER BY base LIMIT 12",arrayOf(word)).use {
            buildList { while(it.moveToNext()) add(it.getString(0)) }
        }
    }

    suspend fun pronunciations(word: String) = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT arp,stresses FROM book.phones WHERE word=?",arrayOf(word.lowercase())).use {
            buildList { while (it.moveToNext()) add(it.getString(0) to it.getString(1)) }
        }
    }

    suspend fun spellingVariants(word: String) = withContext(Dispatchers.IO) {
        val key=lookupKey(word)
        db.rawQuery("SELECT word FROM book.words WHERE word=? UNION SELECT word FROM extra WHERE folded=? " +
            "UNION SELECT word FROM personal WHERE folded=?",arrayOf(key,key,key)).use {
            buildList { while (it.moveToNext()) if (it.getString(0)!=word) add(it.getString(0)) }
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

    // Keep filtering on the normalized key, returning the exact title for cards and exports.
    private fun Plan.sources(countOnly: Boolean = false, keysOnly: Boolean = false): String {
        val columns = when {
            countOnly -> "count(*) AS n"
            keysOnly -> "word"
            else -> "word AS result,pop,tier"
        }
        fun personal(sql:String) = sql.replace("book.clues","personal_clues")
        val base = "SELECT $columns FROM book.words WHERE $where UNION ALL " +
            "SELECT $columns FROM personal_words WHERE ${personal(where)}"
        if (!extended) return base
        val condition = where.replace(noDuplicates, "repeated=0")
        val extra = if (countOnly || keysOnly) columns else "title AS result,pop,tier"
        fun source(table: String) = if (!grid) table else
            "(SELECT grid AS word,grid_size AS size,title,bits,repeated,pop,tier,flags,id FROM $table)"
        return "$base UNION ALL SELECT $extra FROM ${source("book.pattern_extra")} WHERE $condition " +
            "UNION ALL SELECT $extra FROM ${source("personal_extra")} WHERE ${personal(condition)}"
    }

    private fun Plan.bindings(): Array<String> =
        List(if (extended) 4 else 2) { args }.flatten().toTypedArray()

    private fun Plan.ranked(reverse:Boolean = false):String {
        val direction = if (reverse) " DESC" else ""
        val rank = if (order == "tier, word") "pop$direction,tier$direction," else ""
        return sources() + " ORDER BY $rank" + "result$direction"
    }

    internal suspend fun builtInCount(pattern:String)=withContext(Dispatchers.IO) {
        require(pattern.length in 1..MAX_LETTERS && pattern.all { it in 'a'..'z' || it=='?' })
        val clause=if('?' in pattern) "size=? AND word GLOB ?" else "size=? AND word=?"
        db.rawQuery("SELECT count(*) FROM book.words WHERE $clause",arrayOf(pattern.length.toString(),pattern)).use {
            it.moveToFirst()
            it.getInt(0)
        }
    }

    suspend fun distribution(query: Search) = withContext(Dispatchers.IO) {
        val plan = Matcher.compile(query)
        val version = synchronized(cards) {
            hints.get(plan)?.let { return@withContext it }
            revision
        }
        val counts = Array(Matcher.slots(query.text).size) { mutableMapOf<Char,Int>() }
        db.rawQuery(plan.sources(keysOnly = true),plan.bindings()).use {
            while(it.moveToNext()) {
                if (it.position % 128 == 0) coroutineContext.ensureActive()
                val word = it.getString(0)
                if (word.length == counts.size) word.forEachIndexed { i,c ->
                    val map = counts[i]
                    map[c] = (map[c] ?: 0) + 1
                }
            }
        }
        synchronized(cards) { if (version == revision) hints.put(plan,counts) }
        counts
    }

    suspend fun open(progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val assets = context.assets
        val meta = JSONObject(assets.open("lexicon.meta").bufferedReader().use { it.readText() })
        val hash = meta.getString("sha256")
        val directory = context.noBackupFilesDir
        val target = File(directory, "words-$hash.db")
        synchronized(WordRepository::class.java) {
            val receipt = DictionaryReceipt(target,hash)
            val expectedSize = meta.getLong("bytes")
            val known = target.isFile && target.length() == expectedSize && receipt.current()
            fun extract() {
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
            if (!known && !target.hasDigest(hash, expectedSize)) extract()
            try {
                connect(target)
                if (!known) receipt.remember()
            } catch (error: android.database.sqlite.SQLiteException) {
                // Never discard the personal database. Only replace a damaged asset.
                if (!known || target.hasDigest(hash, expectedSize)) throw error
                extract()
                connect(target)
                receipt.remember()
            }
            directory.listFiles()?.filter { it != target && it.name.matches(Regex("words-[a-f0-9]{64}[.]db")) }
                ?.forEach { it.delete() }
        }
    }

    private fun count(plan: Plan, signal: CancellationSignal) =
        db.rawQuery("SELECT sum(n) FROM (" + plan.sources(true) + ")", plan.bindings(), signal)
            .use { it.moveToFirst(); it.getInt(0) }

    suspend fun count(plan: Plan): Int = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                val previous = synchronized(cards) { firstPages.get(plan) }
                val total = count(plan,signal)
                synchronized(cards) {
                    if (previous?.counting == true && firstPages.get(plan) === previous) {
                        firstPages.put(plan,previous.copy(total=total,counting=false))
                    }
                }
                continuation.resume(total)
            } catch (e: Exception) {
                continuation.resumeWithException(e)
            }
        }
    }

    suspend fun page(plan: Plan, start: Int, knownTotal: Int?, deferCount: Boolean = false): Results =
        withContext(Dispatchers.IO) {
            val first = start == 0 && knownTotal == null
            val version = synchronized(cards) {
                if (first) firstPages.get(plan)?.let {
                    if (!it.counting || deferCount) return@withContext it
                }
                revision
            }
            fun remember(results: Results): Results {
                if (first) synchronized(cards) { if (version == revision) firstPages.put(plan, results) }
                return results
            }
            plan.lookup?.let { typed ->
                val matches = lookup(typed)
                return@withContext remember(Results(matches.drop(start).take(PAGE), matches.size, start))
            }
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                try {
                    // Put ORDER BY on the compound query. Ordering an outer view
                    // forces SQLite to materialize and sort all matching rows first.
                    val size = if (knownTotal == null) PAGE + 1 else (knownTotal-start).coerceIn(0,PAGE)
                    val tail = (knownTotal ?: 0) - start - size
                    val reverse = knownTotal != null && tail in 0 until start
                    val offset = if (reverse) tail else start
                    val sql = plan.ranked(reverse) + " LIMIT $size OFFSET $offset"
                    val args = plan.bindings()
                    val rows = db.rawQuery(sql, args, signal).use {
                        buildList { while (it.moveToNext()) add(it.getString(0)) }
                    }
                    val pending = knownTotal == null && rows.size > PAGE && deferCount
                    val total = knownTotal ?: when {
                        pending -> PAGE
                        rows.size <= PAGE -> start + rows.size
                        else -> count(plan,signal)
                    }
                    continuation.resume(remember(Results(if (reverse) rows.reversed() else rows.take(PAGE),total,start,pending)))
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
            InflaterInputStream(it.getBlob(0).inputStream()).use { input ->
                decodeEntry(input, index % 128)
            }
        }
    }

    // Each block contains up to 128 NUL-separated UTF-8 records. Decode only the requested one.
    private fun decodeEntry(input: InflaterInputStream, slot: Int): JSONArray {
        val buffer = ByteArray(8192)
        val entry = ByteArrayOutputStream()
        var current = 0
        while (true) {
            val end = input.read(buffer)
            if (end < 0) break
            var start = 0
            for (i in 0 until end) {
                if (buffer[i].toInt() != 0) continue
                if (current == slot) {
                    entry.write(buffer, start, i - start)
                    return JSONArray(entry.toString("UTF-8"))
                }
                current++
                start = i + 1
            }
            if (current == slot) entry.write(buffer, start, end - start)
        }
        check(current == slot)
        return JSONArray(entry.toString("UTF-8"))
    }

    // Shared read-only snapshots. Never publish an old read after a personal edit.
    internal data class CardData(val entries: List<JSONObject>, val usage: ContextExample?,
        val key: String, val note: String, val bases: List<String>, val band: String, val personal: Boolean)
    private val cards = android.util.LruCache<String, CardData>(24)
    private val firstPages = android.util.LruCache<Plan,Results>(16)
    private val hints = android.util.LruCache<Plan,Array<MutableMap<Char,Int>>>(6)
    private var revision = 0L

    private fun invalidateCards() = synchronized(cards) {
        revision++
        cards.evictAll()
        firstPages.evictAll()
        hints.evictAll()
    }

    internal suspend fun card(word: String): CardData {
        val version = synchronized(cards) {
            cards.get(word)?.let { return it }
            revision
        }
        return withContext(Dispatchers.IO) {
            val data = details(word)
            val entries = List(data.length()) { data.getJSONObject(it) }
            val personal = entries.any { it.optString("source") == "personal" }
            val key = if (personal) entries.first().optString("title",word) else word
            val result = CardData(entries, if (personal) null else usage(word), key, exampleNote(key),
                if (personal) emptyList() else baseWords(word), if (personal) "My words" else frequency(word), personal)
            synchronized(cards) { if (revision == version) cards.put(word, result) }
            result
        }
    }

    suspend fun export(plan: Plan, output: OutputStream) = withContext(Dispatchers.IO) {
        output.bufferedWriter().use { writer ->
            plan.lookup?.let { typed ->
                lookup(typed).forEach { writer.write(it); writer.newLine() }
                return@use
            }
            db.rawQuery(plan.ranked(), plan.bindings()).use {
                while (it.moveToNext()) {
                    writer.write(it.getString(0))
                    writer.newLine()
                }
            }
        }
    }

    fun close() { invalidateCards(); if (::db.isInitialized) db.close() }

    companion object {
        const val PAGE = 80
    }
}
