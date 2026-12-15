<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="88" alt="">
</p>
<h1 align="center">Letterly</h1>
<p align="center">Find the word you almost remember. Search 779,630 English spellings offline on Android.</p>
<p align="center">
  <strong><a href="https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk">Download Letterly 3.0.0 for Android ↓</a></strong>
  · <a href="https://github.com/Abid-Al-Hossain/Lettery_V2/releases/tag/v3.0.0">Release notes</a>
  · <a href="https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk.sha256">SHA-256</a>
</p>

## Download and install

1. On Android 6.0 or newer, [download **Letterly-3.0.0.apk**](https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk). The APK is 167.5 MB. The source archives are for developers.
2. Open the APK in Downloads and tap **Install**. If Android asks, allow this browser or file manager to install apps. You can turn that permission off again afterward.
3. Launch **Letterly**. The first launch unpacks about 245 MB of dictionary data in addition to the app. Keep that space free and let setup finish. The dictionary is already in the APK.

This GitHub edition includes unlimited saved searches and export. It has no ads, purchases, accounts or internet permission.

**Already using Letterly?** Version 3 installs alongside version 2 and keeps its data separate. A local version 3 debug build uses the same app ID with a different signature. Keep it installed if you need its saved data. Uninstalling it erases that data.

## Try a five-letter pattern

Set **Word size** to **5**. Tap boxes **1**, **3** and **5** and include **C**, **A** and **E** respectively. Leave the other boxes open. Tap **Find words** to see all 27 matches for `c?a?e`, including *cease*, *chafe* and *chase*. Drag the blue handle up to see more, or edit a box to narrow the list.

<p align="center">
  <img src="docs/screenshots/pattern.png" width="31%" alt="Five positions with C, A and E set and 27 matches below">
  <img src="docs/screenshots/anagram.png" width="31%" alt="Anagrams of listen include enlist, silent and tinsel">
  <img src="docs/screenshots/entry.png" width="31%" alt="The word card for bank shows pronunciation and several noun meanings">
</p>

Tap any result to see its word card. Depending on the entry, you can read definitions, example sentences, pronunciations, related words, forms, origins and Bengali translations. The screenshots above show the app running on an Infinix X6728.

## Search

Swipe between the ten tabs or scroll the tab bar. Each section offers an automatic first-use walkthrough and a Tour button to reopen it. Starting to interact with the search editor defers the automatic guide for that visit. Search tabs show the editor and results at the same time. Drag the divider to resize, tap it to cycle between sizes, or scroll either panel independently.

- Pattern begins with a word length of 1 to 32. Tap numbered squares to include or exclude comma-separated letters. Insert or remove a square anywhere. Tap Find words, then edit rules for live results.
- More filters handles required and banned letters, repeated counts, prefixes, suffixes, sequences, vowels, unique letters, vocabulary, part of speech and sorting. The optional variable-length field accepts `?` for one unknown letter, `*` for a gap, `[rl]` for alternatives and `[^s]` for exclusions.
- Anagram uses each supplied tile once, supports blanks and optionally includes shorter words.
- Dictionary performs an exact lookup. Synonyms and Antonyms search indexed English Wiktionary links in both directions.
- Rhymes, Homophones, Sound-alike and Consonants use CMUdict. Sound-alike substitutes one phoneme. Only pronunciations in the offline index can match. Consonants compares spoken consonants in order, ignoring vowels. For example, rat and arty both leave R followed by T in CMUdict.
- Results use a continuous RecyclerView. A small cache loads nearby SQLite rows on demand. Common first sorts by spelling-list tier then alphabetically.
- Saved keeps favorites, saved searches and the last 50 searches on your device. Export writes the entire matching list to an Android document destination.

Searches work on single English words of 1–32 letters. The word index combines regular and large ESDB spelling lists with additional Kaikki entries. Proper names, spaces, punctuation, non-ASCII letters and some grammatical categories are outside this edition. Not every spelling has a dictionary entry. Examples use available usage examples rather than attributed quotations. There are no live search APIs, ad SDKs or developer servers.

## Appearance and guided tours

Open the gear in the header and choose **Appearance**. Ocean blue is the default. Preview 18 palettes and follow the device display mode or choose Light or Dark. Search 86 alphabetized typefaces with samples. The 10 platform choices can vary by phone. Apply saves a preview. Cancel, Back or dismissing the dialog restores the previous settings.

