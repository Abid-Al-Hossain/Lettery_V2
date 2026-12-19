package com.example.letterly


enum class Mode(val title: String, val help: String = "") {
    PATTERN("Pattern"), ANAGRAM("Anagram"), DICTIONARY("Dictionary"), SAVED("Saved"), MINE("My words"),
    SYNONYM("Synonyms", "Words with related meanings from Wiktionary and WordNet."),
    ANTONYM("Antonyms", "Words with opposite meanings from Wiktionary and WordNet."),
    RHYME("Rhymes", "Same sounds from the last stressed vowel onward."),
    HOMOPHONE("Homophones", "Different spellings with the same pronunciation."),
    SOUND("Sound-alike", "Words that differ by just one spoken sound."),
    CONSONANT("Consonants", "Match consonant sounds in American English. Rat and arty both have R then T. Vowels and syllable count can differ.");

    val tool get() = help.isNotEmpty()
}

private fun related(mode: Mode, word: String): Plan {
    val statement = when (mode) {
        Mode.SYNONYM, Mode.ANTONYM -> {
            val kind = if (mode == Mode.SYNONYM) 0 else 1
            "SELECT target FROM links WHERE src=? AND kind=$kind"
        }
        Mode.SOUND -> """
            SELECT b.word FROM sounds a
            JOIN sounds b ON b.phones=a.phones
            WHERE a.word=? AND b.code<>a.code AND
            (SELECT count(*) FROM positions WHERE n<=length(a.code)
              AND substr(a.code,n,1)<>substr(b.code,n,1))=1
        """.trimIndent()
        else -> {
            val match = when (mode) {
                Mode.HOMOPHONE -> "a.code=b.code"
                Mode.RHYME -> "a.rhyme=b.rhyme AND a.code<>b.code"
                Mode.CONSONANT -> "a.skeleton=b.skeleton AND a.skeleton<>''"
                else -> error("Unknown relation")
            }
            "SELECT b.word FROM sounds a JOIN sounds b ON $match WHERE a.word=?"
        }
    }
    return Plan("word IN ($statement) AND word<>?", listOf(word,word), "tier, word")
}

internal fun patternKey(value: String): String =
    java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFC).lowercase()
        .map { when (it) {
            '‑','‐','–','—','−' -> '-'
            '‘','’' -> '\''
            '␣' -> ' '
            else -> it
        } }.joinToString("")

internal fun Char.positionName() = when (this) {
    ' ' -> "space"
    ',' -> "comma"
    else -> toString()
}

internal fun Char.allowedSymbol() = isLetterOrDigit() ||
    category == CharCategory.NON_SPACING_MARK || category == CharCategory.OTHER_SYMBOL ||
    category == CharCategory.CURRENCY_SYMBOL || this in " -'.,/&+():;!@#%_~\$\"·`♭♯′…"

data class LetterRule(val include: String = "", val exclude: String = "") {
    fun token(): String {
        val value = include.ifEmpty { exclude }
        // Keep hyphen last inside SQLite GLOB sets so a literal cannot become a range.
        val symbols = value.replace(' ', '␣').replace("-","") + if ('-' in value) "-" else ""
        return when {
            symbols.isEmpty() -> "?"
            include.isEmpty() -> "[^$symbols]"
            symbols.length == 1 && symbols[0] !in "?*" -> symbols
            else -> "[$symbols]"
        }
    }
    companion object {
        fun fromToken(token: String): LetterRule {
            if (token == "?" || token == "*") return LetterRule()
            val letters = patternKey(token.removeSurrounding("[","]"))
            return if (letters.startsWith("^")) LetterRule(exclude = letters.drop(1)) else LetterRule(letters)
        }
        fun parse(allowed: String, banned: String): LetterRule {
            fun clean(input: String): String {
                if (input.isEmpty()) return ""
                if (input == ",") return ","
                if (input.isBlank()) return " "
                return input.split(',').map { item ->
                    val symbol = when (val v = patternKey(item.trim())) {
                        "space" -> ' '
                        "comma" -> ','
                        else -> v.singleOrNull()
                    }
                    require(symbol != null && (symbol.allowedSymbol() || symbol in "?*")) {
                        "Use commas between choices, like a,é,-,space."
                    }
                    symbol
                }.distinct().joinToString("")
            }
            val rule = LetterRule(clean(allowed), clean(banned))
            require(rule.include.none { it in rule.exclude }) { "A character cannot be both allowed and excluded." }
            return rule
        }
    }
}

