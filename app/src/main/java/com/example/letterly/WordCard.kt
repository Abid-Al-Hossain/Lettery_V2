package com.example.letterly

import android.app.Dialog
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import org.json.JSONObject

class WordCard : DialogFragment() {
    private val vm get() = ViewModelProvider(requireActivity())[WordViewModel::class.java]

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val word = requireArguments().getString("word").orEmpty()
        val body = context.column(20)
        val logo = body.loader(60)
        val loading = body.label("Loading word…", 16, R.color.muted)
        val scroll = ScrollView(context).apply { addView(body) }
        val library = vm.library
        var saved = word in library.list("favorites")
        val result = MaterialAlertDialogBuilder(context).setTitle(word)
            .setView(scroll).setPositiveButton("Close", null)
            .setNeutralButton(if (saved) "Unsave" else "Save word",null).create()
        result.setOnShowListener {
            result.getButton(-3).setOnClickListener { button ->
                library.record("favorites",word,remove = saved)
                saved = !saved
                (button as android.widget.Button).text = if (saved) "Unsave" else "Save word"
                (activity as? Letterly)?.refreshFavorites()
            }
        }
        lifecycleScope.launch {
            try {
                if (!vm.ready) {
                    vm.installation.first { vm.ready || it is Screen.Problem }
                }
                val data = vm.words.details(word)
                body.removeView(logo)
                body.removeView(loading)
                body.arrive()
                if (data.length() == 0) {
                    body.label("This spelling is in the word list. The offline edition has no definition for it.")
                    body.label("English Speller Database",14,R.color.muted)
                } else {
                    for (index in 0 until data.length()) renderEntry(body, data.getJSONObject(index))
                    body.label("Adapted from English Wiktionary via Kaikki · CC BY-SA 4.0",13,R.color.muted)
                    body.label("https://en.wiktionary.org/wiki/" + word + "#English",13,R.color.accent)
                        .setTextIsSelectable(true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                body.removeAllViews()
                body.label("Could not read this entry.")
            }
        }
        return result
    }

}

internal fun renderEntry(body: LinearLayout, card: JSONObject) = with(body) {
        val name = when (val pos = card.getString("pos")) {
            "adj" -> "adjective"
            "adv" -> "adverb"
            "prep" -> "preposition"
            "pron" -> "pronoun"
            "conj" -> "conjunction"
            "intj" -> "interjection"
            "det" -> "determiner"
            "num" -> "number"
            else -> pos
        }
        label(name.replaceFirstChar { it.uppercase() },19,R.color.accent,true)
        card.strings("ipa")?.let { label(it,18,R.color.mint) }
        val senses = card.getJSONArray("senses")
        for (i in 0 until senses.length()) {
            val sense = senses.getJSONObject(i)
            sense.strings("labels")?.let { label(it,13,R.color.muted) }
            label((i+1).toString() + ".  " + sense.getString("meaning")).setTextIsSelectable(true)
            if (sense.has("example")) {
                label("“" + sense.getString("example") + "”",15,R.color.muted).apply {
                    setTypeface(typeface,android.graphics.Typeface.ITALIC)
                    setTextIsSelectable(true)
                }
            }
        }
        for ((key,title) in listOf("form_of" to "Base word", "forms" to "Other forms",
            "synonyms" to "Synonyms", "antonyms" to "Antonyms", "related" to "Related words",
            "bn" to "বাংলা", "origin" to "Word origin")) {
            val value = if (key == "origin") card.optString(key) else card.strings(key)
            if (!value.isNullOrBlank()) {
                label(title,14,R.color.mint,true)
                label(value,15).setTextIsSelectable(true)
            }
        }
    }

private fun JSONObject.strings(key: String) = optJSONArray(key)?.let { array ->
        List(array.length()) { array.getString(it) }.joinToString(" · ")
    }
