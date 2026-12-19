package com.example.letterly

import androidx.recyclerview.widget.RecyclerView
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
import androidx.core.widget.doAfterTextChanged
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
import org.json.JSONObject

class WordCard : DialogFragment() {
    private val vm get() = ViewModelProvider(requireActivity())[WordViewModel::class.java]
    private val trail = arrayListOf<String>()
    private val returnTabs = arrayListOf<Int>()
    private var tab = 0
    private var resultIndex = -1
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
        resultIndex=savedInstanceState?.getInt("position") ?: requireArguments().getInt("index",-1)
        val frame = host.column().apply {
            background = rounded(host.getColor(R.color.canvas), host.dp(22))
            clipToOutline = true
        }
        val header = host.column(16).apply { background=host.header() }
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
        val direction = listOf("‹" to "Previous result","›" to "Next result").map { (arrow,desc) ->
            heading.action(arrow) {}.apply {
                layoutParams=LinearLayout.LayoutParams(host.dp(48),host.dp(48))
                contentDescription=desc
                setTextColor(Color.WHITE)
                textSize=22f
                setPadding(0,0,0,0)
                strokeWidth=0
            }
        }
        val description = header.label("",14).apply { setTextColor(Color.WHITE) }
        val tabs = frame.row().apply { setPadding(host.dp(8),host.dp(6),host.dp(8),0) }
        val list=RecyclerView(host).apply {
            layoutManager=androidx.recyclerview.widget.LinearLayoutManager(host)
            itemAnimator=null
            isVisible=false
        }
        frame.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        val body = host.column(12)
        val scroll = ScrollView(host).apply { addView(body) }
        frame.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        fun resetBody() {
            list.adapter=null
            list.isVisible=false
            (body.parent as? android.view.ViewGroup)?.let { if(it!==scroll) it.removeView(body) }
            if(body.parent==null) scroll.addView(body)
            scroll.isVisible=true
            body.removeAllViews()
        }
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
            fun failed() {
                description.text="Could not open entry"
                resetBody()
                body.action("Retry") { load() }
            }
            pending?.cancel()
            host.speaker.stop()
            val word = trail.last()
            title.text = word
            title.textSize = if (word.length > 18) 19f else 26f
            description.text = ""
            back.isVisible = trail.size>1
            val original=requireArguments().getString("query")?.let(::decode)
            direction.forEachIndexed { index,button ->
                val step=if(index==0) -1 else 1
                val target=resultIndex+step
                val matches=original?.let { vm.states.getValue(it.mode).value as? Screen.Matches }
                button.isVisible=trail.size==1 && resultIndex>=0 && matches!=null && matches.query==original &&
                    target>=0 && (matches.page.counting || target<matches.page.total)
                button.setOnClickListener {
                    if(matches==null) return@setOnClickListener
                    pending?.cancel()
                    pending=lifecycleScope.launch {
                        try {
                            val start=target-target%WordRepository.PAGE
                            val page=if(start==0) matches.page else vm.words.page(Matcher.compile(matches.query),
                                start,matches.page.total.takeUnless { matches.page.counting },true)
                            val next=page.rows.getOrNull(target-start)
                            if(next==null) { button.isVisible=false; return@launch }
                            trail[0]=next
                            resultIndex=target
                            tab=0
                            load()
                        } catch(e:CancellationException) { throw e }
                        catch(_:Exception) { failed() }
                    }
                }
            }
            bookmark()
            resetBody()
            tabs.removeAllViews()
            pending = lifecycleScope.launch {
                val indicator = launch {
                    kotlinx.coroutines.delay(180)
                    description.text = "Opening entry…"
                    body.loader(52)
                }
                try {
                    if (!vm.ready) vm.installation.first { vm.ready || it is Screen.Problem }
                    check(vm.ready)
                    val (entries, usage, key, note, baseWords, band, personal) = vm.words.card(word)
                    indicator.cancel()
                    val count = entries.sumOf { it.getJSONArray("senses").length() }
                    val letters = word.count { it.isLetter() }
                    var myExample = note
                    val forms=entries.flatMap { it.values("forms") }.distinct()
                    val linked=entries.flatMap { block ->
                        val senses=block.getJSONArray("senses")
                        (0 until senses.length()).flatMap { senses.getJSONObject(it).values("form_of") }
                    }.toSet()
                    val bases=baseWords.filterNot { it in linked }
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
                    val rules=if(trail.size==1) requireArguments().getString("query")?.let(::decode)?.filters else null
                    val senses=entries.flatMap { entry -> entry.getJSONArray("senses").run {
                        (0 until length()).map { getJSONObject(it) }
                    } }
                    val matched=if(rules==null || (rules.clue.isBlank() && rules.topic.isBlank())) emptySet()
                    else senses.indices.filter { index ->
                        val sense=senses[index]
                        rules.matchesMeaning(sense.getString("meaning"),sense.values("topics"))
                    }.toSet()
                    suspend fun show(section: Int, jump:Int?=null) {
                        val switching = tab != section
                        tab = section
                        tabs.removeAllViews()
                        listOf("Meanings","Related","Language","Explore").forEachIndexed { i,name ->
                            tabs.action(name,i==tab) {
                                if (i!=tab) {
                                    pending?.cancel()
                                    pending = lifecycleScope.launch {
                                        try {
                                            show(i)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            failed()
                                        }
                                    }
                                }
                            }.apply {
                                textSize=12f
                                minimumWidth=0
                                minWidth=0
                                cornerRadius=host.dp(12)
                                isSelected=i==tab
                                setPadding(host.dp(2),0,host.dp(2),0)
                            }
                        }
                        resetBody()
                        scroll.scrollTo(0,0)
                        if (switching) body.arrive()
                        val fullTitle = body.label(word,19,bold=true).apply {
                            isVisible = false
                            setTextIsSelectable(true)
                        }
                        title.doOnLayout {
                            val layout = title.layout ?: return@doOnLayout
                            fullTitle.isVisible = (0 until layout.lineCount).any { layout.getEllipsisCount(it)>0 }
                        }
                        val query = if(trail.size==1) requireArguments().getString("query")?.let(::decode) else null
                        if(section==2) {
                            fun field(title:String, values:List<String>) {
                                if(values.isEmpty()) return
                                body.label(title,16,R.color.accent,true)
                                values.distinct().forEach { body.label(it,16).setTextIsSelectable(true) }
                            }
                            val tagged=entries.flatMap { it.values("accents") }
                            field("Pronunciation",tagged + entries.flatMap { it.values("ipa") }.filterNot { p -> tagged.any { it.endsWith(p) } })
                            field("Word division",entries.flatMap { it.values("division") })
                            val phones=vm.words.pronunciations(word)
                            field("American English · CMUdict",phones.map { (arp,stress) ->
                                "$arp\n${stress.length} "+if (stress.length==1) "syllable · stress $stress" else "syllables · stress $stress"
                            })
                            if(phones.isNotEmpty()) body.label("1 primary stress · 2 secondary · 0 unstressed",14,R.color.muted)
                            field("Inflections",entries.flatMap { it.values("grammar") })
                            body.links("Spelling variants",vm.words.spellingVariants(word),::navigate)
                            if(body.childCount==1) body.label("No additional language data for this spelling.")
                            body.action("Listen offline") { host.speaker.speak(word) }
                            return
                        }
                        if(section==3) {
                            fun run(next:Search) { dismiss(); host.replay(next) }
                            if(query!=null && query.filters.crossing.isNotBlank()) {
                                body.action("Crossing words",true) { run(query.filters.crossSearch(word)) }
                            }
                            if(senses.size>1) body.action("Find a meaning") {
                                val items=senses.mapIndexed { i,s -> "${i+1}. "+s.getString("meaning") }
                                val panel=host.column(12)
                                val input=panel.field("Search in $word","")
                                val results=android.widget.ListView(host)
                                panel.addView(results,LinearLayout.LayoutParams(-1,host.dp(240)))
                                val picker=com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                                    .setView(panel).setNegativeButton("Cancel",null).show()
                                fun filter() {
                                    val hits=items.indices.filter { items[it].contains(input.text.toString().trim(),true) }
                                    results.adapter=android.widget.ArrayAdapter(host,android.R.layout.simple_list_item_1,hits.map { items[it] })
                                    results.setOnItemClickListener { _,_,p,_ ->
                                        picker.dismiss()
                                        pending?.cancel()
                                        pending=lifecycleScope.launch { show(0,hits[p]) }
                                    }
                                }
                                input.doAfterTextChanged { filter() }
                                filter()
                            }
                            body.label("Search from this word",16,R.color.accent,true)
                            if(word.lowercase().all { it in 'a'..'z' }) {
                                listOf(Mode.ANAGRAM,Mode.SYNONYM,Mode.ANTONYM,Mode.RHYME,Mode.HOMOPHONE,Mode.SOUND,Mode.CONSONANT)
                                    .chunked(2).forEach { modes ->
                                        val line=body.row()
                                        modes.forEach { m -> line.action(m.title) { run(Search(m,word)) } }
                                    }
                            }
                            val topics=entries.flatMap { it.getJSONArray("senses").run { (0 until length()).flatMap { i -> getJSONObject(i).values("topics") } } }.distinct()
                            body.links("Explore subjects",topics) { topic -> run(Search(extended=true,filters=WordFilters(topic=topic))) }
                            val similar=vm.words.suggestions(word,true).filterNot { it==word }
                            body.links("Similar spellings",similar,::navigate)
                            body.action("Add to collection") { host.chooseGroup(word) }
                            return
                        }
                        val seenExamples = mutableSetOf<String>()
                        val seenForms = mutableSetOf<String>()
                        var offset = 0
                        val rows = mutableListOf<(LinearLayout)->Unit>()
                        fun meaning(sense:JSONObject, entry:JSONObject) {
                            host.meaningActions(word,sense,entry,::navigate)
                        }
                        for (entry in entries) {
                            renderEntry(body,entry,tab,::navigate,offset,word,forms,seenExamples,seenForms,
                                if(count>12) rows else null,::meaning,matched)
                            offset += entry.getJSONArray("senses").length()
                        }
                        val landing=if(section==0) jump ?: matched.firstOrNull() else null
                        if(rows.isNotEmpty()) {
                            scroll.removeView(body)
                            scroll.isVisible=false
                            list.adapter=SenseRows(rows,body)
                            list.isVisible=true
                            (list.layoutManager as androidx.recyclerview.widget.LinearLayoutManager)
                                .scrollToPositionWithOffset(landing ?: 0,0)
                        } else if(landing!=null && landing>0) {
                            scroll.post {
                                val panel=body.findViewWithTag<View>("sense-$landing")
                                if(panel!=null && scroll.isVisible) scroll.scrollTo(0,panel.top)
                            }
                        }
                        if (section==1) body.links("Possible base words",bases.filterNot { it in seenForms },::navigate)
                        if (rows.isEmpty() && body.childCount == 1) {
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
                    }
                    show(tab)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed()
                } finally {
                    indicator.cancel()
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
        outState.putInt("position",resultIndex)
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

private class SenseRows(
    val rows:List<(LinearLayout)->Unit>,val footer:LinearLayout
):RecyclerView.Adapter<SenseRows.Holder>() {
    class Holder(val panel:LinearLayout):RecyclerView.ViewHolder(panel)
    override fun getItemCount()=rows.size+1
    override fun getItemViewType(position:Int)=if(position==rows.size) 1 else 0
    override fun onCreateViewHolder(parent:android.view.ViewGroup,viewType:Int):Holder {
        val view=if(viewType==1) footer else parent.context.column().apply {
            setPadding(context.dp(12),0,context.dp(12),0)
        }
        view.layoutParams=RecyclerView.LayoutParams(-1,-2)
        return Holder(view)
    }
    override fun onBindViewHolder(holder:Holder,position:Int) {
        if(position<rows.size) {
            holder.panel.removeAllViews()
            rows[position](holder.panel)
        }
    }
}

private fun Letterly.meaningActions(word:String,sense:JSONObject,entry:JSONObject,navigate:(String)->Unit) {
    val meaning=sense.getString("meaning")
    val source=when(entry.optString("source")) {
        "personal" -> "My words"
        "oewn" -> "Open English WordNet 2025 · CC BY 4.0 · https://en-word.net/"
        else -> "English Wiktionary via Kaikki · CC BY-SA 4.0 · https://en.wiktionary.org/wiki/"+
            android.net.Uri.encode(entry.optString("sourceTitle",word).replace(' ','_'))+"#English"
    }
    val data=org.json.JSONArray(listOf(word,meaning,sense.optString("example"),source)).toString()
    val saved=data in vm.library.list("meanings")
    val full="$word — $meaning\n$source"
    val options=arrayOf(if(saved) "Remove saved meaning" else "Save meaning","Copy with source","Share with source","Look up a word")
    com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle(word).setItems(options) { _,i ->
        when(i) {
            0 -> { vm.library.record("meanings",data,saved); refreshFavorites() }
            1 -> getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText(word,full))
            2 -> startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type="text/plain"
                putExtra(android.content.Intent.EXTRA_TEXT,full)
            },"Share meaning"))
            3 -> {
                val words=Regex("[\\p{L}]+(?:[-'’][\\p{L}]+)*").findAll(meaning).map { it.value }.distinct().toList()
                com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Look up")
                    .setItems(words.toTypedArray()) { _,p -> navigate(words[p]) }.show()
            }
        }
    }.show()
}

