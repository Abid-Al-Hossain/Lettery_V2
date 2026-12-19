# Letterly on Google Play

This checklist covers a future Play submission. The [GitHub release](https://github.com/Abid-Al-Hossain/Lettery_V2/releases/tag/v3.2.0) ships the offline edition with unlimited saves and export. Both editions share an application ID. Check signing compatibility before offering an update across distribution channels.

## Listing draft

**Letterly**

Find words by pattern, solve anagrams and explore meanings offline.

Remember the first letter and the ending? Enter what you know and let Letterly fill the gaps. Tap a position to allow several letters or rule some out. Narrow the list with repeated letters, word length and more.

Rearrange letters, use blanks and discover shorter words. Explore synonyms, antonyms, rhymes, homophones, similar sounds and consonant patterns. Swipe between searches and drag the divider to make room for results. Look up names, phrases, contractions and accented words. Start typing for suggestions or check a spelling. Tap a result for meanings, examples and related words. Follow a link to another entry and tap Back to return. Add missing definitions in My words. Save favorites in collections, practice with flashcards and repeat searches without an account. The dictionary works offline and some spellings have no definition.

English vocabulary comes from the English Speller Database and English Wiktionary contributors via Kaikki.org. Additional definitions and examples come from Princeton WordNet and the Open English Wordnet team under CC BY 4.0. Additional sentences come from Tatoeba contributors under CC0 or CC BY 2.0 FR, and from Wiktionary and Simple English Wikipedia contributors under CC BY-SA 4.0. Ranking uses wordfreq. Pronunciation matching uses CMUdict by Carnegie Mellon University. Adapted dictionary content is available under CC BY-SA 4.0. See Settings in the app for sources and licenses.

For the optional Play edition add the following sentence. A one-time purchase unlocks export and more than three saved searches.

The 3.2.0 dictionary alone uses 313,120,322 compressed bytes. Check the actual download size in Play Console and test an in-place upgrade with enough temporary storage for both dictionaries.

## Before the first upload

- Confirm the application ID `com.abidalhossain.letterly`, developer name, version and ownership with the other contributors. The old package was `com.example.letterly`. The new build installs separately. The ID cannot be changed on an existing listing.
- Confirm rights to application code and artwork. The historical README referred to MIT without a license file. Resolve this separately from the database notices. Check attribution in Settings, including the full ESDB notice.
- Decide on the Play edition before building. For it, create one active non-consumable product `letterly_pro` with a single standard buy option, regional prices and no subscription. Use Play Console license testers on an internal testing track. The app has no advertising.
- Generate and safeguard an upload key outside Git. Use the correct Play build flag and sign the generated release bundle using your upload key. Enroll in Play App Signing. Never upload a debug or unsigned build for production.
- Publish the reviewed privacy text at a public URL with a real contact address. Complete Data safety for the exact build and SDKs shipped, content rating, target audience, app access and ads declarations. Review sensitive dictionary content before selecting age groups.
- Capture screenshots from a physical device, check Play Console app size and compatibility reports, complete applicable testing requirements and review the listing before publishing.

## Physical device acceptance

1. Install the debug APK. Turn on airplane mode before first launch. Check dictionary preparation, then relaunch and confirm no repeated install.
2. Set size 8 and include s at position 1 and e at position 8. Confirm saleable is among the results. Set size 5 and select c, a and e in positions 1, 3 and 5. Require r, exclude z and check word-only results. Tap crane and check that one scrollable card opens.
3. Change a tile to several allowed or excluded letters. Test `?`, `*`, duplicate letters, ranges, empty results, bad input and continuous scrolling beyond the 80th word. Drag the divider up and down, scroll each pane, swipe between tabs, repeat a saved search and replay the Tour in each section. Rotate with a draft, a result and a card open.
4. Try listen in Anagram, then a blank tile and shorter words. Look up bank, New York and mother-in-law in Dictionary. Check the spelling suggestion for germniate. Open books, choose Related, tap book and use Back to return. Inspect example sentences and pronunciations where available. Confirm favorites, search history, history deletion and text export after relaunch.
5. Test dark mode, TalkBack, landscape, large text, the keyboard and a small display. Measure storage, first start, query latency and memory. Compare with the previous APK using the same phone.
6. For the Play edition use test payment methods only. Verify cancel, pending, successful purchase, acknowledgment, offline restart, restore after reinstallation, another account and refunded access. Client-side verification is less resistant to tampering. Offline state can remain stale until Play reconnects.

## Privacy policy draft

Optional local reminders use Android notifications and inexact alarms. Letterly saves the time, reminder type and delivery day locally and reschedules after reboot. Reminders default to off. Android can show the daily word on the lock screen. No remote push service is used.

Letterly stores dictionary data, saved words, search history and preferences on the device. It does not send search terms to a dictionary provider, use analytics or display ads. Exports are saved through Android to a destination chosen by the user. A selected cloud provider may process exported files under its own privacy policy.

Exam attempts, game results, missed vocabulary and theme presets are kept locally. A chosen header image is cropped and stored on the device. Exported themes leave photos out. Scores can be shared through the Android chooser.

My words and collections are stored locally. Uninstalling or clearing app storage removes personal entries. Letterly prepares the local voice with a fixed sound in a temporary file. Listening sends the selected word to the phone’s speech engine using an offline English voice. Copy uses the system clipboard. Share opens the Android chooser. The user can save an encrypted backup through the Android file picker. It can contain personal words and examples, saved meanings and collections, history, practice progress and preferences. Backups remain with the chosen provider until the user deletes them.

The optional Play edition uses Google Play Billing to check and restore purchases. Google processes checkout and account information under its privacy policy. Letterly reads purchase status and purchase tokens for acknowledgement and caches access on the device. The developer does not receive card details through the app.

Remove favorites or saved searches in the app and clear history under Saved. Clearing Android app storage or uninstalling removes local Letterly data. Exported files and Google Play records are managed separately.

Before publishing, add the developer's legal or public business name, contact email, effective date and the correct edition-specific disclosures.
