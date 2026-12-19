package com.example.letterly

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import androidx.core.graphics.PathParser
import androidx.core.graphics.ColorUtils
import kotlin.math.sin

/** Pip carries a letter tile and writes with the nib at the end of the tail. */
class Pip @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    enum class Mood { HELLO, SOLVED, THINK, GUIDE, WINK }
    private var pose = Mood.HELLO
    private var t = 1f
    private var motion: ValueAnimator? = null
    private var startOnAttach = false
    // Use the same adjusted accent as the rest of Play. Keep the face light
    // in night mode and the ink dark, even for near-white and black themes.
    private val accent = context.accent
    private fun tint(color: Int, fraction: Float) = ColorUtils.blendARGB(accent,color,fraction)
    private val ink = tint(0xff101323.toInt(),.80f)
    private val coat = tint(Tone.WHITE,.34f)
    private val vest = tint(ink,.22f)
    private val cream = tint(Tone.WHITE,.94f)
    private val tuft = tint(Tone.WHITE,.68f)
    private val blush = tint(0xffff98ad.toInt(),.83f)
    private val tile = accent
    private val tileInk = Tone.on(tile)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    // Static frames are also used by the notification and by render tests.
    internal fun poseAt(to: Mood, progress: Float) {
        motion?.cancel()
        startOnAttach = false
        pose = to
        t = progress.coerceIn(0f,1f)
        invalidate()
    }

    fun react(to: Mood) {
        motion?.cancel()
        pose = to
        t = 1f
        invalidate()
        startOnAttach = !isAttachedToWindow
        if (startOnAttach || !context.motion ||
            (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) return
        motion = ValueAnimator.ofFloat(0f,1f).apply {
            duration = when (to) {
                Mood.SOLVED -> 1280L
                Mood.THINK -> 1120L
                Mood.HELLO -> 1100L
                Mood.GUIDE -> 900L
                Mood.WINK -> 780L
            }
            interpolator = LinearInterpolator()
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (startOnAttach) react(pose)
    }

    override fun onDetachedFromWindow() {
        motion?.cancel()
        motion = null
        t = 1f
        super.onDetachedFromWindow()
    }

    private fun Canvas.shape(path: Path, color: Int, outline: Float = 0f) {
        pen.style = Paint.Style.FILL
        pen.color = color
        drawPath(path,pen)
        if (outline > 0) {
            pen.style = Paint.Style.STROKE
            pen.strokeWidth = outline
            pen.color = ink
            drawPath(path,pen)
        }
    }

    private fun Canvas.dot(x: Float,y: Float,r: Float,color: Int) {
        pen.style = Paint.Style.FILL
        pen.color = color
        drawCircle(x,y,r,pen)
    }

    override fun onDraw(canvas: Canvas) = with(canvas) {
        val scale = minOf(this@Pip.width,this@Pip.height)/144f
        val wave = sin(Math.PI*t).toFloat()
        // Crouch before takeoff, then follow the big hop with a smaller one.
        fun arc(begin: Float, end: Float): Float {
            val u = ((t-begin)/(end-begin)).coerceIn(0f,1f)
            return 4*u*(1-u)
        }
        val happy = pose == Mood.SOLVED
        val bounce = if (happy) arc(.13f,.58f) + .42f*arc(.64f,.94f) else 0f
        val squash = if (happy) arc(0f,.13f)+arc(.58f,.64f)*.64f+arc(.94f,1f)*.28f else 0f
        val guide = if (pose == Mood.GUIDE) wave else 0f
        val wink = pose == Mood.WINK && t in 0.24f..0.67f
        val curious = if (pose == Mood.THINK) wave else 0f
        val wag = sin(4*Math.PI*t).toFloat()*wave
        save()
        translate((this@Pip.width-144*scale)/2,(this@Pip.height-144*scale)/2)
        scale(scale,scale)
        pen.style = Paint.Style.FILL
        pen.color = ColorUtils.setAlphaComponent(ink,40)
        drawOval(20f+8*bounce,127f,123f-8*bounce,137f,pen)
        translate(0f,-11*bounce)
        scale(1f+.045f*squash,1f-.085f*squash,62f,130f)
        save()
        rotate(-13f*wag,88f,119f)
        shape(tail,coat,3f)
        shape(tip,ink)
        dot(118f,82f,3.1f,cream)
        pen.strokeWidth=1.8f
        drawLine(118f,81f,130f,62f,pen)
        restore()
        shape(body,vest,3f)
        shape(bib,cream)
        shape(feet,ink)

        save()
        rotate(10*curious-5*wag+6*guide,60f,81f)
        translate(0f,guide*3f - wave*1.6f)
        shape(head,coat,3.2f)
        shape(ears,ink)
        shape(innerEar,blush)
        shape(cheeks,cream)
        shape(forelock,tuft)
        val blink = t in 0.39f..0.47f
        for (x in eyes) {
            val dx = if (x < 60f) -7f else 7f
            pen.style = Paint.Style.FILL
            pen.color=blush
            drawOval(x+dx-7f,73f,x+dx+7f,80f,pen)
            if ((blink && pose != Mood.WINK) || (wink && x>60) || bounce>.64f) {
                pen.color=ink
                pen.strokeWidth=3.7f
                pen.style=Paint.Style.STROKE
                drawArc(x-8f,61f,x+8f,76f,195f,150f,false,pen)
            } else {
                val pupil = x + curious*3f + guide*2.4f
                save()
                translate(0f,2.8f*guide - 1.6f*curious)
                dot(pupil,63f,9.5f,ink)
                dot(pupil,67.3f,4.1f,vest)
                dot(pupil-2.8f,59.4f,3.2f,Tone.WHITE)
                dot(pupil+3.1f,66.5f,1.45f,cream)
                restore()
            }
        }
        shape(nose,ink)
        pen.style=Paint.Style.STROKE
        pen.strokeWidth=2.7f
        drawPath(if (pose==Mood.THINK) thoughtful else smile,pen)
        if (bounce>.27f || wink || (pose == Mood.HELLO && wave>.46f)) {
            shape(laugh,ink)
            shape(tongue,blush)
        }
        if (curious>.4f) {
            pen.color=ink
            pen.style=Paint.Style.STROKE
            drawArc(75f,46f,87f,51f,205f,130f,false,pen)
        }
        restore()

        save()
        translate(0f,4f-4*bounce)
        rotate(-10f+6f*wag,61f,108f)
        pen.style=Paint.Style.FILL
        pen.color=ink
        drawRoundRect(39f,86f,85f,132f,10f,10f,pen)
        pen.color=cream
        drawRoundRect(42f,89f,82f,127f,8f,8f,pen)
        pen.color=tile
        drawRoundRect(44f,91f,80f,124f,6f,6f,pen)
        shape(letter,tileInk)
        restore()
        dot(40f,112f-4*bounce,8f,ink)
        dot(40f,111f-4*bounce,5.5f,cream)
        save()
        val hello = if (pose==Mood.HELLO || pose==Mood.WINK) wave else 0f
        rotate(22*wag,88f,108f)
        val pawX=86f+11*hello + guide*19f + curious*2f
        val pawY=110f-23*hello-12*bounce-14*guide-18*curious
        dot(pawX,pawY,8.5f,ink)
        dot(pawX,pawY-1,6f,cream)
        if (hello > .25f) dot(pawX,pawY-1,2.7f,blush)
        restore()
        if (guide>0f || curious>0f) {
            save()
            translate(133f,29f-4*wave)
            scale(wave,wave)
            pen.color=accent
            pen.textSize=25f
            pen.isFakeBoldText=true
            drawText(if(guide>0f) "!" else "?",-7f,9f,pen)
            restore()
        }
        if (bounce>0f) {
            save()
            translate(123f,49f-10*bounce)
            scale(bounce,bounce)
            shape(star,accent)
            translate(-11f,-12f)
            scale(.5f,.5f)
            shape(star,coat)
            restore()
        }
        restore()
    }

    private companion object {
        val eyes=floatArrayOf(39f,81f)
        fun path(s:String):Path = requireNotNull(PathParser.createPathFromPathData(s))
        val tail=path("M79 116 Q100 110 99 97 C96 71 119 72 131 59 C128 76 143 95 123 116 Q108 133 79 125 Z")
        val tip=path("M99 93 C98 72 119 72 131 59 Q131 75 133 87 L124 95 L119 90 L111 100 L108 91 Z")
        val body=path("M26 117 Q27 85 44 75 L79 75 Q100 87 102 120 Q88 136 39 130 Z")
        val bib=path("M38 88 Q59 126 86 88 Z")
        val feet=path("M26 117 Q20 134 44 131 L47 121 Z M79 122 L82 132 Q107 134 102 118 Z")
        val head=path("M12 56 C9 42 6 15 17 16 Q28 16 43 32 Q49 30 55 30 L52 24 Q60 24 65 29 L70 24 L69 30 L77 32 C97 10 109 11 110 26 Q112 36 108 55 C119 75 108 98 63 99 Q9 100 9 71 Q8 62 12 56 Z")
        val ears=path("M18 46 L15 22 Q21 17 37 36 Z M83 36 Q100 17 105 22 L102 46 Z")
        val innerEar=path("M21 44 L20 28 L32 37 Z M89 37 L101 28 L99 44 Z")
        val cheeks=path("M12 70 C24 70 20 47 36 47 Q49 45 60 63 Q71 45 84 47 C100 47 96 70 108 70 C106 104 13 106 12 70 Z")
        val forelock=path("M49 37 Q56 37 60 42 Q64 37 71 37 L60 50 Z")
        val nose=path("M55 70 Q54 67 60 67 Q66 67 65 70 L62 73 Q60 75 58 73 Z")
        val smile=path("M51 77 Q55 83 60 77 Q65 83 69 77")
        val thoughtful=path("M57 80 Q60 78 64 80")
        val laugh=path("M51 77 Q60 83 69 77 Q60 97 51 77")
        val tongue=path("M56 83 Q60 80 64 83 Q60 87 56 83 Z")
        val letter=path("M53 95 L60 95 L60 111 L72 111 L72 118 L53 118 Z")
        val star=path("M0 -12 Q2 -2 11 0 Q2 2 0 12 Q-2 2 -11 0 Q-2 -2 0 -12 Z")
    }
}

internal fun LinearLayout.pip(size: Int, mood: Pip.Mood) = Pip(context).also {
    addView(it,LinearLayout.LayoutParams(context.dp(size),context.dp(size)))
    it.react(mood)
}
