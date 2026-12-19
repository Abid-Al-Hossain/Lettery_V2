package com.example.letterly

import androidx.core.widget.doAfterTextChanged
import android.os.SystemClock
import android.view.Gravity
import android.widget.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.util.Random
import kotlin.math.abs

internal fun PlayHub.gameSetup(game:Game) {
    page(game.title,::games)
    body.label(game.hint,18,bold=true)
    if (game == Game.GUESS) {
        body.action("Five letters · 6 tries", true) { startGame(game, 3) }
        body.label("Or play a variable-length puzzle below. Easy gives seven tries, Medium six and Hard five.",14,R.color.muted)
    }
    body.label("Daily",16,R.color.accent,true)
    body.action("Today’s puzzle · shared seed",true) { startGame(game,0) }
    body.label("Endless",16,R.color.accent,true)
    difficulty { gameSetup(game) }
    body.action("Random round") { startGame(game,1) }
    body.label("Campaign",16,R.color.accent,true)
    val unlocked=prefs.getInt("level/$game",1)
    val number=body.field("Level · 1 to 100000",unlocked.toString(),true)
    number.filters=arrayOf(android.text.InputFilter.LengthFilter(6))
    body.action("Start level") {
        val n=number.text.toString().toIntOrNull()
        if(n==null || n !in 1..100000) number.error="Choose level 1–100000"
        else startGame(game,2,n)
    }
    body.label("Levels get harder at 21 and 51. Revisit a number to replay it. Replays give no extra XP.",14,R.color.muted)
}

