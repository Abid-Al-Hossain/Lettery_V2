package com.example.letterly

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class SectionFragment : Fragment(R.layout.section) {
    private var pane: Pane? = null

    override fun onViewCreated(view: View, state: Bundle?) {
        val host = requireActivity() as Letterly
        val mode = Mode.valueOf(requireArguments().getString("section")!!)
        view.tag = mode
        viewLifecycleOwner.lifecycleScope.launch {
            host.vm.installation.first { it == Screen.Form }
            // Build a newly prefetched form after the visible transition finishes.
            host.awaitPage(mode)
            val current = Pane(host,mode,view)
            pane = current
            current.resume()
            host.vm.restore(mode)
            if (mode != Mode.SAVED && mode != Mode.MINE) host.vm.states.getValue(mode).collect { current.render(it) }
        }
    }

    override fun onResume() { super.onResume(); pane?.resume() }
    override fun onPause() { pane?.remember(); super.onPause() }
    override fun onSaveInstanceState(state: Bundle) {
        pane?.remember()
        super.onSaveInstanceState(state)
    }
    override fun onDestroyView() {
        pane?.dispose()
        pane = null
        super.onDestroyView()
    }
    fun refreshSaved() { pane?.refreshSaved() }
}

/** Wide windows keep the search controls visible next to independently scrolling results. */
internal fun LinearLayout.arrangeSearch(widthDp:Int,heightDp:Int):View {
    val editor=findViewById<ScrollView>(R.id.scroll)
    if (!wideSearch(widthDp,heightDp)) return editor
    val dock=findViewById<LinearLayout>(R.id.searchDock)
    val grip=findViewById<android.widget.FrameLayout>(R.id.grip)
    val results=findViewById<LinearLayout>(R.id.results)
    orientation=LinearLayout.HORIZONTAL
    removeView(editor)
    removeView(dock)
    val left=context.column()
    left.addView(editor,LinearLayout.LayoutParams(-1,0,1f))
    left.addView(dock,LinearLayout.LayoutParams(-1,-2))
    addView(left,0,LinearLayout.LayoutParams(0,-1,.5f))
    grip.layoutParams=LinearLayout.LayoutParams(context.dp(32),-1)
    grip.setBackgroundColor(context.getColor(R.color.surface))
    grip.getChildAt(0).layoutParams=android.widget.FrameLayout.LayoutParams(
        context.dp(4),context.dp(36),android.view.Gravity.CENTER)
    results.layoutParams=LinearLayout.LayoutParams(0,-1,.5f)
    return left
}

private class Pane(val host: Letterly, val mode: Mode, val root: View) {
    private val vm = host.vm
    private val scroll = root.findViewById<ScrollView>(R.id.scroll)
    private val form = root.findViewById<LinearLayout>(R.id.form)
    private val dock = root.findViewById<LinearLayout>(R.id.searchDock)
    private val grip = root.findViewById<View>(R.id.grip)
    private val results = root.findViewById<LinearLayout>(R.id.results)
    private val summary = root.findViewById<LinearLayout>(R.id.summary)
    private val list = root.findViewById<RecyclerView>(R.id.words)
    private var editor: SearchForm? = null
    private var revision = -1
    private var active: Search? = null

    init {
        grip.isVisible = mode != Mode.SAVED && mode != Mode.MINE
        results.isVisible = mode != Mode.SAVED && mode != Mode.MINE
        if (mode != Mode.SAVED && mode != Mode.MINE) {
            divider()
            val config = host.resources.configuration
            fun columns(widthDp:Int)=(widthDp/(165*config.fontScale)).toInt().coerceIn(1,4)
            val grid=GridLayoutManager(host,columns(config.screenWidthDp))
            list.layoutManager=grid
            list.addOnLayoutChangeListener { _,l,_,r,_,oldL,_,oldR,_ ->
                if (r-l!=oldR-oldL && r>l) {
                    val count=columns(((r-l)/host.resources.displayMetrics.density).toInt())
                    if (grid.spanCount!=count) grid.spanCount=count
                }
            }
            list.itemAnimator = null
            root.findViewById<ResultRail>(R.id.resultRail).bind(root)
        }
    }

    fun resume() {
        if (mode == Mode.MINE) {
            if (personalAdapter == null) personal()
        } else if (mode == Mode.SAVED) {
            if (libraryRevision != vm.library.revision) refreshSaved()
        }
        else if (revision != (vm.revision[mode] ?: 0)) form()
    }

