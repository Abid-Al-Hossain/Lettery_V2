package com.example.letterly


enum class Mode(val title: String, val help: String = "") {
    PATTERN("Pattern"), ANAGRAM("Anagram"), DICTIONARY("Dictionary"), SAVED("Saved"),
    SYNONYM("Synonyms", "Words with related meanings from Wiktionary."),
    ANTONYM("Antonyms", "Words with opposite meanings from Wiktionary."),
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
            JOIN sounds b ON length(b.code)=length(a.code)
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

data class LetterRule(val include: String = "", val exclude: String = "") {
    fun token() = when {
        include.length == 1 -> include
        include.isNotEmpty() -> "[$include]"
        exclude.isNotEmpty() -> "[^$exclude]"
        else -> "?"
    }
    companion object {
        fun fromToken(token: String): LetterRule {
            val letters = token.filter { it in 'a'..'z' }
            return if ('^' in token) LetterRule(exclude = letters) else LetterRule(letters)
        }
        fun parse(allowed: String, banned: String): LetterRule {
            fun clean(input: String): String {
                if (input.isBlank()) return ""
                val letters = input.lowercase().split(',').map { it.trim() }
                require(letters.all { it.length == 1 && it.first() in 'a'..'z' }) {
                    "Separate letters with commas, like a,e,i."
                }
                return letters.distinct().joinToString("")
            }
            val rule = LetterRule(clean(allowed), clean(banned))
            require(rule.include.none { it in rule.exclude }) { "A letter cannot be both allowed and excluded." }
            require(rule.exclude.length < 26) { "Leave at least one possible letter." }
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
    val variable: Boolean = false
)

data class Plan(val where: String, val args: List<String>, val order: String) {
    fun select(columns: String = "word") = "SELECT $columns FROM words WHERE $where ORDER BY $order"
}

object Matcher {
    private val symbols = Regex("""\[\^?[a-z]+\]|[a-z?*]""")
    fun slots(pattern: String): List<String> {
        val parts = symbols.findAll(pattern.lowercase()).map { it.value }.toList()
        require(parts.joinToString("") == pattern.lowercase()) {
            "Use letters, ? for one space, * for a gap, or sets like [ae] and [^s]."
        }
        require(parts.size <= 32 && parts.count { it == "*" } <= 1) {
            "Use up to 32 positions and at most one *."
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
            require(s.length <= 32 && s.all { it in 'a'..'z' }) { "Use up to 32 English letters." }
            return s
        }
        fun number(input: String, default: Int, min: Int = 1): Int {
            if (input.isBlank()) return default
            return input.toIntOrNull()?.takeIf { it in min..32 }
                ?: throw IllegalArgumentException("Enter a number from $min to 32.")
        }
        val query = text.trim().lowercase()
        if (mode == Mode.DICTIONARY || mode.tool) {
            require(query.matches(Regex("[a-z]{1,32}"))) { "Enter a single English word." }
            if (mode.tool) return related(mode, query)
            return Plan("word = ?", listOf(query), "word")
        }
        val low = number(minimum, 1)
        val high = number(maximum, 32)
        require(low <= high) { "Minimum length must be no larger than maximum length." }
        if (low != 1 || high != 32) terms += "size BETWEEN $low AND $high"
        require(tier in 0..2 && part in 0..11)
        if (tier < 2) terms += "tier <= $tier"
        if (part > 0) terms += "(bits & " + (1 shl (part - 1)) + ") != 0"
        fun count(c: Char) = "(size-length(replace(word,'$c','')))"
        when (mode) {
            Mode.PATTERN -> {
                val parts = slots(query)
                if ("*" !in parts && parts.isNotEmpty()) {
                    require(parts.size in low..high) { "The length range excludes your pattern." }
                    terms += "size = " + parts.size
                }
                if ("*" in parts && parts.size > 1) {
                    // Even without literal letters, each ? consumes exactly one position.
                    terms += "size >= " + (parts.size - 1)
                }
                if (query.any { it != '?' && it != '*' }) condition("word GLOB ?",query)
            }
            Mode.ANAGRAM -> {
                val rack = query.replace(" ", "")
                require(rack.length in 1..32 && rack.all { it in 'a'..'z' || it == '?' }) {
                    "Enter 1 to 32 letters. Use ? for blank tiles."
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
        val must = letters(required)
        val banned = letters(excluded).toSet()
        require(must.none { it in banned }) { "A required letter is also excluded." }
        must.groupingBy { it }.eachCount().forEach { (c, n) ->
            terms += if (n == 1) "instr(word,'$c') > 0" else count(c) + " >= $n"
        }
        if (banned.isNotEmpty()) condition("word NOT GLOB ?", "*[" + banned.joinToString("") + "]*")
        if (prefix.isNotBlank()) condition("word GLOB ?", letters(prefix) + "*")
        if (suffix.isNotBlank()) condition("word GLOB ?", "*" + letters(suffix))
        if (contains.isNotBlank()) condition("instr(word,?) > 0", letters(contains))
        if (unique) {
            // The signature is sorted, so duplicates must be neighbours.
            terms += ('a'..'z').joinToString(" AND ") { "instr(signature,'$it$it') = 0" }
        }
        if (vowels.isNotBlank()) {
            terms += "aeiou".map { count(it) }.joinToString("+") + " = " + number(vowels, 0, 0)
        }
        if (counts.isNotBlank()) {
            val seen = mutableSetOf<Char>()
            counts.lowercase().split(',').forEach {
                val token = it.trim()
                require(token.matches(Regex("[a-z][0-9]{1,2}")) && seen.add(token.first())) {
                    "Enter each exact count once, like e2,t1."
                }
                terms += count(token.first()) + " = " + number(token.drop(1), 0, 0)
            }
        }
        require(query.isNotBlank() || listOf(required,excluded,prefix,suffix,contains,minimum,maximum,
            vowels,counts).any { it.isNotBlank() } || unique || part > 0) {
            "Type a pattern, add positions or choose filters."
        }
        Plan(terms.joinToString(" AND ").ifEmpty { "1" }, values, if (alphabetical) "word" else "tier, word")
    }
}
