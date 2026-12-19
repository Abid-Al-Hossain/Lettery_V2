package com.example.letterly

import android.content.Context
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Only this editor owns the mutable list. Each search receives a snapshot. */
class SlotEditor(private val parent: LinearLayout, draft: Search,
                 private val preview: ((LinearLayout?) -> Unit)?,
                 private val changed: (Boolean) -> Unit) {
    private val context = parent.context
    private val rules = draft.positions.ifEmpty {
        if (draft.variable || '*' in draft.text.replace("[*]","")) emptyList() else
            runCatching { Matcher.slots(draft.text).map(LetterRule::fromToken) }.getOrDefault(emptyList())
    }.toMutableList()
    var query: (() -> Search)? = null
    private val undo = mutableListOf<List<LetterRule>>()
    private val redo = mutableListOf<List<LetterRule>>()
    private var previous=rules.toList()
    private val bar = parent.row()
    private val size = bar.field("Word size", rules.size.takeIf { it > 0 }?.toString().orEmpty(), true)
    private val create = bar.action("Set size", true) { resize() }
    private val suggestions = parent.row()
    private val controls=parent.row()
    private val help = controls.label("Tap a square to set a rule.",14,R.color.muted).apply {
        layoutParams=LinearLayout.LayoutParams(0,-2,2.5f)
    }
    private val back=controls.action("Undo") { restore(undo,redo) }
    private val forward=controls.action("Redo") { restore(redo,undo) }
    private var shown=true
    fun show(visible:Boolean) {
        shown=visible
        bar.isVisible=visible
        grid.isVisible=visible
        controls.isVisible=visible && (configured || undo.isNotEmpty() || redo.isNotEmpty())
        suggestions.isVisible=visible && !configured
    }
    fun setLength(n:Int) { size.setText(n.toString()); resize() }
    fun focusSize() { size.requestFocus() }
    private fun restore(from:MutableList<List<LetterRule>>, to:MutableList<List<LetterRule>>) {
        if(from.isEmpty()) return
        to.add(snapshot())
        rules.clear()
        rules.addAll(from.removeAt(from.lastIndex))
        commit(false)
    }
    fun matches(search:Search,counts:Array<out Map<Char,Int>>?) {
        if (search.text!=pattern() || !configured) return
        val best=counts?.indices?.filter { counts[it].size>1 }
            ?.minByOrNull { counts[it].values.sumOf { n-> n.toLong()*n } }
        help.text= if (best==null) "Tap a square to set a rule." else
            "Try square "+(best+1)+" to narrow results."
        rules.indices.forEach { i ->
            val button=grid.findViewWithTag<MaterialButton>("slot$i")
            button?.strokeWidth=context.dp(if(i==best) 3 else 1)
            button?.strokeColor=android.content.res.ColorStateList.valueOf(if (i==best) context.accent else context.getColor(R.color.line))
        }
    }
    private val grid = context.column()
    private val tiles = mutableListOf<MaterialButton>()
    private var lastWidth = -1

    private fun fit(width:Int) {
        if (tiles.isEmpty() || width<=0 || width==lastWidth) return
        lastWidth=width
        val columns=slotColumns(width, context.dp(54), tiles.size)
        val edge=minOf(context.dp(76),width/columns-context.dp(6)).coerceAtLeast(1)
        // Reuse the same buttons, rules and letter hints as the divider moves.
        var line:LinearLayout?=null
        val regroup=grid.childCount==0 || grid.getChildAt(0).let {
            (it as LinearLayout).childCount != minOf(columns,tiles.size)
        }
        if(regroup) {
            for(i in 0 until grid.childCount) (grid.getChildAt(i) as LinearLayout).removeAllViews()
            grid.removeAllViews()
        }
        tiles.forEachIndexed { i,tile ->
            val params = (tile.layoutParams as? LinearLayout.LayoutParams)
                ?: LinearLayout.LayoutParams(edge,edge).apply {
                    val gap=context.dp(3)
                    setMargins(gap,gap,gap,gap)
                }
            params.width=edge
            params.height=edge
            if (regroup) {
                if(i%columns==0) line=grid.row()
                line!!.addView(tile,params)
            } else tile.layoutParams=params
        }
    }
    private var updating = false
    val hasSize get() = size.text.toString().isNotBlank()
    val configured get() = rules.isNotEmpty()
    val valid get() = configured && size.text.toString().toIntOrNull() == rules.size

    init {
        for (n in 4..8) suggestions.action(n.toString()) {
            size.setText(n.toString())
            resize()
        }
        size.imeOptions = EditorInfo.IME_ACTION_DONE
        size.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) { resize(); true } else false
        }
        size.doAfterTextChanged { if (!updating) create.isEnabled = !valid }
        parent.addView(grid)
        grid.addOnLayoutChangeListener { _,l,_,r,_,oldL,_,oldR,_ ->
            if(r-l!=oldR-oldL && r>l) grid.postOnAnimation { fit(grid.width) }
        }
        render()
    }

    fun replacePositions(next:List<LetterRule>) {
        rules.clear()
        rules.addAll(next)
        commit()
    }

    fun snapshot() = rules.toList()
    fun pattern() = rules.joinToString("") { it.token() }

    fun resize(): Boolean {
        val n = size.text.toString().trim().toIntOrNull()
        if (n == null || n !in 1..MAX_LETTERS) {
            size.error = "Choose 1 to $MAX_LETTERS letters."
            size.requestFocus()
            return false
        }
        size.error = null
        while (rules.size < n) rules.add(LetterRule())
        while (rules.size > n) rules.removeAt(rules.lastIndex)
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(size.windowToken,0)
        size.clearFocus()
        commit()
        return true
    }

    private fun commit(record:Boolean=true) {
        if(record && previous!=rules) {
            if(undo.size==50) undo.removeAt(0)
            undo.add(previous)
            redo.clear()
        }
        previous=snapshot()
        if (preview==null && context.motion) parent.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        parent.flowChange()
        updating = true
        size.setText(if (configured) rules.size.toString() else "")
        updating = false
        render()
        changed(configured)
    }

    private fun render() {
        suggestions.isVisible = !configured
        show(shown)
        help.text="Tap a square to set a rule."
        back.isEnabled=undo.isNotEmpty()
        forward.isEnabled=redo.isNotEmpty()
        create.isEnabled = !valid
        grid.removeAllViews()
        tiles.clear()
        lastWidth=-1
        if (!configured) return
        rules.forEachIndexed { index,rule ->
            val tile = MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle)
            val hint = when {
                rule.include.isNotEmpty() && rule.exclude.isNotEmpty() -> "+${rule.include.length} -${rule.exclude.length}"
                rule.include == "-" -> "“‑”"
                rule.exclude == "-" -> "≠ “‑”"
                rule.include.isNotEmpty() -> "+" + rule.include.replace(' ','␣').uppercase().take(3)
                rule.exclude.isNotEmpty() -> "-" + rule.exclude.replace(' ','␣').uppercase().take(3)
                else -> ""
            }
            tile.text = (index+1).toString() + if (hint.isEmpty()) "" else "\n$hint"
            tile.textSize = if (hint.isEmpty()) 18f else 13f
            if (parent.isLaidOut && preview == null && index < 12) tile.arrive(index * 40L)
            tile.tag = "slot$index"
            tile.letterFont(true)
            tile.setTextColor(context.accent)
            tile.gravity = Gravity.CENTER
            tile.maxLines = 2
            tile.insetTop = 0
            tile.insetBottom = 0
            tile.setPadding(0,0,0,0)
            tile.cornerRadius = context.dp(12)
            tile.setBackgroundColor(context.getColor(if (hint.isBlank()) R.color.surface else R.color.soft))
            fun spoken(value: String) = when (value) {
                "-" -> "hyphen"
                "'" -> "apostrophe"
                " " -> "space"
                "," -> "comma"
                else -> value
            }
            tile.contentDescription = "Position " + (index+1) + if (hint.isEmpty()) ", any letter"
                else ", include " + spoken(rule.include) + ", exclude " + spoken(rule.exclude)
            tile.setOnClickListener { edit(index) }
            tiles.add(tile)
        }
        val available=if(parent.width>0) parent.width-parent.paddingLeft-parent.paddingRight
            else context.dp(context.resources.configuration.screenWidthDp-36)
        fit(available)
    }

    private fun edit(index: Int) {
        val rule = rules[index]
        val fields = context.column(16)
        fields.label("One character per square. Separate choices with commas, like a,é,-. Type space for a gap or comma for a comma. Leave empty for any character.",14,R.color.muted)
        val yes = fields.field("Include letters", rule.include.toList().joinToString(",") { it.positionName() })
        val no = fields.field("Exclude letters", rule.exclude.toList().joinToString(",") { it.positionName() })
        fun addSymbol(value: String) {
            val input = if (no.hasFocus()) no else yes
            val current = input.text.toString().trim().trimEnd(',')
            input.setText(if (current.isEmpty()) value else "$current,$value")
            input.setSelection(input.text?.length ?: 0)
        }
        val symbols = fields.row()
        for ((name,token) in listOf("Hyphen" to "-", "Apostrophe" to "'", "Space" to "space")) {
            symbols.action(name) { addSymbol(token) }.apply {
                textSize = 12f
                setPadding(context.dp(2),0,context.dp(2),0)
            }
        }
        val types=fields.row()
        for ((label,letters) in listOf("Vowels" to "aeiou","Consonants" to "bcdfghjklmnpqrstvwxyz","Digits" to "0123456789")) {
            types.action(label) { addSymbol(letters.toList().joinToString(",")) }.apply {
                textSize = 11f
                setPadding(0,0,0,0)
            }
        }
        val error = fields.label("",14,R.color.accent).apply { visibility = View.GONE }
        val title = "Position " + (index+1)
        val dialog = if (preview != null) null else MaterialAlertDialogBuilder(context).setTitle(title)
            .setView(ScrollView(context).apply { addView(fields) })
            .setNegativeButton("Cancel", null).setPositiveButton("Apply",null).create()
        fun applyRule(insertAt: Int? = null) {
            val next = try {
                LetterRule.parse(yes.text.toString(),no.text.toString())
            } catch (e: IllegalArgumentException) {
                error.text = e.message
                error.isVisible = true
                return
            }
            rules[index] = next
            if (insertAt != null) rules.add(insertAt,LetterRule())
            commit()
            if (dialog != null) dialog.dismiss() else preview?.invoke(null)
        }
        val insert = fields.row()
        insert.action("Insert before") { applyRule(index) }.isEnabled = rules.size < MAX_LETTERS
        insert.action("Insert after") { applyRule(index+1) }.isEnabled = rules.size < MAX_LETTERS
        fields.action("Remove this position") {
            rules.removeAt(index)
            commit()
            if (dialog != null) dialog.dismiss() else preview?.invoke(null)
        }
        if (dialog == null) {
            fields.action("Apply",true) { applyRule() }
            val card = context.column()
            card.label(title,20,bold=true).setPadding(context.dp(16),context.dp(12),context.dp(16),0)
            card.addView(fields)
            preview?.invoke(card)
        } else {
            val picker=fields.action("Show possible letters") {}
            val host=context as? Letterly
            var job:kotlinx.coroutines.Job?=null
            picker.setOnClickListener {
                val current=query?.invoke() ?: return@setOnClickListener
                if(host==null) return@setOnClickListener
                val mask=snapshot().toMutableList().apply { set(index,LetterRule()) }
                val basic=current.copy(text=mask.joinToString("") { it.token() },positions=mask,extended=current.usesExtra())
                picker.isEnabled=false
                picker.text="Counting matches…"
                job=host.lifecycleScope.launch {
                    try {
                        val counts=host.vm.words.distribution(basic)[index]
                        picker.text="Letter counts for square "+(index+1)
                        fields.label("Counts use all your other rules. Tap a letter to toggle it in the selected field.",14,R.color.muted)
                        var target:android.widget.EditText=yes
                        val modes=fields.row()
                        val include=modes.action("Include") { target=yes }
                        val exclude=modes.action("Exclude") { target=no }
                        fun select(input:android.widget.EditText) {
                            target=input
                            include.isEnabled=target!==yes
                            exclude.isEnabled=target!==no
                        }
                        include.setOnClickListener { select(yes) }
                        exclude.setOnClickListener { select(no) }
                        select(yes)
                        val group=com.google.android.material.chip.ChipGroup(context)
                        fields.addView(group)
                        val options = (('a'..'z').toSet() + counts.keys).filter { it.allowedSymbol() || it in "?*" }
                        for (symbol in options.sortedByDescending { counts[it] ?: 0 }) {
                            val letter = symbol.positionName()
                            val total = counts[symbol] ?: 0
                            group.addView(com.google.android.material.chip.Chip(context).apply {
                                text=letter.uppercase()+" · "+total
                                isEnabled=total>0
                                setOnClickListener {
                                    fun read(input:android.widget.EditText) = input.text.toString().lowercase()
                                        .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
                                    val set=read(target)
                                    if (!set.remove(letter)) set.add(letter)
                                    val other=if(target===yes) no else yes
                                    other.setText((read(other)-letter).joinToString(","))
                                    target.setText(set.joinToString(","))
                                }
                            })
                        }
                        picker.post { (fields.parent as? ScrollView)?.smoothScrollTo(0,picker.top) }
                    } catch (e:kotlinx.coroutines.CancellationException) { throw e }
                    catch (e:Exception) { picker.text="Check filters and try again"; picker.isEnabled=true }
                }
            }
            dialog.setOnDismissListener { job?.cancel() }
            dialog.show()
            dialog.getButton(-1).setOnClickListener { applyRule() }
        }
    }
}
