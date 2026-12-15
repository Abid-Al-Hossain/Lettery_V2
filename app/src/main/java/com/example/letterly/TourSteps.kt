package com.example.letterly

/** The same script drives autoplay, manual stepping and restoring a demo after rotation. */
internal data class Lesson(val tip: String, val target: String, val value: String? = null)

internal fun lessons(mode: Mode, play: Boolean) = buildList {
    fun step(tip: String, target: String, value: String? = null) {
        add(Lesson(tip,target,value))
    }
    if (mode == Mode.SAVED) {
        step("Words holds your favorites. Tap a word to read it again.", "Words")
        step("Save word adds a favorite. Unsave removes only the bookmark.", "card")
        step("Searches keeps your saved rules. Tap one to run it again.", "Searches")
        step("History keeps the latest 50 searches on this device. Tap one to repeat it.", "History")
        step("Clear history asks for confirmation. Your saved searches and words stay safe.", "Clear history")
        step("Swipe between sections. Use Tour to replay a guide or open Appearance from the header controls.", "navigation")
        return@buildList
    }
    val pattern = mode == Mode.PATTERN
    val rack = mode == Mode.ANAGRAM
    if (pattern) {
        step("Enter 1 to 32 letters, or tap a quick size from 4 to 8. Let’s try five.", "Word size","5")
        step("Set size makes a square for each letter. Empty squares match any letter.", "Set size")
        step("Tap any numbered square to edit that position. Here’s the first.", "slot0")
        step("Include one letter or several alternatives separated by commas. We’ll allow C or S.", "Include letters","c,s")
        step("Apply keeps the rule. Tap the same square later to edit it or clear both fields.", "Apply")
        step("Let’s set a different rule for the second position.", "slot1")
        step("Exclude letters only here. Typing b,d rules out both at position 2.", "Exclude letters","b,d")
        step("Insert before adds a blank and shifts this rule to the right.", "Insert before")
        step("Tap the new blank to change the length again.", "slot1")
        step("Insert after places another blank to its right.", "Insert after")
        step("Open any square you no longer need.", "slot2")
        step("Remove this position shifts the remaining rules left.", "Remove this position")
        step("Remove the other spare square to get back to five.", "slot1")
        step("Your original rules stay attached to their squares.", "Remove this position")
    } else if (rack) {
        step("Enter your letters in any order. Use ? for one blank tile. Here we’re missing the last letter of listen.", "Letters, e.g. listen","liste?")
        step("Include shorter words lets matches use only some tiles. Leave it off to use every tile.", "Include shorter words")
    } else {
        val word = when (mode) {
            Mode.SYNONYM, Mode.ANTONYM -> "good"
            Mode.HOMOPHONE -> "sea"
            Mode.RHYME -> "light"
            Mode.SOUND, Mode.CONSONANT -> "cat"
            else -> "bank"
        }
        step(mode.help.ifEmpty { "Look up the exact spelling of one English word." } + " Try $word.",
            "Word, e.g. bank",word)
    }
    step("Run the search on this phone. The list opens below, leaving your input in place.", "submit")
    step("Drag the divider up for more results, down for more controls, or tap to cycle sizes.", "divider")
    step("Scroll the results independently. Tap a word to open its card.", "results")
    step("Scroll for meanings, pronunciation, examples, forms, related words, Bangla and origins when available.", "card")
    step("Save word bookmarks the word in Saved. Tap Unsave to remove it. Close returns to the list.", "favorite")
    step("Save keeps this search in Saved. Tap Unsave to remove it.", "save")
    step(if (play) "Export uses the lifetime upgrade. Choose where to save your word list as text."
        else "Export saves the matches as a text file. Choose its destination in the file picker.", "export")
    if (pattern || rack) {
        step("Open More filters to narrow your matches. Tap Hide filters to fold them away.", "More filters")
        step("Require letters anywhere. Repeat a letter for a minimum count, like ee for at least two Es.", "Must contain",if (pattern) "ra" else "li")
        step("Exclude letters from every position. For example, eliminate X and Z.", "Exclude everywhere","xz")
        step("Starts with fixes the opening letters.", "Starts with",if (pattern) "c" else "l")
        step("Ends with fixes the final letters.", "Ends with",if (pattern) "e" else "n")
        step("Contains sequence keeps these letters together, in order.", "Contains sequence",if (pattern) "ra" else "is")
        step("Type a letter followed by a count. Separate rules with commas. Here each letter must appear once.", "Exact counts, e.g. e2,t1",if (pattern) "e1,a1" else "e1,t1")
        step("Enter a number, not letters. 2 means exactly two vowels, counting a, e, i, o and u. Blank allows any count.", "Vowel count (a e i o u)","2")
        step("No repeated letters allows each letter at most once.", "No repeated letters")
        step("Common covers everyday spellings. Extended adds more words. All includes the full offline list.", "vocabulary","0")
        step("Choose a part of speech, or Any to include words without grammar labels.", "grammar",if (pattern) "1" else "2")
        step("Choose alphabetical order here. Otherwise common words come first.", "Sort A to Z instead of common first")
        if (pattern) {
            step("Switch to variable length to use a typed pattern in place of the squares.", "Use a variable length instead of squares")
            step("? stands for one letter and * for any gap. [ae] allows A or E. [^s] rules out S.", "Flexible pattern, e.g. c*e","c?*e")
        }
        step("Set a minimum length from 1 to 32. Leave it blank for no lower limit.", "Min length","4")
        step("Set the longest allowed match here.", "Max length",if (pattern) "8" else "6")
        step("Apply combines the rules. If nothing matches, loosen a filter. Pattern also refreshes as you edit.", "Apply filters")
    }
    step("Clear resets this section. This demonstration leaves your own searches unchanged.", if (pattern || rack) "Clear all" else "Clear")
    step("Swipe left or right for more sections. Tap Tour to replay, or open Appearance in the header for colors, fonts and motion.", "navigation")
}
