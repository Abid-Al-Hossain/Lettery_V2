package com.example.letterly

import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Expose one continuous list. Only the visible neighbourhood is kept in memory. */
class WordAdapter(
    private val repository: WordRepository,
    matches: Screen.Matches,
    private val open: (String) -> Unit
) : RecyclerView.Adapter<WordAdapter.Holder>() {
    private val plan = Matcher.compile(matches.query)
    private var total = matches.page.total
    private val firstRows = matches.page.rows
    fun finishCount(page: Results): Boolean {
        if (page.rows !== firstRows || page.counting || page.total < total) return false
        val start = total
        total = page.total
        if (total > start) notifyItemRangeInserted(start,total-start)
        return true
    }
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val windows = LruCache<Int,List<String>>(6)
    private val loading = mutableMapOf<Int,Job>()
    private val failed = mutableSetOf<Int>()
    init { windows.put(0,matches.page.rows) }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val label = view.findViewById<TextView>(R.id.word).apply { letterFont(true) }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_word,parent,false))

    override fun getItemCount() = total

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val size = WordRepository.PAGE
        val start = position - position % size
        val word = windows.get(start)?.getOrNull(position-start)
        val retry = start in failed
        holder.itemView.visibility = if (word == null && !retry) View.INVISIBLE else View.VISIBLE
        holder.label.text = word ?: if (retry) "Tap to retry" else ""
        // Recycled and jumped-to rows must be immediately readable.
        holder.itemView.setOnClickListener {
            if (word != null) open(word)
            else if (failed.remove(start)) request(start)
        }
        if (word == null && !retry) {
            loading.keys.filter { kotlin.math.abs(it-start) > size*2 }.forEach {
                loading.remove(it)?.cancel()
            }
            request(start)
        }
        if (position-start >= size-36) request(start+size)
        if (position-start < 36) request(start-size)
    }

    private var jump: Job? = null

    fun cancelJump() {
        jump?.cancel()
        jump = null
    }

    // Keep the current rows on screen while a distant window is being read.
    // Only the most recent gesture may move the viewport.
    fun jumpTo(position: Int, capacity: Int, land: () -> Unit) {
        cancelJump()
        val size = WordRepository.PAGE
        val first = position.coerceAtMost((total - capacity).coerceAtLeast(0))
        val last = (position + capacity - 1).coerceAtMost(total - 1)
        val starts = (first / size .. last / size).map { it * size }
        loading.keys.filter { it !in starts && kotlin.math.abs(it-position) > 2*size }
            .forEach { loading.remove(it)?.cancel() }
        if (starts.all { windows.get(it) != null }) {
            land()
            return
        }
        jump = scope.launch {
            for (start in starts) request(start)
            for (start in starts) loading[start]?.join()
            land()
        }
    }

    private fun request(start: Int) {
        if (start !in 0 until total || start in loading || start in failed || windows.get(start) != null) return
        loading[start] = scope.launch {
            try {
                val data = repository.page(plan,start,total)
                windows.put(start,data.rows)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed.add(start)
            } finally {
                if (loading[start] === coroutineContext[Job]) loading.remove(start)
            }
            notifyItemRangeChanged(start,minOf(WordRepository.PAGE,total-start))
        }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        scope.cancel()
        super.onDetachedFromRecyclerView(recyclerView)
    }
}
