package com.example.letterly

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.*

internal class ScreenPreview(private val host: Letterly) {
    private val original = host.currentLook()
    private val header = host.findViewById<View>(R.id.header)
    private val tabs = host.findViewById<TabLayout>(R.id.tabs)
    private val sections = host.findViewById<View>(R.id.sections)
    private val undo = mutableListOf<() -> Unit>()

    fun restore() {
        undo.asReversed().forEach { it() }
        undo.clear()
    }

    fun show(choice: Appearance, palette: Context) {
        restore()
        if (choice == original) return
        for (view in listOf(header,tabs,sections,host.findViewById<View>(R.id.statusInset))) {
            val old = view.background
            undo += { view.background = old }
            view.background = ColorDrawable(if (view === sections) palette.getColor(R.color.canvas) else palette.barColor)
        }
        val face = host.faces()[choice.font]
        fun tint(view: View, inHeader: Boolean) {
            if (view.visibility != View.VISIBLE) return
            if (view is TextView) {
                val old = view.typeface
                val colors = view.textColors
                undo += { view.typeface = old; view.setTextColor(colors) }
                view.typeface = face.type(host,old?.isBold == true)
                if (!inHeader) {
                    val current = view.currentTextColor
                    when {
                        view is MaterialButton -> {
                            val tint = view.backgroundTintList
                            undo += { view.backgroundTintList = tint }
                            if (tint?.defaultColor == host.accent) {
                                view.setBackgroundColor(palette.accent)
                                view.setTextColor(palette.getColor(R.color.on_accent))
                            } else view.setTextColor(palette.accent)
                        }
                        current == host.getColor(R.color.muted) -> view.setTextColor(palette.getColor(R.color.muted))
                        else -> view.setTextColor(palette.getColor(R.color.ink))
                    }
                }
            }
            if (view is ViewGroup && view !is androidx.recyclerview.widget.RecyclerView) {
                for (i in 0 until view.childCount) tint(view.getChildAt(i),inHeader)
            } else if (view is androidx.recyclerview.widget.RecyclerView && view.id != R.id.words) {
                for (i in 0 until view.childCount) tint(view.getChildAt(i),false)
            }
        }
        tint(header,true)
        tint(tabs,true)
        tint(sections,false)
    }
}

private fun Context.panel(fill: Int, border: Int? = null, corner: Int = 16) =
    GradientDrawable().apply {
        cornerRadius = dp(corner).toFloat()
        setColor(fill)
        if (border != null) setStroke(dp(1),border)
    }

