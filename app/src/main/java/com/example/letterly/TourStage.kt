package com.example.letterly

import android.graphics.*
import android.view.View
import android.widget.*
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.delay
import com.google.android.material.textfield.TextInputLayout

/** A disposable instance of the production form. Never connected to user history or billing. */
internal class TourStage(private val host: Letterly, private val mode: Mode) : FrameLayout(host) {
    private val pane = host.layoutInflater.inflate(R.layout.section,this,false)
    private val scroll = pane.findViewById<ScrollView>(R.id.scroll)
    private val form = pane.findViewById<LinearLayout>(R.id.form)
    private val grip = pane.findViewById<View>(R.id.grip)
    private val results = pane.findViewById<LinearLayout>(R.id.results)
    private val summary = pane.findViewById<LinearLayout>(R.id.summary)
    private val list = pane.findViewById<RecyclerView>(R.id.words)
    private val popup = ScrollView(host)
    private val light = Spotlight(host)
    private var query: Search? = null
    private var first = "bank"
    private var animate = true

    init {
        setBackgroundResource(R.color.canvas)
        addView(pane)
        popup.setBackgroundResource(R.drawable.sheet)
        popup.elevation = host.dp(4).toFloat()
        val pad = host.dp(12)
        addView(popup,LayoutParams(-1,-1).apply { setMargins(pad,pad,pad,pad) })
        light.elevation = host.dp(6).toFloat()
        addView(light)
        list.layoutManager = GridLayoutManager(host,2)
        pane.findViewById<ResultRail>(R.id.resultRail).bind(pane)
        // Block editing and keyboard focus inside the demo. The controls below stay accessible.
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        reset()
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent) = true

    private fun showCard(view: View?) {
        light.target = null
        if (animate && popup.isVisible && view == null) flowChange()
        popup.removeAllViews()
        popup.isVisible = view != null
        if (view != null) {
            popup.addView(view)
            popup.scrollTo(0,0)
            if (animate) { popup.arrive(); light.target = popup }
        }
    }

    fun reset() {
        light.target = null
        showCard(null)
        first = "bank"
        list.adapter = null
        form.removeAllViews()
        summary.removeAllViews()
        scroll.scrollTo(0,0)
        grip.isVisible = mode != Mode.SAVED && mode != Mode.MINE
        results.isVisible = mode != Mode.SAVED && mode != Mode.MINE
        if (mode != Mode.SAVED && mode != Mode.MINE) {
            split(0.62f)
            summary.label("Results",18,bold=true)
            SearchForm(form,Search(mode),{ query = it },{},{ reset() },::showCard,pane.findViewById(R.id.searchDock))
        }
    }

    private fun split(top: Float) {
        (scroll.layoutParams as LinearLayout.LayoutParams).weight = top
        (results.layoutParams as LinearLayout.LayoutParams).weight = 1f-top
        pane.requestLayout()
    }

    private suspend fun focus(control: View) {
        if (!animate) return
        // Include the floating hint in the focus ring, even after text is entered.
        val view = if (control is EditText) generateSequence(control.parent) { it.parent }
            .filterIsInstance<TextInputLayout>().firstOrNull() ?: control else control
        delay(60)
        val area = if (popup.isVisible) popup else scroll
        val rect = Rect()
        view.getDrawingRect(rect)
        if (generateSequence(view.parent) { it.parent }.any { it === area }) {
            area.offsetDescendantRectToMyCoords(view,rect)
            val y = (rect.centerY() - area.height/2).coerceAtLeast(0)
            if (host.motion) area.smoothScrollTo(0,y) else area.scrollTo(0,y)
        }
        light.target = view
        delay(if (host.motion) 660 else 350)
    }

    private suspend fun search() {
        val input = requireNotNull(query)
        summary.removeAllViews()
        summary.loader(42)
        val page = host.vm.words.page(Matcher.compile(input),0,null)
        first = page.rows.firstOrNull() ?: "bank"
        summary.removeAllViews()
        summary.label(if (page.total == 1) "1 word" else "%,d words".format(page.total),16,bold=true).apply {
            layoutParams = LinearLayout.LayoutParams(0,-2,1.45f)
        }
        val save = summary.resultAction("Save", R.drawable.ic_saved) {}
        save.tag = "save"
        save.setOnClickListener { save.text = "Unsave" }
        summary.resultAction("Export", R.drawable.ic_export_list) {}.tag = "export"
        list.adapter = WordAdapter(host.vm.words,Screen.Matches(input,page)) { _,_ -> }
        if (animate) focus(results)
    }

