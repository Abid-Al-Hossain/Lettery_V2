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
            view.background=when(view) {
                header -> palette.header(choice.skin)
                sections -> ColorDrawable(if(choice.skin.black) Color.BLACK else palette.getColor(R.color.canvas))
                else -> ColorDrawable(palette.barColor)
            }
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
                            val tint=view.backgroundTintList
                            val radius=view.cornerRadius
                            val stroke=view.strokeColor
                            val width=view.strokeWidth
                            val icon=view.iconTint
                            val ripple=view.rippleColor
                            undo += {
                                view.backgroundTintList=tint
                                view.cornerRadius=radius
                                view.strokeColor=stroke
                                view.strokeWidth=width
                                view.iconTint=icon
                                view.rippleColor=ripple
                            }
                            val primary=tint?.defaultColor==host.accent || (host.skin.custom && tint?.defaultColor==host.skin.fill)
                            if(choice.skin.custom) view.paintSkin(choice.skin,primary,palette)
                            else if (primary) {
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
    internal val pickerWindow get()=picker?.window

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        editing=savedInstanceState?.getBoolean("editing")==true
        draft = savedInstanceState?.getString("preview")?.let { decodeLook(it,true) } ?: host.currentLook()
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

    override fun onSaveInstanceState(outState:Bundle) {
        outState.putBoolean("editing",editing)
        outState.putString("preview",encodeLook(true))
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(host.panelWidth(460),-2)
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
        val footer = theme.column(6)
        val scroll = ScrollView(host)
        scroll.addView(body)
        scroll.background = theme.panel(if(draft.skin.black) Color.BLACK else theme.getColor(R.color.canvas),corner=24)
        scroll.clipToOutline = true
        val title = body.row()
        title.background = if(draft.skin.custom) theme.header() else theme.panel(theme.barColor)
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
            row.minimumHeight = host.dp(if(editing) 52 else 56)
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
            option("Pip reminders") {
                dismiss()
                RemindersDialog().show(host.supportFragmentManager,"reminders")
            }
            option("Search tips") { article("Search tips",listOf("Tips.txt")) }
            option("Dictionary sources and licenses") {
                article("Dictionary sources",listOf("Sources.txt","ESDB.txt","CMU.txt","WordNet.txt","Frequency.txt","MaterialSymbols.txt"))
            }
            option("Font licenses") { choose("Font licenses") }
            option("Backup and restore") { dismiss(); host.backups.choose() }
            option("Privacy") { article("Privacy",listOf("Privacy.txt")) }
            if (host.upgrade.enabled) option(if (host.upgrade.unlocked) "Lifetime upgrade active" else "Upgrade or restore") {
                dismiss(); host.upgrade.show()
            }
            body.action("Close") { dismiss() }
        } else {
            option("Color",if(draft.skin.custom) "Custom" else palettes.keys.elementAt(draft.palette)) { choose("Color") }
            option("Display",if(draft.skin.black) "AMOLED" else names[draft.night]) { choose("Display") }
            option("Typeface",face.name) { choose("Typeface") }
            body.row().apply {
                action("Custom theme") { customize() }
                action("My themes") { themes() }
            }
            option("Animation",draft.animation.title) { choose("Animation") }
            body.check("Reduce motion",draft.reduce).apply {
                typeface = face.type(host)
                setOnCheckedChangeListener { _,checked -> draft = draft.copy(reduce=checked) }
            }
            body.action("Reset preview") { change(Appearance(0,0,0,false)) }.typeface = face.type(host,true)
            val actions = footer.row()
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
        if (editing) {
            val panel=theme.column()
            panel.background=scroll.background
            panel.clipToOutline=true
            scroll.background=null
            panel.addView(scroll,LinearLayout.LayoutParams(-1,-2,1f))
            panel.addView(footer,LinearLayout.LayoutParams(-1,-2))
            frame.addView(panel,FrameLayout.LayoutParams(-1,-2))
        } else frame.addView(scroll,FrameLayout.LayoutParams(-1,-2))
        if (animate && !draft.reduce) scroll.arrive(style=draft.animation)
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
        popup.window?.setLayout(host.panelWidth(440),height)
        picker = popup
        if (!draft.reduce) content.arrive(style=draft.animation)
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
        openPanel(column,host.panelHeight(.74f))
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
            "Animation" -> MotionStyle.entries.map { it.title }
            else -> fonts.map { it.name }
        }
        val options = if (fontMode) labels.indices.filter { !licenses || fonts[it].bundled }
            .sortedBy { labels[it].lowercase() } else labels.indices.toList()
        val selected = when (kind) {
            "Color" -> draft.palette
            "Display" -> draft.night
            "Animation" -> draft.animation.ordinal
            else -> draft.font
        }
        val body = theme.column(14)
        body.background = theme.panel(theme.getColor(R.color.canvas),corner=24)
        body.label(if (fontMode) "$kind  ·  " + options.size else kind,20,R.color.accent,true)
        if (kind=="Color") body.label("Header   ·   Light   ·   Dark",14,R.color.muted)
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
                    val look=draft.copy(palette=i,skin=Skin())
                    val light=look.copy(night=1).themed(host)
                    val dark=look.copy(night=2).themed(host)
                    sample.text = android.text.SpannableString("●  ●  ●").apply {
                        listOf(light.barColor,light.accent,dark.accent).forEachIndexed { at,colour ->
                            setSpan(android.text.style.ForegroundColorSpan(colour),3*at,3*at+1,33)
                        }
                    }
                    sample.contentDescription="Header, light accent and dark accent"
                    sample.textSize=21f
                } else if(kind=="Animation") {
                    sample.text=if(chosen) "Selected" else "Preview"
                    sample.textSize=13f
                    sample.setTextColor(theme.accent)
                } else sample.isVisible = false
                return row
            }
        }
        list.adapter = rows
        list.setOnItemClickListener { _,_,position,_ ->
            val i = rows.getItem(position)
            picker?.dismiss()
            when (kind) {
                "Color" -> change(draft.copy(palette=i,skin=draft.skin.copy(hue=-1,photo="",gradient=false)))
                "Display" -> change(draft.copy(night=i,skin=draft.skin.copy(black=false)))
                "Animation" -> change(draft.copy(animation=MotionStyle.entries[i]))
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
        val available = host.panelHeight(.73f)
        openPanel(body,if (kind == "Display") minOf(available,host.dp(350)) else available)
    }

    private val themeFiles get()=host.getSharedPreferences("themes",0)
    private fun encodeLook(local:Boolean):String {
        val style=if(local) draft.skin else draft.skin.copy(photo="")
        return org.json.JSONArray(listOf("Letterly-v2",draft.palette,draft.night,draft.font,draft.reduce,style.code(),draft.animation.name)).toString()
    }
    private fun decodeLook(raw:String,local:Boolean):Appearance {
        val a=org.json.JSONArray(raw)
        val animation=when (a.getString(0)) {
            "Letterly-v1" -> { require(a.length()==6); MotionStyle.RISE }
            "Letterly-v2" -> { require(a.length()==7); MotionStyle.valueOf(a.getString(6)) }
            else -> error("Unknown theme version")
        }
        val style=Skin.parse(a.getString(5))
        return Appearance(a.getInt(1),a.getInt(2),a.getInt(3),a.getBoolean(4),
            if(local) style else style.copy(photo=""),animation).apply {
            require(palette in palettes.values.indices && night in 0..2 && font in host.faces().indices)
        }
    }

    private fun notice(msg:String)=Toast.makeText(host,msg,Toast.LENGTH_LONG).show()
    private val saveTheme=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) lifecycleScope.launch {
            val resolver=host.contentResolver
            val content=encodeLook(false)
            try {
                withContext(Dispatchers.IO) { checkNotNull(resolver.openOutputStream(uri,"wt")).use { it.write(content.toByteArray()) } }
                notice("Theme exported without private photos")
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { notice("Could not export theme") }
        }
    }
    private val readTheme=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) lifecycleScope.launch {
            val resolver=host.contentResolver
            try {
                val raw=withContext(Dispatchers.IO) {
                    checkNotNull(resolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val data=StringBuilder()
                        while(true) {
                            val n=reader.read()
                            if(n<0) break
                            require(data.length<2048)
                            data.append(n.toChar())
                        }
                        data.toString()
                    }
                }
                change(decodeLook(raw,false))
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { notice("Choose a Letterly theme file") }
        }
    }
    private val choosePhoto=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null) lifecycleScope.launch {
            val owner=host
            try {
                val id=withContext(Dispatchers.IO) {
                    val options=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
                    fun read()=owner.contentResolver.openInputStream(uri).use { android.graphics.BitmapFactory.decodeStream(it,null,options) }
                    read()
                    require(options.outWidth>0 && options.outHeight>0)
                    while(maxOf(options.outWidth,options.outHeight)/options.inSampleSize.coerceAtLeast(1)>1200)
                        options.inSampleSize=options.inSampleSize.coerceAtLeast(1)*2
                    options.inJustDecodeBounds=false
                    val input=checkNotNull(read())
                    val w=minOf(input.width,input.height*6)
                    val h=minOf(input.height,(input.width/6).coerceAtLeast(1))
                    val crop=android.graphics.Bitmap.createBitmap(input,(input.width-w)/2,(input.height-h)/2,w,h)
                    val name=java.util.UUID.randomUUID().toString()
                    owner.photoFile(name).outputStream().use { check(crop.compress(android.graphics.Bitmap.CompressFormat.JPEG,86,it)) }
                    name
                }
                change(draft.copy(skin=draft.skin.copy(photo=id)))
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { notice("Could not open this image") }
        }
    }

    private fun themes() {
        val panel=host.column(16)
        panel.background=host.panel(host.getColor(R.color.canvas))
        panel.label("My themes",21,bold=true)
        val name=panel.field("Name this preview","")
        panel.action("Save current preview",true) {
            val key=name.text.toString().trim()
            if(key.length !in 1..48 || themeFiles.contains(key)) name.error="Choose a new name of 1–48 characters"
            else { themeFiles.edit().putString(key,encodeLook(true)).apply(); themes() }
        }
        panel.label("Import and export keep colours, fonts and shapes. Private photos stay on this phone.",14,R.color.muted)
        panel.row().apply {
            action("Import") { picker?.dismiss();readTheme.launch(arrayOf("*/*")) }
            action("Export") { picker?.dismiss();saveTheme.launch("Letterly-theme.json") }
        }
        themeFiles.all.keys.sortedBy { it.lowercase() }.forEach { key ->
            panel.row().apply {
                action(key) {
                    picker?.dismiss()
                    runCatching { decodeLook(themeFiles.getString(key,"").orEmpty(),true) }.onSuccess { change(it) }
                        .onFailure { notice("This theme is incompatible.") }
                }
                action("Remove") {
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(host).setTitle("Remove $key?")
                        .setNegativeButton("Cancel",null).setPositiveButton("Remove") { _,_ ->
                            themeFiles.edit().remove(key).apply()
                            themes()
                        }.show()
                }
            }
        }
        panel.action("Close") { picker?.dismiss() }
        openPanel(ScrollView(host).apply { addView(panel) },host.panelHeight(.72f))
    }

    private fun customize() {
        val panel=host.column(14)
        panel.background=host.panel(host.getColor(R.color.canvas))
        val sample=panel.label("",16,bold=true).apply {
            gravity=Gravity.CENTER
            minHeight=host.dp(60)
        }
        var value=draft.skin.run { if(custom) this else copy(hue=255) }
        lateinit var hue:SeekBar
        lateinit var chroma:SeekBar
        lateinit var wheel:HueWheel
        fun refresh() {
            wheel.hue=value.hue
            wheel.chroma=value.chroma
            wheel.invalidate()
            val fg=Tone.on(value.fill)
            sample.setTextColor(fg)
            sample.background=host.panel(value.fill,corner=value.radius)
            sample.text="Letterly   #%06X   %.2f:1".format(value.fill and 0xffffff,Tone.contrast(fg,value.fill))
            val next=draft.copy(skin=value)
            preview.show(next,next.themed(host))
        }
        wheel=HueWheel(host) { h,c ->
            hue.progress=h
            chroma.progress=c
        }
        panel.addView(wheel,LinearLayout.LayoutParams(host.dp(164),host.dp(164)).apply { gravity=Gravity.CENTER_HORIZONTAL })
        fun slider(name:String,limit:Int,start:Int,update:(Int)->Unit):SeekBar {
            val row=panel.row()
            val caption=row.label("$name $start",14)
            caption.layoutParams=LinearLayout.LayoutParams(host.dp(111),-2)
            val bar=SeekBar(host)
            bar.contentDescription=name
            bar.max=limit
            bar.progress=start
            row.addView(bar,LinearLayout.LayoutParams(0,host.dp(48),1f))
            bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar:SeekBar) {}
                override fun onStopTrackingTouch(bar:SeekBar) {}
                override fun onProgressChanged(bar:SeekBar,n:Int,user:Boolean) {
                    caption.text="$name $n"
                    update(n)
                    refresh()
                }
            })
            return bar
        }
        hue=slider("Hue",359,value.hue) { value=value.copy(hue=it) }
        chroma=slider("Chroma",36,value.chroma) { value=value.copy(chroma=it) }
        slider("Lightness",100,value.light) { value=value.copy(light=it) }
        slider("Corners",28,value.radius) { value=value.copy(radius=it) }
        panel.check("Gradient header",value.gradient).setOnCheckedChangeListener { _,on ->
            value=value.copy(gradient=on,photo="");refresh()
        }
        panel.check("AMOLED black",value.black).setOnCheckedChangeListener { _,on ->
            value=value.copy(black=on);refresh()
        }
        val pick=panel.action("Choose header photo") {}
        if(value.photo.isNotEmpty()) {
            slider("Photo",100,value.opacity) { value=value.copy(opacity=it) }
            panel.action("Remove photo") { value=value.copy(photo="");refresh() }
        }
        panel.label("The header and button colours adjust for readability. Tap Preview, then Apply to keep your changes.",14,R.color.muted)
        val bottom=panel.row()
        var keep=false
        bottom.action("Cancel") { picker?.dismiss() }
        bottom.action("Preview",true) {
            keep=true
            picker?.dismiss()
            change(draft.copy(skin=value))
        }
        pick.setOnClickListener {
            keep=true
            picker?.dismiss()
            change(draft.copy(skin=value))
            choosePhoto.launch(androidx.activity.result.PickVisualMediaRequest(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        openPanel(ScrollView(host).apply { addView(panel) },host.panelHeight(.84f))
        picker?.setOnDismissListener { if(!keep && isAdded && dialog?.isShowing==true) preview.show(draft,draft.themed(host)) }
        refresh()
    }
}
