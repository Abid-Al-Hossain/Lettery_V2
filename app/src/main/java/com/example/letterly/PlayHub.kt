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
    private var listOffset=0
    internal var dailyOpen=false
    internal var level:Int
        get()=prefs.getInt("level",0).coerceIn(0,2)
        set(value) { prefs.edit().putInt("level",value).apply() }

    override fun onCreateDialog(savedInstanceState:Bundle?):Dialog {
        listOffset=savedInstanceState?.getInt("gamesOffset") ?: 0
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

        scroll=ScrollView(host).apply { addView(body) }
        frame.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        lifecycleScope.launch {
            val pending = launch {
                delay(160)
                body.loader(64)
            }
            try {
                deck = host.vm.gameDeck.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                body.removeAllViews()
                body.label("Game files could not be opened. Reopen Letterly to try again.")
                return@launch
            } finally { pending.cancel() }
            val guess = savedInstanceState?.getBundle("guess")
            if (guess != null) startGame(Game.GUESS, guess.getInt("mode"), guess.getInt("levelNumber"), guess)
            else if(savedInstanceState?.getBoolean("daily")==true) startExam(true)
            else if (savedInstanceState == null && arguments?.getBoolean("five")==true) quick(Game.GUESS)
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
        outState.putInt("gamesOffset",listOffset)
        saveGuess?.let { outState.putBundle("guess",it()) }
        outState.putString("place",place)
        outState.putBoolean("daily",dailyOpen)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(host.panelWidth(600),host.panelHeight(.94f))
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
        val fade=host.motion && host.transitionStyle==MotionStyle.FADE && body.isLaidOut
        if (fade) android.transition.TransitionManager.beginDelayedTransition(body,
            android.transition.Fade().apply { duration=220 })
        body.removeAllViews()
        scroll.scrollTo(0,0)
        if (!fade) body.arrive()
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
    private fun progress(): String {
        val xp=prefs.getInt("xp",0)
        val rank=listOf("Beginner","Learner","Explorer","Scholar","Expert","Master","Grandmaster","Lexicon legend")
            .get(listOf(0,500,1500,5000,15000,30000,75000,150000).indexOfLast { it<=xp })
        val streak=if(prefs.getInt("active",-1)>=calendarDay()-1) prefs.getInt("streak",0) else 0
        return "$rank  ·  $xp XP  ·  $streak day streak"
    }
    internal fun difficulty(change:()->Unit) {
        val line=body.row()
        deck.levels.forEachIndexed { i,name -> line.action(name,level==i) { level=i; change() } }
    }
    private fun quick(game:Game) {
        startGame(game, if (game == Game.GUESS) 3 else 1, quickFrom=place)
    }

    internal fun home() {
        place="home"
        page("Play & learn") { dismiss() }
        val today=calendarDay()
        val daily=Game.entries[today%Game.entries.size]
        val recent = prefs.getString("lastGame",null)
        val last = Game.entries.firstOrNull { it.name==recent && it!=Game.GUESS }
        val gamesToShow = listOfNotNull(Game.GUESS,last,Game.SCRAMBLE,Game.HANG,Game.GRID).distinct().take(4)
        body.row().apply {
            pip(68,Pip.Mood.HELLO).apply {
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
                contentDescription="Say hello to Pip"
                setOnClickListener { react(Pip.Mood.WINK) }
            }
            val words = host.column(4)
            addView(words,LinearLayout.LayoutParams(0,-2,1f))
            words.label("Quick play",21,bold=true)
            words.label(progress(),13,R.color.accent,true)
        }
        gamesToShow.chunked(2).forEach { pair ->
            body.row().apply {
                pair.forEach { game -> playButton(game.title, game==Game.GUESS) { quick(game) } }
            }
        }
        body.row().apply {
            playButton("All games",true) { listOffset=0; games() }
            playButton("Exam centre",false,::exams)
        }
        body.label("Today",18,bold=true)
        val completed=prefs.contains("won/D/$today/$daily")
        body.playButton((if(completed) "Replay" else "Daily puzzle")+"  ·  "+daily.title) { startGame(daily,0,quickFrom=place) }
        val exam = when {
            prefs.contains("exam/$today") -> "Review daily exam"
            prefs.contains("run/$today") -> "Resume daily exam"
            else -> "Daily exam  ·  20 questions in 10 min"
        }
        body.playButton(exam) { startExam(true) }
        val word = dailyWord()
        body.playButton("Word of the day  ·  $word") { dismiss(); host.openWord(word) }
        body.row().apply {
            playButton("Progress",false,::stats)
            playButton("Saved words") {
                val words=host.vm.library.list("favorites")
                if(words.isEmpty()) Toast.makeText(host,"Save a word from its card to practise.",Toast.LENGTH_LONG).show()
                else { dismiss(); host.practice(words) }
            }
        }
    }

    internal fun games() {
        place="games"
        page("Games",::home)
        body.label("Tap a game to play",19,bold=true)
        body.label("Choose Options for difficulty, daily puzzles or levels.",14,R.color.muted)
        Game.entries.forEach { game ->
            body.row().apply {
                playButton(game.title) { listOffset=scroll.scrollY; quick(game) }
                playButton("Options") { listOffset=scroll.scrollY; gameSetup(game) }.apply {
                    contentDescription="Options for "+game.title
                    layoutParams=LinearLayout.LayoutParams(-2,-2).apply { marginStart=host.dp(4) }
                }
            }
        }
        val current = serial
        if (listOffset > 0) scroll.post {
            if (serial == current) scroll.scrollTo(0,listOffset)
        }
    }
    internal fun exams() {
        place="exam"
        page("Exam centre",::home)
        examMenu()
    }
    internal fun stats() {
        place="stats"
        page("Your progress",::home)
        body.label(progress(),15,R.color.accent,true)
        body.label("Wins · ${prefs.getInt("wins",0)}   Perfect exams · ${prefs.getInt("perfect",0)}",16,bold=true)
        body.label("Earn 10 XP for a new win and 50 XP for a daily exam. Get 100 bonus XP at seven consecutive days and 500 at thirty.",14,R.color.muted)
        examHistory()
        for(game in Game.entries) {
            val best=prefs.getInt("best/$game",0)
            if(best>0) body.action("${game.title} · best $best") { gameSetup(game) }
        }
    }
}


// The menu has many short-lived actions. Use a simple button with the current
// theme, a real ripple and keyboard focus instead of inflating a card for each.
internal fun LinearLayout.playButton(title: String, primary: Boolean=false, tap: () -> Unit): Button {
    val ctx = context
    val face = if (primary) ctx.accent else ctx.getColor(R.color.surface)
    val ink = if (primary) Tone.on(face) else ctx.accent
    val shape = GradientDrawable().apply {
        setColor(face)
        cornerRadius = ctx.dp(ctx.skin.radius).toFloat()
        if (!primary) setStroke(ctx.dp(1),ctx.getColor(R.color.line))
    }
    val button=Button(ctx,null,0).apply {
        minHeight=ctx.dp(50)
        setPadding(ctx.dp(10),ctx.dp(8),ctx.dp(10),ctx.dp(8))
        background=android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x40808080),shape,null)
        text=title
        textSize=15f
        setTextColor(ink)
        gravity=Gravity.CENTER
        letterFont(true)
        isAllCaps=false
        setOnClickListener { tap() }
    }
    val params=if (orientation==LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0,-2,1f)
        else LinearLayout.LayoutParams(-1,-2)
    params.setMargins(ctx.dp(3),ctx.dp(3),ctx.dp(3),ctx.dp(3))
    addView(button,params)
    return button
}