internal fun PlayHub.startGame(game:Game,mode:Int,number:Int=1, resume:android.os.Bundle?=null, quickFrom:String?=null) {
    val origin = resume?.getString("quickFrom") ?: quickFrom
    val returnTo: () -> Unit = {
        when (origin) {
            "home" -> home()
            "games" -> games()
            else -> gameSetup(game)
        }
    }
    val day=calendarDay()
    val series=resume?.getString("series") ?: when(mode) {
        0 -> "D/$day/$game"
        1,3 -> "R/${Random().nextLong()}/$game"
        else -> "C/$number/$game"
    }
    val band=resume?.getInt("band") ?: when(mode) {
        0 -> day%3
        1 -> level
        3 -> 1
        else -> if(number<21) 0 else if(number<51) 1 else 2
    }
    val title=when(mode) { 0 -> "Daily";1 -> "Endless";3 -> "Five letters";else -> "Level $number" }
    page(game.title, returnTo)
    val token=serial
    val seed=stableSeed(series)
    lifecycleScope.launch {
        val pending = launch {
            delay(160)
            if (serial==token && isAdded) body.loader(54)
        }
        val recent=prefs.getString("recent/$game","").orEmpty().split('|')
        val puzzle=withContext(Dispatchers.Default) {
            fun draw(s:Long):Puzzle {
                if (mode != 3) return deck.puzzle(game,s,band)
                val five=deck.fiveLetters
                return Puzzle(five[Random(s).nextInt(five.size)],"5 letters")
            }
            var p=resume?.getString("answer")?.let { Puzzle(it,"") } ?: draw(seed)
            if(resume==null && (mode==1 || mode==3)) for(i in 1..8) {
                if(p.answer !in recent) break
                p=draw(seed+i)
            }
            p
        }
        pending.cancel()
        if(serial!=token || !isAdded) return@launch
        if (game!=Game.GUESS && prefs.getString("lastGame",null)!=game.name)
            prefs.edit().putString("lastGame",game.name).apply()
        if(resume==null && (mode==1 || mode==3)) prefs.edit().putString("recent/$game",(listOf(puzzle.answer)+recent).take(8).joinToString("|")).apply()
        body.removeAllViews()
        val moves=mutableListOf<String>()
        var wrong=0
        var hints=0
        var ended=false
        val answer=puzzle.answer
        val guessGame = if (game == Game.GUESS) GuessRound(answer, 7-band) else null
        fun finish(win:Boolean,detail:String,points:Int=100-wrong*10-hints*5) {
            if(ended || serial!=token) return
            ended=true
            val score=if(win) maxOf(1,points) else 0
            val xp=if(win) reward(10,"won/$series") else 0
            val best=maxOf(prefs.getInt("best/$game",0),score)
            if(win) {
                val edit=prefs.edit().putInt("best/$game",best)
                if(xp>0) edit.putInt("wins",prefs.getInt("wins",0)+1)
                if(mode==2 && prefs.getInt("level/$game",1)==number) edit.putInt("level/$game",minOf(100000,number+1))
                edit.apply()
            }
            page(game.title, returnTo)
            body.panel().apply {
                row().apply {
                    pip(76,if(win) Pip.Mood.SOLVED else Pip.Mood.THINK)
                    label(if(win) "Solved" else "Round over",24,R.color.accent,true)
                }
                label("$score points   ·   Best $best   ·   +$xp XP",15,R.color.muted)
                label(detail,18,bold=true)
                if (guessGame != null) guessHistory(guessGame)
                if(puzzle.note.isNotEmpty() && game!=Game.CROSS) label(puzzle.note,15)
            }
            val advance=mode==2 && win && number<100000
            body.action(when { advance->"Next level";mode==1 || mode==3->"New round";else->"Try again" },true) {
                startGame(game,mode,if(advance) number+1 else number, quickFrom=origin)
            }
            body.action("Share score") { share("${game.title} · $title · $score points · $series") }
            body.action("All games",false,::games)
        }
        if (guessGame != null) {
            body.removeAllViews()
            resume?.let { state ->
                state.getStringArrayList("rows")?.forEach { word ->
                    word.forEach(guessGame::type)
                    guessGame.submit(true)
                }
                repeat(state.getInt("hints")) { guessGame.reveal() }
                state.getString("draft").orEmpty().forEach(guessGame::type)
            }
            saveGuess = {
                android.os.Bundle().apply {
                    putString("quickFrom",origin)
                    putInt("mode",mode)
                    putInt("levelNumber",number)
                    putString("series",series)
                    putInt("band",band)
                    putString("answer",answer)
                    putStringArrayList("rows",ArrayList(guessGame.rows.map { it.word }))
                    putInt("hints",guessGame.clues.length)
                    putString("draft",guessGame.draft)
                }
            }
            guessBoard(guessGame,title,token,::finish)
            return@launch
        }
        body.label("$title  ·  ${deck.levels[band]}",14,R.color.accent,true)
        body.label(game.hint,15,R.color.muted)
        val board=body.panel()
        val message=body.label("",16,R.color.accent,true)
        val controls=host.column()
        body.addView(controls)
        fun giveUp() {
            controls.action("Show solution") {
                finish(false,when(game) {
                    Game.BUILDER -> deck.targets.filter { it.withTiles(answer) }.take(3).joinToString(" · ")
                    Game.LADDER -> puzzle.words.joinToString(" → ")
                    Game.CHAIN -> deck.chainExample(answer).joinToString(" → ")
                    Game.PAIRS -> puzzle.words.mapNotNull { word->deck.lessons.find { it.word==word }?.let { it.word+" · "+it.meaning } }.joinToString("\n")
                    Game.GRID,Game.FIND,Game.CROSS -> puzzle.words.joinToString(" · ")
                    else -> answer
                })
            }
        }
        if(game==Game.HANG) {
            hangBoard(answer, board, controls, message, ::finish)
            giveUp()
            return@launch
        }
        if(game==Game.SPEED) {
            var good=0
            var i=0
            val tasks=withContext(Dispatchers.Default) {
                val rng=Random(seed)
                deck.lessons(band).shuffled(rng).map { deck.question(rng, Skill.MEANING, it, deck.lessons(band)) }
            }
            if(serial!=token) return@launch
            val end=SystemClock.elapsedRealtime()+60000
            fun next() {
                board.removeAllViews()
                val q=tasks[i]
                board.label(q.prompt,20,bold=true)
                q.options.forEach { name -> board.action(name) {
                    if(ended || serial!=token || tasks.getOrNull(i)!==q || SystemClock.elapsedRealtime()>=end) return@action
                    if(name==q.answer) good++ else wrong++
                    i++
                    if(good==5 || i>=tasks.size) finish(good==5,"$good correct out of $i",good*20-wrong*2)
                    else next()
                } }
            }
            next()
            tick {
                val left=(end-SystemClock.elapsedRealtime()+999)/1000
                message.text="$left seconds  ·  $good of 5 correct"
                if(left<=0) finish(false,"Time’s up · $good correct")
                left>0
            }
            return@launch
        }
        if(puzzle.options.isNotEmpty()) {
            board.label(puzzle.prompt,21,bold=true)
            puzzle.options.forEach { name -> board.action(name) {
                finish(name==answer,if(name==answer) answer else "You chose $name. Answer · $answer")
            } }
            return@launch
        }
        if(game==Game.PAIRS) {
            val done=mutableSetOf<Int>()
            var first=-1
            val buttons=ArrayList<TextView>()
            puzzle.words.chunked(2).forEachIndexed { i,pair ->
                val line=board.row()
                pair.forEachIndexed { j,name ->
                    val index=i*2+j
                    buttons.add(line.action("Tile ${index+1}") {
                        if(first==index) return@action
                        val clicked=buttons[index]
                        clicked.text=name
                        if(first<0) { first=index;return@action }
                        val a=first
                        first=-1
                        val other=puzzle.words[a]
                        if(deck.lessons.any { (it.word==name && it.meaning==other)||(it.meaning==name && it.word==other) }) {
                            done.addAll(listOf(a,index))
                            clicked.isEnabled=false
                            buttons[a].isEnabled=false
                            if(done.size==puzzle.words.size) finish(true,"Matched ${done.size/2} pairs")
                        } else {
                            wrong++
                            buttons.forEach { it.isClickable=false }
                            clicked.postDelayed({
                                clicked.text="Tile ${index+1}"
                                buttons[a].text="Tile ${a+1}"
                                buttons.forEach { it.isClickable=it.isEnabled }
                            },1100)
                        }
                    })
                }
            }
            giveUp()
            return@launch
        }
        if(game==Game.REVERSE) {
            board.label(answer,23,bold=true)
            val active=mutableSetOf<Int>()
            answer.indices.chunked(5).forEach { group ->
                val row=board.row()
                val columns = minOf(5,answer.length)
                group.forEach { i ->
                    val button=row.action("${i+1}") {}
                    button.setOnClickListener {
                        if(!active.add(i)) active.remove(i)
                        button.text=if(i in active) answer[i].uppercase() else "${i+1}"
                        button.contentDescription = "Position " + (i+1) + if (i in active) ", fixed " + answer[i] else ", open"
                        message.text=""
                    }
                }
                // Keep the remaining positions aligned to the start of the next line.
                repeat(columns-group.size) {
                    row.addView(android.view.View(host),LinearLayout.LayoutParams(0,1,1f).apply {
                        setMargins(host.dp(2),0,host.dp(2),0)
                    })
                }
            }
            val test=controls.action("Count matches",true) {}
            test.setOnClickListener {
                val mask=answer.indices.joinToString("") { if(it in active) answer[it].toString() else "?" }
                test.isEnabled=false
                lifecycleScope.launch {
                    val count=try { host.vm.words.builtInCount(mask) }
                    catch(e:CancellationException) { throw e }
                    catch(_:Exception) { message.text="Could not count matches. Retry.";return@launch }
                    finally { test.isEnabled=true }
                    if (serial!=token || mask!=answer.indices.joinToString("") { if(it in active) answer[it].toString() else "?" }) return@launch
                    if(count==1) finish(true,"$mask · one match",110-10*mask.count { it!='?' })
                    else message.text="$mask · $count matches"
                }
            }
            giveUp()
            return@launch
        }
        suspend fun valid(value:String)=value.matches(Regex("[a-z]{2,32}")) && host.vm.words.builtInCount(value)>0
        if(game==Game.FIND || game==Game.GRID) {
            val n=puzzle.grid.size
            val tiles=puzzle.grid.joinToString("")
            val cells=mutableListOf<TextView>()
            val selected=mutableListOf<Int>()
            val found=mutableSetOf<Int>()
            val straight=game==Game.FIND
            val clue=board.label("",16,bold=true)
            fun redraw() {
                clue.text=if(straight) puzzle.words.filterNot { it in moves }.joinToString(" · ") else
                    selected.map { tiles[it] }.joinToString("").ifBlank { "Tap a starting letter" }
                cells.forEachIndexed { i,v ->
                    val active=i in selected || i in found
                    v.setBackgroundColor(if(active) host.accent else host.getColor(R.color.soft))
                    v.setTextColor(if(active) host.getColor(R.color.on_accent) else host.getColor(R.color.ink))
                }
                message.text=moves.joinToString("  ·  ")
            }
            for(y in 0 until n) {
                val row=board.row()
                for(x in 0 until n) {
                    val i=y*n+x
                    val v=TextView(host)
                    cells.add(v)
                    row.addView(v,LinearLayout.LayoutParams(0,host.dp(if(n<=6) 44 else 35),1f).apply {
                        setMargins(2,2,2,2)
                    })
                    v.text=tiles[i].uppercase()
                    v.gravity=Gravity.CENTER
                    v.letterFont(true)
                    v.textSize=16f
                    v.contentDescription="${v.text}, row ${y+1}, column ${x+1}"
                    v.setOnClickListener {
                        when {
                            selected.isEmpty() -> selected.add(i)
                            selected.last()==i -> selected.removeAt(selected.lastIndex)
                            straight -> {
                                val path=lineBetween(selected.first(),i,n)
                                val word=path.map { tiles[it] }.joinToString("")
                                val match = when {
                                    word in puzzle.words && word !in moves -> word
                                    word.reversed() in puzzle.words && word.reversed() !in moves -> word.reversed()
                                    else -> null
                                }
                                if (match!=null) { moves.add(match); found.addAll(path) }
                                selected.clear()
                                if(moves.size==puzzle.words.size) finish(true,moves.joinToString(" · "))
                            }
                            i !in selected && abs(i%n-selected.last()%n)<=1 && abs(i/n-selected.last()/n)<=1 -> selected.add(i)
                        }
                        redraw()
                    }
                }
            }
            redraw()
            if(!straight) controls.row().apply {
                action("Clear") { selected.clear();redraw() }
                action("Check",true) {
                    val path=selected.toList()
                    val word=path.map { tiles[it] }.joinToString("")
                    lifecycleScope.launch {
                        val accepted = try { word.length >= 3 && valid(word) }
                        catch(e:CancellationException) { throw e }
                        catch(_:Exception) { message.text="Could not check the dictionary. Retry.";return@launch }
                        if (token!=serial || path!=selected) return@launch
                        if(accepted && word !in moves) {
                            moves.add(word)
                            selected.clear()
                            redraw()
                            if(moves.size>=3) finish(true,moves.joinToString(" · "))
                        } else message.text="Try a new word of at least three letters."
                    }
                }
            }
            giveUp()
            return@launch
        }
        val rackGame = game==Game.SCRAMBLE || game==Game.BUILDER
        val covered = game in listOf(Game.VOWELS, Game.DETECTIVE, Game.MISSING)
        if (covered) {
            val mask = puzzle.prompt.substringBefore('\n')
            board.label(answer.length.toString()+" letters",16,R.color.accent,true)
            board.addView(LetterBoard(host,answer.length).apply { show(listOf(mask)) },
                LinearLayout.LayoutParams(-1,-2))
            if ('\n' in puzzle.prompt) board.label(puzzle.prompt.substringAfter('\n'),18,bold=true)
        } else if (!rackGame) board.label(puzzle.prompt,20,bold=true)
        val record=board.label("",16,R.color.muted).apply {
            if (game !in listOf(Game.CROSS,Game.LADDER,Game.CHAIN,Game.BUILDER)) visibility=android.view.View.GONE
        }
        val masked=if(game in listOf(Game.CLUES,Game.CROSS)) LetterBoard(host,answer.length).also {
            board.addView(it,LinearLayout.LayoutParams(-1,-2))
            it.show(listOf("_".repeat(answer.length)))
        } else null
        if(game==Game.SPELL) board.action("Listen offline") { host.speaker.speak(answer) }
        val field=controls.field(when(game) {
            Game.CROSS -> "Across word"
            else -> "Your word"
        },"")
        if (rackGame) {
            board.rack(puzzle.prompt,field)
            message.text="Tap tiles or type a word"
        }
        fun diagram() {
            val typed=field.text.toString().trim().lowercase().filter { it in 'a'..'z' }
            if(game!=Game.CROSS) return
            val y=puzzle.note.toInt()
            val x=puzzle.grid[if(y==0) 1 else 0].indexOf('_')
            val down=moves.isNotEmpty()
            record.text="Across ${answer.length}   ·   Down ${puzzle.words[1].length}   ·   Meet ${x+1}, ${y+1}"
            masked?.show(puzzle.grid.mapIndexed { i,line ->
                if(i==y) {
                    if(down) answer else typed.take(answer.length).padEnd(answer.length,'_')
                } else if(down && i<typed.length) line.replace('_',typed[i]) else line
            },y*answer.length+x)
        }
        if(game==Game.CROSS) {
            field.doAfterTextChanged { diagram() }
            diagram()
        }
        if(game==Game.CLUES) controls.action("Reveal a letter") {
            if(hints<answer.lastIndex) hints++
            masked?.show(listOf(answer.take(hints)+"_".repeat(answer.length-hints)))
        }
        val submit=controls.action("Check",true) {}
        field.imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        field.setOnEditorActionListener { _,action,_ ->
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { if(submit.isEnabled) submit.performClick(); true } else false
        }
        submit.setOnClickListener {
            val guess=field.text.toString().lowercase().trim()
            if(guess.isBlank()) return@setOnClickListener
            submit.isEnabled=false
            lifecycleScope.launch {
                try {
                    fun reject(text:String) { message.text=text }
                    val last=moves.lastOrNull()
                    when(game) {
                        Game.LADDER,Game.BUILDER,Game.CHAIN -> {
                            val previous=last ?: if(game==Game.LADDER) puzzle.words.first() else answer
                            val fits=when(game) {
                                Game.LADDER -> neighbours(previous,guess) && guess!=puzzle.words.first()
                                Game.BUILDER -> guess.length>=3 && guess.withTiles(answer)
                                else -> guess.first()==previous.last() && guess!=answer
                            }
                            if(!fits || guess in moves || !valid(guess)) {
                                reject("Use a new dictionary word that follows the rule.");return@launch
                            }
                            message.text=""
                            moves.add(guess)
                            record.text=moves.joinToString(if(game==Game.BUILDER) " · " else " → ")
                            if(if(game==Game.LADDER) guess==answer else moves.size==3)
                                finish(true,record.text.toString(),if(game==Game.LADDER) 100-5*maxOf(0,moves.size-puzzle.words.size+1) else 100)
                        }
                        else -> {
                            val target=if(game==Game.CROSS && last!=null) puzzle.words[1] else answer
                            if (game==Game.CROSS && last!=null) {
                                val meet=puzzle.note.toInt()
                                if (guess.getOrNull(meet)!=target[meet]) {
                                    reject("Letter " + (meet+1) + " must be " + target[meet].uppercase() + " at the crossing.")
                                    return@launch
                                }
                            }
                            val ok=when(game) {
                                Game.SCRAMBLE -> guess.length==answer.length && guess.withTiles(answer) && valid(guess)
                                Game.MISSING -> guess.length==answer.length && guess.indices.all { puzzle.prompt[it]=='_' || guess[it]==puzzle.prompt[it] } && valid(guess)
                                Game.MORPH -> guess.length==answer.length && guess.first()==answer.first() && morph(puzzle.words[0],guess) && valid(guess)
                                else -> guess==target
                            }
                            if(ok && game==Game.CROSS && last==null) {
                                moves.add(guess)
                                (field.parent.parent as? com.google.android.material.textfield.TextInputLayout)?.hint="Down word"
                                diagram()
                                reject("Across solved. Enter the down word.")
                            } else if(ok) finish(true,if(game==Game.CROSS) puzzle.words.joinToString(" × ") else guess)
                            else {
                                wrong++
                                reject("Try again · ${target.length} letters")
                            }
                        }
                    }
                    field.text?.clear()
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) { message.text="Could not check this word. Please retry." }
                finally { submit.isEnabled=true }
            }
        }
        if(game==Game.LADDER || game==Game.CHAIN) controls.action("Undo last step") {
            if(moves.isNotEmpty()) moves.removeAt(moves.lastIndex)
            record.text=moves.joinToString(" → ")
        }
        giveUp()
    }
}


