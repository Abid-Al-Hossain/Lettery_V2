package com.example.letterly

import java.util.Random
import java.util.ArrayDeque

internal enum class Game(val title:String,val hint:String) {
    GUESS("Guess the word","✓ Right place   ↔ Move   − No copy left"),
    SCRAMBLE("Word scramble","Rearrange all the letters into any valid word."),
    MEANING("Meaning master","Match a word to its meaning."),
    BUILDER("Word builder","Build three words of at least three letters. Use each tile once per word."),
    SPEED("Speed vocabulary","Get five meanings right in 60 seconds."),
    DETECTIVE("Pattern detective","Match the definition and the visible letters."),
    REVERSE("Reverse pattern","Isolate the target using the fewest numbered boxes. Tap a box to fix or clear it."),
    MISSING("Missing letters","Fill the gaps. Any matching dictionary word counts."),
    HANG("Hangman","Try one letter at a time before six misses."),
    LADDER("Word ladder","Change one letter at a time to reach the goal. Every step must be a word."),
    MORPH("Word morph","Make a dictionary word by adding, removing or replacing one letter."),
    CHAIN("Word chain","Start with the last letter of the previous word. Add three different words."),
    FIND("Word search","Tap both ends of each hidden word, in either order. Look in all eight directions."),
    GRID("Letter grid","Link neighbouring tiles in any direction. Use a tile once per word. Find three words."),
    CROSS("Mini crossword","Complete two words with a shared letter. Enter the across word first."),
    SYN("Synonym challenge","Choose the closest meaning in context."),
    ANT("Antonym challenge","Choose the opposite meaning in context."),
    SPELL("Spelling bee","Listen to the word, then spell it. Requires an installed offline English voice."),
    RHYME("Rhyme challenge","Match the sounds from the final stressed vowel."),
    SOUND("Consonant challenge","Match the spoken consonants in order, ignoring vowels."),
    VOWELS("Consonant detective","Replace the missing vowels using the definition."),
    PAIRS("Memory match","Turn over two tiles to match each word to its meaning."),
    ODD("Odd one out","Find the word that breaks the rule."),
    CLUES("Definition puzzle","Solve the clue. Reveal letters if you need help.")
}

internal data class Puzzle(val answer:String,val prompt:String,val options:List<String> = emptyList(),
    val words:List<String> = emptyList(),val grid:List<String> = emptyList(),val note:String="")

private fun Random.mix(word:String):String {
    val letters=word.toList().shuffled(this).joinToString("")
    return if(letters==word) word.drop(1)+word.first() else letters
}

internal fun Deck.puzzle(game:Game,seed:Long,difficulty:Int):Puzzle {
    val rng=Random(seed)
    fun <T> List<T>.pick()=get(rng.nextInt(size))
    val pool=pool(difficulty)
    val word=pool.pick()
    val entries=lessons(difficulty)
    val entry=entries.pick()
    val key=entry.word
    val clue=entry.meaning.replaceFirstChar { it.uppercase() }
    fun covered(text:String):String {
        val kept=text.indices.shuffled(rng).take(maxOf(1,text.length/2-difficulty)).toSet()
        return text.mapIndexed { i,c -> if(i in kept) c else '_' }.joinToString("")
    }
    return when(game) {
        Game.SCRAMBLE -> Puzzle(word,rng.mix(word))
        Game.MISSING -> Puzzle(word,covered(word))
        Game.DETECTIVE -> Puzzle(key,covered(key)+"\n"+clue)
        Game.VOWELS -> Puzzle(key,key.replace(Regex("[aeiou]"),"_")+"\n"+clue)
        Game.CLUES -> Puzzle(key,clue)
        Game.BUILDER -> {
            val bag=targets.filter { it.length in (6+difficulty)..(8+difficulty) }.shuffled(rng).first { bag ->
                targets.asSequence().filter { it.withTiles(bag) }.take(3).count()==3
            }
            Puzzle(bag,rng.mix(bag))
        }
        Game.CHAIN -> Puzzle(word,word)
        Game.REVERSE -> Puzzle(word,word)
        Game.HANG,Game.GUESS -> Puzzle(word,"${word.length} letters")
        Game.SPELL -> Puzzle(key,clue)
        Game.SYN,Game.ANT,Game.MEANING,Game.SPEED -> {
            val type=when(game) { Game.SYN->Skill.SAME; Game.ANT->Skill.OPPOSITE; else->Skill.MEANING }
            val q=question(rng,type,entries.filter { type!=Skill.OPPOSITE || it.opposite.isNotBlank() }.pick())
            Puzzle(q.answer,q.prompt,q.options,note=q.explanation)
        }
        Game.SOUND,Game.RHYME -> {
            val rhyme=game==Game.RHYME
            val terms=pool.shuffled(rng)+targets
            val root=terms.first { a -> targets.any { b -> b!=a && soundMatch(a,b,rhyme) } }
            val others=targets.filter { it!=root && it in pronunciations }
            val (right,wrong)=others.partition { soundMatch(root,it,rhyme) }
            val answer=right.pick()
            Puzzle(answer,root,(wrong.shuffled(rng).take(3)+answer).shuffled(rng))
        }
        Game.ODD -> {
            val letter=pool.flatMap { it.toList() }.distinct().filter { c -> pool.count { c in it }>=3 }.pick()
            val answer=pool.filterNot { letter in it }.pick()
            Puzzle(answer,"Which spelling lacks “$letter”?",(pool.filter { letter in it }.shuffled(rng).take(3)+answer).shuffled(rng))
        }
        Game.PAIRS -> {
            val picked=entries.shuffled(rng).take(3+difficulty)
            Puzzle(key,"Match ${picked.size} pairs",words=picked.flatMap { listOf(it.word,it.meaning) }.shuffled(rng))
        }
        Game.MORPH -> {
            val from=pool.shuffled(rng).first { a -> targets.any { morph(a,it) } }
            val next=targets.filter { morph(from,it) }.pick()
            Puzzle(next,"From $from to any ${next.length}-letter word starting with ${next.first()}",words=listOf(from))
        }
        Game.LADDER -> {
            val short=targets.filter { it.length==minOf(4,3+difficulty) }
            val path=short.shuffled(rng).firstNotNullOf { ladder(short,it,listOf(3,4,7)[difficulty]) }
            Puzzle(path.last(),"${path.first()} → ${path.last()} · par ${path.size-1}",words=path)
        }
        Game.CROSS -> {
            val second=entries.filter { it!=entry && it.word.any { c -> c in key } }.pick()
            val across=key.indices.filter { key[it] in second.word }.pick()
            val down=second.word.indexOf(key[across])
            val board=second.word.indices.map { i -> if(i==down) "_".repeat(key.length) else
                " ".repeat(across)+"_"+" ".repeat(key.lastIndex-across) }
            Puzzle(key,"Across · $clue\nDown · ${second.meaning}",words=listOf(key,second.word),
                grid=board,note=down.toString())
        }
        Game.FIND,Game.GRID -> board(rng,difficulty,game==Game.FIND)
    }
}

