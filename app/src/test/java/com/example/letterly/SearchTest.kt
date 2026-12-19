package com.example.letterly

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.sql.DriverManager

class SearchTest {
    private val db = DriverManager.getConnection("jdbc:sqlite::memory:")
    private val words = listOf("apple","apply","alley","bank","be","bee","bees","case","crane","crate",
        "chafe","chase","clade","crave","craze","listen","silent","enlist","list","sell","saleable",
        "sensible","sentence","tinsel","stone","stream","letter","letters","eerie")

    init {
        db.createStatement().use { it.execute("CREATE TABLE words(word TEXT,size INT,tier INT,bits INT,signature TEXT)") }
        db.prepareStatement("INSERT INTO words VALUES(?,?,?,?,?)").use { stmt ->
            words.forEach { w ->
                stmt.setString(1,w)
                stmt.setInt(2,w.length)
                stmt.setInt(3,if (w == "saleable") 2 else 0)
                stmt.setInt(4,if (w == "crane") 3 else 1)
                stmt.setString(5,w.toList().sorted().joinToString(""))
                stmt.executeUpdate()
            }
        }
    }

    @After fun close() = db.close()

    private fun run(query: Search): List<String> {
        val plan = Matcher.compile(query)
        return db.prepareStatement(plan.select()).use { stmt ->
            plan.args.forEachIndexed { i, arg -> stmt.setString(i+1,arg) }
            stmt.executeQuery().use { rows ->
                buildList { while (rows.next()) add(rows.getString(1)) }
            }
        }
    }

    @Test fun broadSearchDoesNotLoseSaleable() {
        assertEquals(listOf("sensible","sentence","saleable"),run(Search(text="s??????e")))
    }
    @Test fun restrictTierAndSort() {
        assertEquals(listOf("sensible","sentence"),run(Search(text="s??????e",tier=1)))
        assertEquals("saleable",run(Search(text="s??????e",alphabetical=true)).first())
    }
    @Test fun positionsAndGlobalRules() {
        assertEquals(listOf("crane","crate","crave"),run(Search(text="C[RL]A[^Z]E",required="r",excluded="s,z")))
        assertEquals(listOf("chafe","chase","clade"),run(Search(text="c[^r]a?e")))
    }
    @Test fun equalPositionsAndFiltering() {
        assertEquals(listOf("apple","apply"),run(Search(text="a????",repeatAt="2,3",within="pp")))
        assertThrows(IllegalArgumentException::class.java) { Matcher.compile(Search(text="???",repeatAt="1,4")) }
        assertTrue(withinTwo("germnatez","germinate"))
        assertFalse(withinTwo("cattle","apple"))
    }

