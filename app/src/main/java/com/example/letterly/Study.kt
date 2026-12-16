package com.example.letterly

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import android.speech.tts.TextToSpeech
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar
import kotlinx.coroutines.launch

private val dailyWords = ("serendipity lucid cascade resilient flourish glimmer ember solace " +
    "quaint luminous tranquil deft articulate fathom tenacious vivid whisper diligent " +
    "canopy horizon thrive sprout bloom ripple amber summit meadow orchard breeze " +
    "velvet echo oasis vivid woven diligent curious library crimson journey swift " +
    "petrichor lantern compass explore nectar wonder rhythm mosaic flourish olive " +
    "harvest nimble wander whisper harmony embrace clarity courage patient vibrant " +
    "orchid sincere silhouette ingenuity archer serene laughter prism").split(" ").distinct()

internal fun dailyWord():String {
    val date=Calendar.getInstance()
    return dailyWords[(date.get(Calendar.YEAR)*365+date.get(Calendar.DAY_OF_YEAR))%dailyWords.size]
}

class DailyWidget: AppWidgetProvider() {
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray) {
        val intent=Intent(context,Letterly::class.java).setAction("com.example.letterly.DAILY")
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending=PendingIntent.getActivity(context,0,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val views=RemoteViews(context.packageName,R.layout.daily_word)
        views.setTextViewText(R.id.today,dailyWord())
        views.setOnClickPendingIntent(R.id.today,pending)
        manager.updateAppWidget(ids,views)
    }
}

internal fun Letterly.chooseGroup(word:String) {
    val library=vm.library
    val names=library.list("collections")
    fun toggle(name:String) {
        val key="group:$name"
        val remove=word in library.list(key)
        library.record(key,word,remove)
        library.record("collections",name,library.list(key).isEmpty())
        refreshFavorites()
        Toast.makeText(this,if(remove) "Removed from $name" else "Added to $name",Toast.LENGTH_SHORT).show()
    }
    val labels=names.map { if(word in library.list("group:$it")) "✓ $it" else it }
    MaterialAlertDialogBuilder(this).setTitle("Collections")
        .setItems((labels+"New collection…").toTypedArray()) { _,i ->
            if(i<names.size) toggle(names[i])
            else {
                val content=column(14)
                val field=content.field("Collection name","")
                val prompt=MaterialAlertDialogBuilder(this).setTitle("New collection").setView(content)
                    .setPositiveButton("Create",null).setNegativeButton("Cancel",null).show()
                prompt.getButton(-1).setOnClickListener {
                    val name=field.text.toString().trim()
                    if(name.isEmpty() || name in names) field.error="Use a new name"
                    else { prompt.dismiss(); toggle(name) }
                }
            }
        }.show()
}

internal fun Letterly.practice(words:List<String>) {
    if(words.isEmpty()) return
    val cards=words.shuffled()
    var index=0
    val body=column(18)
    val counter=body.label("",14,R.color.muted)
    val title=body.label("",24,bold=true)
    val definition=body.label("",17)
    val button=body.action("Reveal meaning",true) {}
    val dialog=MaterialAlertDialogBuilder(this).setTitle("Flashcards")
        .setView(android.widget.ScrollView(this).apply { addView(body) }).setNegativeButton("Close",null).show()
    var revealed=false
    fun display() {
        counter.text="${index+1} of ${cards.size}"
        title.text=cards[index]
        definition.text="What does this word mean?"
        button.text="Reveal meaning"
        revealed=false
        body.arrive()
    }
    display()
    button.setOnClickListener {
        if(revealed) {
            index++
            if(index==cards.size) dialog.dismiss() else display()
        } else lifecycleScope.launch {
            button.isEnabled=false
            val entry=vm.words.details(cards[index]).optJSONObject(0)
            definition.text=entry?.optJSONArray("senses")?.optJSONObject(0)?.optString("meaning")
                ?: "Spelling only"
            button.isEnabled=true
            revealed=true
            button.text=if(index==cards.lastIndex) "Finish" else "Next word"
        }
    }
}

internal fun Letterly.wordActions(word:String, listen:()->Unit) {
    val options=arrayOf("Listen offline","Copy word","Share word","Collections")
    MaterialAlertDialogBuilder(this).setTitle(word).setItems(options) { _,i ->
        when (i) {
            0 -> listen()
            1 -> getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("Word",word))
            2 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type="text/plain"
                putExtra(Intent.EXTRA_TEXT,word)
            },"Share word"))
            3 -> chooseGroup(word)
        }
    }.show()
}

/** One local voice per activity. Only an explicit tap ever submits speech. */
internal class OfflineSpeaker(private val host: Letterly) {
    private var engine: TextToSpeech? = null
    private var ready = false
    internal val preparedEngine: TextToSpeech? get() = engine?.takeIf { ready && !closed }
    private var closed = false
    private var pending: String? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var sequence = 0
    private val timeout = Runnable {
        if (pending != null) {
            pending = null
            unavailable()
        }
    }

    fun prepare() {
        if (engine != null || closed) return
        engine = TextToSpeech(host.applicationContext) { status ->
            main.post {
                val tts = engine ?: return@post
                host.lifecycleScope.launch {
                    val configured = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        if (status != TextToSpeech.SUCCESS) return@withContext false
                        val voice = tts.voices.orEmpty().filter {
                            it.locale.language == "en" && !it.isNetworkConnectionRequired &&
                                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                        }.minByOrNull { it.latency + if (it.locale.country == "US") 0 else 1 }
                        if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS) return@withContext false
                        // Loading the acoustic model can take seconds even after onInit.
                        // Synthesize a fixed sound to a private file, never to the speaker.
                        // The engine receives an open descriptor before the call returns.
                        try {
                            val sample = java.io.File.createTempFile("voice-", ".wav", host.cacheDir)
                            try {
                                tts.synthesizeToFile("a", android.os.Bundle(), sample, "warm")
                            } finally {
                                sample.delete()
                            }
                        } catch (_: java.io.IOException) {
                            // A full cache must not prevent normal speech.
                        }
                        true
                    }
                    if (closed || engine !== tts) return@launch
                    ready = configured
                    val requested = pending
                    pending = null
                    main.removeCallbacks(timeout)
                    if (!configured) {
                        tts.shutdown()
                        engine = null
                        if (requested != null) unavailable()
                    } else if (requested != null) speak(requested)
                }
            }
        }
    }

    fun speak(word: String) {
        prepare()
        if (!ready) {
            pending = word
            main.removeCallbacks(timeout)
            main.postDelayed(timeout, 2500)
            return
        }
        if (preparedEngine?.speak(word, TextToSpeech.QUEUE_FLUSH, null, "word-${++sequence}") != TextToSpeech.SUCCESS)
            unavailable()
    }

    fun stop() {
        main.removeCallbacks(timeout)
        pending = null
        if (ready && sequence != 0) engine?.stop()
    }

    fun close() {
        stop()
        closed = true
        engine?.shutdown()
        engine = null
    }

    private fun unavailable() {
        Toast.makeText(host,"Check the offline English voice in Android speech settings.",Toast.LENGTH_LONG).show()
    }
}