class SettingsDialog : DialogFragment() {
    private val host get() = requireActivity() as Letterly
    private val names = listOf("Follow device","Light","Dark")
    private lateinit var preview: ScreenPreview
    private lateinit var draft: Appearance
    private lateinit var frame: FrameLayout
    private var reading: Job? = null
    private var editing = false
    private var picker: Dialog? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        draft = host.currentLook()
        preview = ScreenPreview(host)
        frame = FrameLayout(host)
        render(false)
        return Dialog(host).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(frame)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setDimAmount(0.28f)
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout((resources.displayMetrics.widthPixels-host.dp(32)).coerceAtMost(host.dp(460)),-2)
    }

    override fun onDismiss(dialog: DialogInterface) {
        if (::preview.isInitialized) preview.restore()
        super.onDismiss(dialog)
    }

    override fun onDestroyView() {
        reading?.cancel()
        picker?.dismiss()
        picker = null
        if (::preview.isInitialized) preview.restore()
        super.onDestroyView()
    }

    private fun render(animate: Boolean = true) {
        val theme = draft.themed(host)
        val face = host.faces()[draft.font]
        val body = theme.column(14)
        val scroll = ScrollView(host)
        scroll.addView(body)
        scroll.background = theme.panel(theme.getColor(R.color.canvas),corner=24)
        scroll.clipToOutline = true
        val title = body.row()
        title.background = theme.panel(theme.barColor)
        title.setPadding(host.dp(14),host.dp(8),host.dp(10),host.dp(8))
        title.label(if (editing) "Appearance" else "Settings",22,bold=true).apply {
            typeface = face.type(host,true)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0,-2,1f)
        }
        if (editing) {
            title.label("Aa",23).apply {
                setTextColor(Color.WHITE)
                typeface = face.type(host)
            }
        } else title.addView(ImageView(theme).apply {
            setImageResource(R.drawable.ic_options)
        })
        fun option(label: String, value: String? = null, click: () -> Unit) {
            val row = body.row()
            row.layoutParams = LinearLayout.LayoutParams(-1,-2).apply { topMargin = host.dp(9) }
            row.background = theme.panel(theme.getColor(R.color.surface),theme.getColor(R.color.line))
            row.minimumHeight = host.dp(58)
            row.setPadding(host.dp(14),host.dp(4),host.dp(14),host.dp(4))
            row.isFocusable = true
            row.tag = label
            row.setOnClickListener { click() }
            val text = theme.column()
            row.addView(text,LinearLayout.LayoutParams(0,-2,1f))
            text.label(label,if (value == null) 16 else 14,if (value == null) R.color.ink else R.color.muted,true)
                .typeface = face.type(host,true)
            if (value != null) text.label(value,17).typeface = face.type(host)
            if (label == "Color") row.addView(View(theme).apply {
                background = theme.panel(theme.barColor,corner=24)
            },LinearLayout.LayoutParams(host.dp(26),host.dp(26)))
            row.label("  ›",24,R.color.accent,true)
        }
        if (!editing) {
            option("Appearance") { editing = true; render() }
            option("Search tips") { article("Search tips",listOf("Tips.txt")) }
            option("Dictionary sources and licenses") {
                article("Dictionary sources",listOf("Sources.txt","ESDB.txt","CMU.txt","WordNet.txt","Frequency.txt","MaterialSymbols.txt"))
            }
            option("Font licenses") { choose("Font licenses") }
            option("Privacy") { article("Privacy",listOf("Privacy.txt")) }
            if (host.upgrade.enabled) option(if (host.upgrade.unlocked) "Lifetime upgrade active" else "Upgrade or restore") {
                dismiss(); host.upgrade.show()
            }
            body.action("Close") { dismiss() }
        } else {
            option("Color",palettes.keys.elementAt(draft.palette)) { choose("Color") }
            option("Display",names[draft.night]) { choose("Display") }
            option("Typeface",face.name) { choose("Typeface") }
            body.check("Reduce motion",draft.reduce).apply {
                typeface = face.type(host)
                setOnCheckedChangeListener { _,checked -> draft = draft.copy(reduce=checked) }
            }
            body.action("Reset preview") { change(Appearance(0,0,0,false)) }.typeface = face.type(host,true)
            val actions = body.row()
            actions.action("Cancel") { dismiss() }.typeface = face.type(host,true)
            actions.action("Apply",true) {
                val changed = host.currentLook() != draft
                draft.save(host)
                preview.restore()
                dismiss()
                if (changed) host.recreate()
            }.typeface = face.type(host,true)
        }
        frame.removeAllViews()
        frame.addView(scroll,FrameLayout.LayoutParams(-1,-2))
        if (animate && !draft.reduce) scroll.arrive()
    }

    private fun change(value: Appearance) {
        draft = value
        preview.show(value,value.themed(host))
        render()
    }

    private fun openPanel(content: View, height: Int) {
        picker?.dismiss()
        val popup = Dialog(host)
        popup.requestWindowFeature(Window.FEATURE_NO_TITLE)
        popup.setContentView(content)
        popup.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        popup.show()
        popup.window?.setLayout((resources.displayMetrics.widthPixels-host.dp(38)).coerceAtMost(host.dp(440)),height)
        picker = popup
        if (!draft.reduce) content.arrive()
    }

    private fun article(title: String, files: List<String>) {
        val owner = host
        val theme = draft.themed(owner)
        val column = theme.column(16)
        column.background = theme.panel(theme.getColor(R.color.surface),corner=22)
        column.label(title,20,R.color.accent,true)
        val scroll = ScrollView(owner)
        val text = theme.column()
        scroll.addView(text)
        column.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        text.loader(56)
        column.action("Close") { picker?.dismiss(); reading?.cancel() }
        openPanel(column,(resources.displayMetrics.heightPixels*0.74f).toInt())
        reading?.cancel()
        reading = lifecycleScope.launch {
            val contents = withContext(Dispatchers.IO) {
                files.joinToString("\n\n") { file -> owner.assets.open(file).bufferedReader().use { it.readText() } }
            }
            text.removeAllViews()
            text.label(contents,15).setTextIsSelectable(true)
            text.arrive()
        }
    }

    private fun choose(kind: String) {
        val theme = draft.themed(host)
        val fonts = host.faces()
        val licenses = kind == "Font licenses"
        val fontMode = licenses || kind == "Typeface"
        val labels = when (kind) {
            "Color" -> palettes.keys.toList()
            "Display" -> names
            else -> fonts.map { it.name }
        }
        val options = if (fontMode) labels.indices.filter { !licenses || fonts[it].bundled }
            .sortedBy { labels[it].lowercase() } else labels.indices.toList()
        val selected = when (kind) {
            "Color" -> draft.palette
            "Display" -> draft.night
            else -> draft.font
        }
        val body = theme.column(14)
        body.background = theme.panel(theme.getColor(R.color.canvas),corner=24)
        body.label(if (fontMode) "$kind  ·  " + options.size else kind,20,R.color.accent,true)
        // Use the activity for the keyboard token. Keep names readable even in a display font.
        val search = if (fontMode) EditText(host).apply {
            hint = "Search fonts"
            isSingleLine = true
            setTextColor(theme.getColor(R.color.ink))
            setHintTextColor(theme.getColor(R.color.muted))
            body.addView(this,LinearLayout.LayoutParams(-1,host.dp(54)))
        } else null
        val list = ListView(host).apply {
            divider = ColorDrawable(Color.TRANSPARENT)
            dividerHeight = host.dp(6)
            isVerticalScrollBarEnabled = true
        }
        var visible = options
        val rows = object : BaseAdapter() {
            override fun getCount() = visible.size
            override fun getItem(position: Int) = visible[position]
            override fun getItemId(position: Int) = getItem(position).toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val i = getItem(position)
                val row = convertView as? LinearLayout ?: LinearLayout(theme).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = host.dp(60)
                    setPadding(host.dp(12),host.dp(6),host.dp(12),host.dp(6))
                    label("",15).apply {
                        typeface = android.graphics.Typeface.DEFAULT
                        layoutParams = LinearLayout.LayoutParams(0,-2,1f)
                    }
                    label("",18).apply {
                        gravity = Gravity.END
                        layoutParams = LinearLayout.LayoutParams(0,-2,1f)
                    }
                }
                val chosen = i == selected && !licenses
                row.background = theme.panel(theme.getColor(R.color.surface),
                    if (chosen) theme.accent else theme.getColor(R.color.line))
                (row.getChildAt(0) as TextView).text = (if (chosen) "✓  " else "") + labels[i]
                val sample = row.getChildAt(1) as TextView
                if (fontMode) {
                    sample.typeface = fonts[i].type(host)
                    sample.text = "Letterly Ag"
                } else if (kind == "Color") {
                    sample.text = "●"
                    sample.setTextColor(draft.copy(palette=i).themed(host).barColor)
                } else sample.isVisible = false
                return row
            }
        }
        list.adapter = rows
        list.setOnItemClickListener { _,_,position,_ ->
            val i = rows.getItem(position)
            picker?.dismiss()
            when (kind) {
                "Color" -> change(draft.copy(palette=i))
                "Display" -> change(draft.copy(night=i))
                "Typeface" -> change(draft.copy(font=i))
                else -> article(labels[i],listOf("fonts/" + fonts[i].key + ".txt"))
            }
        }
        body.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        val empty = body.label("No matching fonts",16,R.color.muted)
        empty.isVisible = false
        search?.doAfterTextChanged { input ->
            visible = options.filter { labels[it].contains(input.toString().trim(),ignoreCase=true) }
            empty.isVisible = visible.isEmpty()
            rows.notifyDataSetChanged()
            list.setSelection(0)
        }
        body.action("Close") { picker?.dismiss() }
        val available = (resources.displayMetrics.heightPixels*0.73f).toInt()
        openPanel(body,if (kind == "Display") minOf(available,host.dp(350)) else available)
    }
}