data class Search(
    val mode: Mode = Mode.PATTERN,
    val text: String = "",
    val required: String = "",
    val excluded: String = "",
    val prefix: String = "",
    val suffix: String = "",
    val contains: String = "",
    val minimum: String = "",
    val maximum: String = "",
    val vowels: String = "",
    val counts: String = "",
    val unique: Boolean = false,
    val tier: Int = 2,
    val alphabetical: Boolean = false,
    val part: Int = 0,
    val subsets: Boolean = false,
    val positions: List<LetterRule> = emptyList(),
    val variable: Boolean = false,
    val repeatAt:String = "",
    val within:String = "",
    val extended: Boolean = false,
    val filters: WordFilters = WordFilters()
)

data class Plan(val where: String, val args: List<String>, val order: String, val lookup: String? = null,
                val extended: Boolean = false, val grid: Boolean = false) {
    fun ordered() = if (order=="tier, word") copy(order="pop, tier, word").select() else select()
    fun select(columns: String = "word") = "SELECT $columns FROM words WHERE $where ORDER BY $order"
}

internal val noDuplicates = ('a'..'z').joinToString(" AND ") { "instr(signature,'$it$it') = 0" }

internal fun Search.usesExtra(query: String = patternKey(text.trim())) = mode == Mode.PATTERN && (extended || filters.wider ||
    query.any { it !in 'a'..'z' && it !in "?*[]^" } || "[?]" in query || "[*]" in query ||
    listOf(prefix,suffix,contains,within).any { field -> field.lowercase().any { it !in 'a'..'z' } } ||
    positions.any { rule -> (rule.include + rule.exclude).any { it !in 'a'..'z' } })

