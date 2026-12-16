package com.example.letterly

import java.text.Normalizer

private val marks = Regex("\\p{M}+")
private val whitespace = Regex("\\s+")

internal fun headword(text: String): String =
    Normalizer.normalize(text.trim(), Normalizer.Form.NFC).replace(whitespace, " ")
        .replace('’', '\'').replace('‐', '-').replace('‑', '-')

internal fun lookupKey(text: String): String =
    Normalizer.normalize(headword(text).lowercase(), Normalizer.Form.NFD).replace(marks, "")

// Generate only a single edit. A misspelling must never silently replace an exact lookup.
internal fun nearSpellings(key: String) = buildSet {
    val alphabet = "abcdefghijklmnopqrstuvwxyz'- "
    for (i in 0..key.length) {
        val left = key.take(i)
        val right = key.drop(i)
        if (right.isNotEmpty()) {
            add(left+right.drop(1))
            if (right.length > 1) add(left+right[1]+right[0]+right.drop(2))
            for (c in alphabet) add(left+c+right.drop(1))
        }
        for (c in alphabet) add(left+c+right)
    }
    remove(key)
}

// Bounded edit check, including adjacent transposition, without an N x M table.
internal fun withinTwo(a: String, b: String): Boolean {
    fun fits(start:Int, end:Int, edits:Int):Boolean {
        if (kotlin.math.abs((a.length-start)-(b.length-end))>edits) return false
        var i=start
        var j=end
        while (i<a.length && j<b.length && a[i]==b[j]) { i++; j++ }
        if (i==a.length || j==b.length) return (a.length-i)+(b.length-j)<=edits
        if (edits==0) return false
        return fits(i+1,j+1,edits-1) || fits(i,j+1,edits-1) || fits(i+1,j,edits-1) ||
            (i+1<a.length && j+1<b.length && a[i]==b[j+1] && a[i+1]==b[j] && fits(i+2,j+2,edits-1))
    }
    return fits(0,0,2)
}
