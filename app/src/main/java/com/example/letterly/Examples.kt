package com.example.letterly

import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleCoroutineScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Keep spelling-level matches separate from the dictionary's numbered senses. */
internal fun LinearLayout.contextExample(word: String, example: WordRepository.ContextExample) {
    label("In a sentence",17,R.color.accent,true)
    label("“"+example.text+"”").apply {
        emphasize(listOf(word))
        setTextIsSelectable(true)
    }
    val source = when (example.kind) {
        "by" -> "Tatoeba #${example.id} · ${example.credit} · CC BY 2.0 FR"
        "simple" -> "Simple English Wikipedia · ${example.credit} · CC BY-SA 4.0"
        "cc0" -> "Tatoeba #${example.id} · CC0"
        else -> "Wiktionary · ${example.credit} · CC BY-SA 4.0"
    }
    val url = if (example.kind == "simple") "https://simple.wikipedia.org/?curid=${example.id}"
        else if (example.id > 0) "https://tatoeba.org/en/sentences/show/${example.id}"
        else "https://en.wiktionary.org/wiki/" + android.net.Uri.encode(example.credit.replace(' ','_')) + "#English"
    label(source,13,R.color.accent).apply {
        minHeight = context.dp(48)
        gravity = android.view.Gravity.CENTER_VERTICAL
        setOnClickListener {
            MaterialAlertDialogBuilder(context).setTitle("Example source")
                .setMessage(source+"\n"+url+"\n"+when (example.kind) {
                    "by" -> "https://creativecommons.org/licenses/by/2.0/fr/"
                    "cc0" -> "https://creativecommons.org/publicdomain/zero/1.0/"
                    else -> "https://creativecommons.org/licenses/by-sa/4.0/"
                }).setPositiveButton("Close",null).show()
        }
        contentDescription = "$source. Show source details"
    }
}

internal fun exampleKey(text: String) = text.lowercase().trim()
    .replace('’', '\u0027').replace(Regex("\\s+"), " ").trim('“','”','"', '.', '!', '?', ' ')

internal fun LinearLayout.exampleNotebook(word: String, initial: String, repository: WordRepository,
                                        scope: LifecycleCoroutineScope, displayed: Set<String>, changed: (String) -> Unit) {
    var note = initial
    val heading = label("My example",17,R.color.accent,true)
    val sentence = label("").apply { setTextIsSelectable(true) }
    val button = action("") {}
    fun display() {
        heading.isVisible = note.isNotBlank() && exampleKey(note) !in displayed
        sentence.isVisible = heading.isVisible
        sentence.text = note
        sentence.emphasize(listOf(word))
        button.text = if (note.isNotBlank()) "Edit my example" else "Add my example"
    }
    display()
    button.setOnClickListener {
        val panel = context.column(14)
        val input = panel.field("My sentence",note).apply {
            setSingleLine(false)
            minLines = 3
            maxLines = 6
        }
        panel.label("Saved only on this device. Clear the sentence and save to remove it.",14,R.color.muted)
        val dialog = MaterialAlertDialogBuilder(context).setTitle(word).setView(panel)
            .setNegativeButton("Cancel",null).setPositiveButton("Save",null).show()
        val save = dialog.getButton(-1)
        save.setOnClickListener {
            val value = input.text.toString().trim()
            save.isEnabled = false
            scope.launch {
                try {
                    repository.saveExample(word,value)
                    changed(value)
                    note = value
                    display()
                    dialog.dismiss()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    input.error = "Could not save the example. Try again."
                    save.isEnabled = true
                }
            }
        }
    }
}