# Letterly development checklist

## Keep
- [x] Offline search with numbered position boxes and per-box include and exclude cards.
- [x] Expanded dictionary, clues, saved meanings, review sessions and encrypted backup. See the [device and package results](QA.md#infinix-device-run).
- [x] Defer all new advertising, paywalls and purchases. No backend, no emulator, no public release.

## Games, learning and appearance
- [x] Versioned generators, familiar targets and broader offline validation
- [x] Daily, endless and numbered challenges, local records, XP and streaks
- [x] Timed 20-question daily exam, fresh practice, review and history
- [x] Custom OKLCH wheel, automatic contrast, backgrounds, shapes, theme library and sharing
- [x] Earlier development build checked with 26 JVM tests, 29 Infinix tests, APK, AAB and installed data checks
- [x] [Game rules](GAME_RULES.md), duplicate-letter feedback, custom keyboard, tappable racks and a [24-game walkthrough](GAMES.md)
- [x] Current game build checked with 30 JVM tests and four targeted Infinix tests including all 72 game and difficulty combinations
- [x] Update [walkthrough](PLAY_AND_LEARN.md), privacy and QA report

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
