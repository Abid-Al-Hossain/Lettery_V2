package com.example.letterly

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageButton
import androidx.core.view.isVisible
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.roundToInt

/** Maps position to grid rows, independent of the number of columns or loaded windows. */
class ResultRail(context: Context, attrs: AttributeSet) : View(context,attrs) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private lateinit var list: RecyclerView
    private val grid get() = list.layoutManager as GridLayoutManager
    private val size get() = list.adapter?.itemCount ?: 0
    private val inset get() = minOf(context.dp(20).toFloat(),height/4f)
    private var dragOffset = 0f
    private var fraction = 0f

    private lateinit var shortcut: ImageButton
    private var adapter: RecyclerView.Adapter<*>? = null
    private var direction = 0
    private var shown = 0
    private val hide = Runnable { direction = 0; show(0) }

    fun bind(root: View) {
        list = root.findViewById(R.id.words)
        shortcut = root.findViewById(R.id.jumpResult)
        shortcut.setColorFilter(context.accent)
        shortcut.setOnClickListener { seek(if (shown > 0) 1f else 0f) }
        list.isVerticalScrollBarEnabled = false
        list.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> scheduleUpdate() }
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(view: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) {
                    (list.adapter as? WordAdapter)?.cancelJump()
                }
            }

            override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
                if (dy != 0) direction = dy.compareTo(0)
                scheduleUpdate()
            }
        })
    }

    // Place the shortcut over the gutter between the two rightmost columns.
    // A single-column result keeps its text centred, so use the trailing corner.
    private fun alignShortcut() {
        val content = list.width - list.paddingLeft - list.paddingRight
        val fromEnd = if (grid.spanCount > 1) list.paddingEnd + content / grid.spanCount
            else context.dp(44)
        val shift = list.width / 2f - fromEnd
        shortcut.translationX = if (layoutDirection == LAYOUT_DIRECTION_RTL) -shift else shift
    }

    // Change sibling visibility outside RecyclerView's layout pass.
    private var scheduled = false
    private fun scheduleUpdate() {
        if (scheduled) return
        scheduled = true
        list.postOnAnimation {
            scheduled = false
            if (adapter !== list.adapter) {
                adapter = list.adapter
                direction = 0
            }
            val above = list.canScrollVertically(-1)
            val below = list.canScrollVertically(1)
            isVisible = size > 0 && list.height > 0 && (above || below)
            alignShortcut()
            val room = isVisible && list.height >= context.dp(76) && !isPressed
            val canJump = (direction > 0 && below) || (direction < 0 && above)
            show(if (room && canJump) direction else 0)
            if (!isPressed) {
                val first = grid.findFirstVisibleItemPosition().coerceAtLeast(0)
                fraction = when {
                    !above -> 0f
                    !below -> 1f
                    else -> (first.toFloat() / maxStart()).coerceIn(0f,1f)
                }
            }
            invalidate()
        }
    }

    private fun show(next: Int) {
        removeCallbacks(hide)
        if (next != 0) postDelayed(hide, 1800)
        if (shown == next) return
        shortcut.animate().cancel()
        shortcut.isEnabled = next != 0
        if (next == 0) {
            shortcut.animate().alpha(0f).setDuration(140).withEndAction {
                if (shown == 0) shortcut.visibility = INVISIBLE
            }.start()
        } else {
            shortcut.contentDescription = context.getString(if (next > 0) R.string.last_result else R.string.first_result)
            // Rotate only the image so accessibility and touch bounds stay fixed.
            shortcut.setImageResource(if (next > 0) R.drawable.ic_jump else R.drawable.ic_jump_up)
            shortcut.visibility = VISIBLE
            if (shown == 0) {
                shortcut.alpha = 0f
                shortcut.scaleX = 0.88f
                shortcut.scaleY = 0.88f
                shortcut.translationY = context.dp(4).toFloat()
            }
            shortcut.animate().alpha(1f)
                .scaleX(1f).scaleY(1f).translationY(0f).setDuration(180).start()
        }
        shown = next
    }

    private fun maxStart(): Int {
        val visible = grid.findLastVisibleItemPosition() - grid.findFirstVisibleItemPosition() + 1
        return (size - visible).coerceAtLeast(1)
    }

    private fun seek(value: Float) {
        if (size == 0) return
        list.stopScroll()
        val target = value.coerceIn(0f,1f)
        if (target != fraction) direction = target.compareTo(fraction)
        fraction = target
        val columns = grid.spanCount
        val row = if (target == 1f) (size-1)/columns else (target * maxStart() / columns).roundToInt()
        val position = (row * columns).coerceAtMost(size-1)
        val land = { grid.scrollToPositionWithOffset(position,0) }
        val words = list.adapter as? WordAdapter
        if (words == null) land()
        else words.jumpTo(position,(list.height/context.dp(60)+3)*columns,land)
        invalidate()
    }

    private fun thumb() = inset + fraction * (height - 2*inset)

    override fun onDraw(canvas: Canvas) {
        val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) context.dp(7).toFloat()
            else width - context.dp(7).toFloat()
        val half = inset * 0.65f
        pen.color = context.getColor(R.color.line)
        pen.alpha = if (isPressed) 255 else 135
        pen.strokeWidth = context.dp(if (isPressed) 2 else 1).toFloat()
        canvas.drawLine(x,inset-half,x,height-inset+half,pen)
        pen.color = context.accent
        pen.alpha = if (isPressed) 255 else 185
        pen.strokeWidth = context.dp(if (isPressed) 6 else 3).toFloat()
        canvas.drawLine(x,thumb()-half,x,thumb()+half,pen)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                isPressed = true
                dragOffset = (event.y-thumb()).takeIf { abs(it) < inset } ?: 0f
            }
            MotionEvent.ACTION_CANCEL -> { finish(); return true }
        }
        seek(when {
            event.y <= inset -> 0f
            event.y >= height - inset -> 1f
            else -> (event.y - dragOffset - inset) / (height - 2*inset).coerceAtLeast(1f)
        })
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            performClick()
            finish()
        }
        return true
    }

    private fun finish() {
        isPressed = false
        parent.requestDisallowInterceptTouchEvent(false)
        scheduleUpdate()
        invalidate()
    }

    override fun performClick(): Boolean {
        super.performClick()
        if (!isPressed) seek(fraction + 0.1f)
        return true
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.SeekBar"
        info.rangeInfo = AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT,0f,1f,fraction)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: android.os.Bundle?): Boolean {
        when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> seek(fraction+0.1f)
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> seek(fraction-0.1f)
            else -> return super.performAccessibilityAction(action,arguments)
        }
        return true
    }
}