object Matcher {
    fun slots(pattern: String): List<String> {
        val text = patternKey(pattern)
        val parts = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i++]
            if (c == '[') {
                val end = text.indexOf(']',i)
                require(end > i) { "Close each set, like [ae] or [^s]." }
                val rule = LetterRule.fromToken(text.substring(i-1,end+1))
                val chars = rule.include + rule.exclude
                require(chars.isNotEmpty() && chars.all { it.allowedSymbol() || it in "?*" }) {
                    "Use characters such as [ae-] or [^s] in a set."
                }
                parts.add(rule.token().replace('␣',' '))
                i = end+1
            } else {
                require(c.allowedSymbol() || c in "?*") { "Use letters, digits, punctuation, ? or *." }
                parts.add(c.toString())
            }
        }
        require(parts.size <= MAX_LETTERS && parts.count { it == "*" } <= 1) {
            "Use up to $MAX_LETTERS positions and at most one *."
        }
        return parts
    }

    fun compile(search: Search): Plan = with(search) {
        val terms = mutableListOf<String>()
        val values = mutableListOf<String>()
        fun condition(sql: String, value: String) {
            terms += sql
            values += value
        }
        fun letters(input: String): String {
            val s = input.lowercase().replace(",", "").replace(" ", "")
            require(s.length <= MAX_LETTERS && s.all { it in 'a'..'z' }) { "Use up to $MAX_LETTERS English letters." }
            return s
        }
        fun number(input: String, default: Int, min: Int = 1): Int {
            if (input.isBlank()) return default
            return input.toIntOrNull()?.takeIf { it in min..MAX_LETTERS }
                ?: throw IllegalArgumentException("Enter a number from $min to $MAX_LETTERS.")
        }
        val query = if (mode == Mode.PATTERN) patternKey(text.trim()) else text.trim().lowercase()
        val wide = usesExtra(query)
        if (wide) require(tier == 2) { "Choose All vocabulary for names and punctuation." }
        if (mode == Mode.DICTIONARY) {
            require(query.isNotEmpty() && query.length<=960) { "Enter a word or phrase." }
            return Plan("word = ?", listOf(query), "word", lookup = headword(text))
        }
        fun Plan.narrow():Plan {
            val needle=patternKey(within.trim())
            if (needle.isEmpty()) return this
            require(needle.all { it.allowedSymbol() }) { "Use letters, numbers or punctuation." }
            return copy(where="("+where+") AND instr(word,?)>0",args=args+needle)
        }
        if (mode.tool) {
            require(query.matches(Regex("[a-z]{1,$MAX_LETTERS}"))) { "Enter a single English word." }
            return related(mode, query).narrow()
        }
        val low = number(minimum, 1)
        val high = number(maximum, MAX_LETTERS)
        require(low <= high) { "Minimum length must be no larger than maximum length." }
        if (low != 1 || high != MAX_LETTERS) terms += "size BETWEEN $low AND $high"
        require(tier in 0..2 && part in 0..11)
        if (tier < 2) terms += "tier <= $tier"
        if (part > 0) terms += "(bits & " + (1 shl (part - 1)) + ") != 0"
        fun count(c: Char) = "(size-length(replace(word,'$c','')))"
        when (mode) {
            Mode.PATTERN -> {
                val parts = slots(query)
                val fixed = "*" !in parts && parts.isNotEmpty()
                if (fixed) {
                    require(parts.size in low..high) { "The length range excludes your pattern." }
                    terms += "size = " + parts.size
                }
                if ("*" in parts && parts.size > 1) terms += "size >= " + (parts.size - 1)
                if (filters.grid) require(parts.none { it.any { c -> c in "- '." } }) {
                    "Crossword counts letters only. Clear separator rules or switch to exact positions."
                }
                if (filters.alternative.isNotBlank()) {
                    val options = filters.alternative.split('|').map { slots(it.trim()) }
                    require(fixed && options.size<=8 && options.all { it.size==parts.size && "*" !in it }) {
                        "Use up to eight alternatives with the same number of squares. Separate them with |."
                    }
                    val all = listOf(parts)+options
                    terms += all.joinToString(" OR ","(",")") { "word GLOB ?" }
                    values.addAll(all.map { it.joinToString("") })
                } else if (query.any { it != '?' && it != '*' }) condition("word GLOB ?",parts.joinToString(""))
                if (filters.active) filters.conditions(terms,values,if(fixed) parts.size else high)
            }
            Mode.ANAGRAM -> {
                val rack = query.replace(" ", "")
                require(rack.length in 1..MAX_LETTERS && rack.all { it in 'a'..'z' || it == '?' }) {
                    "Enter 1 to $MAX_LETTERS letters. Use ? for blank tiles."
                }
                val blanks = rack.count { it == '?' }
                if (!subsets && blanks == 0) {
                    condition("signature = ?", rack.toList().sorted().joinToString(""))
                } else {
                    terms += if (subsets) "size <= " + rack.length else "size = " + rack.length
                    val available = rack.filter { it != '?' }.groupingBy { it }.eachCount()
                    if (available.isNotEmpty()) {
                        val covered = available.map { (c,n) -> "min(" + count(c) + ",$n)" }
                        terms += "size - (" + covered.joinToString("+") + ") <= $blanks"
                    }
                }
            }
            else -> error("Saved lists do not require a search")
        }
        if (repeatAt.isNotBlank()) {
            require(!unique) { "Equal positions require repeated letters. Turn off No repeated letters." }
            for (group in repeatAt.split('/')) {
                val limit=if (mode==Mode.PATTERN && "*" !in slots(query) && query.isNotEmpty()) slots(query).size else high
                val positions=group.split(',').map { token ->
                    token.trim().toIntOrNull()?.takeIf { it in 1..limit }
                        ?: throw IllegalArgumentException("Use positions from 1 to $limit, like 2,4.")
                }.distinct()
                require(positions.size>=2) { "Choose two different positions per group." }
                terms+="size >= "+positions.max()
                for (i in positions.drop(1)) terms+="substr(word,$i,1)=substr(word,"+positions.first()+",1)"
            }
        }
        val must = letters(required)
        val banned = letters(excluded).toSet()
        require(must.none { it in banned }) { "A required letter is also excluded." }
        must.groupingBy { it }.eachCount().forEach { (c, n) ->
            terms += if (n == 1) "instr(word,'$c') > 0" else count(c) + " >= $n"
        }
        if (banned.isNotEmpty()) condition("word NOT GLOB ?", "*[" + banned.joinToString("") + "]*")
        fun sequence(input: String): String {
            if (mode != Mode.PATTERN) return letters(input)
            val key = patternKey(input)
            require(key.length <= MAX_LETTERS && key.all { it.allowedSymbol() }) { "Check the letters or punctuation in your sequence." }
            return key
        }
        if (prefix.isNotBlank()) condition("word GLOB ?", sequence(prefix) + "*")
        if (suffix.isNotBlank()) condition("word GLOB ?", "*" + sequence(suffix))
        if (contains.isNotBlank()) condition("instr(word,?) > 0", sequence(contains))
        if (unique) {
            // The signature is sorted, so duplicates must be neighbours.
            terms += noDuplicates
        }
        if (vowels.isNotBlank()) {
            terms += "aeiou".map { count(it) }.joinToString("+") + " = " + number(vowels, 0, 0)
        }
        if (counts.isNotBlank()) {
            val seen = mutableSetOf<Char>()
            counts.lowercase().split(',').forEach {
                val token = it.trim()
                require(token.matches(Regex("[a-z][0-9]{1,3}")) && seen.add(token.first())) {
                    "Enter each exact count once, like e2,t1."
                }
                terms += count(token.first()) + " = " + number(token.drop(1), 0, 0)
            }
        }
        require(query.isNotEmpty() || filters.active || listOf(required,excluded,prefix,suffix,contains,minimum,maximum,
            vowels,counts).any { it.isNotBlank() } || unique || part > 0 || repeatAt.isNotBlank()) {
            "Type a pattern, add positions or choose filters."
        }
        Plan(terms.joinToString(" AND ").ifEmpty { "1" }, values, if (alphabetical) "word" else "tier, word", extended = wide, grid = filters.grid).narrow()
    }
}

internal fun Search.explain(title:String):String = buildString {
    val word = if (filters.grid) gridKey(title) else patternKey(title)
    append(word.length).append(if (word.all { it.isLetter() }) " letters · " else " positions · ").append(word.lowercase().count { it in "aeiou" }).append(" vowels")
    if(mode==Mode.ANAGRAM) append("\nTiles: ").append(text)
    if(mode==Mode.PATTERN) {
        val mask=Matcher.slots(text)
        if (filters.alternative.isNotBlank()) {
            append("\nMatches one of the selected patterns.").append("\n").append(description())
            return@buildString
        }
        val star=mask.indexOf("*")
        mask.forEachIndexed { i,token ->
            if (token!="?" && token!="*") {
                val at=if(star>=0 && i>star) word.length-mask.size+i else i
                append("\nPosition ").append(at+1).append("  ·  ").append(word.getOrNull(at)?.positionName()).append(" matches ").append(token.replace(" ","␣"))
            }
        }
    }
    append("\n").append(description())
}
