package com.example.letterly

import android.os.SystemClock
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

private fun PlayHub.weak()=prefs.getStringSet("weak",emptySet()).orEmpty().toSet()

internal fun PlayHub.examMenu() {
    body.label("Choose difficulty",16,bold=true)
    difficulty(::exams)
    body.label("20 questions · 10 minutes",20,bold=true)
    body.label("One point per correct answer. Skipped questions score zero. Your daily timer continues when you leave.",14,R.color.muted)
    body.check("Deduct 0.2 for each wrong answer",prefs.getBoolean("penalty",false)).setOnCheckedChangeListener { _,on ->
        prefs.edit().putBoolean("penalty",on).apply()
    }
    val day=calendarDay()
    body.action(if(prefs.contains("exam/$day")) "Review today’s exam" else if(prefs.contains("run/$day")) "Resume daily exam" else "Start daily exam",true) { startExam(true) }
    body.action("New mock exam") { startExam(false) }
    val weak=weak()
    if(weak.isNotEmpty()) body.action("Revise missed words · ${weak.size}") { startExam(false,missed=true) }
    body.label("Build your own practice",18,bold=true)
    val flags=Skill.entries.map { body.check("${it.title} · ${it.count}",true) }
    body.action("Practise selected topics") {
        val selected=Skill.entries.filter { flags[it.ordinal].isChecked }
        if(selected.isEmpty()) Toast.makeText(host,"Select a topic first",Toast.LENGTH_SHORT).show()
        else startExam(false,selected)
    }
    body.action("Exam history",false,::stats)
}

private fun PlayHub.questions(run:JSONObject):List<Question> {
    val seed=run.getLong("seed")
    val missed=run.optString("missed")
    if(missed.isNotEmpty()) {
        val random=Random(seed)
        return missed.split(',').map { word ->
            deck.question(random,Skill.MEANING,deck.lessons.first { it.word==word })
        }
    }
    return deck.exam(seed,run.getInt("level"),run.getString("skills").split(',').map(Skill::valueOf))
}

internal fun PlayHub.startExam(daily:Boolean,skills:List<Skill> = Skill.entries,missed:Boolean=false) {
    val day=calendarDay()
    val id=if(daily) "$day" else "mock-${System.currentTimeMillis()}"
    val saved=prefs.getString("exam/$id",null)
    if(saved!=null) { report(JSONObject(saved));return }
    val active=if(daily) prefs.getString("run/$id",null) else null
    val run=if(active!=null) JSONObject(active) else JSONObject().apply {
        put("id",id)
        put("day",day)
        put("daily",daily)
        put("seed",stableSeed("exam/$id"))
        put("level",level)
        put("skills",skills.joinToString(",") { it.name })
        put("missed",if(missed) weak().sorted().take(20).joinToString(",") else "")
        put("penalty",prefs.getBoolean("penalty",false))
        put("date",SimpleDateFormat("dd MMM yyyy",Locale.ENGLISH).format(Date()))
        put("deadline",System.currentTimeMillis()+600000L)
        put("elapsed",SystemClock.elapsedRealtime()+600000L)
        put("answers",JSONArray())
        put("index",0)
    }
    val questions=questions(run)
    val answers=run.getJSONArray("answers")
    while(answers.length()<questions.size) answers.put("")
    var index=run.getInt("index")
    fun save() {
        if(daily) prefs.edit().putString("run/$id",run.put("index",index).toString()).apply()
    }
    save()
    page(if(daily) "Daily exam" else "Practice",::exams)
    dailyOpen=daily
    val timer=body.label("",17,R.color.accent,true)
    val panel=body.panel()
    var submitted=false
    fun submit() {
        if(submitted) return
        submitted=true
        val weak=weak().toMutableSet()
        var good=0
        var wrong=0
        questions.forEachIndexed { i,q ->
            val answer=answers.optString(i,"").trim()
            if(answer.equals(q.answer,true)) {
                good++
                weak.remove(q.entry.word)
            } else {
                if(answer.isNotBlank()) wrong++
                weak.add(q.entry.word)
            }
        }
        val score=scoreTenths(good,wrong,run.getBoolean("penalty"))
        val xp=if(daily) reward(50,"examXP/$id") else 0
        run.put("count",questions.size).put("right",good).put("score",score).put("xp",xp)
        val edit=prefs.edit().remove("run/$id").putStringSet("weak",weak)
        if(good==questions.size) edit.putInt("perfect",prefs.getInt("perfect",0)+1)
        val history=(listOf(id)+prefs.getString("history","").orEmpty().split(',').filter { it.isNotEmpty() }).distinct()
        val keep=history.take(90).toMutableSet()
        if("$day" in history) keep.add("$day")
        history.filterNot { it in keep }.forEach { edit.remove("exam/$it") }
        edit.putString("history",keep.joinToString(",")).putString("exam/$id",run.toString()).apply()
        report(run)
    }
    fun seconds():Int {
        val wall=run.getLong("deadline")-System.currentTimeMillis()
        val elapsed=run.getLong("elapsed")-SystemClock.elapsedRealtime()
        return ((minOf(wall,elapsed,600000L).coerceAtLeast(0)+999L)/1000).toInt()
    }
    fun show() {
        panel.removeAllViews()
        val q=questions[index]
        panel.label("${index+1} / ${questions.size}    ${q.kind.title}",14,R.color.muted,true)
        panel.label(q.prompt,19,bold=true)
        val current=answers.optString(index,"")
        if(q.kind==Skill.SPELL) {
            panel.field("Your answer",current).apply {
                filters=arrayOf(android.text.InputFilter.LengthFilter(48))
                val slot=index
                doAfterTextChanged { value ->
                    if(!submitted && seconds()>0) { answers.put(slot,value.toString()); save() }
                }
            }
        } else for(answer in q.options) {
            panel.action(answer,current==answer) {
                if(seconds()<=0) { submit();return@action }
                answers.put(index,if(current==answer) "" else answer)
                save()
                show()
            }
        }
        panel.row().apply {
            action("Previous") { index--;save();show() }.isEnabled=index>0
            if(index<questions.lastIndex) action("Next",true) { index++;save();show() }
            else action("Finish",true) {
                val blank=questions.indices.filter { answers.optString(it,"").isBlank() }
                if(blank.isEmpty()) submit() else {
                    panel.removeAllViews()
                    panel.label("${blank.size} unanswered",20,bold=true)
                    panel.action("Review unanswered") { index=blank.first();save();show() }
                    panel.action("Submit anyway",true,::submit)
                }
            }
        }
    }
    show()
    tick {
        val left=seconds()
        timer.text="%d:%02d".format(left/60,left%60)+"  ·  "+if(run.getBoolean("penalty")) "−0.2 per error" else "No penalty"
        if(left==0) submit()
        left>0
    }
}