    private fun form() {
        revision = (vm.revision[mode] ?: 0)
        form.removeAllViews()
        scroll.scrollTo(0,0)
        editor = SearchForm(form, vm.draft(mode), { query ->
            host.hideKeyboard()
            vm.search(query)
        }, {
            editor?.value()?.let { query ->
                if (vm.states.getValue(mode).value == Screen.Form) vm.remember(query)
                else vm.search(query,remember=false,live=true)
            }
        }, {
            vm.reset(mode)
            form()
            form.arrive()
        }, dock = dock)
        if (mode == Mode.DICTIONARY) editor?.onTyping = { value ->
            vm.search(Search(mode,value), remember = false, live = true)
        }
    }

    fun remember() {
        if (revision == (vm.revision[mode] ?: 0)) editor?.let { vm.remember(it.value()) }
    }

    fun dispose() {
        hints?.cancel()
        personalTask?.cancel()
        remember()
        if (active != null) list.layoutManager?.onSaveInstanceState()?.let { vm.scrollStates[mode] = it }
        list.adapter = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun divider() {
        val config=host.resources.configuration
        val input=(root as LinearLayout).arrangeSearch(config.screenWidthDp,config.screenHeightDp)
        val wide=input!==scroll
        val rtl=wide && root.layoutDirection==View.LAYOUT_DIRECTION_RTL
        fun extent()=if(wide) root.width-grip.width else root.height-grip.height-dock.height
        fun resize(ratio: Float) {
            val available=extent().takeIf { it>0 } ?: host.dp(if(wide) minOf(config.screenWidthDp,960)-32 else config.screenHeightDp)
            val minimum=if(wide) (host.dp(300).toFloat()/available).coerceIn(.30f,.49f)
                else (host.dp(78).toFloat()/available).coerceIn(.10f,.42f)
            val top = ratio.coerceIn(minimum,1f-minimum)
            vm.split(mode,top)
            (input.layoutParams as LinearLayout.LayoutParams).weight = top
            (results.layoutParams as LinearLayout.LayoutParams).weight = 1f-top
            root.requestLayout()
        }
        resize(vm.split(mode))
        grip.setOnClickListener {
            val previous = vm.split(mode)
            (root as android.view.ViewGroup).flowChange()
            resize(when {
                wide && previous<.49f -> .62f
                wide && previous>.51f -> .5f
                wide -> .38f
                previous < 0.4f -> 0.72f
                previous > 0.6f -> 0.5f
                else -> 0.28f
            })
        }
        var x = 0f
        var anchor = 0f
        var start = 0f
        var moving = false
        val slop = ViewConfiguration.get(host).scaledTouchSlop
        grip.setOnTouchListener { v,event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x = event.rawX
                    anchor = event.rawY
                    start = (if(wide) input.width else scroll.height).toFloat()
                    if(wide) v.parent.requestDisallowInterceptTouchEvent(true)
                    moving = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = if(wide) (event.rawX-x)*(if(rtl) -1 else 1) else event.rawY-anchor
                    val other = if(wide) event.rawY-anchor else event.rawX-x
                    if (!moving && abs(delta) > slop && abs(delta) > abs(other)) {
                        moving = true
                        v.parent.requestDisallowInterceptTouchEvent(true)
                    }
                    val available = extent()
                    if (moving && available > 0) resize((start+delta)/available)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent.requestDisallowInterceptTouchEvent(false)
                    if (!moving && abs(event.rawX-x) <= slop && abs(event.rawY-anchor)<=slop && event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                }
            }
            true
        }
    }

    private fun updateHints(screen: Screen.Matches) {
        if (mode != Mode.PATTERN || screen.page.counting || screen.query.variable ||
            screen.query.text.isEmpty() || '*' in screen.query.text.replace("[*]","")) return
        hints = host.lifecycleScope.launch {
            // Let the first frame draw before starting the optional letter counts.
            kotlinx.coroutines.delay(100)
            val counts = if (screen.page.total > 0) vm.words.distribution(screen.query) else null
            editor?.matches(screen.query,counts)
        }
    }

    private fun resultLabel(count: String, query: Search): CharSequence {
        val filter = query.within.ifBlank { "Filter list" }
        return android.text.SpannableString("$count\n$filter").apply {
            val flags = android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            setSpan(android.text.style.ForegroundColorSpan(host.accent),count.length+1,length,flags)
            setSpan(android.text.style.RelativeSizeSpan(0.82f),count.length+1,length,flags)
        }
    }