The 76 bundled regular fonts come from [Google Fonts](https://github.com/google/fonts/tree/main/ofl). Each original file and its matching Open Font License notice are in `app/src/main/assets/fonts`. See **Settings → Font licenses** to read the notices offline.

Guides use sample inputs and the installed dictionary. Tap **Pause** to hold a step, **Play** to resume, or **Back** and **Next** to explore at your own pace. Each chapter closes with a progress message. At the end choose Replay or Done. With reduced motion, guides start paused. The guides do not save searches, change favorites or export files.

## Build

Use JDK 21, Android SDK platform 36.1 and the included Gradle wrapper. The minimum supported Android version is 6.0. The default build includes all search and export tools without billing. It requires no network permission for dictionary use.

```powershell
.\gradlew.bat --no-daemon "-Dorg.gradle.jvmargs=-Xmx768m -Dfile.encoding=UTF-8" testDebugUnitTest assembleDebug assembleRelease lintDebug
python -B tools/verify_lexicon.py --deep app/build/outputs/apk/release/app-release-unsigned.apk
python -B tools/verify_relations.py
```

The optional Play edition uses Google Play Billing for unlimited saved searches and list export. It includes three saved searches for free. No other search tools require payment. Test via Play license testers. This edition uses client-side checks, acknowledges completed purchases and refreshes ownership when the activity resumes. A locally cached entitlement is not proof of current ownership.

```powershell
.\gradlew.bat --no-daemon "-Dorg.gradle.jvmargs=-Xmx768m -Dfile.encoding=UTF-8" -PletterlyPlay=true bundleRelease
python -B tools/verify_lexicon.py app/build/outputs/bundle/release/app-release.aab
```

Sign the offline APK with the GitHub release key for updates. Sign the Play bundle separately with the Play upload key. Both editions use the same package ID. See [release checklist and drafts](docs/PLAY.md) for account setup, privacy review, listing copy and a manual test plan. The GitHub Actions workflow runs only on a manual dispatch and does not deploy or sign builds.

## Data and verification

See the [QA report](docs/QA.md) for coverage, device checks and known limitations.

The packaged assets include a manifest, licenses and compressed chunks of an indexed SQLite database. First launch verifies and installs it in the app’s private storage. User data is stored separately. No dictionary download is needed on device.

For a data refresh, use Python 3.10 or later, with several GB of free scratch space. The large English Wiktionary extract covers many languages. The importer streams it, filters for English and stores an intermediate database under ignored `build/lexicon`. Use a new source snapshot in that folder when deliberately refreshing. Check the generated counts, SHA-256, license notices and package size before distributing an update.

```powershell
python -B tools/lexicon.py
python -B tools/verify_lexicon.py
```

Add `--deep` to the verification command to check all anagram signatures, compressed entries, meanings, examples and bundled font licenses. The additional checks process one entry at a time.

The verifier reconstructs the database, checks its digest and SQLite integrity, compares example queries to an independent scan and inspects sample details. Host timing is not phone performance. The instrumentation suite under `app/src/androidTest` requires a connected Android device. Keep it unlocked and Letterly in the foreground. The spotlight test checks actual screen pixels against the field positions in a dialog, including after scrolling. It processes screenshots in memory and discards them after each check.

## Credits

Abid Al Hossain Swakkhar, Denesh Barua Pantho and Fahad Bin Aziz Nabil.

- [English Speller Database](https://github.com/en-wl/wordlist-diff) by Kevin Atkinson and contributors. Full copyright notices in `app/src/main/assets/ESDB.txt`.
- [CMU Pronouncing Dictionary](https://github.com/cmusphinx/cmudict) by Carnegie Mellon University. See `app/src/main/assets/CMU.txt` for license and copyright.
- [Wiktionary contributors](https://en.wiktionary.org/) via [Kaikki and Wiktextract](https://kaikki.org/dictionary/rawdata.html). Adapted database under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). See `app/src/main/assets/Sources.txt` for changes and attribution.
- Earlier project documentation referred to the MIT license for the app code. A corresponding license file was not present in the checkout. Confirm with the contributors before distributing the app code.