private fun rounded(color:Int,radius:Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius=radius.toFloat()
}

private val groups = listOf("form_of" to "Base word","synonyms" to "Synonyms",
    "antonyms" to "Antonyms","related" to "Related words",
    "hypernyms" to "Broader terms", "hyponyms" to "Narrower terms", "coordinate_terms" to "Peer terms",
    "holonyms" to "Part of", "meronyms" to "Parts")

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
                         seenForms: MutableSet<String> = mutableSetOf(),
                         rows:MutableList<(LinearLayout)->Unit>? = null,
                         actions:((JSONObject,JSONObject)->Unit)?=null, matched:Set<Int> = emptySet()) = with(body) {
    val senses = card.getJSONArray("senses")
    val items = (0 until senses.length()).filter { i ->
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
    val name=pos.replaceFirstChar { it.uppercase() }+source
    val marker=when(pos) { "noun","proper noun" -> "●"; "verb" -> "◆"; "adjective" -> "▲"; else -> "▪" }
    val title=marker+"  "+name
    val heading=if(rows==null) label(name,17,R.color.accent,true) else null
    val ipa=card.values("ipa")
    if (rows==null && section==0 && ipa.isNotEmpty()) label(ipa.joinToString("  ·  "),15,R.color.muted)
    for (i in items) {
        val sense=senses.getJSONObject(i)
        val showExample=section==0 && sense.has("example") && seenExamples.add(exampleKey(sense.getString("example")))
        fun draw(target:LinearLayout) = with(target) {
        if(rows!=null && i==items.first()) {
            label(title,17,R.color.accent,true)
            if(section==0 && ipa.isNotEmpty()) label(ipa.joinToString("  ·  "),15,R.color.muted)
        }
        val panel=context.column(13)
        panel.background=rounded(context.getColor(R.color.surface),context.dp(14)).apply {
            setStroke(context.dp(1),context.getColor(R.color.line))
        }
        addView(panel,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=context.dp(9) })
        val tags=(sense.values("labels")+sense.values("topics")).distinct().filterNot { it=="form-of" || it=="alt-of" }.map { it.replace('-',' ') }
        if (section == 0 && tags.isNotEmpty()) panel.label(tags.joinToString(" · "),13,R.color.muted)
        val number = offset + i + 1
        panel.tag="sense-${number-1}"
        if(number-1 in matched) panel.label("Matches your clue",14,R.color.accent,true)
        if (section == 1) panel.label("Meaning $number",14,R.color.muted,true)
        else panel.label("$number.  "+sense.getString("meaning")).apply {
            setLineSpacing(0f,1.12f)
            setTextIsSelectable(true)
        }
        if (showExample) {
            panel.label("“"+sense.getString("example")+"”",15).apply {
                if(word.isNotEmpty()) emphasize(variants+word)
                background=rounded(ColorUtils.blendARGB(context.getColor(R.color.surface),context.accent,0.08f),context.dp(9))
                setPadding(context.dp(10),context.dp(9),context.dp(10),context.dp(9))
                setTextIsSelectable(true)
            }
        }
        if (showExample && sense.has("synset")) {
            panel.label("Open English WordNet · "+sense.getString("synset"),13,R.color.muted)
                .setTextIsSelectable(true)
        }
        if(section==0 && actions!=null) {
            val label=panel.label("Meaning options  ›",14,R.color.accent,true)
            label.minHeight=context.dp(48)
            label.gravity=Gravity.CENTER_VERTICAL
            label.contentDescription="Options for meaning $number"
            label.setOnClickListener { actions(sense,card) }
        }
        if (section==1) for ((key,group) in groups) panel.links(group,sense.values(key),open)
        Unit
        }
        if(rows==null) draw(body) else rows.add(::draw)
    }
    if (section==1 && forms.isNotEmpty()) {
        if(rows==null) links("Other forms",forms,open) else rows.add { it.links("Other forms",forms,open) }
    }
    if(heading==null) return@with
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