    fun render(screen: Screen) {
        hints?.cancel()
        if (screen is Screen.Matches && active == screen.query &&
            (list.adapter as? WordAdapter)?.finishCount(screen.page) == true) {
            val count = summary.getChildAt(0) as android.widget.TextView
            count.text = resultLabel("%,d words".format(screen.page.total),screen.query)
            updateHints(screen)
            return
        }
        summary.removeAllViews()
        if (screen is Screen.Problem && mode == vm.mode) summary.arrive()
        active = null
        list.adapter = null
        when (screen) {
            Screen.Form -> {
                summary.label("Results",19,bold=true)
                summary.label("Drag the divider to resize",14,R.color.muted).apply {
                    gravity = android.view.Gravity.END
                    layoutParams = LinearLayout.LayoutParams(0,-2,1f)
                }
            }
            is Screen.Loading -> { summary.loader(44); summary.label(screen.message,16,R.color.muted) }
            is Screen.Problem -> summary.label(screen.message,15,R.color.muted)
            is Screen.Matches -> {
                active = screen.query
                if (mode == Mode.DICTIONARY) {
                    val wide = screen.page.total == 1 || screen.page.rows.any { it.length > 12 }
                    val config = host.resources.configuration
                    (list.layoutManager as GridLayoutManager).spanCount = if (wide) 1
                        else (config.screenWidthDp / (165 * config.fontScale)).toInt().coerceIn(1,4)
                }
                if (screen.hint != null) {
                    summary.label(screen.hint,16,R.color.accent,true).layoutParams = LinearLayout.LayoutParams(0,-2,2f)
                    if (screen.hint!="Suggestions") summary.action("Add word") { host.editWord(screen.query.text) }
                    list.adapter = WordAdapter(vm.words,screen) { word,_ ->
                        editor?.dictionaryField?.setText(word)
                        host.hideKeyboard()
                        vm.search(Search(Mode.DICTIONARY,word))
                    }
                    list.scrollToPosition(0)
                    return
                }
                val total = screen.page.total
                updateHints(screen)
                if (total == 0 && screen.query.within.isNotEmpty()) {
                    summary.action("No matches · Show all") { vm.search(screen.query.copy(within=""),false) }
                    return
                }
                if (total == 0 && mode==Mode.DICTIONARY) {
                    summary.label("No entry found").layoutParams=LinearLayout.LayoutParams(0,-2,1.5f)
                    summary.action("Add word",true) { host.editWord(screen.query.text) }
                    return
                }
                if (total == 0) {
                    summary.label(if (mode.tool) "No matches in the offline data for this word."
                        else "No matches. Try another spelling or change the filters.",15,R.color.muted)
                    return
                }
                summary.label(if (screen.page.counting) "Results" else if (total == 1) "1 word" else "%,d words".format(total),16,bold=true).apply {
                    layoutParams = LinearLayout.LayoutParams(0,-2,1.45f)
                    if (mode!=Mode.DICTIONARY) {
                        text = resultLabel(text.toString(),screen.query)
                        minHeight = host.dp(48)
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setOnClickListener { refine(screen.query) }
                    }
                }
                val key = screen.query.encode()
                var saved = key in vm.library.list("patterns")
                val save = summary.resultAction(if (saved) "Unsave" else "Save", R.drawable.ic_saved) {}
                save.setOnClickListener {
                    if (!saved && !host.upgrade.unlocked && vm.library.list("patterns").size >= 3) {
                        host.upgrade.show()
                    } else {
                        vm.library.record("patterns",key,saved)
                        saved = !saved
                        save.text = if (saved) "Unsave" else "Save"
                    }
                }
                summary.resultAction("Export", R.drawable.ic_export_list) { host.export(screen.query) }
                list.adapter = WordAdapter(vm.words,screen) { word,index -> host.openWord(word,screen.query,index) }
                val state = vm.scrollStates.remove(mode)
                if (state != null) list.layoutManager?.onRestoreInstanceState(state)
                else list.scrollToPosition(0)
            }
        }
    }

    private var hints: kotlinx.coroutines.Job? = null
    private fun refine(query:Search) {
        val area=host.column(16)
        val input=area.field("Contains letters",query.within)
        val dialog=MaterialAlertDialogBuilder(host).setTitle("Search these results").setView(area)
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Show all") { _,_ -> vm.search(query.copy(within=""),false) }
            .setPositiveButton("Filter",null).show()
        dialog.getButton(-1).setOnClickListener {
            val value=input.text.toString().trim().lowercase()
            if (patternKey(value).any { !it.allowedSymbol() }) input.error="Use letters, numbers or punctuation."
            else { dialog.dismiss(); vm.search(query.copy(within=value),false) }
        }
    }

    private var personalTask: kotlinx.coroutines.Job? = null

    private var personalAdapter: PersonalAdapter? = null
    private var libraryRevision = -1
    private var reloadWords: (() -> Unit)? = null

