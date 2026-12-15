package com.example.letterly

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.view.isVisible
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
            val current = Pane(host,mode,view)
            pane = current
            current.resume()
            host.vm.restore(mode)
            if (mode != Mode.SAVED) host.vm.states.getValue(mode).collect { current.render(it) }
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

private class Pane(val host: Letterly, val mode: Mode, val root: View) {
    private val vm = host.vm
    private val scroll = root.findViewById<ScrollView>(R.id.scroll)
    private val form = root.findViewById<LinearLayout>(R.id.form)
    private val grip = root.findViewById<View>(R.id.grip)
    private val results = root.findViewById<LinearLayout>(R.id.results)
    private val summary = root.findViewById<LinearLayout>(R.id.summary)
    private val list = root.findViewById<RecyclerView>(R.id.words)
    private var editor: SearchForm? = null
    private var revision = -1
    private var active: Search? = null

    init {
        grip.isVisible = mode != Mode.SAVED
        results.isVisible = mode != Mode.SAVED
        if (mode != Mode.SAVED) {
            divider()
            val config = host.resources.configuration
            val columns = (config.screenWidthDp / (165 * config.fontScale)).toInt().coerceIn(1,4)
            list.layoutManager = GridLayoutManager(host,columns)
            list.itemAnimator = null
        }
    }

    fun resume() {
        if (mode == Mode.SAVED) refreshSaved()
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
        })
    }

    fun remember() {
        if (revision == (vm.revision[mode] ?: 0)) editor?.let { vm.remember(it.value()) }
    }

    fun dispose() {
        remember()
        if (active != null) list.layoutManager?.onSaveInstanceState()?.let { vm.scrollStates[mode] = it }
        list.adapter = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun divider() {
        fun resize(ratio: Float) {
            val height = root.height - grip.height
            val minimum = if (height <= 0) 0.14f else
                (host.dp(78).toFloat() / height).coerceIn(0.10f,0.42f)
            val top = ratio.coerceIn(minimum,1f-minimum)
            vm.split(mode,top)
            (scroll.layoutParams as LinearLayout.LayoutParams).weight = top
            (results.layoutParams as LinearLayout.LayoutParams).weight = 1f-top
            root.requestLayout()
        }
        resize(vm.split(mode))
        grip.setOnClickListener {
            val previous = vm.split(mode)
            (root as android.view.ViewGroup).flowChange()
            resize(when {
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
                    start = scroll.height.toFloat()
                    moving = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = event.rawY - anchor
                    if (!moving && abs(delta) > slop && abs(delta) > abs(event.rawX-x)) {
                        moving = true
                        v.parent.requestDisallowInterceptTouchEvent(true)
                    }
                    val available = root.height - grip.height
                    if (moving && available > 0) resize((start+delta)/available)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent.requestDisallowInterceptTouchEvent(false)
                    if (!moving && abs(event.rawX-x) <= slop && event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                }
            }
            true
        }
    }

    fun render(screen: Screen) {
        summary.removeAllViews()
        summary.arrive()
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
                val total = screen.page.total
                if (total == 0) {
                    summary.label(if (mode.tool) "No matches in the offline data for this word."
                        else "No matches. Try another spelling or change the filters.",15,R.color.muted)
                    return
                }
                summary.label(if (total == 1) "1 word" else "%,d words".format(total),16,bold=true).apply {
                    layoutParams = LinearLayout.LayoutParams(0,-2,1.45f)
                }
                val key = screen.query.encode()
                var saved = key in vm.library.list("patterns")
                val save = summary.action(if (saved) "Unsave" else "Save") {}
                save.setOnClickListener {
                    if (!saved && !host.upgrade.unlocked && vm.library.list("patterns").size >= 3) {
                        host.upgrade.show()
                    } else {
                        vm.library.record("patterns",key,saved)
                        saved = !saved
                        save.text = if (saved) "Unsave" else "Save"
                    }
                }
                summary.action("Export") { host.export(screen.query) }
                list.adapter = WordAdapter(vm.words,screen,host::openWord)
                val state = vm.scrollStates.remove(mode)
                if (state != null) list.layoutManager?.onRestoreInstanceState(state)
                else list.scrollToPosition(0)
            }
        }
    }

    fun refreshSaved() {
        if (mode != Mode.SAVED) return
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
