package com.example.letterly

import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged

private val EditText.value get() = text.toString().trim()

class SearchForm(private val box: LinearLayout, private val draft: Search,
                 private val submit: (Search) -> Unit, private val changed: () -> Unit,
                 reset: () -> Unit,
                 private val previewRule: ((LinearLayout?) -> Unit)? = null) {
    val mode = draft.mode
    private val context = box.context
    private var collect: () -> Search = { draft }
    fun value() = collect()

    init {
        when (mode) {
            Mode.PATTERN, Mode.ANAGRAM -> filterForm(reset)
            else -> lookup(reset)
        }
    }

    private fun lookup(reset: () -> Unit) {
        box.label(mode.title,24,bold=true)
        box.label(mode.help.ifEmpty { "Enter an exact word. Tap a result for meanings and examples." },15,R.color.muted)
        val input = box.field("Word, e.g. bank",draft.text)
        input.textSize = 21f
        collect = { Search(mode,input.value) }
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) { submit(value()); true } else false
        }
        box.action(if (mode.tool) "Find words" else "Look up",true) { submit(value()) }.id = R.id.submit
        box.action("Clear",click=reset)
    }

    private fun filterForm(reset: () -> Unit) {
        val pattern = mode == Mode.PATTERN
        box.label(if (pattern) "How many letters?" else "Make an anagram",22,bold=true)
        val filters = context.column()
        val grid = if (pattern) SlotEditor(box,draft,previewRule) { configured ->
            filters.isVisible = configured
            changed()
        } else null
        val rack = if (!pattern) {
            box.label("Use ? for a blank tile.",15,R.color.muted)
            box.field("Letters, e.g. listen",draft.text)
        } else null
        val subset = if (!pattern) box.check("Include shorter words",draft.subsets) else null
        val flexible = pattern && (draft.variable || '*' in draft.text)
        filters.isVisible = !pattern || grid?.configured == true || flexible
        box.addView(filters)
        fun find() {
            if (grid != null && !grid.valid && !value().variable && !grid.resize()) return
            submit(value())
        }
        rack?.imeOptions = EditorInfo.IME_ACTION_SEARCH
        rack?.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) { find(); true } else false
        }
        filters.action("Find words",true) { find() }.id = R.id.submit
        val advanced = context.column()
        val toggle = filters.action("More filters") {}
        advanced.isVisible = flexible || draft.copy(text="",positions=emptyList(),subsets=false) != Search(mode)
        fun update() { toggle.text = if (advanced.isVisible) "Hide filters" else "More filters" }
        toggle.setOnClickListener {
            box.flowChange()
            advanced.isVisible = !advanced.isVisible
            update()
            if (advanced.isVisible && context.motion) advanced.arrive(75)
            if (advanced.isVisible && previewRule == null) {
                advanced.post {
                    val area = box.parent as? android.widget.ScrollView ?: return@post
                    val y = filters.top + toggle.top - box.paddingTop
                    if (context.motion) area.smoothScrollTo(0,y) else area.scrollTo(0,y)
                }
            }
        }
        update()
        filters.addView(advanced)
        val must = advanced.field("Must contain",draft.required)
        val banned = advanced.field("Exclude everywhere",draft.excluded)
        val starts = advanced.field("Starts with",draft.prefix)
        val ends = advanced.field("Ends with",draft.suffix)
        val inside = advanced.field("Contains sequence",draft.contains)
        val count = advanced.field("Exact counts, e.g. e2,t1",draft.counts)
        val vowels = advanced.field("Vowel count (a e i o u)",draft.vowels,true)
        advanced.label("Enter a number from 0 to 32. For example, 2 matches crane (a and e). Leave blank for any count.",14,R.color.muted)
        val unique = advanced.check("No repeated letters",draft.unique)
        val tier = advanced.choice(listOf("Common vocabulary","Extended vocabulary","All vocabulary"),draft.tier).apply { tag = "vocabulary" }
        val part = advanced.choice(parts,draft.part).apply { tag = "grammar" }
        val alpha = advanced.check("Sort A to Z instead of common first",draft.alphabetical)
        val gap = if (pattern) advanced.check("Use a variable length instead of squares",flexible) else null
        val lengthBox = context.column()
        advanced.addView(lengthBox)
        val variable = if (pattern) lengthBox.field("Flexible pattern, e.g. c*e",if (flexible) draft.text else "*") else null
        if (pattern) lengthBox.label("Use ? for one letter, * for any gap, [ae] for a or e and [^s] to exclude s.",14,R.color.muted)
        val length = lengthBox.row()
        val low = length.field("Min length",draft.minimum,true)
        val high = length.field("Max length",draft.maximum,true)
        lengthBox.isVisible = !pattern || flexible
        gap?.setOnCheckedChangeListener { _, checked ->
            box.flowChange()
            lengthBox.isVisible = checked
            changed()
        }
        advanced.action("Apply filters",true) { find() }
        filters.action("Clear all",click=reset)
        collect = {
            val dynamic = gap?.isChecked == true
            val slots = if (dynamic) emptyList() else grid?.snapshot().orEmpty()
            val text = when {
                dynamic -> variable?.value.orEmpty()
                grid != null -> grid.pattern()
                else -> rack?.value.orEmpty()
            }
            Search(mode,text,must.value,banned.value,starts.value,ends.value,inside.value,
                if (lengthBox.isVisible) low.value else "",if (lengthBox.isVisible) high.value else "",
                vowels.value,count.value,unique.isChecked,tier.selectedItemPosition,alpha.isChecked,
                part.selectedItemPosition,subset?.isChecked ?: false,slots,dynamic)
        }
        if (pattern) {
            listOfNotNull(must,banned,starts,ends,inside,count,vowels,variable,low,high).forEach {
                it.doAfterTextChanged { changed() }
            }
            listOf(unique,alpha).forEach { it.setOnCheckedChangeListener { _,_ -> changed() } }
            for (spinner in listOf(tier,part)) {
                var last = spinner.selectedItemPosition
                spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                    override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?,
                                                position: Int, id: Long) {
                        if (last != position) {
                            last = position
                            changed()
                        }
                    }
                }
            }
        }
    }
}
