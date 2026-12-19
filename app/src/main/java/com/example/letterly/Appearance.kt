package com.example.letterly

import android.content.Context
import android.graphics.Typeface
import android.widget.*
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.MaterialColors

internal val Context.look get() = getSharedPreferences("appearance",0)
internal val Context.accent get() = skin.takeIf { it.custom }?.accent(this) ?: MaterialColors.getColor(this,androidx.appcompat.R.attr.colorPrimary,getColor(R.color.accent))
internal val Context.barColor get() = skin.takeIf { it.custom }?.bar ?: MaterialColors.getColor(this,R.attr.brandBar,0xff0959b3.toInt())

internal val palettes = linkedMapOf(
    "Ocean" to R.style.PaletteOcean,
    "Indigo" to R.style.PaletteIndigo,
    "Iris" to R.style.PaletteIris,
    "Plum" to R.style.PalettePlum,
    "Berry" to R.style.PaletteBerry,
    "Rose" to R.style.PaletteRose,
    "Brick" to R.style.PaletteBrick,
    "Copper" to R.style.PaletteCopper,
    "Honey" to R.style.PaletteHoney,
    "Olive" to R.style.PaletteOlive,
    "Forest" to R.style.PaletteForest,
    "Jade" to R.style.PaletteJade,
    "Teal" to R.style.PaletteTeal,
    "Lagoon" to R.style.PaletteLagoon,
    "Denim" to R.style.PaletteDenim,
    "Slate" to R.style.PaletteSlate,
    "Graphite" to R.style.PaletteGraphite,
    "Espresso" to R.style.PaletteEspresso
)
private val deviceFonts = linkedMapOf(
    "System" to "sans-serif", "Medium" to "sans-serif-medium",
    "Condensed" to "sans-serif-condensed", "Condensed medium" to "sans-serif-condensed-medium",
    "Black" to "sans-serif-black", "Serif" to "serif", "Book" to "serif-monospace",
    "Monospace" to "monospace", "Casual" to "casual", "Cursive" to "cursive"
)
private val nights = listOf(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
    AppCompatDelegate.MODE_NIGHT_NO,AppCompatDelegate.MODE_NIGHT_YES)

private fun Context.option(key: String, count: Int) = look.getInt(key,0).coerceIn(0,count-1)

internal data class Face(val name: String, val key: String, val bundled: Boolean) {
    fun type(context: Context, bold: Boolean = false): Typeface {
        val normal = if (!bundled) Typeface.create(key,Typeface.NORMAL) else synchronized(cache) {
            cache.get(key) ?: Typeface.createFromAsset(context.assets,"fonts/$key.ttf").also { cache.put(key,it) }
        }
        return if (bold) Typeface.create(normal,Typeface.BOLD) else normal
    }
    companion object { private val cache = android.util.LruCache<String,Typeface>(16) }
}

private var fontList: List<Face>? = null
internal fun Context.faces(): List<Face> = fontList ?: buildList {
    // Keep the original numeric choices stable across upgrades. Sort only for display.
    deviceFonts.forEach { (name,key) -> add(Face(name,key,false)) }
    assets.open("fonts/index.txt").bufferedReader().useLines { lines ->
        lines.filter { it.isNotBlank() }.forEach {
            add(Face(it.substringBefore('|'),it.substringAfter('|'),true))
        }
    }
}.also { fontList = it }

internal fun TextView.letterFont(bold: Boolean = false) {
    val choices = context.faces()
    val index = context.option("font",choices.size)
    if (index != 0 || bold) typeface = choices[index].type(context,bold)
}

internal fun Letterly.installAppearance() {
    delegate.localNightMode = if(skin.black) AppCompatDelegate.MODE_NIGHT_YES else nights[option("night",nights.size)]
}

internal data class Appearance(val palette: Int, val night: Int, val font: Int, val reduce: Boolean,val skin:Skin=Skin(),
                               val animation: MotionStyle=MotionStyle.RISE) {
    fun save(context: Context) {
        context.look.edit().putInt("palette",palette).putInt("font",font)
            .putInt("night",night).putBoolean("reduce",reduce).putInt("animation",animation.ordinal).putString("skin",skin.code()).apply()
    }

    fun themed(context: Context): Context {
        val config = android.content.res.Configuration(context.resources.configuration)
        val mask = android.content.res.Configuration.UI_MODE_NIGHT_MASK
        val mode = when (if(skin.black) 2 else night) {
            1 -> android.content.res.Configuration.UI_MODE_NIGHT_NO
            2 -> android.content.res.Configuration.UI_MODE_NIGHT_YES
            else -> context.applicationContext.resources.configuration.uiMode and mask
        }
        config.uiMode = (config.uiMode and mask.inv()) or mode
        return PreviewTheme(context.createConfigurationContext(config),skin).apply { theme.applyStyle(palettes.values.elementAt(palette),true) }
    }
}

internal fun Context.currentLook() = Appearance(option("palette",palettes.size),
    option("night",nights.size),option("font",faces().size),look.getBoolean("reduce",false),skin,transitionStyle)

internal val Mode.icon get() = when (this) {
    Mode.PATTERN -> R.drawable.ic_pattern
    Mode.ANAGRAM -> R.drawable.ic_anagram
    Mode.DICTIONARY -> R.drawable.ic_dictionary
    Mode.SYNONYM -> R.drawable.ic_synonym
    Mode.ANTONYM -> R.drawable.ic_antonym
    Mode.RHYME -> R.drawable.ic_rhyme
    Mode.HOMOPHONE -> R.drawable.ic_homophone
    Mode.SOUND -> R.drawable.ic_sound
    Mode.CONSONANT -> R.drawable.ic_consonant
    Mode.SAVED -> R.drawable.ic_saved
    Mode.MINE -> R.drawable.ic_my_words
}
