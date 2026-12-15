<p align="center"><img src="app/src/main/ic_launcher-playstore.png" width="84" alt=""></p>
<h1 align="center">Letterly</h1>
<p align="center">An offline English word finder for Android</p>
<p align="center">
  <strong><a href="https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk">Download Letterly 3.0.0</a></strong><br>
  Android 6.0 or later · 167.5 MB APK
</p>

Five letters. Starts with **C**, ends in **E**, and there's an **A** in the middle. Enter the letters you know and Letterly will show you every match in its dictionary. Tap a word to see what it means.

Letterly searches 779,630 English spellings on your phone. Searches, bookmarks and exports are free. You can use the app in airplane mode without an account or ads.

[Install](#download-and-install) · [Try a puzzle](#try-a-five-letter-pattern) · [Browse the guide](#visual-walkthrough) · [Release notes](https://github.com/Abid-Al-Hossain/Lettery_V2/releases/tag/v3.0.0)

## Download and install

1. [Download the APK](https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk) on your Android phone. The [SHA-256 checksum](https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk.sha256) is available if you want to verify the file.
2. Open **Letterly-3.0.0.apk** in Downloads and tap **Install**. If Android asks, allow installs from your browser or file manager. You can switch that permission off afterward.
3. Open **Letterly**. The app needs about **245 MB** of extra space to unpack the included dictionary on first launch.

<details>
<summary>First launch and installation help</summary>

<p align="center"><a href="docs/guide/loading.png"><img src="docs/guide/loading.png" width="200" alt="First launch showing the dictionary 25 percent unpacked"></a></p>

The percentage shows how much of the dictionary is ready. If setup stops, check your phone’s free space and tap **Retry**.

**Already have Letterly 2?** Version 3 installs alongside it. Each version keeps its own data.

**Android says the app conflicts with an existing package?** A test copy of Letterly 3 may use a different signature. Keep that copy if you need its saved words and searches. Uninstalling it erases them.

</details>

## Visual walkthrough

| I want to… | Open |
| --- | --- |
| Fill gaps in a word | [Pattern](#try-a-five-letter-pattern) · [Position rules](#allow-or-rule-out-several-letters) · [Change the length](#change-the-word-length) |
| Narrow a long list | [Filters](#more-filters) · [Wildcards](#flexible-patterns) · [Resize results](#work-with-results) |
| Rearrange letters | [Anagram](#anagram) |
| Check a meaning | [Dictionary](#dictionary-and-word-cards) · [Synonyms and antonyms](#synonyms-and-antonyms) |
| Find words by sound | [Rhymes and homophones](#rhymes-and-homophones) · [Sound-alike and consonants](#sound-alike-and-consonants) |
| Keep a word or a list | [Save and export](#save-and-export) · [Saved and history](#saved-and-history) |
| Make Letterly easier to read | [Colors, fonts and motion](#settings-and-appearance) |
| Get help | [Guided tours](#guided-tours) · [No results](#when-nothing-matches) · [Help and licenses](#help-and-licenses) |

Tap any screenshot to enlarge it. The red numbers match the instructions below each image.

<p align="center"><a href="docs/guide/navigate.png"><img src="docs/guide/navigate.png" width="500" alt="Letterly header with tabs, Tour and the settings gear"></a></p>

① Tap a tab or swipe across the page. Scroll the tab bar to see all ten sections.<br>
② Tap **Tour** for a demonstration of the current section.<br>
③ Tap the **gear** to change the appearance or open help.

## Try a five-letter pattern

Open **Pattern** and try `C _ A _ E`. Leave the two unknown letters blank.

| Choose a length | Pick the known positions |
| --- | --- |
| [<img src="docs/guide/start.png" width="350" alt="Enter a word size or tap a quick size from four to eight">](docs/guide/start.png) | [<img src="docs/guide/boxes.png" width="350" alt="Empty squares with positions one, three and five highlighted">](docs/guide/boxes.png) |
| ① Enter `5` in **Word size**. You can search for 1–32 letters.<br>② Tap **Set size**.<br>③ For lengths 4–8, tap a shortcut instead. | ① Tap square **1** for C.<br>② Use square **3** for A.<br>③ Use square **5** for E.<br>④ Once all three are set, tap **Find words**. |

| Set a letter | Explore all 27 matches |
| --- | --- |
| [<img src="docs/guide/single.png" width="350" alt="Include C at position one and apply the rule">](docs/guide/single.png) | [<img src="docs/guide/pattern.png" width="350" alt="C, A and E set on the grid above 27 results">](docs/guide/pattern.png) |
| ① Enter `c` in **Include letters**. Leave the other field blank.<br>② Tap **Apply**. Repeat with `a` and `e` in their squares. | ① Check the grid for **+C**, **+A** and **+E**.<br>② After the first search, edits refresh the list as you go.<br>③ Tap **More filters** to [narrow the list to four](#more-filters).<br>④ Drag the handle up for more room.<br>⑤ Tap **cease** to read its meanings. |

### Allow or rule out several letters

If the first letter could be C or S, you can search for both at once. A rule affects only the square you tapped.

| Allow C or S | Keep B and D out of position 2 |
| --- | --- |
| [<img src="docs/guide/position.png" width="350" alt="Two comma-separated letters in each field">](docs/guide/position.png) | [<img src="docs/guide/excluded.png" width="350" alt="Exclude B and D at position two">](docs/guide/excluded.png) |
| ① Enter `c,s` in **Include letters**.<br>② **Exclude letters** is optional. The example shows how to enter two exclusions, `b,d`.<br>③ Tap **Apply**. The square shows `+2 -2` when both lists contain two letters. | ① Open square **2**. Leave Include blank and enter `b,d` in **Exclude letters**.<br>② Tap **Apply**. To remove the restriction later, clear both fields and apply again. |

### Change the word length

Suppose you missed a letter between the first two squares. Tap square **2** and choose **Insert before**. The other rules move with their letters.

| Edit the grid | After inserting a blank |
| --- | --- |
| [<img src="docs/guide/insert.png" width="350" alt="Position dialog with the two insert commands, removal and Cancel">](docs/guide/insert.png) | [<img src="docs/guide/shift.png" width="350" alt="After inserting a blank, the B and D exclusion is in position three">](docs/guide/shift.png) |
| ① **Insert before** adds a blank on the left.<br>② **Insert after** adds one on the right.<br>③ **Remove this position** deletes the square and its rule.<br>④ **Cancel** keeps the grid as it was. | ① Square **1** keeps its rules.<br>② The new blank is in position **2**.<br>③ The B and D exclusion moves to **3**. |

| After removing the blank | If a rule won’t apply |
| --- | --- |
| [<img src="docs/guide/removed.png" width="350" alt="The grid is back to five squares with the rules in positions one and two">](docs/guide/removed.png) | [<img src="docs/guide/conflict.png" width="350" alt="The letter S is both included and excluded and the editor flags the conflict">](docs/guide/conflict.png) |
| ① Tap the blank and choose **Remove this position**. The first square stays in place.<br>② The exclusion moves back to **2**. | ① The first field allows C and S.<br>② The second field also excludes S.<br>③ Remove S from one field, then tap **Apply**. |

### Work with results

| Resize the panels | Scroll through matches |
| --- | --- |
| [<img src="docs/guide/results.png" width="350" alt="Save and Export on the results panel">](docs/guide/results.png) | [<img src="docs/guide/expanded.png" width="350" alt="Drag the divider upward to see more of the 27 matches">](docs/guide/expanded.png) |
| ① Drag up for more words or down for more controls. Tap the handle to cycle through three sizes.<br>② **Save** keeps the search and its rules.<br>③ **Export** writes the full list to a text file.<br>④ Tap any word to open its card. | ① Scroll the editor and results independently.<br>② Tap **chase**, or keep scrolling for more words. There are no page buttons. |

## More filters

Return to `C _ A _ E`. Tap **More filters** below **Find words**. Drag the handle down and scroll through the filters. With the settings below, the 27 matches narrow to **crane**, **crape**, **crate** and **crave**.

| Letters and sequences | Counts and repeats |
| --- | --- |
| [<img src="docs/guide/letters.png" width="350" alt="Letter filters filled with ra, xz, c, e and ra">](docs/guide/letters.png) | [<img src="docs/guide/counts.png" width="350" alt="Exact counts e1,a1, two vowels and no repeated letters">](docs/guide/counts.png) |
| ① **Hide filters** folds the panel without clearing your choices.<br>② **Must contain** `ra` requires R and A anywhere. Enter `ee` for at least two Es.<br>③ **Exclude everywhere** `xz` rules out X and Z in every position.<br>④ **Starts with** `c` fixes the first letter.<br>⑤ **Ends with** `e` fixes the last one.<br>⑥ **Contains sequence** `ra` keeps R directly before A. | ① **Exact counts** `e1,a1` means one E and one A. For exactly two Es and one T, use `e2,t1`.<br>② **Vowel count** takes a number from 0 to 32. Enter `2` for *crane* (A and E). Only A, E, I, O and U count. Leave blank to allow any number.<br>③ **No repeated letters** limits each letter to one use. Turn it off for rules like `e2`. |

| Vocabulary and order | Check the four matches |
| --- | --- |
| [<img src="docs/guide/order.png" width="350" alt="Common vocabulary and Noun selected with alphabetical sorting enabled">](docs/guide/order.png) | [<img src="docs/guide/narrow.png" width="350" alt="Four matches remain, including crane and crape">](docs/guide/narrow.png) |
| ① Choose **Common** for the regular US and UK lists. **Extended** adds larger spelling lists. **All** includes Wiktionary entries too.<br>② Select **Noun**. Choose **Any** to include words without a grammar label.<br>③ Check **Sort A to Z**. By default, Letterly puts common spellings first and alphabetizes each group.<br>④ Leave variable length off for this puzzle. | ① Tap **Apply filters**, then drag up to see the list.<br>② Open **crane**. It has RA together, exactly two vowels and no repeated letters. |

### Flexible patterns

Unsure how long the word is? Set a starting size, open **More filters** and switch to a typed pattern. While this option is on, the typed pattern replaces the squares.

| Find words of more than one length |
| --- |
| [<img src="docs/guide/flex.png" width="350" alt="Flexible pattern c?*e with minimum 4 and maximum 8">](docs/guide/flex.png) |
| ① Check **Use a variable length instead of squares**.<br>② Enter `c?*e`. Use at most one star.<br>③ Set **Min length** to `4` and **Max length** to `8`. Leave both blank for the full 1–32 range.<br>④ Tap **Apply filters**.<br>⑤ Tap **Clear all** to start over. |

| Symbol | Meaning | Example |
| --- | --- | --- |
| `?` | One unknown letter | `c?a?e` finds *chase*. |
| `*` | Any number of letters, including zero | `cr*e` finds *crane* and *create*. |
| `[ae]` | Either A or E | `b[ae]t` finds *bat* and *bet*. |
| `[^s]` | Any one letter except S | `[^s]at` finds *cat* and skips *sat*. |

## Anagram

| Use every letter | Use a blank or fewer tiles |
| --- | --- |
| [<img src="docs/guide/anagram.png" width="350" alt="The six letters in listen produce seven words including silent">](docs/guide/anagram.png) | [<img src="docs/guide/blank.png" width="350" alt="Anagram entry liste? with shorter words enabled">](docs/guide/blank.png) |
| ① Type `listen`. Leave **Include shorter words** off.<br>② Tap **Find words**. Each tile is used once. The original word can appear too.<br>③ Tap **silent** to read the entry. | ① Type `liste?`. The question mark represents one blank tile.<br>② Check **Include shorter words** to allow unused tiles.<br>③ Open **More filters** for length limits, required letters and counts. Tap **Apply filters** when ready. |

## Dictionary and word cards

Look up a single English word using A–Z. Tap a result in any tab to open its card.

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

### When nothing matches

Dictionary searches for an exact spelling. Try a different spelling or use **Pattern** if you only know some letters. For a pattern with no matches, remove a restriction or try **All vocabulary**.

| No match for abcxyz | Try a known spelling |
| --- | --- |
| [<img src="docs/guide/retry.png" width="350" alt="Exact lookup for abcxyz with no matches">](docs/guide/retry.png) | [<img src="docs/guide/found.png" width="350" alt="Corrected spelling listen returns one result">](docs/guide/found.png) |
| ① Edit the word directly.<br>② **Clear** resets this tab. Pattern and Anagram have a **Clear all** button.<br>③ Drag the handle down for more room. | ① Enter `listen`.<br>② Tap **Look up**.<br>③ Tap **listen** to read its entry. |

Some spellings have no definition. The dictionary includes 777,223 word cards, 1,005,057 meanings and 52,196 examples. Pronunciations, sentences and translations vary by entry. Searches accept single words without spaces, punctuation or accents.

## Synonyms and antonyms

Is *good* the right word for your sentence? Look up alternatives and opposites, then tap a result to check which meaning fits.

| Synonyms | Antonyms |
| --- | --- |
| [<img src="docs/guide/synonym.png" width="350" alt="The Synonyms tab shows acceptable among twenty results for good">](docs/guide/synonym.png) | [<img src="docs/guide/antonym.png" width="350" alt="The Antonyms tab shows bad among nineteen results for good">](docs/guide/antonym.png) |
| ① Enter `good`.<br>② Tap **Find words**.<br>③ Open **acceptable**. It might suit a passing grade better than a glowing review. | ① Enter `good` in Antonyms.<br>② Tap **Find words**.<br>③ Open **bad** to check the opposite meaning. |

## Rhymes and homophones

The four sound searches use American English pronunciations from CMUdict. A word can match on any of its listed pronunciations. Words without pronunciation data won’t appear in these searches.

| Rhymes | Homophones |
| --- | --- |
| [<img src="docs/guide/rhyme.png" width="350" alt="Light returns alight in the Rhymes tab">](docs/guide/rhyme.png) | [<img src="docs/guide/homophone.png" width="350" alt="Sea returns see among other spellings">](docs/guide/homophone.png) |
| ① Enter `light`.<br>② Tap **Find words** to match sounds from the last stressed vowel onward.<br>③ Open **alight**. It shares the ending sound. | ① Enter `sea`.<br>② Tap **Find words** for the same sounds in order, ignoring stress.<br>③ Open **see**. Its spelling and meaning differ. |

## Sound-alike and consonants

| Sound-alike | Consonants |
| --- | --- |
| [<img src="docs/guide/sound.png" width="350" alt="Cat returns bat as a single-sound substitution">](docs/guide/sound.png) | [<img src="docs/guide/consonant.png" width="350" alt="Rat returns arty because the consonant sounds stay in order">](docs/guide/consonant.png) |
| ① Enter `cat`.<br>② Tap **Find words** to replace exactly one spoken sound.<br>③ Open **bat**. Only the initial sound changed. | ① Enter `rat`.<br>② Tap **Find words** to ignore vowels and compare consonants in order.<br>③ Open **arty**. The vowel sounds differ, but both words have **R** followed by **T**. The Y in *arty* makes a vowel sound. |

## Save and export

Tap **Save word** on a card to bookmark one entry. Tap **Save** above the results to keep the whole search, including the filters.

| Export a word list |
| --- |
| [<img src="docs/guide/saved-search.png" width="350" alt="Unsave and Export beside the 27-match count">](docs/guide/saved-search.png) |
| ① After you save a search, **Unsave** removes it from **Saved → Searches**.<br>② Tap **Export**. In the Android file picker, choose a folder, keep or rename `Letterly.txt` and tap **Save**. The file includes every match, even those you haven’t scrolled to. |

## Saved and history

Swipe to **Saved**, the last tab. Your favorites, saved searches and 50 most recent searches stay on your phone. To keep an exported file offline, choose a local folder.

| Words | Searches |
| --- | --- |
| [<img src="docs/guide/words.png" width="350" alt="The Words list contains listen and crane">](docs/guide/words.png) | [<img src="docs/guide/searches.png" width="350" alt="Saved anagram and pattern queries">](docs/guide/searches.png) |
| ① Open **Words**.<br>② Tap **listen** to read it again. Use **Unsave** on the card to remove it. | ① Open **Searches**.<br>② Tap a saved search to restore its settings and run it again. |

| History | Confirm or go back |
| --- | --- |
| [<img src="docs/guide/history.png" width="350" alt="The History page shows recent rhyme and dictionary queries">](docs/guide/history.png) | [<img src="docs/guide/confirm.png" width="350" alt="Clear search history dialog offering Cancel or Clear">](docs/guide/confirm.png) |
| ① Open **History**.<br>② Tap a previous search to repeat it.<br>③ Tap **Clear history** to open the confirmation. | ① **Cancel** keeps your history.<br>② **Clear** removes recent searches. Saved searches and favorite words stay in place. |

## Settings and appearance

Tap the gear to open **Settings**. Letterly starts with the Ocean palette and follows your phone’s light or dark setting.

| Settings | Appearance |
| --- | --- |
| [<img src="docs/guide/settings.png" width="350" alt="Gear menu with shortcuts to appearance, tips, source notices, font licenses and privacy">](docs/guide/settings.png) | [<img src="docs/guide/appearance.png" width="350" alt="Appearance menu with color, display mode, typeface and reduced motion">](docs/guide/appearance.png) |
| ① Tap **Appearance** to customize Letterly.<br>② Read **Search tips** for examples.<br>③ Check the dictionary sources.<br>④ Find a font license.<br>⑤ Read how the app handles your data.<br>⑥ Tap **Close** to return to the current section. | ① **Color** offers 18 palettes.<br>② **Display** controls light and dark mode.<br>③ **Typeface** opens the font browser.<br>④ **Reduce motion** limits animation and starts tours paused. |

| Choose a color | Choose a display mode |
| --- | --- |
| [<img src="docs/guide/colors.png" width="350" alt="Iris highlighted in the color picker">](docs/guide/colors.png) | [<img src="docs/guide/display.png" width="350" alt="Three display options with Follow device selected">](docs/guide/display.png) |
| ① Scroll through the palettes. Tap **Iris** to preview purple. The check mark shows your current choice.<br>② Tap **Close** to leave the picker without choosing a new color. | ① **Follow device** switches with your phone.<br>② **Light** keeps light backgrounds.<br>③ **Dark** keeps dark backgrounds. |

| Compare fonts | Find a typeface |
| --- | --- |
| [<img src="docs/guide/fonts.png" width="350" alt="Typeface list with the font name and a sample of each font">](docs/guide/fonts.png) | [<img src="docs/guide/font-search.png" width="350" alt="Searching for sans narrows the font list to Alegreya Sans">](docs/guide/font-search.png) |
| ① Search by name or browse alphabetically.<br>② Compare the **Letterly Ag** samples. There are 76 bundled fonts and 10 system choices that can vary by phone. | ① Type `sans` to narrow the list. Clear the field to see all 86 choices.<br>② Tap **Alegreya Sans** to preview it. |

### Example of Iris in dark mode

Here’s how **Iris**, **Dark** and **Alegreya Sans** look together. Try them in Appearance, then tap **Apply** to keep them. Pressing Back or closing the dialog discards the preview.

| Preview in Settings | Pattern after applying the theme |
| --- | --- |
| [<img src="docs/guide/preview.png" width="350" alt="Iris, Dark and Alegreya Sans selected in Appearance">](docs/guide/preview.png) | [<img src="docs/guide/applied.png" width="350" alt="Pattern with the Iris palette and dark display after applying changes">](docs/guide/applied.png) |
| ① **Reset preview** returns to Ocean, Follow device, System and normal motion.<br>② **Cancel** restores your last saved appearance.<br>③ **Apply** saves your choices. | ① Tap the gear to change the theme again.<br>② The same appearance carries across every tab. |

## Guided tours

Each tab has its own demonstration. It starts on your first visit unless you begin editing. Tap **Tour** to replay it anytime. The examples leave your own searches, bookmarks and files untouched.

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

</details>

## Credits

Letterly was created by Abid Al Hossain Swakkhar, Denesh Barua Pantho and Fahad Bin Aziz Nabil.

- Spellings come from the [English Speller Database](https://github.com/en-wl/wordlist-diff) by Kevin Atkinson and contributors. [Copyright notices](app/src/main/assets/ESDB.txt)
- Pronunciation searches use Carnegie Mellon University’s [CMU Pronouncing Dictionary](https://github.com/cmusphinx/cmudict). [License](app/src/main/assets/CMU.txt)
- Dictionary entries come from [English Wiktionary contributors](https://en.wiktionary.org/) via [Kaikki and Wiktextract](https://kaikki.org/dictionary/rawdata.html). The adapted database is available under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). [Sources and changes](app/src/main/assets/Sources.txt)
- Bundled typefaces come from [Google Fonts](https://github.com/google/fonts/tree/main/ofl). [Font licenses](app/src/main/assets/fonts)

[Download Letterly](https://github.com/Abid-Al-Hossain/Lettery_V2/releases/download/v3.0.0/Letterly-3.0.0.apk) · [Back to the guide](#visual-walkthrough)