    private fun personal() {
        // Limit the header when the keyboard or a large font reduces usable height.
        results.isVisible = true
        summary.isVisible = false
        scroll.layoutParams = LinearLayout.LayoutParams(-1, -2)
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val height = minOf(form.measuredHeight, (root.height * 0.62f).toInt())
            if (height > 0 && scroll.layoutParams.height != height) {
                scroll.layoutParams = LinearLayout.LayoutParams(-1, height)
            }
        }
        val header = form.row()
        header.label("My words", 22, bold = true).layoutParams = LinearLayout.LayoutParams(0,-2,1f)
        header.action("Add word",true) { host.editWord() }.layoutParams = LinearLayout.LayoutParams(-2,-2)
        val filter = form.field("Search my words","")
        val empty = form.label("",15,R.color.muted).apply { isVisible = false }
        results.setBackgroundColor(host.getColor(R.color.canvas))
        list.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(host)
        val adapter = PersonalAdapter({ host.openWord(it) }, { host.editWord(it,true) }, ::confirmDelete)
        personalAdapter = adapter
        list.adapter = adapter
        var words = emptyList<Pair<String,String>>()
        fun draw() {
            val key = lookupKey(filter.text.toString())
            val matches = words.mapNotNull { (word, folded) -> word.takeIf { key in folded } }
            empty.isVisible = matches.isEmpty()
            empty.text = if (words.isEmpty()) "Add a word you couldn’t find in Dictionary." else "No matching words."
            adapter.submitList(matches)
        }
        filter.doAfterTextChanged { draw() }
        reloadWords = {
            personalTask?.cancel()
            personalTask = host.lifecycleScope.launch {
                words = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    vm.words.myWords().map { it to lookupKey(it) }
                }
                draw()
            }
        }
        reloadWords?.invoke()
    }

    private fun confirmDelete(word: String) {
        MaterialAlertDialogBuilder(host).setTitle("Delete $word?")
            .setMessage("This removes the word and its definitions from this device.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete") { _,_ ->
                host.lifecycleScope.launch {
                    vm.words.removeWord(word)
                    host.wordsChanged(word,null)
                }
            }.show()
    }

    fun refreshSaved() {
        if (mode == Mode.MINE) { reloadWords?.invoke(); return }
        if (mode != Mode.SAVED) return
        libraryRevision = vm.library.revision
        form.removeAllViews()
        form.arrive()
        val tabs = listOf("Words","Searches","History")
        val keys = listOf("favorites","patterns","history")
        val section = vm.savedSection
        form.label("Saved",24,bold=true)
        val row = form.row()
        tabs.forEachIndexed { i,title ->
            row.action(title,i == section) { vm.savedSection = i; refreshSaved() }
        }
        val items = vm.library.list(keys[section])
        if (section==0) {
            val today=dailyWord()
            form.action("Word of the day · $today",true) { host.openWord(today) }
            if (items.isNotEmpty()) form.action("Practice saved words") { host.practice(items) }
            val meanings=vm.library.list("meanings")
            if(meanings.isNotEmpty()) {
                val cards=meanings.map { org.json.JSONArray(it).run { StudyItem(getString(0),getString(1),optString(2)) } }
                form.action("Saved meanings · ${cards.size}") {
                    MaterialAlertDialogBuilder(host).setTitle("Saved meanings")
                        .setItems(cards.map { it.word+" — "+it.gloss }.toTypedArray()) { _,i ->
                            MaterialAlertDialogBuilder(host).setTitle(cards[i].word)
                                .setMessage(org.json.JSONArray(meanings[i]).run { (1 until length()).joinToString("\n\n") { getString(it) } })
                                .setPositiveButton("Open word") { _,_ -> host.openWord(cards[i].word) }
                                .setNeutralButton("Remove") { _,_ -> vm.library.record("meanings",meanings[i],true); refreshSaved() }.show()
                        }.setPositiveButton("Practice") { _,_ -> host.review(cards) }.show()
                }
            }
            for (name in vm.library.list("collections")) {
                val group=vm.library.list("group:$name")
                if (group.isEmpty()) continue
                form.action(name+" · "+group.size) {
                    MaterialAlertDialogBuilder(host).setTitle(name)
                        .setItems(group.toTypedArray()) { _,i -> host.openWord(group[i]) }
                        .setPositiveButton("Flashcards") { _,_ -> host.practice(group) }
                        .show()
                }
            }
        }
        if (items.isEmpty()) {
            form.label(listOf("Tap a word and choose Save word.","Save a search from its results.",
                "Your last 50 searches will appear here.")[section],16,R.color.muted)
            return
        }
        if (section == 2) form.action("Clear history") {
            MaterialAlertDialogBuilder(host).setTitle("Clear search history?")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear") { _,_ ->
                    vm.library.clearHistory()
                    refreshSaved()
                }.show()
        }
        items.forEach { item ->
            if (section == 0) form.action(item) { host.openWord(item) }
            else {
                val query = decode(item)
                form.action(query.mode.title + " · " + query.description()) { host.replay(query) }
            }
        }
    }
}
