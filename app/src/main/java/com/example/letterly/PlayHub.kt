package com.example.letterly

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.util.TimeZone

internal fun calendarDay():Int {
    val now=System.currentTimeMillis()
    return ((now+TimeZone.getDefault().getOffset(now))/86400000L).toInt()
}

internal fun LinearLayout.panel():LinearLayout {
    val view=context.column(12)
    view.background=GradientDrawable().apply {
        cornerRadius=context.dp(16).toFloat()
        setColor(context.getColor(R.color.surface))
        setStroke(context.dp(1),context.getColor(R.color.line))
    }
    addView(view,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=context.dp(10) })
    return view
}

internal fun LinearLayout.tiles(names:List<String>,tap:(Int)->Unit) {
    names.chunked(2).forEachIndexed { i,pair ->
        val line=row()
        pair.forEachIndexed { j,name -> line.action(name) { tap(i*2+j) }.textSize=14f }
    }
}

class PlayHub: DialogFragment() {
    internal val host get()=requireActivity() as Letterly
    internal val prefs get()=host.getSharedPreferences("challenges",0)
    internal lateinit var deck:Deck
    internal lateinit var body:LinearLayout
    private lateinit var scroll:ScrollView
    private lateinit var heading:TextView
    private var timer:Job?=null
    private var back:()->Unit={ dismiss() }
    internal var saveGuess: (() -> Bundle)? = null
    internal var serial=0
    private var place="home"
    internal var dailyOpen=false
    internal var level:Int
        get()=prefs.getInt("level",0).coerceIn(0,2)
        set(value) { prefs.edit().putInt("level",value).apply() }