    @Test fun repeatedLetters() {
        assertEquals(listOf("letter","letters"),run(Search(text="l*",required="t,t",counts="e2")))
        assertEquals(listOf("bee"),run(Search(text="b*",counts="e2",maximum="3")))
    }
    @Test fun onlyDistinctLetters() {
        assertEquals(listOf("be"),run(Search(text="be*",unique=true)))
    }
    @Test fun wordFilters() {
        assertEquals(listOf("crane"),run(Search(prefix="cr",suffix="e",contains="an",vowels="2",part=2)))
        assertEquals(listOf("bee","bees"),run(Search(minimum="3",maximum="4",prefix="be")))
    }
    @Test fun exactLookupNeverSuggests() {
        assertEquals(listOf("bank"),run(Search(Mode.DICTIONARY," BANK ")))
        assertTrue(run(Search(Mode.DICTIONARY,"ban")).isEmpty())
    }
    @Test fun anagramsRespectMultiplicityAndBlanks() {
        assertEquals(listOf("enlist","listen","silent","tinsel"),run(Search(Mode.ANAGRAM,"listen")))
        assertEquals(listOf("be","bee","bees"),run(Search(Mode.ANAGRAM,"bes?",subsets=true)))
        assertEquals(listOf("be"),run(Search(Mode.ANAGRAM,"bes",subsets=true)))
        assertEquals(listOf("bee"),run(Search(Mode.ANAGRAM,"b??")))
    }
    @Test fun wildcardDifferential() {
        for (word in words) for (i in word.indices) {
            val pattern = word.replaceRange(i,i+1,"?")
            val regex = Regex(pattern.replace('?','.'))
            assertEquals(words.filter { it.matches(regex) }.sorted(),run(Search(text=pattern,alphabetical=true)))
        }
    }
    @Test fun tenThousandSearchesAgainstIndependentMatcher() {
        val random = kotlin.random.Random(8627)
        repeat(10000) { i ->
            val seed = words.random(random)
            val type = i % 5
            val cut = random.nextInt(seed.length)
            val tile = seed[cut]
            val letters = seed.toList().shuffled(random).joinToString("")
            val query = when (type) {
                0 -> Search(text=seed.map { if (random.nextBoolean()) '?' else it }.joinToString(""))
                1 -> Search(text=seed.take(cut)+"*"+seed.drop(cut+1))
                2 -> Search(Mode.ANAGRAM,letters.replaceRange(cut,cut+1,"?"),subsets=random.nextBoolean())
                3 -> Search(text="*",required=tile.toString(),counts="$tile"+seed.count { it == tile },
                    vowels=seed.count { it in "aeiou" }.toString(),unique=random.nextBoolean())
                else -> Search(text=seed.replaceRange(cut,cut+1,"[a$tile]"),prefix=seed.take(1),
                    excluded=if (random.nextBoolean()) "z" else "",tier=random.nextInt(3))
            }.copy(alphabetical=true)
            val expected = words.filter { word ->
                when (type) {
                    0 -> word.length == seed.length && word.indices.all { query.text[it] == '?' || query.text[it] == word[it] }
                    1 -> word.length >= seed.length-1 && word.startsWith(seed.take(cut)) && word.endsWith(seed.drop(cut+1))
                    2 -> {
                        val rack = query.text.toMutableList()
                        (query.subsets || word.length == seed.length) && word.all { c -> rack.remove(c) || rack.remove('?') }
                    }
                    3 -> word.count { it == tile } == seed.count { it == tile } &&
                        word.count { it in "aeiou" } == query.vowels.toInt() &&
                        (!query.unique || word.toSet().size == word.length)
                    else -> word.length == seed.length && word.startsWith(query.prefix) &&
                        (word != "saleable" || query.tier == 2) &&
                        word.none { it in query.excluded } &&
                        word.indices.all { word[it] == seed[it] || (it == cut && word[it] == 'a') }
                }
            }.sorted()
            if (expected.isNotEmpty()) assertNull("case $i $query",query.conflict())
            assertEquals("case $i $query",expected,run(query))
        }
    }

    @Test fun wildcardGapsRequireEveryUnknownLetter() {
        for (pattern in listOf("???*", "*???", "?*??", "??*?")) {
            assertEquals(words.filter { it.length >= 3 }.sorted(),
                run(Search(text=pattern,alphabetical=true)))
        }
    }

    @Test fun anotherTwelveThousandCombinedFilters() {
        val random = kotlin.random.Random(143293)
        repeat(12000) { trial ->
            val seed = words.random(random)
            val gap = random.nextInt(0,seed.length+1)
            val mask = seed.map { if (random.nextInt(4) == 0) it else '?' }.joinToString("")
            val expression = mask.take(gap) + "*" + mask.drop(gap)
            val minimum = random.nextInt(1,seed.length+1)
            val maximum = random.nextInt(seed.length,12)
            val prefix = if (random.nextBoolean()) seed.take(1) else ""
            val suffix = if (random.nextBoolean()) seed.takeLast(1) else ""
            val middle = if (random.nextBoolean()) seed.drop(random.nextInt(seed.length)).take(2) else ""
            val excluded = if (random.nextBoolean()) "x,z" else ""
            val v = if (random.nextBoolean()) seed.count { it in "aeiou" }.toString() else ""
            val query = Search(text=expression,minimum=minimum.toString(),maximum=maximum.toString(),
                prefix=prefix,suffix=suffix,contains=middle,excluded=excluded,vowels=v,alphabetical=true)
            val expected = words.filter { candidate ->
                candidate.length in maxOf(minimum,seed.length)..maximum &&
                    candidate.startsWith(prefix) && candidate.endsWith(suffix) && middle in candidate &&
                    candidate.none { it in excluded } &&
                    (v.isBlank() || candidate.count { it in "aeiou" } == v.toInt()) &&
                    mask.indices.all { i ->
                        mask[i] == '?' || mask[i] == candidate[if (i < gap) i else candidate.length-mask.length+i]
                    }
            }.sorted()
            if (expected.isNotEmpty()) assertNull("trial $trial $query",query.conflict())
            assertEquals("trial $trial $query",expected,run(query))
        }
    }

