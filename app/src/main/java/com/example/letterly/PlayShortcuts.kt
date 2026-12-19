package com.example.letterly

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build

internal const val OPEN_PLAY = "com.example.letterly.PLAY"
internal const val OPEN_FIVE = "com.example.letterly.FIVE"

/** Use explicit intents so the shortcut always targets the current application ID. */
internal fun installPlayShortcuts(context: Context) {
    if (Build.VERSION.SDK_INT < 25) return
    try {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val existing = manager.dynamicShortcuts.map { it.id }
        fun link(action: String, name: String, rank: Int): ShortcutInfo =
            ShortcutInfo.Builder(context, action)
                .setShortLabel(name)
                .setRank(rank)
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(Intent(context, Letterly::class.java).setAction(action)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
                .build()
        if (OPEN_PLAY !in existing || OPEN_FIVE !in existing) {
            manager.addDynamicShortcuts(listOf(link(OPEN_FIVE,"Five letters",0),link(OPEN_PLAY,"Play & learn",1)))
        }
    } catch (_: RuntimeException) {
        // A locked profile or unavailable launcher must never block the in-app game menu.
    }
}
