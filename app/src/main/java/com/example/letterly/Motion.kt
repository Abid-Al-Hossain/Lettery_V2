package com.example.letterly

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.transition.*
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatImageView

internal val Context.motion get() = !look.getBoolean("reduce",false) &&
    (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())

internal fun ease() = PathInterpolator(0.22f,0.05f,0.18f,1f)

internal fun View.arrive(delay: Long = 0) {
    animate().cancel()
    val enabled = context.motion
    alpha = if (enabled) 0f else 1f
    translationY = if (enabled) context.dp(20).toFloat() else 0f
    if (enabled) animate().alpha(1f).translationY(0f).setDuration(540)
        .setStartDelay(delay).setInterpolator(ease()).start()
}

internal fun ViewGroup.flowChange() {
    if (isLaidOut && context.motion) {
        val changes = TransitionSet().addTransition(ChangeBounds()).addTransition(Fade())
        changes.duration = 540
        changes.interpolator = ease()
        TransitionManager.beginDelayedTransition(this,changes)
    }
}

class LogoLoader @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    AppCompatImageView(context,attrs) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = context.accent
    }
    private var spin: ValueAnimator? = null
    private var phase = 0f
    private var progress = -1f
    private var fill: ValueAnimator? = null

    fun progressTo(percent: Int) {
        val end = percent.coerceIn(0,100)/100f
        fill?.cancel()
        if (!context.motion || !isAttachedToWindow) {
            progress = end
            invalidate()
            return
        }
        fill = ValueAnimator.ofFloat(progress.coerceAtLeast(0f),end).apply {
            duration = 320
            interpolator = ease()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    init {
        setImageResource(R.mipmap.ic_launcher_round)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        val edge = minOf(w,h)
        pen.strokeWidth = edge * 0.04f
        val inset = edge / 7
        setPadding(inset,inset,inset,inset)
    }

    override fun onDraw(canvas: Canvas) {
        val r = pen.strokeWidth
        val moving = spin != null
        val pulse = if (moving) (1f - kotlin.math.cos(phase * 2f * Math.PI).toFloat()) * 0.5f else 0f
        pen.alpha = 44
        canvas.drawArc(r,r,width-r,height-r,0f,360f,false,pen)
        pen.alpha = 255
        val fraction = if (progress >= 0f) progress else if (moving) pulse else 1f
        canvas.drawArc(r,r,width-r,height-r,-90f,360f*fraction,false,pen)
        canvas.save()
        val scale = 1f - 0.09f * pulse
        canvas.scale(scale,scale,width/2f,height/2f)
        drawable?.alpha = (255 - 112 * pulse).toInt()
        super.onDraw(canvas)
        canvas.restore()
    }

    private fun sync() {
        if (!isAttachedToWindow || !isShown || windowVisibility != VISIBLE || !context.motion) {
            spin?.cancel()
            spin = null
        } else if (spin == null) {
            spin = ValueAnimator.ofFloat(0f,1f).apply {
                duration = 4600
                repeatCount = ValueAnimator.INFINITE
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener { phase = it.animatedFraction; invalidate() }
                start()
            }
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); sync() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView,visibility)
        sync()
    }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        sync()
    }
    override fun onDetachedFromWindow() {
        fill?.cancel()
        spin?.cancel()
        spin = null
        super.onDetachedFromWindow()
    }
}

internal fun LinearLayout.loader(edge: Int) = LogoLoader(context).also {
    addView(it,LinearLayout.LayoutParams(context.dp(edge),context.dp(edge)))
}
