# Letterly Android QA

## GitHub release 3.1.0

The [3.1.0 APK](releases/v3.1.0.md) uses version code 4, minimum API 23 and target API 36. The 175,288,881-byte APK passed signature verification for v1, v2 and v3, zip alignment and the full dictionary scan. Its signing certificate matches the GitHub 3.0.0 release. The package has no internet permission. The offline AAB (174,267,382 bytes) passed the same dictionary digest check and remains a local build artifact.

All 18 JVM tests, 12,299 reference comparisons and 22 instrumentation checks passed. The device run used the isolated debug build on an Infinix X6728, with the voice measurement and screen captures enabled. The signed APK was checked separately. Lint reported 88 warnings and no errors.

## Expanded offline dictionary

The schema 3 asset uses ten compressed parts and groups up to 128 neighbouring cards per block. Its installed SQLite file is 320,770,048 bytes with the new frequency and length indexes. Its SHA-256 is `84ee3e927760330861f74c6ed686aaf4caa052347a7bd6ca040286bfd2292060`. The source URLs, checksums and revisions are in [lexicon.meta](../app/src/main/assets/lexicon.meta).

| Scope | Spellings | Cards | Meanings | Meanings with an example |
| --- | ---: | ---: | ---: | ---: |
| A–Z vocabulary | 780,508 | 778,127 | 1,046,169 | 65,558 (6.27%) |
| Full dictionary | 1,391,078 | 1,388,697 | 1,812,700 | 85,686 (4.73%) |

### Source coverage

