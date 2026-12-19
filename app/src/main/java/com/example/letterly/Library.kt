package com.example.letterly


import android.content.Context
import org.json.JSONArray

internal fun Search.encode() = JSONArray(listOf(mode.name, text, required, excluded, prefix, suffix,
    contains, minimum, maximum, vowels, counts, unique, tier, alphabetical, part, subsets,
    positions.map { listOf(it.include, it.exclude) },variable,repeatAt,within)).apply { if (extended || filters.active) put(extended)
        if (filters.active) with(filters) {
            put(JSONArray(listOf(clue,topic,requireFlags,hideFlags,grid,alternative,different,crossing,meet,ranges,syllables,sound,stress)))
        } }.toString()

internal fun decode(data: String): Search = JSONArray(data).run {
    Search(Mode.valueOf(getString(0)), getString(1), getString(2), getString(3), getString(4),
        getString(5), getString(6), getString(7), getString(8), getString(9), getString(10),
        getBoolean(11), getInt(12), getBoolean(13), getInt(14), getBoolean(15),
        optJSONArray(16)?.let { slots -> List(slots.length()) { index ->
            val slot = slots.getJSONArray(index)
            LetterRule(slot.getString(0), slot.getString(1))
        } }.orEmpty(),optBoolean(17,false),optString(18,""),optString(19,""),optBoolean(20,false),
        optJSONArray(21)?.run { WordFilters(getString(0),getString(1),getInt(2),getInt(3),getBoolean(4),
            getString(5),getString(6),getString(7),getString(8),getString(9),getString(10),getString(11),getString(12)) }
            ?: WordFilters())
}

fun Search.description(): String = listOf(
    text.ifBlank { "Any word" }, required.takeIf { it.isNotBlank() }?.let { "+$it" },
    excluded.takeIf { it.isNotBlank() }?.let { "−$it" },
    prefix.takeIf { it.isNotBlank() }?.let { "$it…" }, suffix.takeIf { it.isNotBlank() }?.let { "…$it" },
    contains.takeIf { it.isNotBlank() }?.let { "…$it…" },
    if (minimum.isNotBlank() || maximum.isNotBlank()) minimum.ifBlank { "1" } + "–" + maximum.ifBlank { MAX_LETTERS.toString() } else null,
    vowels.takeIf { it.isNotBlank() }?.let { "$it vowels" }, counts.takeIf { it.isNotBlank() },
    repeatAt.takeIf { it.isNotBlank() }?.let { "equal $it" },
    within.takeIf { it.isNotBlank() }?.let { "contains $it" },
    filters.summary().takeIf { it.isNotBlank() },
    if (extended) "all spellings" else null,
    if (unique) "unique" else null, if (subsets) "subsets" else null,
    if (tier < 2) listOf("common","extended")[tier] else null,
    if (part > 0) parts[part] else null
).filterNotNull().joinToString(" · ")

val parts = listOf("Any part of speech","Noun","Verb","Adjective","Adverb","Pronoun",
    "Preposition","Conjunction","Interjection","Determiner","Number","Article")

class Library(context: Context) {
    var revision = 0
        private set
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    fun list(key: String): List<String> {
        val a = JSONArray(prefs.getString(key, "[]") ?: "[]")
        return List(a.length()) { a.getString(it) }
    }
    fun record(key: String, value: String, remove: Boolean = false) {
        val next = list(key).toMutableList()
        next.remove(value)
        if (!remove) next.add(0, value)
        val values = if (key == "history") next.take(50) else next
        revision++
        prefs.edit().putString(key, JSONArray(values).toString()).apply()
    }
    internal fun restored() { revision++ }
    fun clearHistory() { revision++; prefs.edit().remove("history").apply() }
}
