package com.example.letterly

import android.app.Dialog
import android.os.Bundle
import android.widget.*
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

internal val personalParts = listOf("noun","verb","adj","adv","pron","prep","conj","intj","det","num","article","name","phrase")
private val relations = linkedMapOf("labels" to "Usage labels","topics" to "Subjects", "form_of" to "Base words",
    "synonyms" to "Synonyms","antonyms" to "Antonyms","related" to "Related words",
    "hypernyms" to "Broader terms", "hyponyms" to "Narrower terms", "coordinate_terms" to "Peer terms",
    "holonyms" to "Part of", "meronyms" to "Parts")

internal fun Letterly.editWord(word: String = "", existing: Boolean = false) {
    if (supportFragmentManager.isStateSaved || supportFragmentManager.findFragmentByTag("editor")!=null) return
    hideKeyboard()
    WordEditor().apply {
        arguments = Bundle().apply { putString("title",word); putBoolean("existing",existing) }
    }.show(supportFragmentManager,"editor")
}

internal fun Letterly.wordsChanged(old:String?, new:String?) {
    if (old!=null && old!=new) {
        val library = vm.library
        for (key in listOf("favorites")+library.list("collections").map { "group:$it" }) {
            if (old in library.list(key)) {
                library.record(key,old,true)
                if (new!=null) library.record(key,new)
                else if (key.startsWith("group:") && library.list(key).isEmpty()) library.record("collections",key.removePrefix("group:"),true)
            }
        }
    }
    vm.states.values.mapNotNull { (it.value as? Screen.Matches)?.query }.forEach {
        vm.search(it,remember=false)
    }
    refreshFavorites()
}

class WordEditor : DialogFragment() {
    private var snapshot: (() -> Bundle)? = null

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        snapshot?.let { outState.putBundle("draft",it()) }
    }

    override fun onDestroyView() {
        snapshot=null
        super.onDestroyView()
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val host = requireActivity() as Letterly
        val initial = requireArguments().getString("title").orEmpty()
        val original = initial.takeIf { requireArguments().getBoolean("existing") }
        val restore = savedInstanceState?.getBundle("draft")
        val content = host.column(16)
        val scroll = ScrollView(host).apply { addView(content) }
        val title = content.field("Word or phrase",restore?.getString("title") ?: initial)
        content.label("Only the word and a definition are required. Separate list items with commas.",14,R.color.muted)
        val blocks = host.column()
        content.addView(blocks)
        val read = mutableListOf<() -> JSONObject>()
        fun list(value: EditText) = JSONArray(value.text.toString().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct())
        fun add(data: JSONObject = JSONObject()) {
            val panel = host.column(6)
            blocks.addView(panel)
            panel.label("Part of speech",15,R.color.accent,true)
            val pos = panel.choice(parts.drop(1)+listOf("Proper noun","Phrase"),
                personalParts.indexOf(data.optString("pos")).coerceAtLeast(0))
            val sense = data.optJSONArray("senses")?.optJSONObject(0) ?: JSONObject()
            val meaning = panel.field("Definition",sense.optString("meaning"))
            val example = panel.field("Example sentence",sense.optString("example"))
            val extra = host.column()
            fun field(name:String, key:String, obj:JSONObject):EditText {
                val items=obj.optJSONArray(key) ?: JSONArray()
                return extra.field(name,(0 until items.length()).joinToString(", ") { items.getString(it) })
            }
            val toggle = panel.action("More details") {}
            panel.addView(extra)
            extra.isVisible = false
            toggle.setOnClickListener {
                panel.flowChange()
                extra.isVisible = !extra.isVisible
                toggle.text = if (extra.isVisible) "Hide details" else "More details"
            }
            val ipa = field("Pronunciations (IPA)","ipa",data)
            val accents=field("Accents and IPA","accents",data)
            val grammar=field("Inflections","grammar",data)
            val division=field("Word division","division",data)
            val forms = field("Other forms","forms",data)
            val origin = extra.field("Word origin",data.optString("origin"))
            val fields = relations.mapValues { (k,name) -> field(name,k,sense) }
            for (input in listOf(meaning,example,origin)) {
                input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                input.maxLines = 5
                input.setHorizontallyScrolling(false)
            }
            val build = {
                val item=JSONObject().put("meaning",meaning.text.toString().trim())
                if (!example.text.isNullOrBlank()) item.put("example",example.text.toString().trim())
                for ((key,input) in fields) if (list(input).length()>0) item.put(key,list(input))
                JSONObject().put("source","personal").put("pos",personalParts[pos.selectedItemPosition])
                    .put("senses",JSONArray().put(item)).put("ipa",list(ipa)).put("forms",list(forms))
                    .put("accents",list(accents)).put("grammar",list(grammar)).put("division",list(division))
                    .put("origin",origin.text.toString().trim())
            }
            read.add(build)
            if (read.size>1) panel.action("Remove meaning") {
                read.remove(build)
                blocks.removeView(panel)
            }
        }
        content.action("Add another meaning") { add(); scroll.post { scroll.smoothScrollTo(0,blocks.bottom-scroll.height/2) } }
        val error=content.label("",15,R.color.accent).apply { isVisible=false }
        val dialog=MaterialAlertDialogBuilder(host).setTitle(if(original==null) "Add word" else "Edit word")
            .setView(scroll).setPositiveButton("Save",null).setNegativeButton("Cancel",null).create()
        fun entries() = JSONArray(read.map { it() })
        fun fill(data: JSONArray) {
            if(data.length()==0) add() else for (i in 0 until data.length()) add(data.getJSONObject(i))
            snapshot = { Bundle().apply { putString("title",title.text.toString()); putString("data",entries().toString()) } }
            dialog.getButton(-1).isEnabled=true
        }
        dialog.setOnShowListener {
            val save=dialog.getButton(-1)
            save.isEnabled=false
            if (restore!=null) fill(JSONArray(restore.getString("data")!!))
            else if (original==null) fill(JSONArray())
            else lifecycleScope.launch {
                try {
                    host.vm.installation.first { host.vm.ready || it is Screen.Problem }
                    check(host.vm.ready)
                    val data=host.vm.words.details(original)
                    check(data.optJSONObject(0)?.optString("source")=="personal")
                    if (dialog.isShowing) fill(data)
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { error.text="Unable to read this entry."; error.isVisible=true }
            }
            save.setOnClickListener {
                save.isEnabled=false
                val data=entries()
                val word=title.text.toString()
                lifecycleScope.launch {
                    try {
                        val saved=host.vm.words.saveWord(original,word,data)
                        host.wordsChanged(original,saved)
                        dismiss()
                        Toast.makeText(host,"Saved to My words",Toast.LENGTH_SHORT).show()
                    } catch(e:CancellationException) { throw e }
                    catch(e:Exception) {
                        error.text=if(e is IllegalArgumentException) e.message else "Could not save. Your previous entry is unchanged."
                        error.isVisible=true
                        save.isEnabled=true
                        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
                    }
                }
            }
        }
        return dialog
    }
}
