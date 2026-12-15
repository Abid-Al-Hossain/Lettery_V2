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
    private val total = matches.page.total
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val windows = LruCache<Int,List<String>>(6)
    private val loading = mutableMapOf<Int,Job>()
    private val failed = mutableSetOf<Int>()
    init { windows.put(0,matches.page.rows) }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val label = view.findViewById<TextView>(R.id.word).apply { letterFont(true) }
        val loading = view.findViewById<LogoLoader>(R.id.waiting)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_word,parent,false))

    override fun getItemCount() = total

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val size = WordRepository.PAGE
        val start = position - position % size
        val word = windows.get(start)?.getOrNull(position-start)
        val retry = start in failed
        holder.loading.visibility = if (word == null && !retry) View.VISIBLE else View.GONE
        holder.label.text = word ?: if (retry) "Tap to retry" else ""
        if (word != null && (position < 12 || holder.itemView.isAttachedToWindow))
            holder.itemView.arrive(if (position < 12) 40L * position else 0L)
        else {
            holder.itemView.animate().cancel()
            holder.itemView.alpha = 1f
            holder.itemView.translationY = 0f
        }
        holder.itemView.setOnClickListener {
            if (word != null) open(word)
            else if (failed.remove(start)) request(start)
        }
        if (word == null && !retry) request(start)
        if (position-start >= size-20) request(start+size)
        if (position-start < 12) request(start-size)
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
                loading.remove(start)
            }
            notifyItemRangeChanged(start,minOf(WordRepository.PAGE,total-start))
        }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        scope.cancel()
        super.onDetachedFromRecyclerView(recyclerView)
    }
}
