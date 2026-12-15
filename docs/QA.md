# Letterly Android QA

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
