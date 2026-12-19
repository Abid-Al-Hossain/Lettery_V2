package com.example.letterly

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** One TalkBack stop per guess, with a shape as well as a colour for each result. */
internal class GuessStrip(context: Context, private val length: Int) : View(context) {
    private val box = RectF()
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val line = context.getColor(R.color.line)
    private val surface = context.getColor(R.color.surface)
    private val accent = context.accent
    private val ink = context.getColor(R.color.ink)
    private var letters = ""
    private var marks: List<Mark> = emptyList()
    private var current = false

    fun bind(word: String, result: GuessRow?, active: Boolean) {
        if (letters == (result?.word ?: word) && marks == result?.marks.orEmpty() && current == active) return
        letters = result?.word ?: word
        marks = result?.marks.orEmpty()
        current = active
        contentDescription = result?.description() ?: if (active) {
            "Current guess, " + word.toList().joinToString(" ") + ", " + (length - word.length) + " empty"
        } else null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val step = minOf(width.toFloat() / length, height * 1.15f)
        val left = (width - step * length) / 2
        val gap = minOf(step * .06f, context.dp(2).toFloat())
        val cell = minOf(step, height.toFloat())
        for (i in 0 until length) {
            val mark = marks.getOrNull(i) ?: Mark.UNUSED
            val filled = mark != Mark.UNUSED
            val focus = current && i == letters.length
            val x = left + i * step
            box.set(x + gap, gap, x + step - gap, height - gap)
            val radius = cell * .18f
            pen.style = Paint.Style.FILL
            pen.color = if (filled) mark.fill else surface
            canvas.drawRoundRect(box, radius, radius, pen)
            if (!filled) {
                pen.style = Paint.Style.STROKE
                pen.strokeWidth = context.dp(if (focus) 2 else 1).toFloat()
                pen.color = if (focus || i < letters.length) accent else line
                canvas.drawRoundRect(box, radius, radius, pen)
            }
            if (i >= letters.length) continue
            pen.style = Paint.Style.FILL
            pen.color = if (filled) Tone.on(mark.fill) else ink
            pen.isFakeBoldText = true
            pen.textSize = cell * if (filled) .47f else .54f
            val centre = box.centerY() - (pen.descent() + pen.ascent()) / 2
            canvas.drawText(letters[i].uppercase(), box.centerX(),
                if (filled) centre - height * .115f else centre, pen)
            if (filled) {
                pen.textSize = minOf(step * .5f, height * .30f)
                canvas.drawText(mark.symbol, box.centerX(), box.bottom - pen.descent() * .75f, pen)
            }
        }
    }
}

internal fun LinearLayout.guessHistory(game: GuessRound) {
    game.rows.forEach { row ->
        addView(GuessStrip(context, game.answer.length).apply { bind("", row, false) },
            LinearLayout.LayoutParams(-1, context.dp(40)))
    }
}

private fun Button.keyFace(mark: Mark, name: String) {
    if (contentDescription == "$name, " + mark.description) return
    val fill = if (mark == Mark.UNUSED) context.getColor(R.color.surface) else mark.fill
    setTextColor(Tone.on(fill))
    val cap = GradientDrawable().apply {
        cornerRadius = context.dp(7).toFloat()
        setColor(fill)
        if (mark == Mark.UNUSED) setStroke(context.dp(1), context.getColor(R.color.line))
    }
    background = RippleDrawable(ColorStateList.valueOf(0x40808080), cap, null)
    text = if (mark == Mark.UNUSED) name else name + "\n" + mark.symbol
    contentDescription = if (name.length == 1) "$name, " + mark.description else name
}

