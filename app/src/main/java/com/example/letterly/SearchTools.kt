package com.example.letterly

import android.content.Context
import android.widget.ScrollView
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder

internal fun groupedPositions(input:String): List<LetterRule> {
    val source=input.trim()
    require(source.matches(Regex("[0-9]{1,3}([, -][0-9]{1,3})+"))) { "Use 3,5 for a phrase or 6-2-3 for hyphens." }
    val sizes=source.split(',', ' ', '-').map(String::toInt)
    require(sizes.all { it>0 } && sizes.sum()+sizes.size-1<=MAX_LETTERS) { "Use 1–256 positions including separators." }
    val separators=source.filterNot { it.isDigit() }
    return buildList {
        sizes.forEachIndexed { index,n ->
            if (index>0) add(LetterRule(if (separators[index-1]=='-') "-" else " "))
            repeat(n) { add(LetterRule()) }
        }
    }
}

internal fun Context.searchTools(old: WordFilters, current: () -> Search, preview:((LinearLayout?)->Unit)?=null, apply: (WordFilters,List<LetterRule>?) -> Unit) {
    val body=column(16)
    val scroll=ScrollView(this).apply { if(preview==null) addView(body) }
    body.label("Use words from one definition. Leave the squares empty to search by meaning alone.",14,R.color.muted)
    val clue=body.field("Clue, e.g. machine",old.clue)
    val topic=body.field("Subject, e.g. biology",old.topic)
    fun group(name:String,active:Boolean):LinearLayout {
        val header=body.action(name) {}
        val area=column(4)
        body.addView(area)
        area.isVisible=active
        fun update() { header.text=name+if (area.isVisible) "   ▴" else "   ▾" }
        header.setOnClickListener { body.flowChange(); area.isVisible=!area.isVisible; update() }
        update()
        return area
    }
    val forms=group("Spelling and vocabulary",old.requireFlags!=0 || old.hideFlags!=0 || old.grid)
    val grid=forms.check("Crossword · count letters only",old.grid)
    forms.label("Ignore spaces, periods, apostrophes and hyphens. To count them instead, create groups below. This replaces the current squares and can be undone.",14,R.color.muted)
    val shape=forms.field("New groups, e.g. 3,5 or 6-2-3","")
    forms.label("Each required category must match. A subject label comes from the dictionary. Alphabet neighbours include AB and BA.",14,R.color.muted)
    val choices=categories.mapIndexed { i,name ->
        val flag=1 shl i
        val line=forms.row()
        line.label(name,15).layoutParams=LinearLayout.LayoutParams(0,-2,1f)
        line.choice(listOf("Any","Require","Hide"),when {
            old.requireFlags and flag!=0 -> 1
            old.hideFlags and flag!=0 -> 2
            else -> 0
        }).apply { layoutParams=LinearLayout.LayoutParams(dp(125),dp(48)) }
    }
    val rules=group("Counts and alternatives",old.ranges+old.different+old.alternative!="")
    val ranges=rules.field("Occurrences, e.g. e2-4,a0-1",old.ranges)
    val different=rules.field("Different squares, e.g. 1,3/2,4",old.different)
    rules.label("Alternatives use the same number of squares. Separate patterns with |. A ? is one unknown.",14,R.color.muted)
    val other=rules.field("Also match, e.g. b?a?e",old.alternative)
    val cross=group("Intersecting words",old.crossing!="")
    cross.label("Set your main boxes first. Add a second A–Z word and enter where they cross, main position first. Open a result and choose Explore to see its crossing words.",14,R.color.muted)
    val crossing=cross.field("Crossing pattern, e.g. pl?ne",old.crossing)
    val meet=cross.field("Positions, e.g. 3,3",old.meet)
    val sounds=group("Syllables and sounds",old.syllables+old.sound+old.stress!="")
    sounds.label("Matches one recorded American pronunciation. Enter CMU phonemes with spaces. Stress uses 0 for unstressed, 1 for primary, 2 for secondary and ? for any.",14,R.color.muted)
    val syllables=sounds.field("Syllables, e.g. 2",old.syllables,true)
    val sound=sounds.field("Sound sequence, e.g. SH or K R",old.sound)
    val stress=sounds.field("Stress, e.g. 10",old.stress)
    val error=body.label("",15,R.color.accent).apply { isVisible=false }
    if(preview!=null) {
        body.action("Apply clues",true) {
            apply(old.copy(clue=clue.text.toString(),crossing=crossing.text.toString(),meet=meet.text.toString()),null)
            preview(null)
        }
        body.action("Reset rules") { apply(WordFilters(),null); preview(null) }
        preview(body)
        return
    }
    val dialog=MaterialAlertDialogBuilder(this).setTitle("Clues and rules").setView(scroll)
        .setPositiveButton("Apply",null).setNegativeButton("Cancel",null)
        .setNeutralButton("Reset rules") { _,_ -> apply(WordFilters(),null) }.show()
    dialog.getButton(-1).setOnClickListener {
        try {
            fun mask(state:Int)=choices.indices.fold(0) { bits,i ->
                if (choices[i].selectedItemPosition==state) bits or (1 shl i) else bits
            }
            fun android.widget.EditText.read()=text.toString().trim()
            val options=WordFilters(clue.read(),topic.read(),mask(1),mask(2),grid.isChecked,other.read(),
                different.read(),crossing.read(),meet.read(),ranges.read(),syllables.read(),sound.read(),stress.read())
            val positions=shape.read().takeIf { it.isNotEmpty() }?.let(::groupedPositions)
            val query=current()
            if (options.active || positions!=null) {
                val next=query.copy(filters=options,tier=if(options.wider || positions!=null) 2 else query.tier,
                    text=positions?.joinToString("") { it.token() } ?: query.text,
                    positions=positions ?: query.positions)
                Matcher.compile(next)
                next.conflict()?.let { throw IllegalArgumentException(it) }
            }
            apply(options,positions)
            dialog.dismiss()
        } catch(e:IllegalArgumentException) {
            error.text=e.message
            error.isVisible=true
            scroll.post { scroll.smoothScrollTo(0,error.top) }
        }
    }
}
