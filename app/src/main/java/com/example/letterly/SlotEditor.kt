package com.example.letterly

import android.content.Context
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
        if (draft.variable || '*' in draft.text) emptyList() else
            runCatching { Matcher.slots(draft.text).map(LetterRule::fromToken) }.getOrDefault(emptyList())
    }.toMutableList()
    private val bar = parent.row()
    private val size = bar.field("Word size", rules.size.takeIf { it > 0 }?.toString().orEmpty(), true)
    private val create = bar.action("Set size", true) { resize() }
    private val suggestions = parent.row()
    private val help = parent.label("Tap a number to add rules, insert a position or remove it.",14,R.color.muted)
    private val grid = context.column()
    private var updating = false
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
        render()
    }

    fun snapshot() = rules.toList()
    fun pattern() = rules.joinToString("") { it.token() }

    fun resize(): Boolean {
        val n = size.text.toString().trim().toIntOrNull()
        if (n == null || n !in 1..32) {
            size.error = "Choose 1 to 32 letters."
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

    private fun commit() {
        parent.flowChange()
        updating = true
        size.setText(if (configured) rules.size.toString() else "")
        updating = false
        render()
        changed(configured)
    }

    private fun render() {
        suggestions.isVisible = !configured
        help.isVisible = configured
        create.isEnabled = !valid
        grid.removeAllViews()
        if (!configured) return
        val available = if (parent.width > 0) parent.width - parent.paddingLeft - parent.paddingRight
            else context.dp(context.resources.configuration.screenWidthDp - 36)
        val capacity = (available / context.dp(54)).coerceIn(1,9)
        val rows = (rules.size + capacity - 1) / capacity
        val columns = ((rules.size + rows - 1) / rows).coerceAtLeast(minOf(4,capacity))
        val edge = minOf(context.dp(76),available / columns - context.dp(6))
        var line = grid.row()
        rules.forEachIndexed { index, rule ->
            if (index > 0 && index % columns == 0) line = grid.row()
            val tile = MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle)
            val hint = when {
                rule.include.isNotEmpty() && rule.exclude.isNotEmpty() -> "+${rule.include.length} -${rule.exclude.length}"
                rule.include.isNotEmpty() -> "+" + rule.include.uppercase().take(3)
                rule.exclude.isNotEmpty() -> "-" + rule.exclude.uppercase().take(3)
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
            tile.contentDescription = "Position " + (index+1) + if (hint.isEmpty()) ", any letter"
                else ", include " + rule.include + ", exclude " + rule.exclude
            tile.setOnClickListener { edit(index) }
            line.addView(tile,LinearLayout.LayoutParams(edge,edge).apply {
                setMargins(context.dp(3),context.dp(3),context.dp(3),context.dp(3))
            })
        }
    }

    private fun edit(index: Int) {
        val rule = rules[index]
        val fields = context.column(16)
        fields.label("Separate letters with commas, like a,e,i. Leave both blank for any letter.",14,R.color.muted)
        val yes = fields.field("Include letters", rule.include.toList().joinToString(","))
        val no = fields.field("Exclude letters", rule.exclude.toList().joinToString(","))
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
        insert.action("Insert before") { applyRule(index) }.isEnabled = rules.size < 32
        insert.action("Insert after") { applyRule(index+1) }.isEnabled = rules.size < 32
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
            dialog.show()
            dialog.getButton(-1).setOnClickListener { applyRule() }
        }
    }
}
