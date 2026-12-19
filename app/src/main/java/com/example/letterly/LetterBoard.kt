package com.example.letterly

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.min

/** A non-interactive diagram. The answer field remains the single input for the keyboard and accessibility. */
internal class LetterBoard(context:Context,private val widthInLetters:Int):View(context) {
    private var rows=listOf<String>()
    private var crossing=-1
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    private val frame=RectF()
    private val line=context.getColor(R.color.line)
    private val surface=context.getColor(R.color.surface)
    private val ink=context.getColor(R.color.ink)
    private val accent=context.accent
    private val soft=context.getColor(R.color.soft)
    private val tile=context.dp(38).toFloat()
    fun show(lines:List<String>,shared:Int=-1) {
        crossing=shared
        rows=lines
        contentDescription=if(shared>=0) "Across $widthInLetters letters and down ${lines.size} letters. They meet at positions ${shared%widthInLetters+1} and ${shared/widthInLetters+1}."
            else lines.joinToString(", ") { it.replace("_"," blank ") }
        requestLayout()
        invalidate()
    }

    override fun onMeasure(w:Int,h:Int) {
        val width=MeasureSpec.getSize(w)
        val step=min(tile,width.toFloat()/widthInLetters)
        setMeasuredDimension(width,(step*rows.size).toInt())
    }
    override fun onDraw(canvas:Canvas) {
        val size=min(tile,width.toFloat()/widthInLetters)
        val start=(width-size*widthInLetters)/2
        val margin=size*0.06f
        pen.textSize=size*0.53f
        pen.textAlign=Paint.Align.CENTER
        pen.isFakeBoldText=true
        for((y,row) in rows.withIndex()) for((x,c) in row.withIndex()) {
            if(c==' ') continue
            val meet=y*widthInLetters+x==crossing
            frame.set(start+x*size+margin,y*size+margin,start+(x+1)*size-margin,(y+1)*size-margin)
            pen.style=Paint.Style.FILL
            pen.color=when { meet -> accent; c=='_' -> surface;else -> soft }
            canvas.drawRoundRect(frame,size*.18f,size*.18f,pen)
            pen.style=Paint.Style.STROKE
            pen.strokeWidth=context.dp(1).toFloat()
            pen.color=if(meet || c!='_') accent else line
            canvas.drawRoundRect(frame,size*.18f,size*.18f,pen)
            pen.style=Paint.Style.FILL
            pen.color=if(meet) Tone.on(accent) else ink
            if(c!='_') canvas.drawText(c.uppercase(),frame.centerX(),frame.centerY()-(pen.descent()+pen.ascent())/2,pen)
            else if(meet) canvas.drawCircle(frame.centerX(),frame.centerY(),size*.1f,pen)
        }
    }
}