    // The independent reference check consumes the exact SQL generated by the Android matcher.
    @Test fun exportRelationshipPlansForSourceVerification() {
        val folder = java.io.File("build/qa/plans").apply { mkdirs() }
        for (mode in Mode.entries.filter { it.tool || it == Mode.DICTIONARY }) {
            val plan = Matcher.compile(Search(mode,"  RaT  "))
            assertEquals(if (mode.tool) listOf("rat","rat") else listOf("rat"),plan.args)
            assertEquals(plan.args.size,plan.select().count { it == '?' })
            folder.resolve(mode.name + ".sql").writeText(plan.ordered())
        }
    }

    @Test fun positionSymbolsRoundTripAndPreserveWildcards() {
        for (symbol in " -'é9.,/?*") {
            val rule = LetterRule.parse(symbol.positionName(),"")
            assertEquals(rule,LetterRule.fromToken(Matcher.slots(rule.token()).single()))
            assertTrue(Matcher.compile(Search(text = rule.token())).extended)
        }
        assertEquals("[az-]", LetterRule.parse("a,-,z","").token())
        assertEquals("[^az-]", LetterRule.parse("","a,-,z").token())
        assertEquals("don't", patternKey("DON’T"))
        assertEquals("mother-in-law",patternKey("mother‑in–law"))
        assertEquals("café",patternKey("CAFE\u0301"))
        assertNull(Search(text="ice␣cream").conflict())
        assertFalse(Matcher.compile(Search(text="?[ae]??")).extended)
        assertTrue(Matcher.compile(Search(text="????",extended=true)).extended)
        assertThrows(IllegalArgumentException::class.java) { LetterRule.parse("’","'") }
    }

    @Test fun invalidFiltersNeverExecute() {
        for (query in listOf(Search(), Search(text="**a"),Search(text="x' OR 1=1"),Search(text="[]"),
            Search(text="a",minimum="3"),Search(counts="e2,e1"),Search(required="a",excluded="a"),
            Search(Mode.ANAGRAM,"a*"), Search(text="a",vowels="-1"),Search(required="'"))) {
            assertThrows(IllegalArgumentException::class.java) { Matcher.compile(query) }
        }
    }

    @Test fun dictionaryPreservesSpellingAndOffersSingleEditCorrections() {
        assertEquals("New York",Matcher.compile(Search(Mode.DICTIONARY,"  New   York ")).lookup)
        assertEquals("don't",headword("don’t"))
        assertEquals("cafe",lookupKey("CAFÉ"))
        assertEquals("mother-in-law",lookupKey("mother‑in‑law"))
        for (typo in listOf("germniate","geminate","germinatxe","germimate")) {
            assertTrue(typo,"germinate" in nearSpellings(typo))
        }
    }

    @Test fun noThirtyTwoLetterCutoff() {
        for (n in listOf(33,45,100,MAX_LETTERS)) {
            Matcher.compile(Search(text="?".repeat(n)))
            Matcher.compile(Search(Mode.ANAGRAM,"a".repeat(n)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Matcher.compile(Search(text="?".repeat(MAX_LETTERS+1)))
        }
    }

    @Test fun filterExplanationsKeepFeasiblePatterns() {
        assertTrue(Search(text="a??",prefix="b").conflict()!!.contains("Position 1"))
        assertNotNull(Search(text="[ae]??",vowels="0").conflict())
        assertNotNull(Search(text="????",contains="ee",unique=true).conflict())
        assertNotNull(Search(Mode.ANAGRAM,"rat",required="z").conflict())
        assertNull(Search(text="g*e",contains="min",suffix="ate",vowels="4").conflict())
        assertNull(Search(Mode.ANAGRAM,"ra?",required="z").conflict())
    }
}