private fun PlayHub.report(run:JSONObject) {
    page("Exam results",::exams)
    val questions=questions(run)
    val answers=run.getJSONArray("answers")
    val score=run.getInt("score")/10.0
    val good=run.getInt("right")
    val line="$score / ${questions.size}"
    body.row().apply {
        pip(74,if(good==questions.size) Pip.Mood.SOLVED else Pip.Mood.THINK)
        label(line,28,R.color.accent,true)
    }
    body.label(run.getString("date")+" · $good correct"+if(good==questions.size) " · Perfect!" else "",16,bold=true)
    if(run.getInt("xp")>0) body.label("Daily award · ${run.getInt("xp")} XP")
    body.row().apply {
        action("Share") { share("Exam · "+run.getString("date")+" · $line") }
        action("Practice",true,::exams)
    }
    val missed=body.check("Show mistakes only",false)
    val list=host.column()
    body.addView(list)
    fun display() {
        list.removeAllViews()
        questions.forEachIndexed { i,q ->
            val value=answers.optString(i,"").trim()
            val right=value.equals(q.answer,true)
            if(right && missed.isChecked) return@forEachIndexed
            list.panel().apply {
                label("${i+1}. ${q.kind.title} · "+if(right) "Correct" else if(value.isBlank()) "Skipped" else "Review",14,R.color.accent,true)
                label(q.prompt,16,bold=true)
                if(!right) label("Your answer · "+value.ifBlank { "—" },14,R.color.muted)
                label(q.answer,17,R.color.accent,true)
                label(q.explanation,15)
                action("Open ${q.entry.word}") { dismiss();host.openWord(q.entry.word) }
            }
        }
        if(list.childCount==0) list.label("No mistakes in this exam.")
    }
    missed.setOnCheckedChangeListener { _,_-> display() }
    display()
}

internal fun PlayHub.examHistory() {
    val history=prefs.getString("history","").orEmpty().split(',').mapNotNull { id ->
        prefs.getString("exam/$id",null)?.let { JSONObject(it) }
    }
    if(history.isEmpty()) return
    body.label("Recent accuracy",19,bold=true)
    history.take(10).forEach { run ->
        val correct=run.getInt("right")
        val count=run.getInt("count")
        val label=if(run.getBoolean("daily")) "Daily" else "Practice"
        val line=body.row()
        line.action(run.getString("date")+" · $label") { report(run) }
        val bar=ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal)
        bar.max=count
        bar.progress=correct
        line.addView(bar,LinearLayout.LayoutParams(host.dp(62),-2))
        line.label("  $correct/$count",14)
    }
    if(history.size>10) body.action("Older results") {
        val old=history.drop(10)
        com.google.android.material.dialog.MaterialAlertDialogBuilder(host).setTitle("Past exams")
            .setItems(old.map { it.getString("date")+" · "+it.getInt("right")+"/"+it.getInt("count") }.toTypedArray()) { _,i -> report(old[i]) }.show()
    }
    if(weak().isNotEmpty()) body.action("Practise ${weak().size} missed words") { startExam(false,missed=true) }
}
