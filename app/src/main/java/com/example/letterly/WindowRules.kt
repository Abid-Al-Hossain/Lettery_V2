package com.example.letterly

internal fun wideSearch(widthDp:Int,heightDp:Int) =
    widthDp>=840 || (heightDp<500 && widthDp>=640)

internal fun slotColumns(available:Int, minimum:Int, count:Int):Int {
    val capacity=(available/minimum.coerceAtLeast(1)).coerceIn(1,9)
    val rows=(count+capacity-1)/capacity
    return ((count+rows-1)/rows.coerceAtLeast(1)).coerceAtLeast(minOf(4,capacity))
}
