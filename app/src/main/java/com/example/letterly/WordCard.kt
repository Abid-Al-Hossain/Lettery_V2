package com.example.letterly

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.doOnLayout
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class WordCard : DialogFragment() {
    private val vm get() = ViewModelProvider(requireActivity())[WordViewModel::class.java]
    private val trail = arrayListOf<String>()
    private val returnTabs = arrayListOf<Int>()
    private var tab = 0
    private var pending: Job? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val host = requireActivity() as Letterly
        host.speaker.prepare()
        val library = vm.library
        trail.clear()
        trail.addAll(savedInstanceState?.getStringArrayList("trail")
            ?: listOf(requireArguments().getString("word").orEmpty()))
        returnTabs.clear()
        savedInstanceState?.getIntegerArrayList("returnTabs")?.let { returnTabs.addAll(it) }
        tab = savedInstanceState?.getInt("section") ?: 0
        val frame = host.column().apply {
            background = rounded(host.getColor(R.color.canvas), host.dp(22))
            clipToOutline = true
        }
        val header = host.column(16).apply { setBackgroundColor(host.barColor) }
        frame.addView(header)
        val heading = header.row()
        val back = heading.action("Back") {}.apply {
            setTextColor(Color.WHITE)
            strokeColor = android.content.res.ColorStateList.valueOf(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(-2,-2).apply { marginEnd = host.dp(10) }
        }
        val title = heading.label("",26,bold=true).apply {
            setTextColor(Color.WHITE)
            setTextIsSelectable(true)
            layoutParams = LinearLayout.LayoutParams(0,-2,1f)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val description = header.label("",14).apply { setTextColor(Color.WHITE) }
        val tabs = frame.row().apply { setPadding(host.dp(8),host.dp(6),host.dp(8),0) }
        val body = host.column(12)
        val scroll = ScrollView(host).apply { addView(body) }
        frame.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val actions = frame.row().apply {
            setPadding(host.dp(10),host.dp(6),host.dp(10),host.dp(8))
            setBackgroundColor(host.getColor(R.color.surface))
        }
        val favorite = actions.action("Save word",true) {}
        actions.action("Tools") {
            val word=trail.last()
            host.wordActions(word) { host.speaker.speak(word) }
        }
        actions.action("Close") { dismiss() }
        val dialog = ComponentDialog(host).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(frame)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setDimAmount(0.38f)
        }

        fun bookmark() {
            favorite.text = if (trail.last() in library.list("favorites")) "Unsave" else "Save word"
        }
        favorite.setOnClickListener {
            val word = trail.last()
            library.record("favorites", word, word in library.list("favorites"))
            bookmark()
            host.refreshFavorites()
        }
        fun load() {
            pending?.cancel()
            host.speaker.stop()
            val word = trail.last()
            title.text = word
            title.textSize = if (word.length > 18) 19f else 26f
            description.text = "Opening entry…"
            back.isVisible = trail.size>1
            bookmark()
            body.removeAllViews()
            tabs.removeAllViews()
            body.loader(52)
            pending = lifecycleScope.launch {
                try {
                    if (!vm.ready) vm.installation.first { vm.ready || it is Screen.Problem }
                    check(vm.ready)
                    val data = vm.words.details(word)
                    val entries = List(data.length()) { data.getJSONObject(it) }
                    val count = entries.sumOf { it.getJSONArray("senses").length() }
                    val letters = word.count { it.isLetter() }
                    val personal=entries.any { it.optString("source")=="personal" }
                    val usage=if(personal) null else vm.words.usage(word)
                    val key = if (personal) entries.first().optString("title",word) else word
                    var myExample = vm.words.exampleNote(key)
                    val forms=entries.flatMap { it.values("forms") }.distinct()
                    val linked=entries.flatMap { block ->
                        val senses=block.getJSONArray("senses")
                        (0 until senses.length()).flatMap { senses.getJSONObject(it).values("form_of") }
                    }.toSet()
                    val bases=if(personal) emptyList() else vm.words.baseWords(word).filterNot { it in linked }
                    val band=if(personal) "My words" else vm.words.frequency(word)
                    description.text = listOf(band,
                        if (letters==1) "1 letter" else "$letters letters",
                        when (count) { 0 -> "Spelling only"; 1 -> "1 meaning"; else -> "$count meanings" }
                    ).filter { it.isNotBlank() }.joinToString("  ·  ")

                    fun navigate(target: String) {
                        if (target == word) return
                        if (trail.size>=30) {
                            trail.removeAt(1)
                            returnTabs.removeAt(1)
                        }
                        returnTabs.add(tab)
                        trail.add(target)
                        tab=0
                        load()
                    }
                    fun show(section: Int) {
                        tab = section
                        tabs.removeAllViews()
                        listOf("Meanings","Related").forEachIndexed { i,name ->
                            tabs.action(name,i==tab) { if (i!=tab) show(i) }.apply {
                                textSize=13f
                                cornerRadius=host.dp(12)
                                isSelected=i==tab
                                setPadding(host.dp(2),0,host.dp(2),0)
                            }
                        }
                        body.removeAllViews()
                        val fullTitle = body.label(word,19,bold=true).apply {
                            isVisible = false
                            setTextIsSelectable(true)
                        }
                        title.doOnLayout {
                            val layout = title.layout ?: return@doOnLayout
                            fullTitle.isVisible = (0 until layout.lineCount).any { layout.getEllipsisCount(it)>0 }
                        }
                        val seenExamples = mutableSetOf<String>()
                        val seenForms = mutableSetOf<String>()
                        var offset = 0
                        for (entry in entries) {
                            renderEntry(body,entry,tab,::navigate,offset,word,forms,seenExamples,seenForms)
                            offset += entry.getJSONArray("senses").length()
                        }
                        if (section==1) body.links("Possible base words",bases.filterNot { it in seenForms },::navigate)
                        if (body.childCount == 1) {
                            body.label(when(tab) {
                                1 -> "No word links are recorded for this spelling."
                                else -> "No definition is available for this spelling."
                            },16,R.color.muted)
                            val similar = body.action("Find similar spellings") {}
                            similar.setOnClickListener {
                                similar.isEnabled = false
                                similar.text = "Looking up spellings…"
                                pending = lifecycleScope.launch suggestions@{
                                    try {
                                        val names = vm.words.suggestions(word, correct = true)
                                        if (similar.parent !== body) return@suggestions
                                        if (names.isEmpty()) {
                                            similar.text = "No similar spellings found"
                                        } else {
                                            body.removeView(similar)
                                            body.links("Similar spellings",names,::navigate)
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        similar.isEnabled = true
                                        similar.text = "Retry"
                                    }
                                }
                            }
                        }
                        if (tab==0) {
                            if (usage != null && seenExamples.add(exampleKey(usage.text))) {
                                body.contextExample(key,usage)
                            }
                            body.exampleNotebook(key,myExample,vm.words,lifecycleScope,seenExamples) { myExample = it }
                            if(personal) {
                                body.action("Edit word") { dismiss(); host.editWord(entries.first().optString("title",word),true) }
                            } else if (count==0) {
                                body.action("Add to My words") { dismiss(); host.editWord(word) }
                            }
                            if (trail.size==1) requireArguments().getString("query")?.let { encoded ->
                                val search=decode(encoded)
                                if(search.mode==Mode.PATTERN || search.mode==Mode.ANAGRAM) {
                                    val toggle=body.action("Why this matches") {}
                                    val explanation=body.label(search.explain(word),15,R.color.muted)
                                    explanation.isVisible=false
                                    toggle.setOnClickListener {
                                        body.flowChange()
                                        explanation.isVisible=!explanation.isVisible
                                    }
                                }
                            }
                            // Identify the meanings to which each etymology belongs.
                            var first = 1
                            val origins = linkedMapOf<String,MutableList<String>>()
                            for (entry in entries) {
                                val last = first + entry.getJSONArray("senses").length() - 1
                                val origin = entry.optString("origin").trim()
                                if (origin.isNotEmpty()) {
                                    origins.getOrPut(origin) { mutableListOf() }
                                        .add(if (first == last) "$first" else "$first–$last")
                                }
                                first = last + 1
                            }
                            if (origins.isNotEmpty()) {
                                val panel = host.column(10)
                                val toggle = body.action("Word origin") {}
                                panel.isVisible=false
                                origins.forEach { (origin, numbers) ->
                                    val source = if (personal) "My words" else "English Wiktionary"
                                    panel.label("$source · " + numbers.joinToString(", "),14,R.color.accent,true)
                                    panel.label(origin,15).setTextIsSelectable(true)
                                }
                                body.addView(panel)
                                toggle.setOnClickListener {
                                    body.flowChange()
                                    panel.isVisible = !panel.isVisible
                                    toggle.text = if (panel.isVisible) "Hide word origin" else "Word origin"
                                }
                            }
                            for (titleText in entries.filter { !it.has("source") }
                                .map { it.optString("sourceTitle",word) }.distinct()) {
                                body.label("English Wiktionary via Kaikki · CC BY-SA 4.0",13,R.color.muted)
                                body.label("https://en.wiktionary.org/wiki/" +
                                    android.net.Uri.encode(titleText.replace(' ','_')) + "#English",13,R.color.accent)
                                    .setTextIsSelectable(true)
                            }
                            if (entries.any { it.optString("source")=="oewn" }) {
                                body.label("Open English WordNet 2025 · CC BY 4.0\nPrinceton WordNet and the Open English Wordnet team",13,R.color.muted)
                            }
                        }
                        scroll.scrollTo(0,0)
                        body.arrive()
                    }
                    show(tab)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    description.text="Could not open entry"
                    body.removeAllViews()
                    body.action("Retry") { load() }
                }
            }
        }
        fun previous() {
            if (trail.size<=1) { dismiss(); return }
            trail.removeAt(trail.lastIndex)
            tab=returnTabs.removeAt(returnTabs.lastIndex)
            load()
        }
        back.setOnClickListener { previous() }
        dialog.onBackPressedDispatcher.addCallback { previous() }
        load()
        return dialog
    }

    override fun onStart() {
        super.onStart()
        val size = resources.displayMetrics
        dialog?.window?.setLayout(minOf(size.widthPixels-requireContext().dp(24),requireContext().dp(500)),
            (size.heightPixels*0.85f).toInt())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("trail",ArrayList(trail))
        outState.putIntegerArrayList("returnTabs",ArrayList(returnTabs))
        outState.putInt("section",tab)
    }

    override fun onStop() {
        (activity as? Letterly)?.speaker?.stop()
        super.onStop()
    }

    override fun onDestroyView() {
        pending?.cancel()
        (activity as? Letterly)?.speaker?.stop()
        super.onDestroyView()
    }
}

private fun rounded(color:Int,radius:Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius=radius.toFloat()
}

private val groups = listOf("form_of" to "Base word","synonyms" to "Synonyms",
    "antonyms" to "Antonyms","related" to "Related words")

private fun JSONObject.values(key:String): List<String> {
    val a=optJSONArray(key) ?: return emptyList()
    return List(a.length()) { a.getString(it) }
}

private fun LinearLayout.links(name:String,words:List<String>,open:(String)->Unit) {
    if (words.isEmpty()) return
    label(name,14,R.color.muted,true)
    val chips=ChipGroup(context)
    addView(chips)
    words.forEach { word ->
        chips.addView(Chip(context).apply {
            text=word
            letterFont()
            setTextColor(context.accent)
            chipBackgroundColor=android.content.res.ColorStateList.valueOf(
                ColorUtils.blendARGB(context.getColor(R.color.surface),context.accent,0.09f))
            chipStrokeWidth=0f
            setEnsureMinTouchTargetSize(true)
            setOnClickListener { open(word) }
        })
    }
}

internal fun renderEntry(body: LinearLayout, card: JSONObject, section:Int=0,
                         open:(String)->Unit={}, offset: Int = 0, word:String = "", variants:List<String> = emptyList(),
                         seenExamples: MutableSet<String> = mutableSetOf(),
                         seenForms: MutableSet<String> = mutableSetOf()) = with(body) {
    val senses = card.getJSONArray("senses")
    val items = (0 until senses.length()).distinctBy { senses.getJSONObject(it).toString() }.filter { i ->
        val s=senses.getJSONObject(i)
        section == 0 || groups.any { s.has(it.first) }
    }
    val forms = card.values("forms").filter { it != word && seenForms.add(it) }
    if (items.isEmpty() && (section!=1 || forms.isEmpty())) return@with
    val pos = when (val key=card.getString("pos")) {
        "adj" -> "adjective"
        "adv" -> "adverb"
        "prep" -> "preposition"
        "pron" -> "pronoun"
        "conj" -> "conjunction"
        "intj" -> "interjection"
        "det" -> "determiner"
        "num" -> "number"
        "name" -> "proper noun"
        else -> key
    }
    val source = when(card.optString("source")) {
        "personal" -> "  ·  My words"
        "oewn" -> "  ·  WordNet"
        else -> ""
    }
    val start=childCount
    val heading=label(pos.replaceFirstChar { it.uppercase() }+source,17,R.color.accent,true)
    val marker=when(pos) { "noun","proper noun" -> "●"; "verb" -> "◆"; "adjective" -> "▲"; else -> "▪" }
    val title=marker+"  "+heading.text
    val ipa=card.values("ipa")
    if (section==0 && ipa.isNotEmpty()) label(ipa.joinToString("  ·  "),15,R.color.muted)
    for (i in items) {
        val sense=senses.getJSONObject(i)
        val panel=context.column(13)
        panel.background=rounded(context.getColor(R.color.surface),context.dp(14)).apply {
            setStroke(context.dp(1),context.getColor(R.color.line))
        }
        addView(panel,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=context.dp(9) })
        val tags=sense.values("labels").filterNot { it=="form-of" || it=="alt-of" }.map { it.replace('-',' ') }
        if (section == 0 && tags.isNotEmpty()) panel.label(tags.joinToString(" · "),13,R.color.muted)
        val number = offset + i + 1
        if (section == 1) panel.label("Meaning $number",14,R.color.muted,true)
        else panel.label("$number.  "+sense.getString("meaning")).apply {
            setLineSpacing(0f,1.12f)
            setTextIsSelectable(true)
        }
        if (section==0 && sense.has("example") && seenExamples.add(exampleKey(sense.getString("example")))) {
            panel.label("“"+sense.getString("example")+"”",15).apply {
                if(word.isNotEmpty()) emphasize(variants+word)
                background=rounded(ColorUtils.blendARGB(context.getColor(R.color.surface),context.accent,0.08f),context.dp(9))
                setPadding(context.dp(10),context.dp(9),context.dp(10),context.dp(9))
                setTextIsSelectable(true)
            }
        }
        if (section==0 && sense.has("synset") && sense.has("example")) {
            panel.label("Open English WordNet · "+sense.getString("synset"),13,R.color.muted)
                .setTextIsSelectable(true)
        }
        if (section==1) for ((key,name) in groups) panel.links(name,sense.values(key),open)
    }
    if (section==1) links("Other forms",forms,open)
    val children=(start+1 until childCount).map { getChildAt(it) }
    heading.text=title+"   ▾"
    heading.minHeight=context.dp(48)
    heading.setOnClickListener {
        val expanded=children.firstOrNull()?.isVisible!=true
        flowChange()
        children.forEach { it.isVisible=expanded }
        heading.text=title+if (expanded) "   ▾" else "   ▸"
    }
}

internal fun android.widget.TextView.emphasize(words:List<String>) {
    val value=android.text.SpannableString(text)
    val variants=words.filter { it.isNotBlank() }.joinToString("|") { Regex.escape(it) }
    Regex("(?<![\\p{L}])(?:$variants)(?![\\p{L}])",RegexOption.IGNORE_CASE).findAll(value).forEach {
        value.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD),it.range.first,it.range.last+1,33)
    }
    text=value
}
