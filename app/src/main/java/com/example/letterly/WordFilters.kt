package com.example.letterly

/** Stable bit order shared with tools/discovery.py. */
internal val categories = listOf("Proper names", "Places", "Abbreviations and acronyms", "Hyphenated",
    "Apostrophes and contractions", "Multiple words", "Digits", "Accented letters",
    "Dated or archaic", "Has a subject label", "Palindrome", "Double letters", "Alphabet neighbours")

data class WordFilters(
    val clue: String = "", val topic: String = "", val requireFlags: Int = 0, val hideFlags: Int = 0,
    val grid: Boolean = false, val alternative: String = "", val different: String = "",
    val crossing: String = "", val meet: String = "", val ranges: String = "",
    val syllables: String = "", val sound: String = "", val stress: String = ""
) {
    val active get() = this != WordFilters()
    val wider get() = grid || requireFlags and 255 != 0 ||
        alternative.lowercase().any { it !in 'a'..'z' && it !in "?*[]^|" }
    fun summary() = buildList {
        if (grid) add("Crossword")
        if (clue.isNotBlank()) add("Clue “$clue”")
        if (topic.isNotBlank()) add("Topic $topic")
        for ((i,name) in categories.withIndex()) {
            if (requireFlags and (1 shl i) != 0) add(name)
            if (hideFlags and (1 shl i) != 0) add("No ${name.lowercase()}")
        }
        if (alternative.isNotBlank()) add("or $alternative")
        if (crossing.isNotBlank()) add("Cross $crossing at $meet")
        if (different.isNotBlank()) add("Different $different")
        if (ranges.isNotBlank()) add(ranges)
        if (syllables.isNotBlank()) add("$syllables syllables")
        if (sound.isNotBlank()) add(sound.uppercase())
        if (stress.isNotBlank()) add("Stress $stress")
    }.joinToString(" · ")

    private fun tokens(text: String) = Regex("[\\p{L}\\p{N}]+").findAll(text.lowercase()).map { it.value }.toList()

    fun matchesMeaning(definition:String,subjects:List<String>) =
        tokens(definition).containsAll(tokens(clue)) && subjects.flatMap(::tokens).containsAll(tokens(topic))

    fun conditions(terms: MutableList<String>, values: MutableList<String>, length: Int) {
        require(requireFlags and hideFlags == 0) { "A category cannot be both required and hidden." }
        if (requireFlags != 0) terms += "(flags & $requireFlags)=$requireFlags"
        if (hideFlags != 0) terms += "(flags & $hideFlags)=0"
        val keys = (tokens(clue)+tokens(topic).map { "#$it" }).distinct()
        require(keys.size <= 12 && (clue.isBlank() || tokens(clue).isNotEmpty()) &&
            (topic.isBlank() || tokens(topic).isNotEmpty())) { "Enter one to twelve clue or topic words." }
        if (keys.isNotEmpty()) {
            val marks = keys.joinToString(",") { "?" }
            val group = if (keys.size==1) "" else " GROUP BY doc,sense HAVING count(*)=${keys.size}"
            terms += "id IN (SELECT doc FROM book.clues WHERE term IN ($marks)$group)"
            values.addAll(keys)
        }
        if (syllables.isNotBlank() || sound.isNotBlank() || stress.isNotBlank()) {
            val filters = mutableListOf<String>()
            if (syllables.isNotBlank()) {
                val n=syllables.toIntOrNull()
                require(n!=null && n in 1..64) { "Use 1 to 64 syllables." }
                filters += "length(stresses)=$n"
            }
            if (sound.isNotBlank()) {
                val arp=sound.trim().uppercase().replace(Regex("\\s+")," ")
                require(arp.matches(Regex("[A-Z]{1,3}( [A-Z]{1,3}){0,31}"))) { "Use phonemes separated by spaces, like SH or K R." }
                filters += "instr(' '||arp||' ',?)>0"
                values += " $arp "
            }
            if (stress.isNotBlank()) {
                require(stress.matches(Regex("[012?]{1,64}")) && (syllables.isBlank() || stress.length==syllables.toInt())) {
                    "Use one 0, 1, 2 or ? per syllable."
                }
                filters += "stresses GLOB ?"
                values += stress
            }
            terms += "word IN (SELECT word FROM book.phones WHERE ${filters.joinToString(" AND ")})"
        }
        val ranged=mutableSetOf<Char>()
        if (ranges.isNotBlank()) for (token in ranges.lowercase().split(',')) {
            val match = Regex("([a-z])([0-9]{1,3})-([0-9]{1,3})").matchEntire(token.trim())
            require(match!=null) { "Enter count ranges like e2-4,a0-1." }
            val (c,lo,hi)=match.destructured
            require(ranged.add(c.single())) { "Give each letter only one count range." }
            require(lo.toInt()<=hi.toInt() && hi.toInt()<=MAX_LETTERS && lo.toInt()<=length) {
                "Check the count range for $c against the number of squares."
            }
            terms += "(size-length(replace(word,'$c',''))) BETWEEN ${lo.toInt()} AND ${hi.toInt()}"
        }
        if (different.isNotBlank()) for (pair in different.split('/')) {
            val (a,b)=coordinates(pair,length,length)
            require(a!=b) { "Choose two different squares." }
            terms += "size>=${maxOf(a,b)} AND substr(word,$a,1)<>substr(word,$b,1)"
        }
        if (crossing.isNotBlank() || meet.isNotBlank()) {
            val other=Matcher.slots(crossing)
            require(other.isNotEmpty() && other.size<=MAX_LETTERS && other.all { it.all { c -> c in 'a'..'z' || c in "?[]^" } }) { "Give the crossing word a fixed size. Use ? for each unknown." }
            val (a,b)=coordinates(meet,length,other.size)
            terms += "size>=$a AND substr(word,$a,1) IN (SELECT substr(word,$b,1) FROM words WHERE size=${other.size} AND word GLOB ?)"
            values += other.joinToString("")
        }
    }
    private fun coordinates(value:String,n:Int,m:Int):Pair<Int,Int> {
        val p=value.split(',').map { it.trim().toIntOrNull() ?: 0 }
        require(p.size==2 && p[0] in 1..n && p[1] in 1..m) { "Use two positions like 3,2 within the word sizes." }
        return p[0] to p[1]
    }
    fun crossSearch(title:String):Search {
        val other = Matcher.slots(crossing).toMutableList()
        val key = if (grid) gridKey(title) else patternKey(title)
        val (a,b) = coordinates(meet,key.length,other.size)
        other[b-1] = LetterRule(key[a-1].toString()).token()
        return Search(text=other.joinToString(""))
    }
}

internal fun gridKey(word:String) = patternKey(word).filterNot { it in "- '." }
