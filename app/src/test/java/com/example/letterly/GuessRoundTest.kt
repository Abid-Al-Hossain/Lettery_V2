package com.example.letterly

import org.junit.Assert.*
import org.junit.Test

class GuessRoundTest {
    // Independent oracle: compare the rank of each misplaced copy to the
    // number available outside exact positions. No decrementing letter pool.
    private fun expected(answer: String, guess: String, at: Int): Mark {
        if (answer[at] == guess[at]) return Mark.EXACT
        val c = guess[at]
        var rank = 0
        var available = 0
        for (i in answer.indices) {
            if (answer[i] == guess[i]) continue
            if (answer[i] == c) available++
            if (i <= at && guess[i] == c) rank++
        }
        return if (rank <= available) Mark.MOVED else Mark.SPENT
    }

    private fun compare(answer: String, guess: String) {
        val row = evaluateGuess(answer, guess)
        for (i in answer.indices) {
            val mark = expected(answer, guess, i)
            if (mark != row.marks[i]) fail("$answer / $guess at $i expected $mark got " + row.marks)
        }
    }

    @Test fun exhaustiveDuplicateCountsAndPositions() {
        // Every pair of five-position strings over four letters, including runs and alternating copies.
        val words = Array(1024) { number ->
            String(CharArray(5) { pos -> 'a' + (number shr (pos * 2) and 3) })
        }
        for (answer in words) for (guess in words) compare(answer, guess)
        val random = java.util.Random(461)
        repeat(100000) {
            val size = 3 + it % 13
            val range = 2 + it % 25
            fun word() = String(CharArray(size) { 'a' + random.nextInt(range) })
            compare(word(), word())
        }
    }

    @Test fun examplesKeyboardAndRejections() {
        val game = GuessRound("sleep", 6)
        fun enter(word: String) = word.forEach(game::type)
        enter("zz")
        assertNotNull(game.submit(true))
        enter("zzz")
        assertNotNull(game.submit(false))
        assertEquals("zzzzz",game.draft)
        assertEquals(Mark.UNUSED,game.key('z'))
        repeat(5) { game.erase() }
        enter("geese")
        assertNull(game.submit(true))
        assertEquals(listOf(Mark.SPENT, Mark.MOVED, Mark.EXACT, Mark.MOVED, Mark.SPENT),game.rows.single().marks)
        assertEquals(Mark.EXACT,game.key('e'))
        assertEquals(Mark.MOVED,game.key('s'))
        enter("geese")
        assertNotNull(game.submit(true))
        assertEquals(1,game.rows.size)
        repeat(5) { game.erase() }
        enter("enter")
        assertNull(game.submit(true))
        assertEquals(Mark.EXACT,game.key('e'))
        enter("sleep")
        assertNull(game.submit(true))
        assertTrue(game.solved && game.finished)
        enter("other")
        assertTrue(game.draft.isEmpty())
        assertNotNull(game.submit(true))
        assertEquals(listOf(Mark.SPENT,Mark.SPENT,Mark.SPENT,Mark.EXACT,Mark.EXACT),
            evaluateGuess("hotel","level").marks)
    }

    @Test fun noExtraTurnsAndHintsLeaveTheActualInputIntact() {
        val game = GuessRound("hotel", 6)
        game.type('r')
        game.reveal()
        assertEquals("h",game.clues)
        assertEquals("r",game.draft)
        game.erase()
        for (word in listOf("level","heart","there","brave","heard","light")) {
            word.forEach(game::type)
            assertNull(game.submit(true))
            assertEquals(Mark.EXACT,game.key('h'))
        }
        assertTrue(game.finished && !game.solved)
        assertEquals(6,game.rows.size)
        for (mark in Mark.entries.drop(1)) assertTrue(Tone.contrast(Tone.on(mark.fill),mark.fill)>=4.5)
    }
}
