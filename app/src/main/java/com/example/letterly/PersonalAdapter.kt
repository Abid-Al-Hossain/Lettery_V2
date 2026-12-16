package com.example.letterly

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

internal class PersonalRow(context: Context) : LinearLayout(context) {
    private val title = label("", 17, bold = true).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
        minHeight = context.dp(48)
        setPaddingRelative(context.dp(14), context.dp(6), context.dp(6), context.dp(6))
        setBackgroundResource(android.R.drawable.list_selector_background)
        layoutParams = LayoutParams(0, -2, 1f)
    }

    private fun icon(drawable: Int) = ImageButton(context).apply {
        setImageResource(drawable)
        setColorFilter(context.accent)
        setBackgroundResource(android.R.drawable.list_selector_background)
        this@PersonalRow.addView(this, LayoutParams(context.dp(48), context.dp(48)))
    }
    private val pencil = icon(R.drawable.ic_edit_entry)
    private val trash = icon(R.drawable.ic_delete_entry)

    init {
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            setColor(context.getColor(R.color.surface))
            setStroke(context.dp(1), context.getColor(R.color.line))
            cornerRadius = context.dp(14).toFloat()
        }
        clipToOutline = true
    }

    fun bind(word: String, open: (String)->Unit, edit: (String)->Unit, delete: (String)->Unit) {
        title.text = word
        title.setOnClickListener { open(word) }
        pencil.contentDescription = "Edit $word"
        pencil.setOnClickListener { edit(word) }
        trash.contentDescription = "Delete $word"
        trash.setOnClickListener { delete(word) }
    }
}

internal class PersonalAdapter(
    private val open: (String)->Unit,
    private val edit: (String)->Unit,
    private val delete: (String)->Unit
) : ListAdapter<String, PersonalAdapter.Holder>(object : DiffUtil.ItemCallback<String>() {
    override fun areItemsTheSame(oldItem: String, newItem: String) = oldItem == newItem
    override fun areContentsTheSame(oldItem: String, newItem: String) = oldItem == newItem
}) {
    class Holder(val row: PersonalRow) : RecyclerView.ViewHolder(row)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val gap = parent.context.dp(6)
        return Holder(PersonalRow(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(gap, 0, gap, gap) }
        })
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.row.bind(getItem(position), open, edit, delete)
    }
}