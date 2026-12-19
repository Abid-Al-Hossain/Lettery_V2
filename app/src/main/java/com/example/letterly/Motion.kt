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

internal enum class MotionStyle(val title: String) {
    RISE("Soft rise"), CUBIC("Cubic"), CIRCLE("Circular reveal"), SLIDE("Slide"),
    FADE("Fade in and out"), ZOOM("Gentle zoom"), SPRING("Spring")
}

internal val Context.transitionStyle get() = MotionStyle.entries.getOrNull(look.getInt("animation",0)) ?: MotionStyle.RISE

internal fun View.arrive(delay: Long = 0, style: MotionStyle = context.transitionStyle, direction: Int = 1) {
    animate().cancel()
    (getTag(R.id.reveal_animation) as? android.animation.Animator)?.cancel()
    setTag(R.id.reveal_animation,null)
    alpha = 1f
    translationX = 0f
    translationY = 0f
    scaleX = 1f
    scaleY = 1f
    if (!context.motion) return
    val curve = when (style) {
        MotionStyle.CUBIC -> PathInterpolator(.2f,.8f,.2f,1f)
        MotionStyle.SPRING -> android.view.animation.OvershootInterpolator(1.1f)
        else -> ease()
    }
    when (style) {
        MotionStyle.RISE -> translationY = context.dp(12).toFloat()
        MotionStyle.CUBIC -> translationY = context.dp(24).toFloat()
        MotionStyle.SLIDE -> translationX = context.dp(36).toFloat()*direction
        MotionStyle.SPRING, MotionStyle.ZOOM -> { scaleX = .93f; scaleY = .93f }
        MotionStyle.FADE -> Unit
        MotionStyle.CIRCLE -> {
            val token = Any()
            setTag(R.id.reveal_animation,token)
            androidx.core.view.OneShotPreDrawListener.add(this) {
                if (getTag(R.id.reveal_animation) === token && isAttachedToWindow && width>0 && height>0) {
                    val radius = kotlin.math.hypot(width.toDouble(),height.toDouble()).toFloat()*.51f+2f
                    val anim = android.view.ViewAnimationUtils.createCircularReveal(this,width/2,height/2,0f,radius)
                    setTag(R.id.reveal_animation,anim)
                    anim.interpolator = curve
                    anim.duration = 330
                    anim.start()
                }
            }
            return
        }
    }
    alpha = if (style == MotionStyle.FADE) 0f else .48f
    animate().alpha(1f).translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
        .setDuration(if (style==MotionStyle.SPRING) 390 else 275)
        .setStartDelay(delay).setInterpolator(curve).start()
}

internal fun ViewGroup.flowChange() {
    if (isLaidOut && context.motion) {
        val changes = TransitionSet().addTransition(ChangeBounds()).addTransition(Fade())
        changes.duration = 300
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
