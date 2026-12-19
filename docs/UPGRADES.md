# Letterly development checklist

## Keep
- [x] Offline search with numbered position boxes and per-box include and exclude cards.
- [x] Expanded dictionary, clues, saved meanings, review sessions and encrypted backup. See the [device and package results](QA.md#infinix-device-run).
- [x] Defer all new advertising, paywalls and purchases. The [3.2.0 GitHub edition](releases/v3.2.0.md) stays offline.

## Games, learning and appearance
- [x] Versioned generators, familiar targets and broader offline validation
- [x] Daily, endless and numbered challenges, local records, XP and streaks
- [x] Timed 20-question daily exam, fresh practice, review and history
- [x] Custom OKLCH wheel, automatic contrast, backgrounds, shapes, theme library and sharing
- [x] Earlier development build checked with 26 JVM tests, 29 Infinix tests, APK, AAB and installed data checks
- [x] [Game rules](GAME_RULES.md), duplicate-letter feedback, custom keyboard, tappable racks and a [24-game walkthrough](GAMES.md)
- [x] Quick play build checked with 30 JVM tests, 33 Infinix functional tests and one device timing test, including 72 solved rounds and six Pip palettes
- [x] Update [walkthrough](PLAY_AND_LEARN.md), privacy and QA report

## Quick play and responsiveness

- [x] Start Guess from the gamepad in two taps. Keep the most recent other game beside it. Start any game from its row and use Options for the longer setup path.
- [x] Provide Android launcher shortcuts for Five letters and Play & learn. Keep search state when a game closes.
- [x] Load puzzle data off the UI thread once per activity model. Reuse recent result windows, position counts and word cards until library changes.
- [x] Draw Pip from local vector paths. Use the active theme accent for the tile, adapt the fur and eyes to that colour and respect Reduce motion. Keep the original Letterly logo in the header.
- [ ] Observe new players finding a game, starting it, changing difficulty and returning to a partially filled Pattern. Record time, wrong turns and completion alongside tap counts.

### Design notes

[Nielsen Norman Group on navigation](https://www.nngroup.com/articles/3-click-rule/) explains why scanning menus and waiting between steps both matter. Letterly keeps a short list of frequently useful actions and a separate full list. [Android shortcuts](https://developer.android.com/develop/ui/compose/system/shortcuts/creating-shortcuts) provide another entry point for repeat players.

[Android startup guidance](https://developer.android.com/topic/performance/issues/launch-time) separates the first visible frame from readiness for interaction. [Slow rendering guidance](https://developer.android.com/topic/performance/issues/render) informed the work to avoid rebuilding unchanged keys and rows. See [QA](QA.md) for what the device measurements include.

[Duolingo’s character design article](https://blog.duolingo.com/building-character/) discusses using a shared visual vocabulary. Pip uses Letterly’s rounded tiles and a fountain pen tail. Round cheeks, larger eyes and a smaller nose draw on [research into how people perceive facial proportions](https://pmc.ncbi.nlm.nih.gov/articles/PMC3260535/). Short reactions leave controls usable throughout. Android exposes the [system animator preference](https://developer.android.com/reference/android/animation/ValueAnimator#areAnimatorsEnabled()) from API 26.

## Pip, reminders and responsive screens

- [x] Keep the original launcher and header mark. Connect five short Pip reactions to Play and the lesson state. [Duolingo’s character animation notes](https://blog.duolingo.com/world-character-visemes/) informed the coordination of eyes, mouth and gesture.
- [x] Provide voluntary, local word or puzzle reminders with a quiet default of no scheduled reminders. Follow Android’s [notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission), [notification layout](https://developer.android.com/develop/ui/views/notifications/build-notification) and [inexact alarm](https://developer.android.com/develop/background-work/services/alarms) guidance. No remote push service or exact alarm permission.
- [x] Base form placement on [window width and height](https://developer.android.com/develop/ui/views/layout/use-window-size-classes). Use side-by-side panels at 840 dp or above, or in short windows at least 640 dp wide. The compact height threshold here is 500 dp. Bound the content area at 960 dp and let columns use the actual results width.
- [x] Retain preset IDs, separate [header and accent colour roles](https://developer.android.com/design/ui/mobile/guides/styles/color) and check normal text against the [4.5 to 1 contrast target](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html).
- [x] Seven entrance styles with a [reduced motion](https://www.w3.org/WAI/WCAG22/Understanding/animation-from-interactions.html) override. Read version 1 and version 2 themes. Version 2 includes the motion choice.

## Remaining device coverage

- [ ] Test the system photo picker and theme import and export on a physical device.
- [ ] Confirm compatibility on Android 6 hardware.

## Design references

- [Java Random reproducibility](https://docs.oracle.com/en/java/javase/15/docs/api/java.base/java/util/Random.html) and [Kotlin version limits](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin.random/-random.html)
- [Princeton breadth-first paths](https://algs4.cs.princeton.edu/41graph/) and [crossword constraints](https://cs50.harvard.edu/extension/ai/2022/fall/projects/3/crossword/)
- [WordNet meaning groups](https://wordnet.princeton.edu/) and [CMUdict](https://cmusphinx.github.io/wiki/tutorialdict/)
- [Waterloo assessment guidance](https://uwaterloo.ca/centre-for-teaching-excellence/catalogs/tip-sheets/designing-multiple-choice-questions) and [IES practice guide](https://ies.ed.gov/ncee/wwc/PracticeGuide/1)
- [Android clocks](https://developer.android.com/reference/android/os/SystemClock) and [state restoration](https://developer.android.com/topic/libraries/architecture/saving-states)
- [OKLab and OKLCH conversions](https://www.w3.org/TR/css-color-4/), [WCAG minimum contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html), [Android accessibility](https://developer.android.com/guide/topics/ui/accessibility/apps) and [photo picker](https://developer.android.com/training/data-storage/shared/photo-picker)