    override fun onCreateDialog(savedInstanceState:Bundle?):Dialog {
        val frame=host.column()
        frame.setBackgroundColor(if(host.skin.black) Color.BLACK else host.getColor(R.color.canvas))
        val bar=frame.row()
        bar.background=host.header()
        bar.setPadding(host.dp(6),host.dp(4),host.dp(10),host.dp(4))
        bar.action("‹") { back() }.apply {
            contentDescription="Back"
            setTextColor(Color.WHITE)
            strokeWidth=0
            textSize=23f
            layoutParams=LinearLayout.LayoutParams(host.dp(52),host.dp(52))
        }
        heading=bar.label("Play & learn",20,bold=true).apply {
            setTextColor(Color.WHITE)
            layoutParams=LinearLayout.LayoutParams(0,-2,1f)
        }
        bar.action("Close") { dismiss() }.apply {
            setTextColor(Color.WHITE)
            strokeWidth=0
            layoutParams=LinearLayout.LayoutParams(-2,-2)
        }
        body=host.column(14)
        body.loader(64)
        scroll=ScrollView(host).apply { addView(body) }
        frame.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        lifecycleScope.launch {
            deck=withContext(Dispatchers.IO) {
                fun lines(name:String)=host.assets.open("$name-v1.txt").bufferedReader().use { it.readLines() }
                Deck(lines("practice"),lines("targets"),lines("sounds"))
            }
            val guess = savedInstanceState?.getBundle("guess")
            if (guess != null) startGame(Game.GUESS, guess.getInt("mode"), guess.getInt("levelNumber"), guess)
            else if(savedInstanceState?.getBoolean("daily")==true) startExam(true)
            else when(savedInstanceState?.getString("place")) {
                "games" -> games()
                "exam" -> exams()
                "stats" -> stats()
                else -> home()
            }
        }
        return ComponentDialog(host).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(frame)
            onBackPressedDispatcher.addCallback { back() }
        }
    }

    override fun onSaveInstanceState(outState:Bundle) {
        saveGuess?.let { outState.putBundle("guess",it()) }
        outState.putString("place",place)
        outState.putBoolean("daily",dailyOpen)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(minOf(resources.displayMetrics.widthPixels-host.dp(16),host.dp(570)),
                (resources.displayMetrics.heightPixels*0.91f).toInt())
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }
    override fun onDestroyView() {
        timer?.cancel()
        serial++
        host.speaker.stop()
        super.onDestroyView()
    }

    internal fun page(title:String,go:()->Unit) {
        timer?.cancel()
        serial++
        dialog?.setOnKeyListener(null)
        saveGuess=null
        dailyOpen=false
        host.speaker.stop()
        heading.text=title
        back=go
        body.removeAllViews()
        scroll.scrollTo(0,0)
        body.arrive()
    }

    internal fun tick(task:()->Boolean) {
        timer?.cancel()
        timer=lifecycleScope.launch { while(isActive && task()) delay(240) }
    }
    internal fun share(value:String) {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type="text/plain"
            putExtra(Intent.EXTRA_TEXT,"Letterly · $value")
        },"Share result"))
    }
    internal fun reward(points:Int,key:String):Int {
        if(prefs.contains(key)) return 0
        val today=calendarDay()
        val last=prefs.getInt("active",-1)
        val days=prefs.getInt("streak",0)
        val streak=when(last) { today->days; today-1->days+1; else->1 }
        val total=points+if(last!=today) when(streak) { 7->100; 30->500; else->0 } else 0
        prefs.edit().putBoolean(key,true).putInt("active",today).putInt("streak",streak)
            .putInt("xp",prefs.getInt("xp",0)+total).apply()
        return total
    }
    private fun progress() {
        val xp=prefs.getInt("xp",0)
        val rank=listOf("Beginner","Learner","Explorer","Scholar","Expert","Master","Grandmaster","Lexicon legend")
            .get(listOf(0,500,1500,5000,15000,30000,75000,150000).indexOfLast { it<=xp })
        val streak=if(prefs.getInt("active",-1)>=calendarDay()-1) prefs.getInt("streak",0) else 0
        body.label("$rank   ·   $xp XP   ·   $streak day streak",15,R.color.accent,true)
    }
    internal fun difficulty(change:()->Unit) {
        val line=body.row()
        deck.levels.forEachIndexed { i,name -> line.action(name,level==i) { level=i; change() } }
    }
    internal fun home() {
        place="home"
        page("Play & learn") { dismiss() }
        progress()
        val today=calendarDay()
        val game=Game.entries[today%Game.entries.size]
        body.panel().apply {
            label("DAILY CHALLENGE",13,R.color.accent,true)
            label(game.title,23,bold=true)
            label(game.hint,15,R.color.muted)
            action(if(prefs.contains("won/D/$today/$game")) "Play again" else "Play today’s puzzle",true) { startGame(game,0) }
        }
        body.panel().apply {
            label("Daily exam",21,bold=true)
            label("20 questions  ·  10 minutes",15,R.color.muted)
            row().apply {
                action(if(prefs.contains("exam/$today")) "Review" else if(prefs.contains("run/$today")) "Resume" else "Start",true) { startExam(true) }
                action("Practice") { exams() }
            }
        }
        body.tiles(listOf("All games","Exam centre","Progress","Saved words")) {
            when(it) {
                0 -> games()
                1 -> exams()
                2 -> stats()
                else -> {
                    val words=host.vm.library.list("favorites")
                    if(words.isEmpty()) Toast.makeText(host,"Save a word from its card to practise.",Toast.LENGTH_LONG).show()
                    else { dismiss(); host.practice(words) }
                }
            }
        }
        body.action("Word of the day · "+dailyWord()) { dismiss(); host.openWord(dailyWord()) }
    }
    internal fun games() {
        place="games"
        page("Games",::home)
        progress()
        body.label("Choose a game",22,bold=true)
        body.label("Daily puzzles, endless rounds and numbered levels",14,R.color.muted)
        body.tiles(Game.entries.map { it.title }) { gameSetup(Game.entries[it]) }
    }
    internal fun exams() {
        place="exam"
        page("Exam centre",::home)
        examMenu()
    }
    internal fun stats() {
        place="stats"
        page("Your progress",::home)
        progress()
        body.label("Wins · ${prefs.getInt("wins",0)}   Perfect exams · ${prefs.getInt("perfect",0)}",16,bold=true)
        body.label("Earn 10 XP for a new win and 50 XP for a daily exam. Get 100 bonus XP at seven consecutive days and 500 at thirty.",14,R.color.muted)
        examHistory()
        for(game in Game.entries) {
            val best=prefs.getInt("best/$game",0)
            if(best>0) body.action("${game.title} · best $best") { gameSetup(game) }
        }
    }
}