/** Track individual rack occurrences so a second copy stays available until it is used. */
private fun LinearLayout.rack(letters: String, field: EditText) {
    val tiles = ArrayList<TextView>()
    val order = letters.indices.toMutableList()
    val columns = if (letters.length <= 5) letters.length else (letters.length + 1) / 2
    letters.indices.chunked(columns).forEach { group ->
        val row = row()
        group.forEach { i ->
            val button = row.action(letters[i].uppercase()) {
                order.remove(i)
                order.add(0,i)
                field.editableText.append(letters[i])
                field.setSelection(field.length())
            }
            button.tag = "rack-$i"
            button.contentDescription = "Tile " + (i+1) + ", " + letters[i].uppercase()
            tiles.add(button)
        }
        if (group.size < columns) row.addView(android.view.View(context),
            LinearLayout.LayoutParams(0,1,1f).apply { setMargins(context.dp(2),0,context.dp(2),0) })
    }
    field.doAfterTextChanged { value ->
        val used = value.toString().lowercase().toMutableList()
        order.forEach { i ->
            val tile=tiles[i]
            val taken = used.remove(letters[i])
            tile.isEnabled = !taken
            tile.text = if (taken) "·" else letters[i].uppercase()
        }
    }
    row().apply {
        action("Clear") { field.editableText.clear() }
        action("Delete") {
            val end = field.length()
            if (end > 0) field.editableText.delete(end-1,end)
        }
    }
}