    private suspend fun word(section: Int = 0, linked: Boolean = false, notebook: Boolean = false) {
        val content = host.column(10)
        val title = content.row().apply {
            setBackgroundColor(host.barColor)
            setPadding(host.dp(12),host.dp(8),host.dp(12),host.dp(8))
        }
        if (linked) title.action("Back") {}.setTextColor(Color.WHITE)
        val word = if (linked) "book" else first
        title.label(word,22,bold=true).apply {
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0,-2,1f)
        }
        val tabs = content.row()
        listOf("Meanings","Related").forEachIndexed { index, name ->
            tabs.action(name,index==section) {}.apply {
                textSize = 13f
                setPadding(host.dp(2),0,host.dp(2),0)
            }
        }
        val body = host.column(6)
        content.addView(body)
        val footer = content.row()
        footer.action("Save word",true) {}.apply {
            tag = "favorite"
            setOnClickListener { text = "Unsave" }
        }
        footer.action("Close") {}
        showCard(content)
        val entries = host.vm.words.details(word)
        // A short preview keeps the bookmark control reachable even for long entries.
        for (i in 0 until entries.length()) {
            renderEntry(body, entries.getJSONObject(i),section)
            if (body.childCount > 0) break
        }
        if (notebook) {
            val add = body.action("Add my example") {}
            focus(add)
            return
        }
        if (body.childCount == 0) body.label("No entry for this spelling in this section.")
        focus(if (linked) title else tabs.getChildAt(section))
    }

    private fun saved(key: String) {
        showCard(null)
        form.removeAllViews()
        form.label("Saved",24,bold=true)
        val buttons = form.row()
        listOf("Words","Searches","History").forEach { buttons.action(it,key == it) {} }
        if (key == "History") form.action("Clear history") {}
        form.action(if (key == "Words") "bank" else "Dictionary · bank") {}
    }

    suspend fun perform(step: Lesson, visible: Boolean) {
        animate = visible
        val key = step.target
        if (!visible) light.target = null
        when (key) {
            "myAdd","myForm","myEdit" -> {
                form.removeAllViews()
                form.label("My words",22,bold=true)
                val add=form.action("Add word",true) {}
                if (key=="myForm") {
                    val title=form.field("Word or phrase","")
                    focus(title)
                    for (c in "moonleaf") { title.append(c.toString()); if (visible && host.motion) delay(100) }
                    form.field("Definition","A leaf that opens under moonlight.")
                    focus(form.action("Save",true) {})
                } else if (key=="myEdit") {
                    val row = PersonalRow(host)
                    row.bind("moonleaf", {}, {}, {})
                    form.addView(row)
                    focus(row)
                } else focus(add)
                return
            }
            "Words","Searches","History" -> saved(key)
            "divider" -> {
                focus(grip)
                if (visible) (pane as LinearLayout).flowChange()
                split(0.32f)
                return
            }
            "results" -> {
                focus(list)
                if (visible && host.motion) list.smoothScrollBy(0,host.dp(88))
                return
            }
            "card" -> { word(); return }
            "demoNotebook" -> { word(notebook=true); return }
            "demoRelated" -> { word(1); return }
            "demoLink" -> {
                val views = ArrayList<View>()
                popup.findViewsWithText(views,"book",View.FIND_VIEWS_WITH_TEXT)
                val chip = views.first { it is com.google.android.material.chip.Chip && it.text.toString()=="book" }
                focus(chip)
                word(linked=true)
                return
            }
            "demoBack" -> {
                focus(popup.findViewWithTag<View>("Back"))
                word(1)
                return
            }
            "save" -> showCard(null)
            "More filters" -> split(0.72f)
            "navigation" -> {
                val contents = host.column(18)
                contents.label("Letterly",24,bold=true)
                contents.label("Tour   ·   Appearance   ·   Search tips",16,R.color.accent,true)
                val strip = HorizontalScrollView(host)
                val bar = LinearLayout(host)
                host.vm.sections.forEach { bar.action(it.title) {}.apply {
                    layoutParams = LinearLayout.LayoutParams(-2,-2)
                    setIconResource(it.icon)
                } }
                strip.addView(bar)
                contents.addView(strip)
                showCard(contents)
                focus(popup)
                if (visible && host.motion) strip.smoothScrollBy(host.dp(240),0)
                return
            }
        }
        val target = if (key == "submit") pane.findViewById<View>(R.id.submit)
            else (if (popup.isVisible) popup else pane).findViewWithTag<View>(key)
        checkNotNull(target) { "Missing guide control: $key" }
        focus(target)
        when (target) {
            is EditText -> {
                val value = requireNotNull(step.value)
                if (visible && host.motion) {
                    target.setText("")
                    for (letter in value) {
                        delay(220)
                        target.append(letter.toString())
                    }
                } else target.setText(value)
            }
            is Spinner -> target.setSelection(requireNotNull(step.value).toInt())
            else -> {
                if (visible && host.motion) {
                    target.isPressed = true
                    delay(380)
                    target.isPressed = false
                }
                target.performClick()
                if (animate && key in listOf("Apply","Insert before","Insert after","Remove this position","Set size")) {
                    val firstTile = pane.findViewWithTag<View>("slot0")
                    val grid = firstTile?.parent?.parent as? View
                    if (grid != null) focus(grid)
                }
                if (key == "submit" || key == "Apply filters") search()
            }
        }
    }

    fun release() {
        light.target = null
        list.adapter = null
    }
}
