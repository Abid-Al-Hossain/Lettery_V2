package com.example.letterly

internal const val MAX_LETTERS = 256

// Validate cross-field constraints after Matcher has checked the individual field formats.
// Try each possible length, including each valid expansion of a variable gap.
internal fun Search.conflict(): String? {
    if (mode != Mode.PATTERN && mode != Mode.ANAGRAM) return null
    if (filters.alternative.isNotBlank()) {
        val patterns = listOf(text) + filters.alternative.split('|').map { it.trim() }
        val plain = filters.copy(alternative="")
        return if (patterns.any { copy(text=it,filters=plain).conflict()==null }) null
            else "Every alternative conflicts with your other filters."
    }
    if (unique && filters.requireFlags and (1 shl 11) != 0) return "Double letters require repeated letters."
    fun String.clean() = lowercase().filter { it in 'a'..'z' }
    val need = required.clean()
    val banned = excluded.clean()
    fun sequence(value: String) = if (mode == Mode.PATTERN) patternKey(value) else value.clean()
    val start = sequence(prefix)
    val end = sequence(suffix)
    val inside = sequence(contains)
    val exact = counts.lowercase().split(',').filter { it.isNotBlank() }.associate {
        it.trim().first() to it.trim().drop(1).toInt()
    }
    val ranges=filters.ranges.split(',').filter { it.isNotBlank() }.associate {
        val token=it.lowercase().trim()
        token.first() to (token.drop(1).substringBefore('-').toInt()..token.substringAfter('-').toInt())
    }
    if (ranges.any { (letter,range) -> exact[letter]?.let { it !in range }==true })
        return "The exact count falls outside the requested range."
    val rack = if (mode == Mode.ANAGRAM) text.lowercase().replace(" ","") else ""
    val pattern = if (mode == Mode.PATTERN) Matcher.slots(text.trim()) else emptyList()
    val star = pattern.indexOf("*")
    val fixed = pattern.isNotEmpty() && star < 0
    val min = maxOf(minimum.toIntOrNull() ?: 1, pattern.size - (if (star < 0) 0 else 1),
        if (subsets) 1 else rack.length)
    val max = minOf(maximum.toIntOrNull() ?: MAX_LETTERS, if (fixed) pattern.size else MAX_LETTERS,
        if (rack.isEmpty()) MAX_LETTERS else rack.length)
    if (min > max) return "The length limits conflict with the number of positions or tiles."
    if (maxOf(start.length,end.length,inside.length)>max) return "A prefix, suffix or sequence is longer than the word."
    val vowelCount = vowels.toIntOrNull()
    if (vowelCount != null && vowelCount > max) return "The vowel count exceeds the word length."
    val wide = usesExtra()
    val symbols = if (wide) (patternKey(text) + start + end + inside + " -'é01")
        .filterNot { it in "[]^" }.toSet() else emptySet()
    val alphabet = (('a'..'z').toSet() + symbols).filter { it !in banned && exact[it] != 0 }
    if (!wide && unique && min > alphabet.size) return "There are too few distinct allowed letters. Turn off No repeated letters."
    val countsNeeded = ('a'..'z').associateWith { c ->
        maxOf(need.count { it==c }, inside.count { it==c }, exact[c] ?: 0, ranges[c]?.first ?: 0,
            if (subsets) 0 else rack.count { it==c })
    }
    for ((c,n) in countsNeeded) {
        if (n>0 && c in banned) return "The letter $c is both required and excluded."
        if (unique && n>1) return "You require $c more than once. Turn off No repeated letters."
        if (n > (exact[c] ?: max)) return "The required number of $c conflicts with Exact counts or the word length."
    }
    if (countsNeeded.values.sum()>max) return "More letters are required than the word can hold."
    val masks = pattern.map { token ->
        when {
            token == "?" || token == "*" -> alphabet
            '^' in token -> alphabet.filter { it !in token }
            else -> alphabet.filter { it in token }
        }
    }
    var reason = "The letters conflict with your length limits."
    for (length in min..max) {
        val choices = List(length) { i ->
            val mask = when {
                masks.isEmpty() -> alphabet
                star<0 || i<star -> masks[i]
                i>=length-(masks.size-star-1) -> masks[i-length+masks.size]
                else -> alphabet
            }
            val left = start.getOrNull(i)
            val right = end.getOrNull(i+end.length-length)
            if (left==null && right==null) mask else mask.filter {
                (left==null || left==it) && (right==null || right==it)
            }
        }
        val empty = choices.indexOfFirst { it.isEmpty() }
        if (empty>=0) {
            reason = "Position ${empty+1} has no allowed letter. Check its rule, exclusions and the word ends."
            continue
        }
        if (inside.isNotEmpty() && (0..length-inside.length).none { i ->
                inside.indices.all { j -> inside[j] in choices[i+j] } }) {
            reason = "The required sequence cannot fit these positions."
            continue
        }
        if (filters.different.isNotBlank() && filters.different.split('/').any { pair ->
                val (a,b)=pair.split(',').map { it.trim().toInt()-1 }
                a>=length || b>=length || (choices[a].size==1 && choices[a]==choices[b])
            }) {
            reason="Two squares marked different cannot have different letters with these rules."
            continue
        }
        val forced = choices.mapNotNull { it.singleOrNull() }
        val requiredCounts = countsNeeded.mapValues { (c,n) -> maxOf(n,forced.count { it==c }) }
        val bad = requiredCounts.entries.firstOrNull { (c,n) ->
            n > (exact[c] ?: ranges[c]?.last ?: length) || unique && n>1 || n>choices.count { c in it }
        }
        if (bad!=null) {
            reason = "Position rules conflict with the count for ${bad.key}. Check repeats and Exact counts."
            continue
        }
        if (requiredCounts.values.sum()>length) {
            reason = "The fixed positions leave too few spaces for the required letters."
            continue
        }
        if (rack.isNotEmpty() && requiredCounts.map { (c,n) -> maxOf(0,n-rack.count { it==c }) }.sum()>rack.count { it=='?' }) {
            reason = "Those letters need more tiles or blanks than you supplied."
            continue
        }
        if (vowelCount!=null) {
            val lo = maxOf(choices.count { set -> set.all { it in "aeiou" } },
                requiredCounts.filterKeys { it in "aeiou" }.values.sum())
            val hi = minOf(choices.count { set -> set.any { it in "aeiou" } },
                length-requiredCounts.filterKeys { it !in "aeiou" }.values.sum(), if (unique) 5 else length)
            if (vowelCount !in lo..hi) {
                reason = "The vowel count conflicts with your letter rules. Change it or leave it blank."
                continue
            }
        }
        return null
    }
    return reason
}
