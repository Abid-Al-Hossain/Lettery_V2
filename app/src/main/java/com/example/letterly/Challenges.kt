package com.example.letterly

import java.util.Random

internal data class LessonWord(val word:String,val part:String,val meaning:String,val same:String,
                               val opposite:String,val sentence:String) {
    val example get()=sentence.replace("~",word)
    val gap get()=sentence.replace("~","_____")
}

internal enum class Skill(val title:String,val count:Int) {
    MEANING("Meaning",5), SAME("Synonym",3), OPPOSITE("Antonym",3), SPELL("Spelling",3),
    GAP("Missing word",3), GRAMMAR("Part of speech",2), USAGE("Word usage",1)
}
internal data class Question(val kind:Skill,val entry:LessonWord,val prompt:String,
                            val options:List<String>,val answer:String) {
    val explanation get()=entry.run {
        "$word · $part\n$meaning\n$example"+when(kind) {
            Skill.SAME -> "\nIn this sense, $word means $same."
            Skill.OPPOSITE -> "\nIn this sense, $opposite expresses the opposite."
            else -> ""
        }
    }
}

internal class Deck(lines:List<String>,val targets:List<String>,sounds:List<String>) {
    val lessons=lines.map { line ->
        val a=line.split('|')
        require(a.size==6 && a[5].count { it=='~' }==1)
        LessonWord(a[0],a[1],a[2],a[3],a[4],a[5])
    }
    val pronunciations=sounds.map { it.split('|') }.groupBy { it.first() }
    val levels=listOf("Easy","Medium","Hard")
    val bands=listOf(3..5,5..7,7..15)
    private val pools = bands.map { band -> targets.filter { it.length in band } }
    val fiveLetters = targets.filter { it.length == 5 }
    fun pool(level:Int)=pools[level]
    fun lessons(level:Int)=lessons.subList(24*level,24*(level+1))

    // The seed, selection order and assets together define format v1.
    fun exam(seed:Long,level:Int,skills:List<Skill> = Skill.entries,weak:Set<String> = emptySet()):List<Question> {
        val rng=Random(seed)
        val source=lessons(level)
        val available=source.shuffled(rng).sortedBy { it.word !in weak }.toMutableList()
        val kinds=skills.flatMap { kind -> List(kind.count) { kind } }
        return kinds.sortedBy { it!=Skill.OPPOSITE }.map { kind ->
            val entry=available.first { kind!=Skill.OPPOSITE || it.opposite.isNotEmpty() }
            available.remove(entry)
            question(rng,kind,entry,source)
        }.shuffled(rng)
    }

    fun question(rng:Random,kind:Skill,entry:LessonWord,source:List<LessonWord> = lessons):Question = with(entry) {
        val prompt=when(kind) {
            Skill.MEANING -> "Which word means “$meaning”?"
            Skill.SAME -> "Which word is closest to “$word” here?\n\n$example"
            Skill.OPPOSITE -> "Which word means the opposite of “$word” here?\n\n$example"
            Skill.SPELL -> "Type the missing word.\n\n$gap\n\n$meaning · ${word.length} letters · starts with ${word.first()}"
            Skill.GAP -> "$gap\n\n$meaning"
            Skill.GRAMMAR -> "What is the role of “$word” in this sentence?\n\n$example"
            Skill.USAGE -> "Which sentence uses a word meaning “$meaning”?"
        }
        fun choice(e:LessonWord)=when(kind) {
            Skill.SAME -> e.same
            Skill.OPPOSITE -> e.opposite
            Skill.GRAMMAR -> e.part
            Skill.USAGE -> e.example
            else -> e.word
        }
        val answer=choice(entry)
        val others=when(kind) {
            Skill.SPELL -> emptyList()
            Skill.GRAMMAR -> listOf("noun","verb","adjective","adverb")
            else -> source.filter { it!=entry && it.part==part && it.word !in setOf(same,opposite) }
                .map(::choice).filter { it.isNotBlank() && it!=word && it!=same && it!=opposite && !example.contains(" $it ",true) }
        }
        val choices=if(kind==Skill.SPELL) emptyList() else
            (others.distinct().filter { it!=answer }.shuffled(rng).take(3)+answer).shuffled(rng)
        Question(kind,entry,prompt,choices,answer)
    }

    fun soundMatch(a:String,b:String,rhyme:Boolean):Boolean =
        pronunciations[a].orEmpty().any { x -> pronunciations[b].orEmpty().any { y ->
            if(rhyme) x[2].isNotEmpty() && x[2]==y[2] && x[1]!=y[1]
            else x[3].isNotEmpty() && x[3]==y[3]
        } }
}

internal fun scoreTenths(right:Int, wrong:Int,penalty:Boolean)=10*right-(if(penalty) 2*wrong else 0)

internal fun String.withTiles(letters:String):Boolean {
    val rack=letters.toMutableList()
    return all { rack.remove(it) }
}

internal fun neighbours(a:String,b:String)=a.length==b.length && a.indices.count { a[it]!=b[it] }==1
internal fun morph(a:String,b:String):Boolean {
    if(a.length==b.length) return neighbours(a,b)
    val (long,short)=if(a.length>b.length) a to b else b to a
    return long.length==short.length+1 && long.indices.any { long.removeRange(it,it+1)==short }
}

internal fun stableSeed(id:String):Long = ("letterly-v1/"+id).fold(17L) { value,c -> 31L*value+c.code }