internal fun PlayHub.alphabet(keyboard: LinearLayout, keys: MutableMap<Char, Button>, input: (Char) -> Unit) {
    keyboard.removeAllViews()
    keys.clear()
    val lines = if (prefs.getBoolean("wideKeys", false)) "abcde fghij klmn opqr stuv wxyz"
        else "qwertyuiop asdfghjkl zxcvbnm"
    lines.split(' ').forEach { letters ->
        val line = keyboard.row()
        val inset = host.dp(when (letters.length) { 9 -> 12; 7 -> 30; 2 -> 68; else -> 0 })
        line.setPadding(inset, 0, inset, 0)
        letters.forEach { letter ->
            val key = Button(host, null, 0).apply {
                isAllCaps = false
                setPadding(0, 0, 0, 0)
                minWidth = 0
                minHeight = 0
                stateListAnimator = null
                includeFontPadding = false
                gravity = Gravity.CENTER
                textSize = (16f / resources.configuration.fontScale.coerceAtLeast(1f)).coerceAtMost(16f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                tag = "guess-$letter"
                setOnClickListener { input(letter) }
            }
            keys[letter] = key
            line.addView(key, LinearLayout.LayoutParams(0, host.dp(48), 1f).apply {
                setMargins(host.dp(1), host.dp(1), host.dp(1), host.dp(1))
            })
        }
    }
}

internal fun PlayHub.hangBoard(answer: String, board: LinearLayout, controls: LinearLayout,
                                message: TextView, finish: (Boolean, String, Int) -> Unit) {
    val guesses = mutableSetOf<Char>()
    val keys = mutableMapOf<Char, Button>()
    val strip = LetterBoard(host, answer.length)
    board.addView(strip, LinearLayout.LayoutParams(-1, -2))
    val status = board.label("", 16, R.color.accent, true)
    status.gravity = Gravity.CENTER
    status.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    val keyboard = host.column()
    controls.addView(keyboard)
    fun refresh() {
        val misses = guesses.count { it !in answer }
        strip.show(listOf(answer.map { if (it in guesses) it else '_' }.joinToString("")))
        status.text = (6 - misses).toString() + " misses left  ·  " + answer.length + " letters"
        message.text = if (guesses.isEmpty()) "Tap a letter to reveal every match"
            else "Misses  ·  " + guesses.filter { it !in answer }.joinToString(" ") { it.uppercase() }.ifEmpty { "None" }
        for ((letter, key) in keys) {
            val mark = when {
                letter !in guesses -> Mark.UNUSED
                letter in answer -> Mark.EXACT
                else -> Mark.SPENT
            }
            key.keyFace(mark, letter.uppercase())
            key.isEnabled = letter !in guesses
        }
        val won = answer.all { it in guesses }
        if (won || misses == 6) finish(won, answer.uppercase(), 100 - misses * 10)
    }
    alphabet(keyboard, keys) { if (guesses.add(it)) refresh() }
    refresh()
}

internal fun PlayHub.guessBoard(game: GuessRound, title: String, token: Int,
                                 finish: (Boolean, String, Int) -> Unit) {
    val width = game.answer.length
    val limit = game.limit
    val keys = mutableMapOf<Char, Button>()
    val help = body.row()
    val info = help.label("", 15, R.color.accent, true).apply {
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    }
    var busy = false
    val strips = mutableListOf<GuessStrip>()
    val height = if (limit > 6) 34 else 39
    repeat(limit) {
        val strip = GuessStrip(host, width)
        strips.add(strip)
        body.addView(strip, LinearLayout.LayoutParams(-1, host.dp(height)))
    }
    val message = body.label("", 14, R.color.ink, true).apply {
        gravity = Gravity.CENTER
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        minimumHeight = host.dp(32)
    }
    val keyboard = host.column()
    body.addView(keyboard)
    val controls = body.row()
    val hint = controls.playButton("Hint") {}
    val enter = controls.playButton("Check", true) {}
    val erase = controls.playButton("Delete") {}
    val legend = body.label(Game.GUESS.hint, 13, R.color.muted)
    legend.gravity = Gravity.CENTER
    fun refresh(error: String? = null) {
        info.text = "$title  ·  " + minOf(game.rows.size + 1, limit) + " of " + limit
        strips.forEachIndexed { i, strip ->
            val active = i == game.rows.size
            strip.bind(if (active) game.draft else "", game.rows.getOrNull(i), active)
        }
        val clue = game.clues.uppercase()
        message.text = error ?: if (clue.isEmpty()) "Find a $width-letter word" else "Starts with $clue"
        hint.isEnabled = !busy && clue.length < width - 1
        enter.isEnabled = !busy
    }
    fun updateKeys() {
        keys.forEach { (letter, key) -> key.keyFace(game.key(letter), letter.uppercase()) }
    }
    fun input(c: Char) {
        if (busy || token != serial) return
        if (c == '\b') game.erase() else game.type(c)
        refresh()
    }
    fun drawKeyboard() {
        alphabet(keyboard, keys, ::input)
        updateKeys()
    }
    help.playButton("How to play") {
        val wide = prefs.getBoolean("wideKeys", false)
        MaterialAlertDialogBuilder(host)
            .setTitle("$width letters · $limit tries")
            .setMessage("Enter a dictionary word and tap Check. Only new, valid guesses use a turn.\n\n" +
                "✓ Green • right place\n↔ Gold • move this letter\n− Slate • no copies left\n\n" +
                "Each copy counts once. Correct positions come first, then other copies from left to right. " +
                "For HOTEL, the guess LEVEL earns − − − ✓ ✓. The last E and L use both matches.\n\n" +
                "Keys keep their strongest clue. A hint reveals the next starting letter and costs 5 points.")
            .setNeutralButton(if (wide) "QWERTY" else "Larger keys") { _, _ ->
                prefs.edit().putBoolean("wideKeys", !wide).apply()
                drawKeyboard()
            }
            .setPositiveButton("Play", null).show()
    }.apply { layoutParams = LinearLayout.LayoutParams(-2, -2) }
    hint.setOnClickListener {
        game.reveal()
        updateKeys()
        refresh()
    }
    erase.setOnClickListener { input('\b') }
    erase.setOnLongClickListener {
        if (!busy) repeat(game.draft.length) { game.erase() }
        refresh()
        true
    }
    enter.setOnClickListener {
        if (busy || serial != token) return@setOnClickListener
        game.error()?.let { refresh(it); return@setOnClickListener }
        busy = true
        refresh()
        lifecycleScope.launch {
            val word = game.draft
            val valid = try {
                host.vm.words.builtInCount(word) > 0
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (serial == token) {
                    busy = false
                    refresh("Could not check the dictionary. Retry.")
                }
                return@launch
            }
            if (serial != token || !isAdded) return@launch
            busy = false
            val error = game.submit(valid)
            refresh(error)
            if (error != null) return@launch
            updateKeys()
            if (game.finished) {
                val misses = game.rows.size - if (game.solved) 1 else 0
                finish(game.solved, game.answer.uppercase() + "  ·  " + game.rows.size + " / $limit",
                    100 - misses * 10 - game.clues.length * 5)
            } else {
                val last = strips[game.rows.lastIndex]
                if (host.motion) {
                    last.alpha = .45f
                    last.animate().alpha(1f).setDuration(200).start()
                }
                message.text = game.rows.last().word.uppercase() + "  ·  " +
                    (limit - game.rows.size) + " left" + if (game.clues.isEmpty()) "" else "  ·  " + game.clues.uppercase()
            }
        }
    }
    requireDialog().setOnKeyListener { _, code, event ->
        val letter = event.unicodeChar.toChar().lowercaseChar()
        when {
            event.isCtrlPressed || event.isAltPressed -> false
            code == KeyEvent.KEYCODE_DEL -> true.also { if (event.action == KeyEvent.ACTION_DOWN) input('\b') }
            code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER -> true.also {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) enter.performClick()
            }
            letter in 'a'..'z' -> true.also { if (event.action == KeyEvent.ACTION_DOWN) input(letter) }
            else -> false
        }
    }
    drawKeyboard()
    refresh()
    body.action("Show solution") {
        if (!busy) MaterialAlertDialogBuilder(host).setTitle("End this round?")
            .setMessage("Reveal the word and finish without scoring.")
            .setNegativeButton("Keep playing", null)
            .setPositiveButton("Reveal") { _, _ -> finish(false, game.answer.uppercase(), 0) }.show()
    }
}
