# Building Letterly

[User guide](../README.md) · [QA](QA.md) · [Play checklist](PLAY.md)

## Build

Use JDK 21, Android SDK platform 36.1 and the included Gradle 9.6.0 wrapper. The project uses Android Gradle Plugin 9.5.3 and Kotlin 2.3.0. The minimum supported Android version is 6.0. The default build includes all search and export tools without billing. It requires no network permission for dictionary use.

```powershell
.\gradlew.bat --no-daemon "-Dorg.gradle.jvmargs=-Xmx768m -Dfile.encoding=UTF-8" testDebugUnitTest assembleDebug assembleDebugAndroidTest assembleRelease bundleRelease lintDebug
python -B tools/verify_lexicon.py --deep app/build/outputs/apk/release/app-release-unsigned.apk
python -B tools/verify_relations.py
```

The optional Play edition uses Google Play Billing for unlimited saved searches and list export. It includes three saved searches for free. No other search tools require payment. Test via Play license testers. This edition uses client-side checks, acknowledges completed purchases and refreshes ownership when the activity resumes. A locally cached entitlement is not proof of current ownership.

```powershell
.\gradlew.bat --no-daemon "-Dorg.gradle.jvmargs=-Xmx768m -Dfile.encoding=UTF-8" -PletterlyPlay=true bundleRelease
python -B tools/verify_lexicon.py app/build/outputs/bundle/release/app-release.aab
```

Sign the offline APK with the GitHub release key for updates. Sign the Play bundle separately with the Play upload key. Both editions use the same package ID. See [release checklist and drafts](PLAY.md) for account setup, privacy review, listing copy and a manual test plan. The GitHub Actions workflow runs only on a manual dispatch and does not deploy or sign builds.

## Data and verification

See the [QA report](QA.md) for coverage, device checks and known limitations.

The packaged assets include a manifest, licenses and compressed chunks of an indexed SQLite database. First launch verifies and installs it in the app’s private storage. User data is stored separately. No dictionary download is needed on device.

For a data refresh, use Python 3.10 or later, with several GB of free scratch space. The large English Wiktionary extract covers many languages. The importer streams it, filters for English and stores an intermediate database under ignored `build/lexicon`. Use a new source snapshot in that folder when deliberately refreshing. Check the generated counts, SHA-256, license notices and package size before distributing an update.

```powershell
python -m pip install --target build/qa/freqtools wordfreq==3.1.1 msgpack --no-deps
python -m pip install --target build/qa/corpus-tools duckdb==1.4.3 orjson==3.11.5
python -B tools/lexicon.py
python -B tools/card_blocks.py
python -B tools/verify_sources.py
python -B tools/verify_lexicon.py --deep
```

The `--deep` flag checks all anagram signatures, compressed entries, meanings, examples and bundled font licenses. The additional checks process one entry at a time.

The current package uses 24 chunks. Package schema 5 adds the definition and subject index, CMUdict stress and sound data, spelling categories, crossword keys and extra-title ranking. The default importer uses the [raw feed](https://kaikki.org/dictionary/rawdata.html). To reproduce the current selection with the archived English snapshot, supply the exact `english.jsonl.gz` identified by the manifest and use `python -B tools/lexicon.py --snapshot`. Run `python -B tools/verify_sources.py build/edition` for the staged data, or omit the directory for the default workspace. The audit checks the three file digests before comparing the records.

### Games, exams and themes

The three v1 files in assets are versioned together. The ordered target pool has 808 familiar words. Keep the order and the random draws stable. Run `python -B tools/game_sounds.py --check build/edition/compact.sqlite` to verify target and exercise membership, crossword partners and pronunciation keys without modifying assets. Omit `--check` only to regenerate the sound file. When changing questions, retain a reader for the old daily history. Changing seed order, pronunciations or targets requires a new version. Campaign numbers represent repeatable draws and can revisit a puzzle. Validation uses the built-in vocabulary, excluding personal words.

The 72 original learning entries cover three difficulty levels. Each record stores the spelling, part of speech, gloss, contextual synonym, optional antonym and a sentence containing one blank. Keep 24 per group for this format. The generator draws 20 different entries, selecting antonym items first. See `ChallengeTest` and `ToneTest` for deterministic and contrast checks.

To refresh the [device profile](https://developer.android.com/topic/performance/baselineprofiles/manually-create-measure), capture the app’s ART text dump after the test journeys and run `python -B tools/profile.py build/qa/runtime-prof.txt`. Remeasure frame timings on a physical release build before making performance claims.

### Older package formats

The previous schema 4 added the `pattern_extra` index to the existing SQLite format (user version 3). The index stores each extra title with its normalized key, position count, grammar flags and repeated-letter flag. Pattern uses the key for matching and the original title for display, export and card lookup. A plain grid keeps the A–Z vocabulary unless the wider search is enabled.

The 3.1.0 release uses ten chunks. Keep all chunks and `lexicon.meta` from the same build together. The app verifies the new file before replacing the old one. See [3.1.0 release notes](releases/v3.1.0.md) for the APK checksum and signing certificate.

The verifier reconstructs the database, checks its digest and SQLite integrity, compares example queries to an independent scan and inspects sample details. Host timing is not phone performance. The instrumentation suite under `app/src/androidTest` requires a connected Android device. Keep it unlocked and Letterly in the foreground. The spotlight test checks actual screen pixels against the field positions in a dialog, including after scrolling. It processes screenshots in memory and discards them after each check.
