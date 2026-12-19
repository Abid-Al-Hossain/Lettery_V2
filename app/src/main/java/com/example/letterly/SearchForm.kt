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
                 private val previewRule: ((LinearLayout?) -> Unit)? = null,
                 private val dock: LinearLayout) {
    val mode = draft.mode
    var onTyping: ((String) -> Unit)? = null
    var dictionaryField: EditText? = null
        private set
    private var slots: SlotEditor? = null
    fun matches(query: Search, counts: Array<out Map<Char,Int>>?) { slots?.matches(query,counts) }
    private val context = box.context
    private var collect: () -> Search = { draft }
    fun value() = collect()

    init {
        dock.removeAllViews()
        dock.isVisible = true
        when (mode) {
            Mode.PATTERN, Mode.ANAGRAM -> filterForm(reset)
            else -> lookup(reset)
        }
    }

    private fun lookup(reset: () -> Unit) {
        val header = box.row()
        header.label(mode.title,22,bold=true).layoutParams = LinearLayout.LayoutParams(0,-2,1f)
        header.action("Clear", click=reset).layoutParams = LinearLayout.LayoutParams(-2,-2)
        box.label(mode.help.ifEmpty { "Enter a word, name or phrase. Tap a suggestion to look it up." },15,R.color.muted)
        val input = box.field("Word, e.g. bank",draft.text)
        if (mode == Mode.DICTIONARY) {
            dictionaryField = input
            input.doAfterTextChanged { onTyping?.invoke(input.value) }
        }
        input.textSize = 21f
        collect = { Search(mode,input.value) }
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) { submit(value()); true } else false
        }
        dock.action(if (mode.tool) "Find words" else "Look up",true) { submit(value()) }.id = R.id.submit
    }

    private fun filterForm(reset: () -> Unit) {
        val pattern = mode == Mode.PATTERN
        val toolbar = box.row()
        val advanced = context.column()
        val toggle = toolbar.action("More filters") {}
        var tools = draft.filters
        val rules = if (pattern) toolbar.action("Clues") {} else null
        toolbar.action("Clear all",click=reset)
        val description = if (pattern) box.label(tools.summary(),14,R.color.accent).apply {
            isVisible = tools.active
        } else null
        box.addView(advanced)
        val grid = if (pattern) SlotEditor(box,draft,previewRule) { changed() } else null
        slots=grid
        grid?.query = { value() }
        if (!pattern) box.label("Make an anagram",22,bold=true)
        val rack = if (!pattern) {
            box.label("Use ? for a blank tile.",15,R.color.muted)
            box.field("Letters, e.g. listen",draft.text)
        } else null
        val subset = if (!pattern) box.check("Include shorter words",draft.subsets) else null
        val flexible = pattern && (draft.variable || '*' in draft.text.replace("[*]",""))
        fun find() {
            if (grid != null && (grid.configured || !tools.active || grid.hasSize) && !grid.valid && !value().variable && !grid.resize()) return
            submit(value())
        }
        rack?.imeOptions = EditorInfo.IME_ACTION_SEARCH
        rack?.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) { find(); true } else false
        }
        dock.action("Find words",true) { find() }.id = R.id.submit

        advanced.isVisible = flexible || draft.copy(filters=WordFilters(),text="",positions=emptyList(),subsets=false) != Search(mode)
        fun update() { toggle.text = if (advanced.isVisible) "Hide filters" else "More filters" }
        // Avoid inflating a dozen hidden Material text fields during a swipe.
        collect = { draft.copy(filters=tools,text = grid?.pattern() ?: rack?.value.orEmpty(),
            positions = grid?.snapshot().orEmpty(), subsets = subset?.isChecked ?: false) }
        fun inflateFilters() {
            if (advanced.childCount > 0) return
            val must = advanced.field("Must contain",draft.required)
            val banned = advanced.field("Exclude everywhere",draft.excluded)
            val starts = advanced.field("Starts with",draft.prefix)
            val ends = advanced.field("Ends with",draft.suffix)
            val inside = advanced.field("Contains sequence",draft.contains)
            val repeats = if (pattern) advanced.field("Same letter at positions, e.g. 2,4",draft.repeatAt) else null
            if (pattern) advanced.label("Use commas for equal positions. Separate groups with /, like 1,4/2,5.",14,R.color.muted)
            val count = advanced.field("Exact counts, e.g. e2,t1",draft.counts)
            val vowels = advanced.field("Vowel count (a e i o u)",draft.vowels,true)
            advanced.label("Enter a number from 0 to $MAX_LETTERS. For example, 2 matches crane (a and e). Leave blank for any count.",14,R.color.muted)
            val unique = advanced.check("No repeated letters",draft.unique)
            val expanded = if (pattern) advanced.check("Include names, spaces and punctuation",draft.extended) else null
            if (pattern) advanced.label("All vocabulary includes these spellings when enabled. A hyphen, apostrophe, space or accent in a square also includes them automatically.",14,R.color.muted)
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
            grid?.show(!flexible)
            gap?.setOnCheckedChangeListener { _, checked ->
                box.flowChange()
                lengthBox.isVisible = checked
                grid?.show(!checked)
                changed()
            }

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
                    part.selectedItemPosition,subset?.isChecked ?: false,slots,dynamic,repeats?.value.orEmpty(),
                    extended = expanded?.isChecked == true,filters=tools)
            }
            if (pattern && grid!=null) {
                val presets=advanced.row()
                presets.action("Crossword") {
                    gap?.isChecked=false
                    tier.setSelection(2)
                    advanced.isVisible=false
                    update()
                    grid.focusSize()
                }
                presets.action("5-letter puzzle") {
                    gap?.isChecked=false
                    expanded?.isChecked = false
                    tier.setSelection(0)
                    grid.setLength(5)
                    advanced.isVisible=false
                    update()
                }
                advanced.label("Crossword uses all words. 5-letter puzzle sets five squares and common vocabulary. Other filters stay active.",14,R.color.muted)
            }
            if (pattern) {
                listOfNotNull(must,banned,starts,ends,inside,count,repeats,vowels,variable,low,high).forEach {
                    it.doAfterTextChanged { changed() }
                }
                expanded?.setOnCheckedChangeListener { _, checked ->
                    if (checked) tier.setSelection(2)
                    changed()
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
        rules?.setOnClickListener {
            context.searchTools(tools,::value,previewRule) { options, positions ->
                tools=options
                if (options.wider || positions!=null) {
                    inflateFilters()
                    advanced.findViewWithTag<android.widget.Spinner>("vocabulary")?.setSelection(2)
                }
                if (positions!=null) {
                    advanced.findViewWithTag<android.widget.CheckBox>("Use a variable length instead of squares")?.isChecked=false
                    grid?.replacePositions(positions)
                }
                description?.text=tools.summary()
                description?.isVisible=tools.active
                changed()
            }
        }
        if (advanced.isVisible) inflateFilters()
        toggle.setOnClickListener {
            inflateFilters()
            box.flowChange()
            advanced.isVisible = !advanced.isVisible
            update()
            if (advanced.isVisible && context.motion) advanced.arrive(75)
            if (advanced.isVisible && previewRule == null) {
                advanced.post {
                    val area = box.parent as? android.widget.ScrollView ?: return@post
                    val y = 0
                    if (context.motion) area.smoothScrollTo(0,y) else area.scrollTo(0,y)
                }
            }
        }
        update()
    }
}
