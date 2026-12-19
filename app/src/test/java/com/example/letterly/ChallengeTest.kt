package com.example.letterly

import java.io.File
import org.junit.Test
import org.junit.Assert.*

class ChallengeTest {
    private fun read(name:String)=File("src/main/assets/$name-v1.txt").readLines()
    private val deck=Deck(read("practice"),read("targets"),read("sounds"))
    @Test fun examsAndScoring() {
        repeat(1000) { seed ->
            val questions=deck.exam(seed.toLong(),seed%3)
            assertEquals(20,questions.size)
            assertEquals(20,questions.map { it.entry.word }.distinct().size)
            assertEquals(questions,deck.exam(seed.toLong(),seed%3))
            for(q in questions) {
                assertTrue(q.answer.isNotEmpty())
                if(q.kind==Skill.SPELL) assertTrue(q.options.isEmpty())
                else {
                    assertTrue(q.options.size>=2)
                    assertEquals(1,q.options.count { it==q.answer })
                    assertEquals(q.options.size,q.options.distinct().size)
                }
            }
        }
        assertEquals(94,scoreTenths(10,3,true))
    }
    @Test fun everyStartHasACompleteChain() {
        for (start in deck.targets) {
            val path = deck.chainExample(start)
            assertEquals(start,path.first())
            assertEquals(4,path.distinct().size)
            assertTrue(path.zipWithNext().all { (a,b) -> a.last()==b.first() })
        }
    }

    @Test fun gamesAreSolvable() {
        for(g in Game.entries) repeat(if(g==Game.LADDER) 15 else 150) {
            val seed=stableSeed("$g/$it")
            val p=deck.puzzle(g,seed,it%3)
            if(it<6) assertEquals(p,deck.puzzle(g,seed,it%3))
            if(p.options.isNotEmpty()) assertEquals(1,p.options.count { it==p.answer })
            when(g) {
                Game.LADDER -> assertTrue(p.words.zipWithNext().all { (a,b)-> neighbours(a,b) })
                Game.BUILDER -> assertTrue(deck.targets.count { it.withTiles(p.answer) }>=3)
                Game.MORPH -> assertTrue(morph(p.answer,p.words.first()))
                Game.SCRAMBLE -> assertTrue(p.prompt!=p.answer && p.prompt.withTiles(p.answer))
                Game.CROSS -> assertTrue(p.words[0].any { c -> c in p.words[1] })
                Game.FIND,Game.GRID -> {
                    val cells=p.grid.joinToString("")
                    val n=p.grid.size
                    for(w in p.words) assertTrue(cells.indices.any { a ->
                        cells[a]==w[0] && cells.indices.any { b ->
                            cells[b]==w.last() && lineBetween(a,b,n).map { cells[it] }.joinToString("")==w
                        }
                    })
                }
                Game.RHYME,Game.SOUND -> assertEquals(1,p.options.count { deck.soundMatch(p.prompt,it,g==Game.RHYME) })
                else -> assertTrue(p.answer.isNotEmpty())
            }
        }
        assertEquals(listOf(Mark.EXACT, Mark.SPENT, Mark.SPENT), evaluateGuess("art","aaa").marks)
    }
}
