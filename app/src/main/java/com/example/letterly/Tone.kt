package com.example.letterly

import kotlin.math.*

/** OKLCH -> OKLab -> linear sRGB, reducing chroma at a fixed lightness and hue. */
internal object Tone {
    private fun gamma(c:Double)=if(c<=0.0031308) 12.92*c else 1.055*c.pow(1.0/2.4)-0.055
    private fun linear(c:Double)=if(c<=0.04045) c/12.92 else ((c+0.055)/1.055).pow(2.4)
    private fun cube(c:Double)=c*c*c
    fun rgb(h:Int,c:Int,l:Int):Int {
        val angle=Math.toRadians(h.toDouble())
        val light=l/100.0
        fun render(chroma:Double):Int? {
            val a=chroma*cos(angle)
            val b=chroma*sin(angle)
            val x=cube(light+0.3963377774*a+0.2158037573*b)
            val y=cube(light-0.1055613458*a-0.0638541728*b)
            val z=cube(light-0.0894841775*a-1.2914855480*b)
            val r=4.0767416621*x-3.3077115913*y+0.2309699292*z
            val g=-1.2684380046*x+2.6097574011*y-0.3413193965*z
            val blue=-0.0041960863*x-0.7034186147*y+1.7076147010*z
            if(minOf(r,g,blue)<-0.000001 || maxOf(r,g,blue)>1.000001) return null
            fun channel(v:Double)=(gamma(v)*255).roundToInt().coerceIn(0,255)
            return 0xff000000.toInt() or (channel(r) shl 16) or (channel(g) shl 8) or channel(blue)
        }
        var hi=c/100.0
        render(hi)?.let { return it }
        var lo=0.0
        repeat(10) {
            val mid=(lo+hi)/2
            if(render(mid)==null) hi=mid else lo=mid
        }
        return requireNotNull(render(lo))
    }
    private fun y(color:Int):Double {
        fun channel(n:Int)=linear(((color ushr n) and 255)/255.0)
        return 0.2126*channel(16)+0.7152*channel(8)+0.0722*channel(0)
    }
    fun contrast(fg:Int,bg:Int):Double {
        val a=y(fg)
        val b=y(bg)
        return (max(a,b)+0.05)/(min(a,b)+0.05)
    }
    const val BLACK=-16777216
    const val WHITE=-1
    fun on(fill:Int)=if(contrast(BLACK,fill)>contrast(WHITE,fill)) BLACK else WHITE
    fun legible(color:Int,surfaces:List<Int>,fallback:Int):Int {
        for(step in 0..100) {
            fun mix(n:Int)=(((color ushr n and 255)*(100-step)+(fallback ushr n and 255)*step)+50)/100
            val candidate=BLACK or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
            if(surfaces.all { contrast(candidate,it)>=4.5 }) return candidate
        }
        return fallback
    }
}
