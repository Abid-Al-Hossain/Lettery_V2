package com.example.letterly

/** The same script drives autoplay, manual stepping and restoring a demo after rotation. */
internal data class Lesson(val tip: String, val target: String, val value: String? = null)

internal fun lessons(mode: Mode, play: Boolean) = buildList {
    fun step(tip: String, target: String, value: String? = null) {
        add(Lesson(tip,target,value))
    }
    if (mode == Mode.MINE) {
        step("Add a spelling missing from Dictionary. It stays on this phone.", "myAdd")
        step("Enter the word, definition and optional example. More details adds pronunciation and links. Add another meaning for a different use.", "myForm")
        step("Tap the word to read it, the pencil to edit it or the bin to delete it after confirmation.", "myEdit")
        return@buildList
    }
    if (mode == Mode.SAVED) {
        step("Practice saved words or individual meanings. Choose a daily goal, spelling, listening or sentence practice.", "Words")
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
        step("Enter 1 to $MAX_LETTERS letters, or tap a quick size from 4 to 8. Let’s try five.", "Word size","5")
        step("Set size makes a square for each letter. Empty squares match any letter.", "Set size")
        step("Tap a square to edit its position. Undo and Redo reverse recent box changes.", "slot0")
        step("Type choices like c,s or use Hyphen, Apostrophe or Space. Each takes one square.", "Include letters","c,s")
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
        step("Clues adds meaning and sound to these same squares.", "Clues")
        step("Type a word from the definition. Try machine to find crane.", "Clue, e.g. machine","machine")
        step("For a crossword, use ? where a letter is missing.", "Intersecting words")
        step("This second word crosses your first.", "Crossing pattern, e.g. pl?ne","pl?ne")
        step("3,3 means square 3 of each word must agree.", "Positions, e.g. 3,3","3,3")
        step("Apply keeps the boxes. Open Explore on a match to see the crossing words.", "Apply clues")
        step("Only words meeting all the clues remain.", "submit")
        step("Open Clues again to change or clear those rules.", "Clues")
        step("Use groups such as 6-2-3 to make boxes with hyphens. Crossword counts just the letters.", "Spelling and vocabulary")
        step("Enter e2-4 for two to four Es. Add an alternative with the same number of squares.", "Counts and alternatives")
        step("Use K R for a sound sequence or 10 for two syllables with stress on the first.", "Syllables and sounds")
        step("Reset rules keeps your original squares.", "Reset rules")
    } else if (rack) {
        step("Enter your letters in any order. Use ? for one blank tile. Here we’re missing the last letter of listen.", "Letters, e.g. listen","liste?")
        step("Include shorter words lets matches use only some tiles. Leave it off to use every tile.", "Include shorter words")
    } else {
        val word = when (mode) {
            Mode.SYNONYM, Mode.ANTONYM -> "good"
            Mode.HOMOPHONE -> "sea"
            Mode.RHYME -> "light"
            Mode.SOUND, Mode.CONSONANT -> "cat"
            Mode.DICTIONARY -> "books"
        }
        step(mode.help.ifEmpty { "Type a word or phrase. Tap a completion, or use Look up for spelling suggestions." } + " Try $word.",
            "Word, e.g. bank",word)
    }
    step("Run the search on this phone. The list opens below, leaving your input in place.", "submit")
    step("Drag the divider to resize. Tap or drag the side bar to skip through results. Scroll down or up, then tap the double chevron to jump to that end.", "divider")
    step("Tap a word to open its card. Filter list narrows a result list.", "results")
    step("Use Meaning options to save a definition. Language shows speech and forms. Explore starts a new search.", "card")
    if (mode == Mode.DICTIONARY) {
        step("Examples appear under Meanings. Add my example saves your own sentence on this phone.", "demoNotebook")
        step("Related groups links by meaning. Here, books is the plural of book.", "demoRelated")
        step("Tap book to read the base word. You can follow synonyms and antonyms the same way.", "demoLink")
        step("Back returns to the link you followed. Close leaves the card.", "demoBack")
    }
    step("Save word bookmarks the word. Tools lets you hear, copy, share or collect it. Close returns to the list.", "favorite")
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
        if (pattern) step("To repeat a letter, enter two positions like 2,4. Leave blank for this example.", "Same letter at positions, e.g. 2,4","")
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
        step("Set a minimum length from 1 to $MAX_LETTERS. Leave it blank for no lower limit.", "Min length","4")
        step("Set the longest allowed match here.", "Max length",if (pattern) "8" else "6")
        step("Find words combines your rules. The button stays above the divider as you drag.", "submit")
    }
    step("Clear resets this section. This demonstration leaves your own searches unchanged.", if (pattern || rack) "Clear all" else "Clear")
    step("Swipe left or right for more sections. Tap Tour to replay, or open Appearance in the header for colors, fonts and motion.", "navigation")
}