The table counts only examples attached to individual meanings. The independent spelling index covers 215,310 spellings. It contains 95,951 matches from Tatoeba, 18,462 from English Wiktionary and 100,897 from the [Simple English Wikipedia snapshot](https://huggingface.co/datasets/wikimedia/wikipedia). A sentence can match several words. Across both indexes, 223,866 distinct spellings have a sourced example and 1,167,212 have none. The 2,381 spelling-only entries have no dictionary definition.

Letterly keeps the two kinds of examples separate. It filters short, repetitive and incomplete text, excludes flagged Tatoeba material, and never substitutes generated practice sentences. The source audit verifies text and attribution. It cannot guarantee the educational value or accuracy of each contribution. A spelling match alone does not establish a sense.

The importer retained 533,552 etymology records, including 24,983 longer than the previous 450-character limit. Word origin groups each history with its meaning numbers. Missing etymologies stay absent.

- Exact Dictionary searches preserve case and accents. The fallback ignores case and combining marks. Try `New York`, `don’t`, `café`, `mother-in-law` and `ice cream`. Type `germinat` for completion and submit `germniate` for correction. Suggestions are limited to six. Corrections consider one edit for inputs of 2–256 characters. When fewer than six suggestions match, a second pass checks two edits against ranked common words for 5–24 characters.
- Pattern and Anagram accept up to 256 positions. The longest A–Z item in this snapshot has 100 letters. The longest additional title has 115 characters. Use `pneumonoultramicroscopicsilicovolcanoconiosis` for a 45-letter regression check.
- The earlier expression index on pronunciation length failed on SQLite 3.8.10.2. The new schema indexes a stored integer. Opening it and running `PRAGMA quick_check` passed with that engine. This checks the database format only. [SQLite expression index compatibility](https://sqlite.org/expridx.html)
- The installer hashes the database on a cold open. It can reuse that check for an unchanged file within the same process. The instrumentation test damages a same-length temporary copy, checks automatic replacement and searches the restored data. It leaves the main dictionary and library alone.

### Personal entries and search checks

- **My words** stores definitions independently in `personal.sqlite`. Personal A–Z spellings participate in All vocabulary, anagrams, patterns and supplied synonym and antonym links. Sound matching still depends on the pronunciation index. Check edits, duplicate rejection, deletion and library persistence across a dictionary repair.
- For `c?a?e`, an unmodified dictionary returns 28 matches. The fourth square should be highlighted. In square 2, **Show possible letters** offers R with 10 matches. Apply R, then try Undo and Redo.
- All search sections keep **Find words** or **Look up** directly above the grip. Scroll a long form and resize both ways. The full button should remain visible. Check that More filters and Clear all stay at the start of the form.
- **My words** shows one row per entry. Confirm the word opens its card, the pencil edits, and the bin requires confirmation. Check that typing in Search my words narrows the list.
- **Meanings** shows each distinct example once. Look up `condom` and check that the source example appears once under its sense. Check personal sentences below the senses. Write a sentence, close the card, reopen it and edit it. Rename a personal word and confirm the sentence moves with it. Clear and save to remove it. Check source credits with germinate, café and mother-in-law.
- Install the build-only corpus readers with `python -m pip install --target build/qa/corpus-tools duckdb==1.4.3 orjson==3.11.5`. Run `python -B tools/verify_sources.py` after rebuilding. It checks dictionary text, WordNet IDs, sentence IDs, Tatoeba contributors and article titles against the local dumps.
- Install the build-only frequency inputs with `python -m pip install --target build/qa/freqtools wordfreq==3.1.1 msgpack --no-deps`. Run `python -B tools/lexicon.py` for a fresh import. With a freshly regenerated schema 2 build input in `build/lexicon/letterly.sqlite`, `python -B tools/compact.py` rebuilds only the packed asset. Run `python -B tools/card_blocks.py` to compare every unpacked card with that input.

### Continuous search and word cards

- Search for five letters with all positions open. The bundled vocabulary has 22,824 results. The initial window holds 80 words. Check that the total updates in place and the first rows stay put. Filter the list and check that no results arrive from the previous search.
- Tap the centre of the side bar and drag to both ends. Check that a jump keeps words visible until the target rows are ready. Scroll down and tap the double chevron to see the last word. Scroll back up and tap it to see the first. The shortcut should disappear at the destination, after a pause or when all rows fit.
- Jump directly from Pattern to Consonant, then swipe between adjacent sections. Check that each search retains its draft and split.
- With a local English voice installed, open a card and select **Tools** then **Listen offline**. Try another word immediately and close the card during playback. Check that only the current request plays. The optional `measureSpeech` instrumentation argument runs a muted voice test and records engine callbacks in `cache/voice.txt` in the test app. This does not measure speaker output.

### Ten-part build verification on 16 December 2026

The debug APK (180,081,219 bytes) and unsigned release bundle (174,267,380 bytes) passed dictionary verification. The deep scan covered 780,508 signatures and 1,388,697 cards. The installed database on the Infinix X6728 matched the digest above after the update. SQLite 3.8.10.2 returned `ok` for `quick_check`. All 18 JVM tests, 12,299 independent relationship and lookup comparisons, and 22 isolated Android tests passed. Android lint reported 88 warnings and no errors.

The Infinix test used the 22,824-word list, checked both scrolling directions, tapped the midpoint, dragged to the endpoints and jumped to a distant section. Window captures show the floating shortcut between the two columns. A single result has neither a track nor a shortcut. The first-tap keyboard check failed once on Anagram before the focus adjustment and passed in the targeted and full runs afterward.

The final 30-transition sample recorded 374 frames with a median of 14.7 ms, 95th percentile of 63.1 ms and maximum of 142.1 ms. Some slow frames remain. In the muted speech check, after a 4.5-second search interval, the engine reported starts at 113, 108 and 130 ms after submission. Earlier cold testing observed 2,298 ms on the first request. These timings use different preparation intervals and do not predict audible delay immediately after launch.

### Nine-part build verification on 16 December 2026

The debug APK is 166,907,351 bytes and the offline release bundle is 161,119,237 bytes. Both passed dictionary verification. All 1,388,697 unpacked cards matched the rebuild input. SQLite 3.8.10.2 returned `ok` for the packed database. The source audit matched the original Wiktionary word titles, complete origin texts and examples, WordNet synset examples, Tatoeba sentences and credits, and Wikipedia article titles and sentences.

Among A–Z entries ranked by `pop, word`, 997 of the first 1,000 and 9,701 of the first 10,000 have a spelling or sense example. These counts are case sensitive. The three missing lowercase entries in the first 1,000 are `india`, `paul` and `washington`. Capitalized entries have independent records. For a long origin check, open **apple** and expand **Word origin**. Its source text has 2,835 characters.

The repeated navigation check uses the same 30 animated adjacent page changes in each debug build on the Infinix X6728. FrameMetrics reports total duration for the activity window, including setup during the sample. The tests used different asset revisions. These measurements describe the two runs on this phone.

| Pager | Frames | Median | 95th percentile | Maximum |
| --- | ---: | ---: | ---: | ---: |
| Adjacent pages only | 349 | 10.8 ms | 73.4 ms | 142.2 ms |
| Reused page views and deferred offscreen forms | 441 | 11.3 ms | 36.0 ms | 84.9 ms |

All 19 instrumentation checks passed in the isolated Infinix installation, including window captures, the pinned Pattern button, position rules, the compact word row, example edits and dictionary repair. Visual checks covered Pattern, My words, germinate and the empty example state for acarologies. The host passed 18 JVM tests and 12,299 independent search comparisons. Lint returned 0 errors and 91 warnings.

### Earlier eight-part build verification on 15 December 2026

The standard debug APK was 148,107,566 bytes. The on-device update preserved app data, installed the dictionary and created the independent personal word store. All 1,388,697 cards matched the original build input byte for byte. The full scan verified the packaged SHA-256, all word signatures and all 76 font and license pairs. SQLite 3.8.10.2 returned `ok` for `PRAGMA quick_check`.

All 18 JVM tests passed, including 22,000 generated searches. All 12,299 independent search comparisons passed using frequency ordering. The Infinix X6728 on Android 15 passed 19 checks including screenshot capture on the isolated package. They cover editor changes, deletion, duplicate rollback, repair with personal data, box controls, suggested letters, undo and redo, navigation and tours. Lint reported 0 errors and 89 warnings. The widget provider was registered. Launcher placement, speech quality, sharing to other apps and other Android versions remain unverified.

### Prior schema 2 verification on 15 December 2026

The standard debug APK was 267,141,724 bytes. Gradle 9.6.0 and Android Gradle Plugin 9.5.3 built the app, test APK and unit suite. Lint reported 0 errors and 68 warnings. The 17 JVM tests include 22,000 generated searches and check that conflict messages do not reject known matches. The independent relation check completed 12,299 comparisons. The packaged dictionary passed the full scan.

All 16 instrumentation tests passed in one run on the Infinix X6728 running Android 15, using a separate application ID. This includes same-size corruption recovery, long spellings, correction, linked entries, keyboard focus, theme preview and tour controls. An opt-in capture run produced app-window screenshots. Visual checks covered the Dictionary buttons, the 45-letter heading, the example on germinate and the base-word links on books. No Android 6 device or emulator was used.

## GitHub release checks on 15 December 2026

The [3.0.0 APK](releases/v3.0.0.md) passed Android signature verification for v1, v2 and v3 and the zip alignment check. The manifest reports version code 3, minimum API 23 and target API 36, with no internet permission or debug flag. The deep check on the signed APK verified all eight dictionary chunks, SQLite integrity, all word signatures and cards, and all 76 bundled font and notice pairs.

The opt-in screenshot test passed on the Infinix using the debug build. The three README captures use sample queries. The signed build was verified as a file. The existing debug installation and its data were kept on the device.

## Tested scope on 14 December 2026

The debug app ran on one physical Infinix X6728 in portrait. The display capture was 720 × 1600 and Android's animator duration scale was 0.5. No emulator was used. The original Ocean palette, device display mode, system font and motion setting were restored after the preview tests.

| Check | Outcome |
| --- | --- |
| Gradle JVM tests | 14 passed, including 22,000 seeded search comparisons |
| Physical-device instrumentation | 15 passed in the final full run |
| Android lint, debug app | 0 errors and 58 warnings |
| Packaged word index | 779,630 signatures checked |
| Compressed word cards | 777,223 decoded, with 1,005,057 senses and 52,196 examples |
| Font assets | 76 bundled fonts with license notices, plus 10 platform choices |
| Color checks | 18 palettes in both light and dark modes, including header, surface and accent text |

The seeded search tests compare SQLite to independent Kotlin filters over a small fixture. They cover wildcard and variable lengths, anagram blanks, multiplicity, exact counts, vowels, uniqueness, ordering, tiers and exclusions. The full dictionary verifier also compares three indexed patterns against independent scans. The deep scan checks structure and readability. Editorial correctness and completeness of definitions require separate review.

Device tests cover editable positions, insert and remove, dragging, continuous results, opening cards, recreation, relation indexes, all ten sample tour scripts, guide playback and replay, preview cancellation and persistence, font loading, contrast, and screenshots of seven spotlight targets. A temporary install directory isolates first-use extraction, warm reopening and a complete large search. The logo test samples opacity over time and checks the full ring every ten degrees at 100%.

## Functional follow-up

The matcher runs 10,000 original cases plus 12,000 combined wildcard and filter cases against an independent Kotlin implementation. An additional check executes the generated SQL on the packaged APK and compares complete ordered lists against independent result sets. The 12,293 comparisons break down as follows.

| Mode | Cases | Reference |
| --- | ---: | --- |
| Consonants | 2,018 | Non-vowel phones in order |
| Rhymes | 2,019 | Pronunciation tail from the last stressed vowel |
| Homophones | 2,018 | Matching phones ignoring stress |
| Sound-alike | 180 | Direct enumeration of one-phone substitutions |
| Dictionary | 2,020 | Exact vocabulary membership |
| Synonyms | 2,020 | Word card links in both directions |
| Antonyms | 2,018 | Word card links in both directions |

The pronunciation reference uses the [pinned CMUdict revision](https://github.com/cmusphinx/cmudict/tree/74790861f652b15e4ac49015a90074ad62a27690) and its raw phonemes. For example, `rat` is `R AE1 T` and `arty` is `AA1 R T IY0`. Their R T consonant sequence matches. The synonyms and antonyms checks test retrieval against the bundled cards, not whether a link applies to every sense of a word.

A fast first tap originally opened a scheduled guide over Anagram. The new checks tap as soon as the page is ready, verify window focus and keyboard visibility across the delayed guide interval, and type a character. The first-visit regression failed on Anagram before the fix and passed afterward. A separate test covers eight previously visited sections. Visual checks confirmed the keyboard stayed open after one tap on Dictionary and Synonyms. Another regression test covers `???*`, which must require at least three letters. Saved variable-length queries now preserve that editing mode even without a star.

## Visual review

On the phone, inspect the gear, themed settings card, appearance rows, alphabetical font picker, previewed type, status bar, spotlight, tour progress and chapter break. The review caught a temporary preference cleanup problem and a pale status bar after switching colors. Both were corrected. A screenshot check supplements the interaction tests because a working button can still have a misplaced highlight.

Android frame statistics for the debug app included 13 slow frames out of 565 during startup and initial interaction. A separate walkthrough sample after resetting the counters had 5 slow frames out of 385, with a 15 ms 95th percentile and a 22 ms 99th percentile. These are separate intervals on one device. They do not establish an improvement percentage or guarantee performance on other devices.

## Repeat checks

Use a test phone or a separate Android profile for instrumentation. Some tests exercise normal search history. Keep the device unlocked, the app visible and the screen unobstructed during screenshot tests.

```powershell
.\gradlew.bat --max-workers=1 :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
python -B tools/verify_lexicon.py --deep app/build/outputs/apk/debug/app-debug.apk
python -B tools/verify_relations.py
.\gradlew.bat --max-workers=1 :app:connectedDebugAndroidTest
```

The relations check uses the SQL files exported to `app/build/qa/plans` by the JVM suite. If missing, run `:app:testDebugUnitTest --rerun-tasks`. The first run of the Python check downloads the pinned CMUdict text into the ignored build directory and validates its SHA-256. The app remains offline.

## Remaining coverage

Review on other Android versions and screen sizes, in landscape, with large system type, TalkBack and additional font and palette combinations. Device fonts can differ between vendors. Play Billing purchase, restore and refund flows require Play license testers. The Play bundle must be signed before distribution.