private fun ladder(pool:List<String>,start:String,distance:Int):List<String>? {
    val queue=ArrayDeque<List<String>>()
    queue.add(listOf(start))
    val seen=mutableSetOf(start)
    while(queue.isNotEmpty()) {
        val path=queue.removeFirst()
        if(path.size>distance) return path
        for(next in pool) if(next !in seen && neighbours(next,path.last())) {
            seen.add(next)
            queue.add(path+next)
        }
    }
    return null
}

private fun Deck.board(rng:Random,level:Int,straight:Boolean):Puzzle {
    val n=if(straight) 7+level else 4+level
    val cells=CharArray(n*n)
    val chosen=mutableListOf<String>()
    val dirs=(-1..1).flatMap { y -> (-1..1).map { x -> x to y } }.filter { it!=(0 to 0) }
    for(word in targets.filter { it.length in (n-1).coerceAtMost(4)..n }.shuffled(rng)) {
        val placements=cells.indices.shuffled(rng).firstNotNullOfOrNull { start ->
            dirs.shuffled(rng).firstNotNullOfOrNull { (dx,dy) ->
                val x=start%n+dx*word.lastIndex
                val y=start/n+dy*word.lastIndex
                if(x !in 0 until n || y !in 0 until n) null else
                    word.indices.map { start+it*(dx+n*dy) }.takeIf { path ->
                        path.indices.all { cells[path[it]].code==0 || cells[path[it]]==word[it] }
                    }
            }
        } ?: continue
        chosen.add(word)
        placements.forEachIndexed { i,p -> cells[p]=word[i] }
        if(chosen.size==if(straight) 4+level else 3) break
    }
    check(chosen.size>=3)
    for(i in cells.indices) if(cells[i].code==0) cells[i]='a'+rng.nextInt(26)
    return Puzzle(chosen.first(),"",words=chosen,grid=cells.concatToString().chunked(n))
}

/** X has no starting word in the v1 target pool. Xylophone is in the full dictionary. */
internal fun Deck.chainExample(start: String): List<String> {
    val path = mutableListOf(start)
    repeat(3) {
        val last = path.last().last()
        path.add(if (last == 'x') "xylophone" else targets.first { it.first() == last && it !in path && it.last() != 'x' })
    }
    return path
}

internal fun lineBetween(a:Int,b:Int,n:Int):List<Int> {
    val dx=b%n-a%n
    val dy=b/n-a/n
    if(dx!=0 && dy!=0 && kotlin.math.abs(dx)!=kotlin.math.abs(dy)) return emptyList()
    return (0..maxOf(kotlin.math.abs(dx),kotlin.math.abs(dy))).map { a+it*(dy.compareTo(0)*n+dx.compareTo(0)) }
}
