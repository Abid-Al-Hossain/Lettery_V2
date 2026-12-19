package com.example.letterly

/** Ordered by strength. A grey extra copy cannot undo a known match. */
internal enum class Mark(val symbol: String, val description: String, val fill: Int) {
    UNUSED("", "unused", 0),
    SPENT("−", "no copy left", 0xff53647a.toInt()),
    MOVED("↔", "different position", 0xfff3be48.toInt()),
    EXACT("✓", "correct position", 0xff09765b.toInt())
}

internal data class GuessRow(val word: String, val marks: List<Mark>) {
    fun description() = word.indices.joinToString(", ") {
        word[it].uppercase() + " " + marks[it].description
    }
}

internal fun evaluateGuess(answer: String, guess: String): GuessRow {
    require(answer.length == guess.length && answer.isNotEmpty())
    val counts = IntArray(26)
    val marks = MutableList(answer.length) { Mark.SPENT }
    for (i in answer.indices) {
        require(answer[i] in 'a'..'z' && guess[i] in 'a'..'z')
        if (answer[i] == guess[i]) marks[i] = Mark.EXACT
        else counts[answer[i] - 'a']++
    }
    for (i in guess.indices) {
        val letter = guess[i] - 'a'
        if (marks[i] != Mark.EXACT && counts[letter] > 0) {
            marks[i] = Mark.MOVED
            counts[letter]--
        }
    }
    return GuessRow(guess, marks)
}

internal class GuessRound(val answer: String, val limit: Int) {
    val rows = mutableListOf<GuessRow>()
    private val keys = Array(26) { Mark.UNUSED }
    var draft = ""
        private set
    var clues = ""
        private set
    val solved get() = rows.lastOrNull()?.word == answer
    val finished get() = solved || rows.size == limit
    fun key(c: Char) = keys[c - 'a']
    fun type(c: Char) {
        if (!finished && c in 'a'..'z' && draft.length < answer.length) draft += c
    }
    fun erase() {
        if (!finished) draft = draft.dropLast(1)
    }
    fun reveal() {
        if (!finished && clues.length < answer.lastIndex) {
            val c = answer[clues.length]
            clues += c
            keys[c - 'a'] = Mark.EXACT
        }
    }
    fun error(): String? = when {
        finished -> "Round complete"
        draft.length < answer.length -> "Enter " + answer.length + " letters"
        rows.any { it.word == draft } -> "Already tried. Choose another word."
        else -> null
    }
    fun submit(isWord: Boolean): String? {
        error()?.let { return it }
        if (!isWord) return "Word not found. Try another spelling."
        val row = evaluateGuess(answer, draft)
        rows.add(row)
        draft.forEachIndexed { i, c -> keys[c - 'a'] = maxOf(key(c), row.marks[i]) }
        draft = ""
        return null
    }
}
