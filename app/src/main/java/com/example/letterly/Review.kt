package com.example.letterly

import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

internal fun Letterly.practice(words:List<String>) {
    review(words.distinct().map { StudyItem(it) })
}

internal data class StudyItem(val word:String,val gloss:String="",val example:String="") {
    val key get()=org.json.JSONArray(listOf(word,gloss)).toString()
}

internal fun reviewDelay(previous:Int, rating:Int):Int = when(rating) {
    0 -> 0
    1 -> maxOf(1,previous)
    2 -> maxOf(2,previous*2)
    else -> maxOf(4,previous*3)
}.coerceAtMost(365)

internal fun blankSentence(word:String, text:String):String? {
    val re=Regex("(?<![\\p{L}\\p{N}])"+Regex.escape(word)+"(?![\\p{L}\\p{N}])",RegexOption.IGNORE_CASE)
    if(!re.containsMatchIn(text)) return null
    return re.replace(text,"_____")
}

internal fun Letterly.review(items:List<StudyItem>) {
    if(items.isEmpty()) return
    val prefs=getSharedPreferences("reviews",0)
    fun day():Int {
        val now=System.currentTimeMillis()
        return ((now+java.util.TimeZone.getDefault().getOffset(now))/86400000L).toInt()
    }
    val today=day()
    val goal=prefs.getInt("goal",10)
    val last=prefs.getInt("day",0)
    val done=if(last==today) prefs.getInt("count",0) else 0
    val streak=if(last>=today-1) prefs.getInt("streak",0) else 0
    fun due(item:StudyItem)=prefs.getInt("due"+item.key,0)
    val ready=items.filter { due(it)<=today }.sortedBy { due(it).takeIf { d -> d>0 } ?: today }
    val modes=arrayOf("Review due · ${ready.size}","Flashcards · all","Spell from a meaning","Fill in the blank","Listen and spell","Daily goal · $goal")
    MaterialAlertDialogBuilder(this).setTitle("Today  $done / $goal  ·  $streak day streak")
        .setItems(modes) { _,mode ->
            if(mode==5) {
                val goals=listOf(5,10,15,20,30,50)
                MaterialAlertDialogBuilder(this).setTitle("Cards per day").setItems(goals.map { it.toString() }.toTypedArray()) { _,i ->
                    prefs.edit().putInt("goal",goals[i]).apply()
                    review(items)
                }.show()
                return@setItems
            }
            val cards=if(mode==0) ready.take((goal-done).coerceAtLeast(1)) else items.shuffled()
            if(cards.isEmpty()) {
                Toast.makeText(this,"All caught up. Try Flashcards to practise early.",Toast.LENGTH_LONG).show()
                return@setItems
            }
            val body=column(16)
            val scroll=android.widget.ScrollView(this).apply { addView(body) }
            val dialog=MaterialAlertDialogBuilder(this).setTitle(modes[mode]).setView(scroll)
                .setNegativeButton("Close",null).show()
            var index=0
            var skipped=0
            var correct=0
            var job:kotlinx.coroutines.Job?=null
            fun display() {
                body.removeAllViews()
                scroll.scrollTo(0,0)
                speaker.stop()
                if(index>=cards.size) {
                    body.label("Session complete",21,bold=true)
                    body.label("${index-skipped} reviewed"+if(mode>=2) " · $correct correct" else "")
                    if(skipped>0) body.label("$skipped skipped without a usable prompt.")
                    return
                }
                val card=cards[index]
                body.label("${index+1} of ${cards.size}",14,R.color.muted)
                job=lifecycleScope.launch {
                    try {
                        val data=vm.words.card(card.word)
                        val senses=data.entries.flatMap { entry -> entry.getJSONArray("senses").run {
                            (0 until length()).map { getJSONObject(it) }
                        } }
                        val sense=if(card.gloss.isNotEmpty()) null else if(mode==3)
                            senses.firstOrNull { blankSentence(card.word,it.optString("example"))!=null }
                            else senses.firstOrNull()
                        val gloss=card.gloss.ifBlank { sense?.optString("meaning").orEmpty() }
                        val example=card.example.ifBlank { sense?.optString("example").orEmpty() }
                        val sentence=blankSentence(card.word,example)
                            ?: data.usage?.text?.takeIf { card.gloss.isEmpty() }?.let { blankSentence(card.word,it) }
                        if((mode==3 && sentence==null) || (mode!=4 && mode!=3 && gloss.isEmpty())) {
                            skipped++; index++
                            body.post { if(dialog.isShowing) display() }
                            return@launch
                        }
                        when(mode) {
                            2 -> body.label(blankSentence(card.word,gloss) ?: gloss,18)
                            3 -> body.label(sentence.orEmpty(),18)
                            4 -> body.action("Listen offline") { speaker.speak(card.word) }
                            else -> body.label(card.word,23,bold=true)
                        }
                        val answer=if(mode>=2) body.field("Your spelling","") else null
                        val reveal=body.action(if(answer==null) "Reveal meaning" else "Check answer",true) {}
                        reveal.setOnClickListener {
                            speaker.stop()
                            body.removeView(reveal)
                            answer?.let {
                                it.isEnabled=false
                                val right=patternKey(it.text.toString().trim())==patternKey(card.word)
                                if(right) correct++
                                body.label(if(right) "Correct · ${card.word}" else "Answer · ${card.word}",20,bold=true)
                            }
                            if(mode!=2 && gloss.isNotBlank()) body.label(gloss)
                            if(example.isNotBlank()) body.label(example,15,R.color.muted)
                            body.label("When should this return?",14,R.color.muted)
                            val previous=prefs.getInt("gap"+card.key,0)
                            listOf("Again","Hard","Good","Easy").chunked(2).forEachIndexed { row,names ->
                                val line=body.row()
                                names.forEachIndexed { n,name ->
                                    val gap=reviewDelay(previous,2*row+n)
                                    line.action(if(gap==0) name else "$name · ${gap}d") {
                                        val d=day()
                                        val prev=prefs.getInt("day",0)
                                        val run=prefs.getInt("streak",0)
                                        prefs.edit().putInt("gap"+card.key,gap).putInt("due"+card.key,d+gap)
                                            .putInt("day",d).putInt("count",if(prev==d) prefs.getInt("count",0)+1 else 1)
                                            .putInt("streak",when(prev) { d -> run; d-1 -> run+1; else -> 1 }).apply()
                                        index++
                                        display()
                                    }
                                }
                            }
                        }
                    } catch(e:kotlinx.coroutines.CancellationException) { throw e }
                    catch(_:Exception) { body.action("Could not load. Retry") { display() } }
                }
            }
            dialog.setOnDismissListener { job?.cancel(); speaker.stop() }
            display()
        }.show()
}
