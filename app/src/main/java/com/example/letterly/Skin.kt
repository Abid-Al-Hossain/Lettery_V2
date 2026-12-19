package com.example.letterly

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.*
import android.view.*
import android.widget.*
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import java.io.File
import kotlin.math.*

internal data class Skin(val hue:Int=-1,val chroma:Int=16,val light:Int=56,val gradient:Boolean=false,
                         val black:Boolean=false,val radius:Int=15,val photo:String="",val opacity:Int=30) {
    val custom get()=hue>=0
    val fill by lazy { Tone.rgb(maxOf(hue,0),chroma,light) }
    val bar by lazy { Tone.legible(fill,listOf(Color.WHITE),Color.BLACK) }
    private val dark by lazy { Tone.legible(fill,listOf(0xff101a24.toInt(),0xff1b2a39.toInt(),0xff2b4661.toInt(),0xff08233c.toInt()),Color.WHITE) }
    private val pale by lazy { Tone.legible(fill,listOf(0xfff4f7fc.toInt(),Color.WHITE,0xffdceaff.toInt()),Color.BLACK) }
    fun accent(context:Context)=if(context.getColor(R.color.on_accent)==Color.WHITE) pale else dark
    fun code()=listOf(hue,chroma,light,gradient,black,radius,photo,opacity).joinToString(",")
    companion object {
        fun parse(value:String?):Skin {
            if(value.isNullOrBlank()) return Skin()
            val a=value.split(',')
            require(a.size==8)
            return Skin(a[0].toInt(),a[1].toInt(),a[2].toInt(),a[3].toBooleanStrict(),a[4].toBooleanStrict(),
                a[5].toInt(),a[6],a[7].toInt()).apply {
                require(hue in -1..359 && chroma in 0..36 && light in 0..100 && radius in 0..28 && opacity in 0..100)
                require(photo.isEmpty() || photo.matches(Regex("[a-f0-9-]{36}")))
            }
        }
    }
}

internal class PreviewTheme(base:Context,val skin:Skin):androidx.appcompat.view.ContextThemeWrapper(base,R.style.Theme_Letterly)
private var cached:Pair<String,Skin>?=null
internal val Context.skin:Skin get() {
    if(this is PreviewTheme) return this.skin
    val encoded=look.getString("skin","").orEmpty()
    cached?.let { if(it.first==encoded) return it.second }
    return Skin.parse(encoded).also { cached=encoded to it }
}

internal fun MaterialButton.paintSkin(design:Skin,primary:Boolean,theme:Context=context) {
    cornerRadius=context.dp(design.radius)
    if(!design.custom) return
    val ink=design.accent(theme)
    val textColor=if(primary) Tone.on(design.fill) else ink
    if(primary) {
        backgroundTintList=ColorStateList.valueOf(design.fill)
        strokeWidth=context.dp(1)
    }
    strokeColor=ColorStateList.valueOf(ink)
    iconTint=ColorStateList.valueOf(textColor)
    setTextColor(textColor)
    rippleColor=ColorStateList.valueOf(ColorUtils.setAlphaComponent(textColor,36))
}

internal fun Context.photoFile(id:String)=File(noBackupFilesDir,"wall-$id.jpg")

private val wallpapers=android.util.LruCache<String,Bitmap>(2)
internal fun Context.header(design:Skin=skin):Drawable {
    if(design.photo.isNotEmpty()) {
        val image=wallpapers.get(design.photo) ?: BitmapFactory.decodeFile(photoFile(design.photo).path)?.also { wallpapers.put(design.photo,it) }
        if(image!=null) {
            // A white photograph under this scrim still gives white labels at least 4.5:1.
            val strength=design.opacity*112/100
            return LayerDrawable(arrayOf(BitmapDrawable(resources,image).apply { gravity=Gravity.FILL },
                ColorDrawable(Color.argb(255-strength,0,0,0))))
        }
    }
    if(!design.gradient || !design.custom) return ColorDrawable(barColor)
    val other=Tone.legible(Tone.rgb((design.hue+55)%360,design.chroma,design.light),listOf(Color.WHITE),Color.BLACK)
    return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,intArrayOf(design.bar,other))
}

/** Hue around the circle, chroma along its radius. The slider pair is a keyboard alternative. */
internal class HueWheel(context:Context,private val onPick:(Int,Int)->Unit):View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val disk=Bitmap.createBitmap(156,156,Bitmap.Config.ARGB_8888)
    var hue=0
    var chroma=0
    init {
        contentDescription="OKLCH colour wheel. Hue and chroma sliders below."
        isClickable=true
        for(y in 0..155) for(x in 0..155) {
            val radius=hypot(x-77.5,y-77.5)
            if(radius>77.5) continue
            disk.setPixel(x,y,Tone.rgb(angle(x-77.5,y-77.5),(36*radius/77.5).toInt(),68))
        }
    }
    private fun angle(x:Double,y:Double)=(Math.toDegrees(atan2(y,x)).roundToInt()+360)%360
    override fun onDraw(canvas:Canvas) {
        canvas.drawBitmap(disk,null,Rect(0,0,width,height),null)
        val theta=Math.toRadians(hue.toDouble())
        val r=width/2f
        val x=r+(cos(theta)*r*chroma/36).toFloat()
        val y=r+(sin(theta)*r*chroma/36).toFloat()
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=context.dp(4).toFloat()
        paint.color=Color.BLACK
        canvas.drawCircle(x,y,context.dp(8).toFloat(),paint)
        paint.strokeWidth=context.dp(2).toFloat()
        paint.color=Color.WHITE
        canvas.drawCircle(x,y,context.dp(8).toFloat(),paint)
    }
    override fun performClick():Boolean { super.performClick();return true }
    override fun onTouchEvent(event:MotionEvent):Boolean {
        val x=event.x-width/2.0
        val y=event.y-height/2.0
        parent.requestDisallowInterceptTouchEvent(event.actionMasked!=MotionEvent.ACTION_UP && event.actionMasked!=MotionEvent.ACTION_CANCEL)
        if(event.actionMasked!=MotionEvent.ACTION_CANCEL) onPick(angle(x,y),(72*hypot(x,y)/width).roundToInt().coerceIn(0,36))
        if(event.actionMasked==MotionEvent.ACTION_UP) performClick()
        return true
    }
}
