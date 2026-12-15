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

[Visual walkthrough](#visual-walkthrough) · [Try a puzzle](#try-a-five-letter-pattern) · [Customize the app](#settings-and-appearance) · [Build from source](#build)

## Download and install

1. On Android 6.0 or newer, [download **Letterly-3.0.0.apk**](https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk). The APK is 167.5 MB. The source archives are for developers.
2. Open the APK in Downloads and tap **Install**. If Android asks, allow this browser or file manager to install apps. You can turn that permission off again afterward.
3. Launch **Letterly**. The first launch unpacks about 245 MB of dictionary data in addition to the app. Keep that space free and let setup finish. The dictionary is already in the APK.

<details>
<summary>What does the first launch look like?</summary>

<p align="center"><a href="docs/guide/loading.png"><img src="docs/guide/loading.png" width="206" alt="First launch unpacking the offline dictionary at 25 percent"></a></p>

The percentage shows local setup progress. You can leave Wi-Fi and mobile data off. If setup fails, check your free storage and tap **Retry**.

</details>

This GitHub edition includes unlimited saved searches and export. It has no ads, purchases, accounts or internet permission.

**Already using Letterly?** Version 3 installs alongside version 2 and keeps its data separate. A local version 3 debug build uses the same app ID with a different signature. Keep it installed if you need its saved data. Uninstalling it erases that data.

## Visual walkthrough

The red numbers point to controls in each screenshot. Follow the matching numbers under the image. Tap an image to enlarge it. The numbers **inside** the squares are letter positions.

| Find words | Explore meanings and sounds | Manage Letterly |
| --- | --- | --- |
| [Pattern](#try-a-five-letter-pattern) · [Insert or remove](#change-the-word-length) | [Dictionary and word cards](#dictionary-and-word-cards) | [Save and export](#save-and-export) |
| [Filters](#more-filters) · [Wildcards](#flexible-patterns) | [Synonyms and antonyms](#synonyms-and-antonyms) | [Saved and history](#saved-and-history) |
| [Anagram](#anagram) | [Rhymes and homophones](#rhymes-and-homophones) | [Settings and appearance](#settings-and-appearance) |
| [Resize results](#work-with-results) | [Sound-alike and consonants](#sound-alike-and-consonants) | [Guided tours](#guided-tours) · [Help and licenses](#help-and-licenses) |

### Find your way around

<p align="center"><a href="docs/guide/navigate.png"><img src="docs/guide/navigate.png" width="520" alt="Letterly header showing the section strip, Tour and the settings gear"></a></p>

① **Tabs** · Tap a tab, scroll the strip to see all ten, or swipe across the page. Each section keeps its own inputs.<br>
② **Tour** · Play a guided example in the current tab. On your first visit the guide starts automatically unless you begin editing.<br>
③ **Gear** · Open Settings for appearance, search tips, sources, licenses and privacy.

## Try a five-letter pattern

Imagine you remember `C _ A _ E`. The blank positions could be any letters. Here is how to get all **27 matches** and then narrow them to four.

| 1. Choose a length | 2. Choose positions |
| --- | --- |
| [<img src="docs/guide/start.png" width="350" alt="Enter a word size or tap a quick size from four to eight">](docs/guide/start.png) | [<img src="docs/guide/boxes.png" width="350" alt="Empty squares with positions one, three and five highlighted">](docs/guide/boxes.png) |
| ① Enter `5` in **Word size**. The range is 1–32.<br>② Tap **Set size**.<br>③ Or tap **5** on the shortcut row. This also sets the size. | ① Tap position **1**. Include `c` and apply it.<br>② Repeat at **3** with `a`.<br>③ At **5**, include `e`. Leave **2** and **4** blank.<br>④ Tap **Find words** once you have set all three. |

| 3. Fix one letter | 4. Read the results |
| --- | --- |
| [<img src="docs/guide/single.png" width="350" alt="Position one in the dark theme with C as the only allowed letter">](docs/guide/single.png) | [<img src="docs/guide/pattern.png" width="350" alt="C, A and E set on the grid above 27 results">](docs/guide/pattern.png) |
| ① Type `c` in **Include letters** and keep Exclude empty.<br>② Tap **Apply**, then set the other two known positions the same way. | ① Check **+C**, **+A** and **+E**.<br>② Tap **Find words** once. Pattern edits now refresh the results live.<br>③ Open **More filters** to narrow them.<br>④ Drag the divider to resize the panels.<br>⑤ Tap **cease** to read the entry. |

### Allow or rule out several letters

Try these variations separately from the five-letter puzzle. The light and dark examples use the same controls.

| Allow alternatives | Exclude only at this position |
| --- | --- |
| [<img src="docs/guide/position.png" width="350" alt="Two comma-separated letters in each field">](docs/guide/position.png) | [<img src="docs/guide/excluded.png" width="350" alt="Position two with B and D excluded and no include list">](docs/guide/excluded.png) |
| ① Type `c,s` to allow C **or** S in this position.<br>② The example also excludes B and D. With the C or S limit in place, those exclusions are already covered.<br>③ Tap **Apply** to keep the rule. A square with both lists shows how many letters you added to each. | ① Leave Include empty. Enter `b,d` in **Exclude letters** to allow any letter except B and D here.<br>② Tap **Apply**. To reset the square, open it again, clear both fields and apply. |

### Change the word length

Open any square. To follow this example, set the two rules above and tap square **2**. **Insert before** adds a blank to its left. **Insert after** adds one to its right. Existing rules move with their squares.

| Insert, remove or cancel | Follow a rule as it moves |
| --- | --- |
| [<img src="docs/guide/insert.png" width="350" alt="Position dialog with the two insert commands, removal and Cancel">](docs/guide/insert.png) | [<img src="docs/guide/shift.png" width="350" alt="After inserting a blank, the B and D exclusion is in position three">](docs/guide/shift.png) |
| ① **Insert before** shifts this rule one place right.<br>② **Insert after** leaves this rule in place.<br>③ **Remove this position** deletes its rule and shifts later squares left.<br>④ **Cancel** discards pending edits. | ① Position **1** keeps the include and exclude lists.<br>② A new blank now occupies position **2**.<br>③ The B and D exclusion moved to **3**. Tap **2** and remove it to shift the rule back. |

| After removing the blank | Fix a conflicting rule |
| --- | --- |
| [<img src="docs/guide/removed.png" width="350" alt="The grid is back to five squares with the rules in positions one and two">](docs/guide/removed.png) | [<img src="docs/guide/conflict.png" width="350" alt="The letter S is both included and excluded and the editor flags the conflict">](docs/guide/conflict.png) |
| ① The first square keeps both lists.<br>② The second square again excludes B and D. Other positions remain open. | ① The first field allows C or S.<br>② The second field excludes S.<br>③ Clear S from one field before tapping **Apply** again. |

### Work with results

| Resize the panels | Browse the larger list |
| --- | --- |
| [<img src="docs/guide/results.png" width="350" alt="Results handle above Save, Export and the first match">](docs/guide/results.png) | [<img src="docs/guide/expanded.png" width="350" alt="An expanded results panel with a highlighted match">](docs/guide/expanded.png) |
| ① Drag up to expand results or down for the editor. Tap the handle to cycle among three sizes.<br>② **Save** keeps the query and filters.<br>③ **Export** writes every match.<br>④ Tap a tile to read a word card. | ① Scroll each half independently. The editor stays above the handle.<br>② Tap **chase** or keep scrolling. The list loads continuously without page buttons. |

### When nothing matches

| Check the query | Try again |
| --- | --- |
| [<img src="docs/guide/retry.png" width="350" alt="Exact lookup for abcxyz with no matches">](docs/guide/retry.png) | [<img src="docs/guide/found.png" width="350" alt="Corrected spelling listen returns one result">](docs/guide/found.png) |
| ① Replace an unknown spelling like `abcxyz`.<br>② Use **Clear** to reset the section. In Pattern and Anagram use **Clear all** or loosen a filter.<br>③ Drag down if you need more room to edit. | ① Type `listen`.<br>② Tap **Look up** again.<br>③ Tap the result to read the entry. |

## More filters

In **Pattern**, set a size first. Tap **More filters**, drag the divider down and scroll the upper panel. **Anagram** shares the letter, count, vocabulary and sorting controls. Try these settings on `c?a?e`.

| Where letters go | How often letters appear |
| --- | --- |
| [<img src="docs/guide/letters.png" width="350" alt="Letter filters filled with ra, xz, c, e and ra">](docs/guide/letters.png) | [<img src="docs/guide/counts.png" width="350" alt="Exact counts e1,a1, two vowels and no repeated letters">](docs/guide/counts.png) |
| ① **Hide filters** folds the controls away and keeps their values.<br>② **Must contain** `ra` requires R and A anywhere. Use `ee` for at least two Es.<br>③ **Exclude everywhere** `xz` rejects X and Z across the whole word.<br>④ **Starts with** `c` fixes the prefix.<br>⑤ **Ends with** `e` fixes the suffix.<br>⑥ **Contains sequence** `ra` keeps R immediately before A. | ① **Exact counts** `e1,a1` means exactly one E and one A. Use `e2,t1` for two Es and one T.<br>② **Vowel count** takes a number from 0 to 32. In `crane`, A and E make **2**. Only A, E, I, O and U count. Leave blank for any number.<br>③ **No repeated letters** rules out any spelling that uses a letter twice. Turn this off for `e2`. |

| Which words to include | Check the narrowed list |
| --- | --- |
| [<img src="docs/guide/order.png" width="350" alt="Common vocabulary and Noun selected with alphabetical sorting enabled">](docs/guide/order.png) | [<img src="docs/guide/narrow.png" width="350" alt="Four matches remain, including crane and crape">](docs/guide/narrow.png) |
| ① Choose **Common** for the regular US and UK spelling lists, **Extended** for larger lists or **All** to add Wiktionary entries.<br>② Choose **Noun**. A part-of-speech filter skips entries without a matching label. **Any** removes this restriction.<br>③ Check **Sort A to Z** for alphabetical order. The default groups spellings by list tier, then alphabetizes each group.<br>④ Leave variable length off for this puzzle. | ① After **Apply filters**, drag up to see the four matches.<br>② The matches are *crane*, *crape*, *crate* and *crave*. Tap **crane**. It begins with C, contains RA, ends in E and has two vowels. |

### Flexible patterns

Use **Clear all** to start fresh, set a size to expose **More filters**, then switch to a typed pattern. The typed expression replaces the square rules while this option is on.

| Switch to wildcards |
| --- |
| [<img src="docs/guide/flex.png" width="350" alt="Flexible pattern c?*e with minimum 4 and maximum 8">](docs/guide/flex.png) |
| ① Turn on **Use a variable length instead of squares**.<br>② Enter `c?*e`. You can use at most one star.<br>③ Set **Min length** to `4` and **Max length** to `8`. Leave a bound empty for the full range of 1–32.<br>④ Tap **Apply filters**.<br>⑤ Use **Clear all** to reset the section. |

| Symbol | What it matches | Try it |
| --- | --- | --- |
| `?` | Exactly one unknown letter | `c?a?e` matches *chase*. |
| `*` | Any gap, including no letters | `cr*e` matches *crane* and *create*. |
| `[ae]` | A or E in this position | `b[ae]t` matches *bat* and *bet*. |
| `[^s]` | One letter other than S | `[^s]at` matches *cat* and excludes *sat*. |

## Anagram

| Use every tile | Allow blanks or shorter words |
| --- | --- |
| [<img src="docs/guide/anagram.png" width="350" alt="The six letters in listen produce seven words including silent">](docs/guide/anagram.png) | [<img src="docs/guide/blank.png" width="350" alt="Anagram entry liste? with shorter words enabled">](docs/guide/blank.png) |
| ① Type `listen` and leave **Include shorter words** off.<br>② Tap **Find words**. Each tile is used once. The original word can also appear.<br>③ Tap **silent** or another result to read it. | ① Enter `liste?`. The question mark is one blank tile.<br>② Enable **Include shorter words** to allow unused tiles.<br>③ Open **More filters** for the same letter and count rules plus length limits. Tap **Apply filters** to run them. |

## Dictionary and word cards

Enter one English word using A–Z. Letterly looks up the exact spelling. You can also tap any result in another tab to open the same scrollable card.

| Look up a word | Read and bookmark |
| --- | --- |
| [<img src="docs/guide/dictionary.png" width="350" alt="Exact dictionary lookup for listen with one matching entry">](docs/guide/dictionary.png) | [<img src="docs/guide/card.png" width="350" alt="The verb listen with pronunciation, two definitions, examples and bookmark controls">](docs/guide/card.png) |
| ① Enter `listen`.<br>② Tap **Look up** or the keyboard search action.<br>③ Tap **listen** to open the entry. | ① Check the part of speech. A word may have several.<br>② Read the pronunciation in phonetic notation.<br>③ Read the numbered meanings.<br>④ See the example sentence for this sense.<br>⑤ Tap **Save word** to bookmark it.<br>⑥ Tap **Close** to return to the same list. |

| Scroll down for word relationships | Keep scrolling for language notes |
| --- | --- |
| [<img src="docs/guide/links.png" width="350" alt="Forms, synonyms, antonyms, related words and the Unsave button">](docs/guide/links.png) | [<img src="docs/guide/origin.png" width="350" alt="Bengali translation and word origin in the entry for listen">](docs/guide/origin.png) |
| ① **Other forms** shows spellings such as *listened* and *listening*.<br>② Read the **Synonyms**.<br>③ Check the **Antonyms**.<br>④ Explore **Related words**.<br>⑤ **Unsave** removes the bookmark. | ① **বাংলা** shows a Bengali translation when available.<br>② **Word origin** gives the available etymology. Scroll to the bottom for attribution. |

<details>
<summary>Why does a plural point to another word?</summary>

| Find the base form |
| --- |
| [<img src="docs/guide/forms.png" width="350" alt="The entry for books points to book as its base word">](docs/guide/forms.png) |
| ① Look up `books` and scroll to **Base word**. For the main entry, type `book` in Dictionary. |

</details>

The offline index contains **779,630 spellings** and **777,223 word cards** with **1,005,057 senses** and **52,196 examples**. Some spellings have no definition. Pronunciation, examples, translations and other fields depend on the source entry. Phrases, punctuation and accented letters are outside the search index.

## Synonyms and antonyms

These tabs follow English Wiktionary links in both directions. A word may have several senses, so open a result to check its meaning in context.

| Synonyms | Antonyms |
| --- | --- |
| [<img src="docs/guide/synonym.png" width="350" alt="The Synonyms tab shows acceptable among twenty results for good">](docs/guide/synonym.png) | [<img src="docs/guide/antonym.png" width="350" alt="The Antonyms tab shows bad among nineteen results for good">](docs/guide/antonym.png) |
| ① Enter `good`.<br>② Tap **Find words**.<br>③ Tap **acceptable** to check how closely it fits your sentence. | ① Enter the same word, `good`.<br>② Tap **Find words**.<br>③ Tap **bad** to read one opposite. |

## Rhymes and homophones

The four sound tabs use American English pronunciations from CMUdict. A word must have a pronunciation in the local index to match. Any listed pronunciation can qualify.

| Rhymes | Homophones |
| --- | --- |
| [<img src="docs/guide/rhyme.png" width="350" alt="Light returns alight in the Rhymes tab">](docs/guide/rhyme.png) | [<img src="docs/guide/homophone.png" width="350" alt="Sea returns see among other spellings">](docs/guide/homophone.png) |
| ① Enter `light`.<br>② Tap **Find words** to match sounds from the last stressed vowel onward.<br>③ Open **alight**. It shares the ending sound. | ① Enter `sea`.<br>② Tap **Find words** for the same sounds in order, ignoring stress.<br>③ Open **see**. Its spelling and meaning differ. |

## Sound-alike and consonants

| Sound-alike | Consonants |
| --- | --- |
| [<img src="docs/guide/sound.png" width="350" alt="Cat returns bat as a single-sound substitution">](docs/guide/sound.png) | [<img src="docs/guide/consonant.png" width="350" alt="Rat returns arty because the consonant sounds stay in order">](docs/guide/consonant.png) |
| ① Enter `cat`.<br>② Tap **Find words** to replace exactly one spoken sound.<br>③ Open **bat**. Only the initial sound changed. | ① Enter `rat`.<br>② Tap **Find words** to ignore vowels and compare consonants in order.<br>③ Open **arty**. In the indexed pronunciation, *rat* is `R AE1 T` and *arty* is `AA1 R T IY0`. Both leave **R → T**. |

## Save and export

**Save word** bookmarks an entry. **Save** in a results panel keeps the search itself, including its rules. Both work offline.

| Save the current search | Remove the saved query or export again |
| --- | --- |
| [<img src="docs/guide/results.png" width="350" alt="Save and Export on the results panel">](docs/guide/results.png) | [<img src="docs/guide/saved-search.png" width="350" alt="Unsave and Export beside the 27-match count">](docs/guide/saved-search.png) |
| ① Drag the handle up to reveal the panel.<br>② Tap **Save**. Reopen this query later in **Saved → Searches**.<br>③ Tap **Export** to create a text file containing every match.<br>④ Tap a result if you want to save just one word from its card. | ① Tap **Unsave** to remove the saved query. You can still read its results.<br>② Tap **Export**. In the Android file picker, choose a destination, keep or rename `Letterly.txt` and tap **Save**. Choose a local folder for an offline copy. |

## Saved and history

Swipe to the last tab. Saved words, queries and the last 50 searches are stored on this device.

| Words | Searches |
| --- | --- |
| [<img src="docs/guide/words.png" width="350" alt="The Words list contains listen and crane">](docs/guide/words.png) | [<img src="docs/guide/searches.png" width="350" alt="Saved anagram and pattern queries">](docs/guide/searches.png) |
| ① Open **Words**.<br>② Tap **listen** to read it again. Use **Unsave** on the card to remove it. | ① Open **Searches**.<br>② Tap a saved query to restore its settings and run it again. |

| History | Confirm or go back |
| --- | --- |
| [<img src="docs/guide/history.png" width="350" alt="The History page shows recent rhyme and dictionary queries">](docs/guide/history.png) | [<img src="docs/guide/confirm.png" width="350" alt="Clear search history dialog offering Cancel or Clear">](docs/guide/confirm.png) |
| ① Open **History**.<br>② Tap a previous search to repeat it.<br>③ Tap **Clear history** to open the confirmation. | ① **Cancel** keeps your history.<br>② **Clear** removes recent queries. Saved searches and favorite words stay in place. |

## Settings and appearance

Tap the gear in the header. The default theme is **Ocean**. Color, display and typeface changes preview immediately. **Apply** keeps the preview. **Cancel**, Android Back or dismissing the dialog restores the previous appearance.

| Open Settings | Choose what to preview |
| --- | --- |
| [<img src="docs/guide/settings.png" width="350" alt="Gear menu with shortcuts to appearance, tips, source notices, font licenses and privacy">](docs/guide/settings.png) | [<img src="docs/guide/appearance.png" width="350" alt="Appearance menu with color, display mode, typeface and reduced motion">](docs/guide/appearance.png) |
| ① **Appearance** opens customization.<br>② **Search tips** explains the input formats.<br>③ **Dictionary sources and licenses** lists the data providers.<br>④ **Font licenses** opens a searchable list.<br>⑤ **Privacy** explains on-device storage.<br>⑥ **Close** returns to the current tab. | ① **Color** opens 18 palettes.<br>② **Display** controls light and dark surfaces.<br>③ **Typeface** opens the font browser.<br>④ **Reduce motion** limits animation and starts the guides paused. |

| Choose a palette | Choose a display mode |
| --- | --- |
| [<img src="docs/guide/colors.png" width="350" alt="Iris highlighted in the color picker">](docs/guide/colors.png) | [<img src="docs/guide/display.png" width="350" alt="Follow device, Light and Dark in the display selector">](docs/guide/display.png) |
| ① Scroll and tap a name to preview it. Try **Iris** for purple. A check marks the current choice.<br>② **Close** leaves the picker without choosing a different color. | ① **Follow device** uses the phone’s preference.<br>② **Light** keeps light surfaces.<br>③ **Dark** keeps dark surfaces. Try this with Iris. |

| Compare fonts | Filter by name |
| --- | --- |
| [<img src="docs/guide/fonts.png" width="350" alt="Alphabetical list of 86 typefaces with live samples in dark mode">](docs/guide/fonts.png) | [<img src="docs/guide/font-search.png" width="350" alt="Searching for sans narrows the font list to Alegreya Sans">](docs/guide/font-search.png) |
| ① Scroll or start typing in **Search fonts**.<br>② Compare the **Letterly Ag** sample next to each name. There are 76 bundled fonts and 10 platform choices that can vary by phone. | ① Type part of a name, such as `sans`. Clear the field to see the full list.<br>② Tap **Alegreya Sans** to see the font in the appearance preview. |

### Keep or discard your changes

| Review the combined preview | After tapping Apply |
| --- | --- |
| [<img src="docs/guide/preview.png" width="350" alt="Iris, dark display and a new font before applying the settings">](docs/guide/preview.png) | [<img src="docs/guide/applied.png" width="350" alt="The Pattern tab now uses the Iris palette, dark surfaces and the new font">](docs/guide/applied.png) |
| ① **Reset preview** restores Ocean, Follow device, System and normal motion in the preview.<br>② **Cancel** returns to the last saved appearance.<br>③ **Apply** saves the current choices. | ① Reopen the gear to adjust the choices again.<br>② Swipe to another section to see the same theme across the app. |

## Guided tours

Open any tab and tap **Tour**. Watch the sample inputs, highlighted controls and results. Each chapter announces its end. The demo leaves your own searches, favorites and files alone.

| Follow the demonstration | Take your time |
| --- | --- |
| [<img src="docs/guide/tour.png" width="350" alt="The first Pattern tour step spotlights Word size and shows progress">](docs/guide/tour.png) | [<img src="docs/guide/manual.png" width="350" alt="The tour is paused with Back, Play and Next controls">](docs/guide/manual.png) |
| ① **Skip tour** returns to the app. Tap **Tour** to restart later.<br>② **Back** revisits a step after you advance.<br>③ **Pause** holds the explanation.<br>④ **Next** moves ahead without waiting. | ① **Back** revisits the previous example.<br>② **Play** resumes autoplay, including when reduced motion is enabled.<br>③ **Next** advances one step while paused. |

| Finish a section |
| --- |
| [<img src="docs/guide/done.png" width="350" alt="Saved tour complete with Replay and Done buttons">](docs/guide/done.png) |
| ① **Replay** repeats the current section.<br>② **Done** closes the guide. Switch tabs for a different tour. |

## Help and licenses

Open the gear to read these pages offline.

<details>
<summary>Search tips, dictionary credits and privacy</summary>

| Search tips | Dictionary sources and licenses |
| --- | --- |
| [<img src="docs/guide/tips.png" width="350" alt="In-app instructions for Pattern and other searches">](docs/guide/tips.png) | [<img src="docs/guide/sources.png" width="350" alt="Attribution page for the spelling lists, pronunciation data and dictionary">](docs/guide/sources.png) |
| ① Scroll for examples and tap **Close** to return to Settings. | ① Scroll to read the source details and notices. Tap **Close** when finished. |

| Privacy |
| --- |
| [<img src="docs/guide/privacy.png" width="350" alt="Privacy panel describing history, export and the optional Play edition">](docs/guide/privacy.png) |
| ① Read what stays on the device and what happens if you export to a cloud folder. Tap **Close**. |

</details>

<details>
<summary>Find the license for a bundled font</summary>

| Find the font | Read the notice |
| --- | --- |
| [<img src="docs/guide/license-list.png" width="350" alt="The licenses picker lists 76 bundled fonts">](docs/guide/license-list.png) | [<img src="docs/guide/license.png" width="350" alt="ABeeZee copyright and SIL Open Font License">](docs/guide/license.png) |
| ① Search by font name. The list covers the fonts distributed with Letterly.<br>② Tap a family, such as **ABeeZee**. | ① Scroll to read the notice. Tap **Close** to return. |

The 76 bundled regular fonts come from [Google Fonts](https://github.com/google/fonts/tree/main/ofl). Each original font and its Open Font License notice are in [the fonts directory](app/src/main/assets/fonts).

</details>

*Captured in a separate Letterly 3.0.0 test installation on an Infinix X6728 with sample searches. The red numbers and outlines appear only in this guide.*

[Back to the walkthrough](#visual-walkthrough) · [Download and install](#download-and-install) · [QA report](docs/QA.md)

<details>
<summary>View the original screenshots without annotations</summary>

[Pattern](docs/screenshots/pattern.png) · [Anagram](docs/screenshots/anagram.png) · [Word card](docs/screenshots/entry.png)

</details>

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
