# Game rules and comparisons

[How to play](PLAY_AND_LEARN.md) · [Device tests](QA.md)

## Guess the word

For a five-letter round, tap the **gamepad → Guess the word**. Use **All games → Options** next to the title to change the mode. Daily, endless and numbered rounds retain Letterly’s different word lengths and turn limits. Only a new dictionary word of the required length uses a turn.

[Stanford’s word-game exercise](https://nifty.stanford.edu/2022/eroberts-spelling-bee-wordle/Wordle/java/WordleAssignment.pdf) explains duplicate accounting and why a keyboard should keep the best evidence for each letter. [These worked cases](https://poozee.com/blog/wordle-double-letters) demonstrate the effect of repeated letters. Letterly uses its own puzzle lists, scoring and hints.

| Answer | Guess | Marks in guess order | Why |
| --- | --- | --- | --- |
| HOTEL | LEVEL | − − − ✓ ✓ | The last two exact matches account for both E and L. |
| SLEEP | GEESE | − ↔ ✓ ↔ − | The third letter is correct. Only one other E remains. |
| ART | AAA | ✓ − − | One A in the answer can match only once. |
| SLEEP | SLEEP | ✓ ✓ ✓ ✓ ✓ | Each copy is in the right position. |

Each position gets its own mark. The keyboard shows the strongest mark across all guesses and hints. A gold or slate tile never replaces a green key. The board also uses symbols and spoken descriptions, following [W3C guidance on using colour](https://www.w3.org/WAI/WCAG22/Understanding/use-of-color.html). The standard keyboard trades width for a familiar layout. **How to play → Larger keys** gives the letters more horizontal room. [Android recommends 48 dp targets](https://developer.android.com/guide/topics/ui/accessibility/apps), which a ten-key row cannot fit on many phones.

## Other game families

| Games | Rule or difference |
| --- | --- |
| Word scramble, Word builder | [Dictionary.com’s anagram game](https://www.dictionary.com/games/9words) uses every letter. Scramble accepts any dictionary anagram with the same counts. Builder requires three different words of at least three letters and restores the rack after each one. |
| Missing letters, Pattern detective, Consonant detective, Definition puzzle | Missing letters accepts any matching dictionary spelling. The three clue games have intended lesson answers. Consonant detective hides written A, E, I, O and U. |
| Hangman | As in [Hasbro’s letter guessing instructions](https://www.hasbro.com/common/instruct/HandHeldHangman.PDF), a hit reveals matching letters. Letterly disables used keys and ends the round on the sixth miss. |
| Word ladder, Word morph, Word chain | [Stanford’s ladder rules](https://web.stanford.edu/class/archive/cs/cs106b/cs106b.1182/assn/WordLadder.html) require one replacement and a valid word at each step. Par reflects the selected target pool. The broader dictionary may allow a shorter ladder. Morph also accepts insertion or deletion. Chain links final to initial letters. |
| Letter grid | [Princeton’s adjacency rules](https://coursera.cs.princeton.edu/algs4/assignments/boggle/specification.php) include diagonals and prohibit tile reuse within a word. Letterly uses one letter per tile, including Q, and finishes after three different words. |
| Word search | Follow one straight line along any of [eight directions](https://www.puzzlebaron.com/portfolio-item/printable-word-searches/). Letterly accepts either endpoint first. Each listed word counts once even if it appears in more than one place. |
| Mini crossword, Reverse pattern | Two crossword answers must agree at their intersection, as in [Harvard’s crossword constraints](https://cs50.harvard.edu/extension/ai/2022/fall/projects/3/crossword/). Reverse pattern uses Letterly’s numbered positions to isolate one built-in word. |
| Memory match | The [pair matching mechanic](https://www.ravensburger.org/spielanleitungen/ecm/Spielanleitungen/20877%20anl%202155250.pdf) uses a word and its meaning in Letterly. |
| Rhyme challenge, Consonant challenge | The [rhyme key](https://pronouncing.readthedocs.io/en/latest/pronouncing.html) begins at the last stressed vowel. Consonant matching uses consonant sounds in order, as in [Datamuse’s sample and simple example](https://www.datamuse.com/api/). Pronunciations come from the offline CMUdict edition and can differ by accent. |
| Spelling bee | An offline English voice and a meaning provide the prompts. [Scripps guidance](https://spellingbee.com/sites/default/files/inline-files/2025_Suggested_Rules_for_Spelling_Bees.pdf) describes the role of definitions and pronunciation. This practice round checks one lesson spelling. |
| Meaning master, Speed vocabulary, Synonym challenge, Antonym challenge, Odd one out | Use the displayed definition or sentence to choose an answer. Speed requires five correct answers within 60 seconds. Odd one out uses a visible spelling rule. |

## Repeating the checks

Run `testDebugUnitTest` for the independent letter-count oracle, keyboard invariants, generator checks and theme contrast. Run `python -B tools/game_sounds.py --check build/edition/compact.sqlite` to verify the vocabulary and sounds.

Use a disposable Android package ending in `.guide` for the gameplay tests. They create local wins and change keyboard preferences. The tests run on a physical phone.

- `repeatedLettersStayMarkedOnTheBoardAndKeyboard` enters GEESE, recreates the activity, tests a duplicate guess and solves SLEEP.
- `verifyRenderedMarksOnThousandsOfRows` draws the actual Android row view at two widths for 3–15 positions and samples fill, letter and symbol pixels. It checks visibility, not the legibility of every possible font.
- `solveEveryGameThroughItsControls` operates the Android controls at levels 1, 21 and 55 and checks the solved screen. It knows the expected answer, so this checks playability, not human difficulty or whether a clue has another reasonable interpretation.
