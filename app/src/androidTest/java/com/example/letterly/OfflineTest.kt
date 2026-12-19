package com.example.letterly

import android.view.View
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager2.widget.ViewPager2
import org.hamcrest.Matchers.allOf
import org.junit.*
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tours = context.getSharedPreferences("tours",0)
    private val original = tours.all

    @Before fun isolateGuides() {
        if(context.packageName.endsWith(".guide")) check(context.look.edit().clear().commit())
        tours.edit().apply { Mode.entries.forEach { putBoolean(it.name,true) } }.commit()
    }

    @After fun restoreGuides() {
        tours.edit().apply {
            Mode.entries.forEach { if (it.name in original) putBoolean(it.name, original[it.name] == true) else remove(it.name) }
        }.commit()
    }

    private fun waitFor(scenario: ActivityScenario<Letterly>, test: (Letterly) -> Boolean) {
        val limit = android.os.SystemClock.elapsedRealtime() + 45000
        do {
            var ready = false
            scenario.onActivity { ready = test(it) }
            if (ready) return
            Thread.sleep(100)
        } while (android.os.SystemClock.elapsedRealtime() < limit)
        throw AssertionError("Timed out waiting for Letterly")
    }

    private fun Letterly.pane() = supportFragmentManager.fragments.filterIsInstance<SectionFragment>()
        .firstOrNull { it.isResumed && it.arguments?.getString("section") == vm.mode.name }?.view

    private fun select(scenario: ActivityScenario<Letterly>, mode: Mode) {
        waitFor(scenario) { it.vm.ready && it.findViewById<ViewPager2>(R.id.sections).adapter != null }
        scenario.onActivity { it.findViewById<ViewPager2>(R.id.sections).setCurrentItem(it.vm.sections.indexOf(mode),false) }
        waitFor(scenario) { it.vm.mode == mode && it.pane() != null }
    }

    private fun submit(scenario: ActivityScenario<Letterly>) {
        scenario.onActivity { it.pane()!!.findViewById<View>(R.id.submit).performClick() }
        waitFor(scenario) { it.vm.screen.value is Screen.Matches }
    }

    private fun current(activity: Letterly) = activity.vm.screen.value as? Screen.Matches

    @Test fun addAndEditMyWord() {
        val word="zztest"+java.util.UUID.randomUUID().toString().take(6)
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.MINE)
            onView(withText("Add word")).perform(click())
            onView(withHint("Word or phrase")).perform(replaceText(word),closeSoftKeyboard())
            onView(withHint("Definition")).perform(scrollTo(),replaceText("A test word"),closeSoftKeyboard())
            onView(withText("Save")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click())
            fun waitWord() = waitFor(scenario) { host ->
                val views=ArrayList<View>()
                host.pane()?.findViewsWithText(views,word,View.FIND_VIEWS_WITH_TEXT)
                host.hasWindowFocus() && views.isNotEmpty()
            }
            waitWord()
            scenario.onActivity { host ->
                val row = host.pane()!!.findViewById<RecyclerView>(R.id.words).getChildAt(0) as PersonalRow
                assertTrue(row.childCount == 3 && row.height <= host.dp(60))
                assertTrue(row.getChildAt(0).right <= row.getChildAt(1).left)
                assertTrue(row.getChildAt(1).right <= row.getChildAt(2).left)
            }
            if (context.packageName.endsWith(".guide") && android.os.Build.VERSION.SDK_INT >= 26 &&
                InstrumentationRegistry.getArguments().getString("captureReadme")=="true") {
                var win: android.view.Window? = null
                scenario.onActivity { win = it.window }
                ReadmeScreens().captureWindow(checkNotNull(win),java.io.File(context.cacheDir,"readme/mywords.png").apply { parentFile?.mkdirs() })
            }
            onView(withContentDescription("Edit "+word)).perform(click())
            waitFor(scenario) {
                val views=ArrayList<View>()
                (it.supportFragmentManager.findFragmentByTag("editor") as? DialogFragment)?.dialog?.window?.decorView
                    ?.findViewsWithText(views,"A test word",View.FIND_VIEWS_WITH_TEXT)
                views.isNotEmpty()
            }
            onView(withHint("Definition")).perform(scrollTo(),replaceText("A revised test word"),closeSoftKeyboard())
            onView(withText("Save")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click())
            waitWord()
            onView(withText(word)).perform(click())
            waitFor(scenario) {
                val views=ArrayList<View>()
                (it.supportFragmentManager.findFragmentByTag("card") as? DialogFragment)?.dialog?.window?.decorView
                    ?.findViewsWithText(views,"revised test word",View.FIND_VIEWS_WITH_TEXT)
                views.isNotEmpty()
            }
            onView(withText("Examples")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
            onView(withText("Practice sentence")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
            onView(withText("Add my example")).perform(scrollTo(),click())
            onView(withHint("My sentence")).perform(replaceText("This is $word."),closeSoftKeyboard())
            onView(withText("Save")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click())
            waitFor(scenario) { host ->
                val views = ArrayList<View>()
                (host.supportFragmentManager.findFragmentByTag("card") as? DialogFragment)?.dialog?.window?.decorView
                    ?.findViewsWithText(views,"This is $word.",View.FIND_VIEWS_WITH_TEXT)
                views.isNotEmpty()
            }
            pressBack()
            onView(withContentDescription("Delete "+word)).perform(click())
            onView(withText("Delete")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click())
        }
    }

    @Test fun possibleLettersUndoRedoAndFilterOrder() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.DICTIONARY)
            scenario.onActivity { host -> host.replay(Search(Mode.PATTERN,"c?a?e")) }
            select(scenario,Mode.PATTERN)
            waitFor(scenario) { current(it)?.query?.text=="c?a?e" }
            scenario.onActivity { host ->
                val pane=host.pane()!!
                val controls=pane.findViewById<android.widget.LinearLayout>(R.id.form)
                assertTrue(controls.getChildAt(0).findViewWithTag<View>("More filters")!=null)
                assertTrue(controls.findViewById<View>(R.id.submit)==null)
                assertTrue(pane.findViewById<View>(R.id.submit).parent === pane.findViewById<View>(R.id.searchDock))
            }
            onView(withContentDescription("Position 2, any letter")).perform(scrollTo(),click())
            onView(withText("Show possible letters")).perform(scrollTo(),click())
            Thread.sleep(1000)
            onView(withText("R · 10")).perform(scrollTo(),click())
            onView(withText("Apply")).perform(click())
            waitFor(scenario) { current(it)?.query?.text=="cra?e" }
            onView(withText("Undo")).perform(scrollTo(),click())
            waitFor(scenario) { current(it)?.query?.text=="c?a?e" }
            onView(withText("Redo")).perform(scrollTo(),click())
            waitFor(scenario) { current(it)?.query?.text=="cra?e" }
        }
    }

    /** Optional device measurement. Only this utterance is muted, never the phone. */
    @Test fun localVoiceStartup() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("measureSpeech") == "true")
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.DICTIONARY)
            // Allow time for a normal search before the first card opens.
            Thread.sleep(4500)
            val start = android.os.SystemClock.elapsedRealtime()
            scenario.onActivity { it.openWord("garden") }
            waitFor(scenario) { it.speaker.preparedEngine != null }
            val ready = android.os.SystemClock.elapsedRealtime()
            lateinit var engine: TextToSpeech
            scenario.onActivity { engine = checkNotNull(it.speaker.preparedEngine) }
            assertTrue(engine.voice?.isNetworkConnectionRequired == false)
            val times = mutableListOf<Long>()
            val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,0f) }
            for (word in listOf("garden","breathe","germinate")) {
                val began = java.util.concurrent.CountDownLatch(1)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String) { if (id == word) began.countDown() }
                    override fun onDone(id: String) = Unit
                    @Deprecated("Required on earlier engines")
                    override fun onError(id: String) = Unit
                })
                val tap = android.os.SystemClock.elapsedRealtime()
                Assert.assertEquals(TextToSpeech.SUCCESS,engine.speak(word,TextToSpeech.QUEUE_FLUSH,params,word))
                assertTrue(began.await(5,java.util.concurrent.TimeUnit.SECONDS))
                times.add(android.os.SystemClock.elapsedRealtime()-tap)
                Thread.sleep(750)
            }
            java.io.File(context.cacheDir,"voice.txt").writeText("readyMs=${ready-start} onStartMs=$times")
        }
    }

    @Test fun largeListsAllowDirectJumpsAndDragging() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            val query = Search(text="?????")
            scenario.onActivity { it.vm.search(query,remember=false) }
            waitFor(scenario) { host ->
                val page = current(host)?.page
                page != null && !page.counting && page.total > 1000 &&
                    page.rows.size == WordRepository.PAGE && host.pane()!!.findViewById<View>(R.id.resultRail).isShown
            }
            fun reached(first: Boolean) = waitFor(scenario) { host ->
                val list = host.pane()?.findViewById<RecyclerView>(R.id.words) ?: return@waitFor false
                val position = if (first) 0 else list.adapter!!.itemCount - 1
                val holder = list.findViewHolderForAdapterPosition(position) as? WordAdapter.Holder
                holder?.label?.text?.length == 5 && !list.canScrollVertically(if (first) -1 else 1)
            }
            fun shortcut(down: Boolean) {
                val label = if (down) R.string.last_result else R.string.first_result
                lateinit var window: android.view.Window
                scenario.onActivity { host ->
                    window = host.window
                    val list = host.pane()!!.findViewById<RecyclerView>(R.id.words)
                    list.scrollBy(0, if (down) 400 else -400)
                }
                waitFor(scenario) { host ->
                    val button = host.pane()?.findViewById<View>(R.id.jumpResult)
                    button?.isShown == true && button.contentDescription == host.getString(label) && button.alpha == 1f
                }
                if (android.os.Build.VERSION.SDK_INT >= 26 &&
                    InstrumentationRegistry.getArguments().getString("captureReadme") == "true") {
                    val output = java.io.File(context.cacheDir,"readme").apply { mkdirs() }
                    ReadmeScreens().captureWindow(window,java.io.File(output,if (down) "down.png" else "up.png"))
                }
                onView(allOf(withId(R.id.jumpResult),withContentDescription(label),isDisplayed())).perform(click())
                reached(!down)
                waitFor(scenario) { it.pane()?.findViewById<View>(R.id.jumpResult)?.isShown == false }
            }
            shortcut(true)
            shortcut(false)
            onView(allOf(withId(R.id.resultRail),isDisplayed())).perform(click())
            waitFor(scenario) { host ->
                val list = host.pane()?.findViewById<RecyclerView>(R.id.words) ?: return@waitFor false
                val position = list.getChildAdapterPosition(list.getChildAt(0) ?: return@waitFor false)
                position in list.adapter!!.itemCount*4/10..list.adapter!!.itemCount*6/10
            }
            onView(allOf(withId(R.id.resultRail),isDisplayed())).perform(swipeDown())
            reached(false)
            onView(allOf(withId(R.id.resultRail),isDisplayed())).perform(swipeUp())
            reached(true)
            scenario.onActivity { host ->
                val tabs = host.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tabs)
                tabs.getTabAt(host.vm.sections.indexOf(Mode.CONSONANT))!!.select()
                assertTrue(host.findViewById<ViewPager2>(R.id.sections).scrollState == ViewPager2.SCROLL_STATE_IDLE)
            }
            waitFor(scenario) { it.vm.mode==Mode.CONSONANT && it.pane()!=null }
            for (mode in Mode.entries.filter { it!=Mode.MINE && it!=Mode.SAVED }) {
                select(scenario,mode)
                scenario.onActivity {
                    val root = it.pane()!!
                    val dock = root.findViewById<View>(R.id.searchDock)
                    assertTrue(mode.title,root.findViewById<View>(R.id.submit).parent === dock)
                }
            }
        }
    }

    @Test fun wordCardKeepsOneCopyOfEachExample() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.DICTIONARY)
            scenario.onActivity { it.openWord("condom") }
            fun cardViews(host: Letterly): List<String> {
                val root = (host.supportFragmentManager.findFragmentByTag("card") as? DialogFragment)
                    ?.dialog?.window?.decorView ?: return emptyList()
                val labels = mutableListOf<String>()
                fun visit(view: View) {
                    if (view is android.widget.TextView) labels.add(view.text.toString())
                    if (view is android.view.ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
                }
                visit(root)
                return labels
            }
            waitFor(scenario) { "Add my example" in cardViews(it) }
            scenario.onActivity {
                val labels = cardViews(it)
                val sentences = labels.filter { text -> text.startsWith("“") }.map(::exampleKey)
                assertTrue("Examples" !in labels && "Meanings" in labels && "Related" in labels)
                assertTrue(sentences.isNotEmpty() && sentences.size == sentences.distinct().size)
            }
        }
    }

    @Test fun hyphenSquareAndExtendedCards() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            onView(withHint("Word size")).perform(replaceText("5"),closeSoftKeyboard())
            onView(withText("Set size")).perform(click())
            onView(withContentDescription("Position 3, any letter")).perform(scrollTo(),click())
            onView(withText("Hyphen")).perform(click())
            onView(withHint("Include letters")).check(matches(withText("-")))
            onView(withText("Apply")).perform(click())
            submit(scenario)
            waitFor(scenario) { current(it)?.query?.text == "??-??" && current(it)?.page?.counting == false }
            scenario.onActivity { host ->
                val rows = current(host)!!.page.rows
                assertTrue(current(host)!!.page.total == 153 && rows.all { patternKey(it)[2]=='-' })
            }
            if (InstrumentationRegistry.getArguments().getString("captureReadme")=="true") {
                Thread.sleep(400)
                lateinit var window: android.view.Window
                scenario.onActivity { window = it.window }
                ReadmeScreens().captureWindow(window,java.io.File(context.cacheDir,"readme/hyphen.png").apply { parentFile?.mkdirs() })
            }
            onView(withContentDescription("Position 3, include hyphen, exclude ")).perform(scrollTo(),click())
            onView(withHint("Include letters")).perform(replaceText(""),closeSoftKeyboard())
            onView(withHint("Exclude letters")).perform(click(),closeSoftKeyboard())
            onView(withText("Apostrophe")).perform(scrollTo(),click())
            onView(withText("Space")).perform(scrollTo(),click())
            onView(withHint("Exclude letters")).check(matches(withText("',space")))
            onView(withText("Cancel")).perform(click())
        }
    }

    @Test fun widerVocabularySwitchAndBack() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            onView(withHint("Word size")).perform(replaceText("5"),closeSoftKeyboard())
            onView(withText("Set size")).perform(click())
            onView(allOf(withText("More filters"),isDisplayed())).perform(click())
            for (enabled in listOf(true,false)) {
                val label = "Include names, spaces and punctuation"
                // Wait for both the expanding form and its scroll animation to settle.
                var stable = 0
                val last = android.graphics.Rect()
                waitFor(scenario) { host ->
                    val pane = host.pane() ?: return@waitFor false
                    val toggle = pane.findViewWithTag<View>(label) ?: return@waitFor false
                    if (!toggle.isLaidOut || toggle.height == 0) return@waitFor false
                    val area = pane.findViewById<android.widget.ScrollView>(R.id.scroll)
                    val bounds = android.graphics.Rect()
                    toggle.getDrawingRect(bounds)
                    area.offsetDescendantRectToMyCoords(toggle, bounds)
                    area.scrollTo(0, bounds.centerY() - area.height / 2)
                    val visible = android.graphics.Rect()
                    val shown = toggle.getGlobalVisibleRect(visible) && visible.height() == toggle.height &&
                        visible.width() == toggle.width && (toggle.parent as View).alpha >= 0.99f
                    stable = if (shown && last == visible) stable + 1 else 0
                    last.set(visible)
                    stable >= 3
                }
                onView(withText(label)).perform(click()).check(matches(if (enabled) isChecked() else isNotChecked()))
                submit(scenario)
                waitFor(scenario) { current(it)?.query?.extended == enabled && current(it)?.page?.counting == false }
                scenario.onActivity { host ->
                    assertTrue(current(host)!!.page.total == if (enabled) 48268 else 22888)
                }
            }
        }
    }

    @Test fun expandedPatternAndCard() = kotlinx.coroutines.runBlocking {
        val repo = WordRepository(context)
        repo.open { }
        try {
            val standard = repo.count(Matcher.compile(Search(text="?????")))
            assertTrue(standard==22888)
            val cold = mutableListOf<Long>()
            val warm = mutableListOf<Long>()
            val sample = repo.page(Matcher.compile(Search(text="?????")),0,null).rows
            for (title in sample) {
                val start = System.nanoTime()
                val first = repo.card(title)
                val split = System.nanoTime()
                val second = repo.card(title)
                val end = System.nanoTime()
                assertTrue(first === second)
                cold.add((split-start)/1000)
                warm.add((end-split)/1000)
            }
            val timing = listOf(cold,warm).joinToString { "${it.size} reads, median ${it.sorted()[it.size/2]} us, p95 ${it.sorted()[it.size*95/100]} us" }
            java.io.File(context.cacheDir,"card-timing.txt").writeText(timing)
            val wide = Search(text="?????", extended=true)
            assertTrue(decode(wide.encode()) == wide && repo.count(Matcher.compile(wide)) > standard)
            for ((pattern,title) in listOf("mother‑in-law" to "mother-in-law", "ice␣cream" to "ice cream",
                    "don’t" to "don't", "CAFÉ" to "café", "new york" to "New York", "mother[a-]in-law" to "mother-in-law")) {
                val search=Search(text=pattern)
                assertTrue(search.conflict()==null)
                val plan=Matcher.compile(search)
                assertTrue(title in repo.page(plan,0,null).rows)
                val out=java.io.ByteArrayOutputStream()
                repo.export(plan,out)
                assertTrue(title in out.toString("UTF-8").lines())
                val card=repo.card(title)
                assertTrue(card.entries.isNotEmpty() && card === repo.card(title))
            }
            assertTrue((repo.distribution(Search(text="mother?in-law"))[6]['-'] ?: 0)>0)
            assertTrue("mother-in-law" !in repo.page(Matcher.compile(Search(text="mother[^-]in-law")),0,null).rows)
            val word="letterly-qa-é"
            val content=org.json.JSONArray("""[{"source":"personal","pos":"noun","senses":[{"meaning":"Test"}]}]""")
            repo.saveWord(null,word,content)
            try {
                val plan=Matcher.compile(Search(text=word))
                assertTrue(repo.page(plan,0,null).rows==listOf(word))
                val card=repo.card(word)
                repo.saveExample(word, "Example note")
                assertTrue(card.personal && repo.card(word).note=="Example note")
            } finally { repo.removeWord(word) }
            assertTrue(repo.card(word).entries.isEmpty())
        } finally { repo.close() }
    }

    @Test fun indexedDiscoveryAndBackup() = kotlinx.coroutines.runBlocking {
        val repo=WordRepository(context)
        repo.open {}
        try {
            suspend fun rows(pattern:String,rules:WordFilters):List<String> {
                val q=Search(text=pattern,filters=rules)
                assertTrue(q==decode(q.encode()))
                return repo.page(Matcher.compile(q),0,null).rows
            }
            assertTrue("crane" in rows("c?a?e",WordFilters(clue="machine")))
            assertTrue("crane" !in rows("crane",WordFilters(clue="bird machine")))
            assertTrue("bank" in rows("bank",WordFilters(topic="finance")))
            assertTrue("bank" in rows("bank",WordFilters(clue="financial money")))
            assertTrue("bank" !in rows("bank",WordFilters(clue="river money")))
            assertTrue("mother-in-law" in rows("motherinlaw",WordFilters(grid=true)))
            assertTrue("ice cream" in rows("icecream",WordFilters(grid=true,requireFlags=32)))
            val cross=WordFilters(crossing="pl?ne",meet="3,3",different="1,3")
            assertTrue("crane" in rows("crane",cross))
            assertTrue("crane" !in rows("crane",cross.copy(meet="2,3")))
            assertTrue(cross.crossSearch("crane").text=="plane")
            assertTrue("cat" in rows("cat",WordFilters(syllables="1",sound="K AE",stress="1")))
            assertTrue("cat" !in rows("cat",WordFilters(stress="0")))
            assertTrue("level" in rows("level",WordFilters(requireFlags=1024,ranges="e2-2")))
            assertTrue("level" !in rows("level",WordFilters(hideFlags=1024)))
            assertTrue("bank" in rows("crab",WordFilters(alternative="bank")))
            val pages=Matcher.compile(Search(text="?????",alphabetical=true))
            val total=repo.count(pages)
            val tail=repo.page(pages,total-11,total)
            val forward=repo.page(pages,total-11,null)
            assertTrue(tail.rows.size==11 && forward.rows==tail.rows)
            val word="qa-letterly-ephemeral"
            val entry=org.json.JSONArray("""[{"source":"personal","pos":"noun","senses":[{"meaning":"Opal spindle","topics":["clockwork"]}]}]""")
            repo.saveWord(null,word,entry)
            try {
                val data=repo.snapshot()
                repo.removeWord(word)
                repo.importPersonal(data,false)
                assertTrue(word in rows(word,WordFilters(clue="opal spindle",topic="clockwork")))
                val bad=data.getJSONObject("words").put("qa-incomplete",org.json.JSONArray())
                assertTrue(bad.length()>1 && runCatching { repo.importPersonal(data,true) }.isFailure)
                assertTrue(word in repo.myWords() && "qa-incomplete" !in repo.myWords())
            } finally { if(word in repo.myWords()) repo.removeWord(word) }
        } finally { repo.close() }
    }

    @Test fun repeatedLettersStayMarkedOnTheBoardAndKeyboard() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        context.getSharedPreferences("challenges",0).edit().remove("wideKeys").commit()
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            onView(withId(R.id.playLearn)).perform(click())
            fun hub(it:Letterly) = it.supportFragmentManager.findFragmentByTag("play") as PlayHub
            fun visible(value:String) = waitFor(scenario) { host ->
                val game = host.supportFragmentManager.findFragmentByTag("play") as? PlayHub
                if (game?.isResumed != true) return@waitFor false
                val views = ArrayList<View>()
                game.body.findViewsWithText(views,value,View.FIND_VIEWS_WITH_TEXT)
                views.any { it.isShown }
            }
            fun tap(word:String) {
                for (letter in word) onView(withTagValue(org.hamcrest.Matchers.equalTo<Any>("guess-$letter"))).perform(scrollTo(), click())
            }
            fun snap(name:String) {
                if(android.os.Build.VERSION.SDK_INT<26) return
                Thread.sleep(360)
                lateinit var window:android.view.Window
                scenario.onActivity { window=hub(it).requireDialog().window!! }
                val dir=java.io.File(context.cacheDir,"readme").apply { mkdirs() }
                ReadmeScreens().captureWindow(window,java.io.File(dir,"$name.png"))
            }
            visible("All games")
            onView(withText("All games")).perform(scrollTo(),click())
            onView(withContentDescription("Options for Guess the word")).perform(scrollTo(),click())
            onView(withText("Five letters · 6 tries")).perform(scrollTo(),click())
            visible("Find a 5-letter word")
            tap("a")
            onView(withText("Delete")).perform(scrollTo(),click())
            onView(withText("Check")).perform(scrollTo(),click())
            visible("Enter 5 letters")
            scenario.onActivity {
                hub(it).startGame(Game.GUESS,3,resume=android.os.Bundle().apply {
                    putString("answer","sleep")
                    putString("series","test-sleep")
                    putInt("band",1)
                })
            }
            visible("Find a 5-letter word")
            tap("geese")
            onView(withText("Check")).perform(scrollTo(),click())
            visible("5 left")
            onView(withContentDescription("E, correct position")).check(matches(isDisplayed()))
            onView(withContentDescription("S, different position")).check(matches(isDisplayed()))
            onView(withContentDescription("G, no copy left")).check(matches(isDisplayed()))
            snap("marked")
            tap("ge")
            scenario.recreate()
            visible("Find a 5-letter word")
            onView(withContentDescription("E, correct position")).check(matches(isDisplayed()))
            tap("ese")
            onView(withText("Check")).perform(scrollTo(),click())
            visible("Already tried")
            onView(withText("Delete")).perform(scrollTo(),longClick())
            tap("sleep")
            onView(withText("Check")).perform(scrollTo(),click())
            visible("Solved")
            visible("2 / 6")
            snap("solved")
        }
    }

    @Test fun verifyRenderedMarksOnThousandsOfRows() {
        // Draw actual game views on Android. Check pixels independently of the guessed mark.
        val activity = ActivityScenario.launch(Letterly::class.java)
        val rng = java.util.Random(414)
        val inst = InstrumentationRegistry.getInstrumentation()
        val image = android.graphics.Bitmap.createBitmap(600,80,android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(image)
        try {
            for (n in 3..15) {
                val view = GuessStrip(context,n)
                for (width in listOf(490,600)) {
                    val height = if(width==490) 68 else 78
                    inst.runOnMainSync {
                        view.layout(0,0,width,height)
                        repeat(100) {
                            val word = String(CharArray(n) { 'a' + rng.nextInt(26) })
                            val marks = List(n) { Mark.entries[1+rng.nextInt(3)] }
                            image.eraseColor(0)
                            view.bind("",GuessRow(word,marks),false)
                            view.draw(canvas)
                            val step = minOf(width.toFloat()/n,height*1.15f)
                            for(i in marks.indices) {
                                val left = (width-step*n)/2+step*i
                                val pixel = image.getPixel((left+step*.16f).toInt(),height/4)
                                assertTrue("Missing fill at $width / $word / $i", pixel == marks[i].fill)
                                fun hasInk(start:Int,end:Int):Boolean {
                                    for(y in start until end) for(x in (left+step*.18f).toInt()..(left+step*.82f).toInt()) {
                                        val p = image.getPixel(x,y)
                                        if (p!=0 && p!=marks[i].fill) return true
                                    }
                                    return false
                                }
                                assertTrue("Missing letter at $width / $word / $i",hasInk(height/5,height/2))
                                assertTrue("Missing symbol at $width / $word / $i",hasInk(height*2/3,height*9/10))
                            }
                        }
                    }
                }
            }
        } finally { image.recycle(); activity.close() }
    }

    @Test fun solveEveryGameThroughItsControls() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            onView(withId(R.id.playLearn)).perform(click())
            fun hub(it:Letterly)=it.supportFragmentManager.findFragmentByTag("play") as PlayHub
            fun views(v:View):Sequence<View> = sequence {
                yield(v)
                if(v is android.view.ViewGroup) for(i in 0 until v.childCount) yieldAll(views(v.getChildAt(i)))
            }
            fun find(it:Letterly, name:String) = views(hub(it).body).firstOrNull { v ->
                v is android.widget.TextView && v.text.toString()==name
            }
            waitFor(scenario) { find(it,"All games")!=null }
            lateinit var deck:Deck
            scenario.onActivity { deck=hub(it).deck }
            fun press(name:String) {
                scenario.onActivity { host ->
                    val view = find(host,name) ?: error("Missing button $name")
                    check(view.isEnabled && view.performClick()) { "Inactive $name" }
                }
            }
            fun enter(word:String) {
                scenario.onActivity { host ->
                    views(hub(host).body).filterIsInstance<android.widget.EditText>().single().setText(word)
                }
                press("Check")
                waitFor(scenario) { host ->
                    views(hub(host).body).filterIsInstance<android.widget.EditText>().all { it.text.isEmpty() }
                }
            }
            for ((band,number) in listOf(1,21,55).withIndex()) for(game in Game.entries) {
                java.io.File(context.cacheDir,"played.txt").appendText("Playing $game level $number\n")
                val seed=stableSeed("C/$number/$game")
                val puzzle=deck.puzzle(game,seed,band)
                val answer=puzzle.answer
                scenario.onActivity { hub(it).startGame(game,2,number) }
                waitFor(scenario) { find(it,game.hint)!=null }
                if(number==21 && android.os.Build.VERSION.SDK_INT>=26) {
                    Thread.sleep(360)
                    lateinit var win:android.view.Window
                    scenario.onActivity { win=hub(it).requireDialog().window!! }
                    val dir=java.io.File(context.cacheDir,"readme").apply { mkdirs() }
                    ReadmeScreens().captureWindow(win,java.io.File(dir,"round-$game.png"))
                }
                when(game) {
                    Game.GUESS -> {
                        scenario.onActivity { host ->
                            answer.forEach { hub(host).body.findViewWithTag<View>("guess-$it").performClick() }
                        }
                        press("Check")
                    }
                    Game.SPEED -> repeat(5) {
                        waitFor(scenario) { host -> views(hub(host).body).filterIsInstance<android.widget.TextView>().any { it.text.startsWith("Which word means") } }
                        scenario.onActivity { host ->
                            val entry=deck.lessons.single { e -> views(hub(host).body)
                                .filterIsInstance<android.widget.TextView>().any { e.meaning in it.text.toString() } }
                            check(checkNotNull(find(host,entry.word)).performClick())
                        }
                    }
                    Game.MEANING,Game.SYN,Game.ANT,Game.ODD,Game.RHYME,Game.SOUND -> press(answer)
                    Game.PAIRS -> deck.lessons.filter { it.word in puzzle.words }.forEach { e ->
                        press("Tile "+(puzzle.words.indexOf(e.word)+1))
                        press("Tile "+(puzzle.words.indexOf(e.meaning)+1))
                    }
                    Game.REVERSE -> {
                        for(i in 1..answer.length) press(i.toString())
                        press("Count matches")
                    }
                    Game.GRID,Game.FIND -> {
                        val n=puzzle.grid.size
                        val cells=puzzle.grid.joinToString("")
                        for (word in puzzle.words) {
                            val path=cells.indices.firstNotNullOf { a ->
                                cells.indices.map { b -> lineBetween(a,b,n) }.firstOrNull { p ->
                                    p.map { cells[it] }.joinToString("")==word
                                }
                            }
                            val steps=if(game==Game.GRID) path else listOf(path.last(),path.first())
                            scenario.onActivity { host ->
                                for(i in steps) check(views(hub(host).body).first {
                                    it.contentDescription?.endsWith("row "+(i/n+1)+", column "+(i%n+1))==true
                                }.performClick())
                            }
                            if (game==Game.GRID) {
                                press("Check")
                                waitFor(scenario) { find(it,"Tap a starting letter")!=null || find(it,"Solved")!=null }
                            }
                        }
                    }
                    Game.CROSS -> puzzle.words.forEach(::enter)
                    Game.LADDER -> puzzle.words.drop(1).forEach(::enter)
                    Game.CHAIN -> {
                        val used=mutableListOf(answer)
                        repeat(3) {
                            val next=deck.targets.first { it !in used && it.first()==used.last().last() &&
                                deck.targets.any { v -> v.first()==it.last() && v !in used } }
                            used.add(next)
                            enter(next)
                        }
                    }
                    Game.BUILDER -> deck.targets.filter { it.withTiles(answer) }.take(3).forEach(::enter)
                    Game.HANG -> scenario.onActivity { host ->
                        answer.toList().distinct().forEach { letter ->
                            val key=hub(host).body.findViewWithTag<View>("guess-$letter")
                            check(key.isEnabled && key.performClick())
                            check(!key.isEnabled)
                        }
                    }
                    Game.SCRAMBLE -> {
                        scenario.onActivity { host ->
                            answer.forEach { c ->
                                val button=views(hub(host).body).filterIsInstance<android.widget.Button>()
                                    .first { it.isEnabled && it.text.toString()==c.uppercase() }
                                check(button.performClick())
                                check(!button.isEnabled)
                            }
                        }
                        press("Check")
                    }
                    Game.MISSING,Game.SPELL,Game.MORPH,Game.VOWELS,Game.CLUES,Game.DETECTIVE -> enter(answer)
                }
                waitFor(scenario) { find(it,"Solved")!=null }
                java.io.File(context.cacheDir,"played.txt").appendText("Solved $game level $number\n")
            }
        }
    }

    @Test fun pipReactionsAndWindowSizes() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            val bitmap=android.graphics.Bitmap.createBitmap(880,880,android.graphics.Bitmap.Config.ARGB_8888)
            scenario.onActivity { host ->
                val canvas=android.graphics.Canvas(bitmap)
                canvas.drawColor(host.getColor(R.color.canvas))
                val fox=Pip(host)
                fox.layout(0,0,176,176)
                for ((row,mood) in Pip.Mood.entries.withIndex()) {
                    for ((i,t) in listOf(0f,.23f,.36f,.55f,.8f).withIndex()) {
                        canvas.save()
                        canvas.translate(i*176f,row*176f)
                        fox.poseAt(mood,t)
                        fox.draw(canvas)
                        canvas.restore()
                    }
                }
                for (width in listOf(320,360,412,600,840,1024,1280)) {
                    for (font in listOf(1f,1.5f,2f)) {
                        val config=android.content.res.Configuration(host.resources.configuration)
                        config.fontScale=font
                        config.screenWidthDp=width
                        val ctx=androidx.appcompat.view.ContextThemeWrapper(host.createConfigurationContext(config),R.style.Theme_Letterly)
                        val layout=android.view.LayoutInflater.from(ctx).inflate(R.layout.activity_letterly,null)
                        for(height in listOf(360,850)) {
                            val workspace=android.view.LayoutInflater.from(ctx).inflate(R.layout.section,null) as android.widget.LinearLayout
                            val pane=workspace.arrangeSearch(width,height)
                            val dock=workspace.findViewById<android.widget.LinearLayout>(R.id.searchDock)
                            val card=workspace.findViewById<android.widget.LinearLayout>(R.id.form)
                            val form=SearchForm(card,Search(text="c?a?e"),{}, {}, {},dock=dock)
                            workspace.measure(View.MeasureSpec.makeMeasureSpec(ctx.dp(minOf(width,960)),View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(ctx.dp(height),View.MeasureSpec.EXACTLY))
                            workspace.layout(0,0,workspace.measuredWidth,workspace.measuredHeight)
                            val result=workspace.findViewById<View>(R.id.results)
                            assertTrue(dock.height>0 && result.height>0 && result.width>0)
                            if (wideSearch(width,height)) assertTrue(pane.right<=result.left)
                            else assertTrue(pane.bottom<=result.top)
                            assertTrue(form.value().text.isNotBlank())
                        }
                        val header=layout.findViewById<View>(R.id.header)
                        host.sizeHeader(header)
                        val w=ctx.dp(width)
                        header.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED)
                        header.layout(0,0,w,header.measuredHeight)
                        for (id in listOf(R.id.tour,R.id.playLearn,R.id.options,R.id.brand)) {
                            val item=header.findViewById<View>(id)
                            assertTrue("width $width scale $font",item.width>0 && item.right<=w && item.left>=0)
                        }
                    }
                }
            }
            val dir=java.io.File(context.cacheDir,"readme").apply { mkdirs() }
            java.io.File(dir,"pip-poses.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            fun capture(tag:String,name:String) {
                if(android.os.Build.VERSION.SDK_INT<26) return
                Thread.sleep(700)
                lateinit var win:android.view.Window
                scenario.onActivity { win=(it.supportFragmentManager.findFragmentByTag(tag) as DialogFragment).requireDialog().window!! }
                ReadmeScreens().captureWindow(win,java.io.File(dir,"$name.png"))
            }
            onView(withId(R.id.tour)).perform(click())
            capture("tour","pip-tour")
            onView(withText("Skip tour")).perform(click())
            onView(withId(R.id.options)).perform(click())
            onView(withText("Pip reminders")).perform(click())
            capture("reminders","pip-settings")
            onView(withText("Close")).perform(scrollTo(),click())
            onView(withId(R.id.options)).perform(click())
            onView(withText("Appearance")).perform(click())
            capture("settings","appearance")
            fun captureOptions(name:String) {
                if (android.os.Build.VERSION.SDK_INT<26) return
                Thread.sleep(450)
                lateinit var win:android.view.Window
                scenario.onActivity { win=(it.supportFragmentManager.findFragmentByTag("settings") as SettingsDialog).pickerWindow!! }
                ReadmeScreens().captureWindow(win,java.io.File(dir,"$name.png"))
            }
            onView(withText("Color")).perform(click())
            captureOptions("presets")
            onView(withText("Close")).perform(click())
            onView(withText("Animation")).perform(scrollTo(),click())
            captureOptions("animations")
            onView(withText("Circular reveal")).perform(click())
            onView(withText("Apply")).perform(click())
            waitFor(scenario) { it.transitionStyle==MotionStyle.CIRCLE && it.hasWindowFocus() }
            for (style in MotionStyle.entries) {
                scenario.onActivity { it.findViewById<View>(R.id.sections).arrive(style=style) }
                Thread.sleep(480)
                scenario.onActivity {
                    val v=it.findViewById<View>(R.id.sections)
                    assertTrue(v.alpha==1f && v.translationX==0f && v.translationY==0f && v.scaleX==1f && v.scaleY==1f)
                }
            }
        }
    }

    @Test fun reminderDeliveryAndCancellation() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        val pref=PipReminders.prefs(context)
        val manager=context.getSystemService(android.app.NotificationManager::class.java)!!
        val now=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/New_York"))
        now.set(2026,java.util.Calendar.MARCH,7,18,0,0)
        now.set(java.util.Calendar.MILLISECOND,0)
        assertTrue(PipReminders.next(now,18*60)-now.timeInMillis==23*3600000L)
        assertTrue(PipReminders.next(now,18*60+1)-now.timeInMillis==60000L)
        if (android.os.Build.VERSION.SDK_INT>=33 && !PipReminders.allowed(context)) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,android.Manifest.permission.POST_NOTIFICATIONS)
        }
        fun current()=manager.activeNotifications.firstOrNull { it.id==PipReminders.ID }
        try {
            pref.edit().clear().commit()
            assertTrue(!PipReminders.enabled(context))
            assertTrue(!PipReminders.post(context))
            ActivityScenario.launch(Letterly::class.java).use { scenario ->
                select(scenario,Mode.PATTERN)
                onView(withId(R.id.options)).perform(click())
                onView(withText("Pip reminders")).perform(click())
                onView(withText("Five letters")).perform(click())
                onView(withText("Enable reminders")).perform(scrollTo(),click())
                assertTrue(PipReminders.enabled(context) && PipReminders.game(context))
                val alarm=PipReceiver()
                val tick=android.content.Intent(PipReminders.FIRE)
                scenario.onActivity { alarm.onReceive(context,tick) }
                waitFor(scenario) { current()!=null }
                val notification=checkNotNull(current()).notification
                assertTrue(notification.getLargeIcon()!=null && notification.contentIntent!=null)
                assertTrue(notification.extras.getString(android.app.Notification.EXTRA_TITLE)=="Play with Pip")
                onView(withText("Turn off reminders")).perform(scrollTo(),click())
                waitFor(scenario) { current()==null }
                assertTrue(!PipReminders.enabled(context))
                pref.edit().putBoolean("enabled",true).commit()
                scenario.onActivity { alarm.onReceive(context,tick) }
                Thread.sleep(320)
                assertTrue(current()==null)
                // AndroidX tracks lifecycle events by the launch intent. The real singleTop
                // notification changes that intent, so put it back only for scenario teardown.
                lateinit var launch:android.content.Intent
                scenario.onActivity { launch=it.intent }
                notification.contentIntent.send()
                waitFor(scenario) { host ->
                    host.supportFragmentManager.findFragmentByTag("reminders")==null &&
                        host.supportFragmentManager.findFragmentByTag("play") is PlayHub
                }
                onView(withText("Find a 5-letter word")).check(matches(isDisplayed()))
                onView(withText("Close")).perform(click())
                scenario.onActivity { it.intent=launch }
            }
        } finally {
            pref.edit().clear().commit()
            PipReminders.schedule(context)
        }
    }

    @Test fun pipThemeGallery() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            val image = android.graphics.Bitmap.createBitmap(864,576,android.graphics.Bitmap.Config.ARGB_8888)
            scenario.onActivity { host ->
                val canvas = android.graphics.Canvas(image)
                val looks = listOf(Appearance(0,1,0,false), Appearance(10,1,0,false),
                    Appearance(0,2,0,false), Appearance(0,1,0,false,Skin(305,24,55)),
                    Appearance(0,2,0,false,Skin(32,22,65,black=true)),
                    Appearance(0,1,0,false,Skin(90,36,99)))
                for ((i,look) in looks.withIndex()) {
                    val theme=look.themed(host)
                    val x=i%3*288
                    val y=i/3*288
                    canvas.save()
                    canvas.translate(x.toFloat(),y.toFloat())
                    canvas.clipRect(0,0,288,288)
                    canvas.drawColor(if (look.skin.black) android.graphics.Color.BLACK else theme.getColor(R.color.canvas))
                    val fox=Pip(theme)
                    fox.layout(0,0,288,288)
                    fox.draw(canvas)
                    canvas.restore()
                    // Centre of the blank right half of the tile, clear of the glyph.
                    assertTrue(image.getPixel(x+142,y+202)==theme.accent)
                    assertTrue(Tone.contrast(Tone.on(theme.accent),theme.accent)>=4.5)
                }
                assertTrue(host.findViewById<android.view.ViewGroup>(R.id.header).getChildAt(0) is android.widget.ImageView)
            }
            val dir=java.io.File(context.cacheDir,"readme").apply { mkdirs() }
            java.io.File(dir,"pip-themes.png").outputStream().use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
        }
    }

    @Test fun quickPlayAndPip() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        fun waitText(scenario:ActivityScenario<Letterly>, text:String) = waitFor(scenario) {
            val hub=it.supportFragmentManager.findFragmentByTag("play") as? PlayHub
            val hits=ArrayList<View>()
            hub?.dialog?.window?.decorView?.findViewsWithText(hits,text,View.FIND_VIEWS_WITH_TEXT)
            hits.any { hit -> hit.isShown && hit.width>0 }
        }
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            fun snap(name:String, main:Boolean=false) {
                if(android.os.Build.VERSION.SDK_INT<26) return
                Thread.sleep(850)
                lateinit var window:android.view.Window
                scenario.onActivity {
                    window=if(main) it.window else (it.supportFragmentManager.findFragmentByTag("play") as PlayHub).requireDialog().window!!
                }
                val dir=java.io.File(context.cacheDir,"readme").apply { mkdirs() }
                ReadmeScreens().captureWindow(window,java.io.File(dir,"$name.png"))
            }
            select(scenario,Mode.PATTERN)
            snap("pip-header",true)
            onView(withId(R.id.playLearn)).perform(click())
            waitText(scenario,"Quick play")
            snap("quick")
            onView(withText("Guess the word")).perform(click())
            waitText(scenario,"Find a 5-letter word")
            snap("quick-board")
            pressBack()
            waitText(scenario,"Quick play")
            onView(withText("All games")).perform(scrollTo(),click())
            snap("pip-all")
            onView(withText("Word scramble")).perform(scrollTo(),click())
            waitText(scenario,Game.SCRAMBLE.hint)
            pressBack()
            waitText(scenario,"Tap a game to play")
            pressBack()
            waitText(scenario,"Quick play")
            onView(withText("Close")).perform(click())
        }
        val intent=android.content.Intent(context,Letterly::class.java).setAction(OPEN_FIVE)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<Letterly>(intent).use { scenario ->
            waitText(scenario,"Find a 5-letter word")
            onView(withText("Close")).perform(click())
            scenario.recreate()
            select(scenario,Mode.PATTERN)
            scenario.onActivity { assertTrue(it.supportFragmentManager.findFragmentByTag("play")==null) }
        }
    }

    @Test fun playAllModesAndReviewDailyExam() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        val prefs=context.getSharedPreferences("challenges",0)
        prefs.edit().clear().commit()
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            onView(withId(R.id.playLearn)).perform(click())
            fun hub(host:Letterly)=host.supportFragmentManager.findFragmentByTag("play") as PlayHub
            fun visible(text:String)=waitFor(scenario) {
                val views=ArrayList<View>()
                hub(it).body.findViewsWithText(views,text,View.FIND_VIEWS_WITH_TEXT)
                views.any { v -> v.isShown }
            }
            fun snap(name:String) {
                if(android.os.Build.VERSION.SDK_INT<26) return
                Thread.sleep(380)
                lateinit var window:android.view.Window
                scenario.onActivity { window=hub(it).requireDialog().window!! }
                val dir=java.io.File(context.cacheDir,"readme").apply { mkdirs() }
                ReadmeScreens().captureWindow(window,java.io.File(dir,"$name.png"))
            }
            visible("All games")
            snap("play")
            for(game in Game.entries) {
                scenario.onActivity { hub(it).startGame(game,2,55) }
                visible(game.hint)
                if(game in listOf(Game.CROSS,Game.GRID,Game.GUESS,Game.SYN)) snap(game.name)
            }
            scenario.onActivity { hub(it).startGame(Game.SCRAMBLE,2,1) }
            visible(Game.SCRAMBLE.hint)
            var target=""
            scenario.onActivity { target=hub(it).deck.puzzle(Game.SCRAMBLE,stableSeed("C/1/SCRAMBLE"),0).answer }
            onView(withHint("Your word")).perform(replaceText(target),closeSoftKeyboard())
            onView(withText("Check")).perform(click())
            visible("Solved")
            assertTrue(prefs.getInt("xp",0)==10)
            scenario.onActivity { hub(it).startExam(true) }
            visible("1 / 20")
            snap("exam")
            onView(withText("Next")).perform(click())
            scenario.recreate()
            waitFor(scenario) { it.supportFragmentManager.findFragmentByTag("play")?.isResumed==true }
            visible("2 / 20")
            repeat(18) { onView(withText("Next")).perform(scrollTo(),click()) }
            onView(withText("Finish")).perform(scrollTo(),click())
            onView(withText("Submit anyway")).perform(click())
            visible("Show mistakes only")
            assertTrue(prefs.getInt("xp",0)==60 && prefs.getStringSet("weak",null)?.size==20)
            scenario.onActivity { hub(it).startExam(true) }
            visible("Show mistakes only")
            assertTrue(prefs.getInt("xp",0)==60)
        }
    }

    @Test fun customPaletteCancelAndApply() {
        Assume.assumeTrue(context.packageName.endsWith(".guide"))
        val before=context.currentLook()
        try {
            ActivityScenario.launch(Letterly::class.java).use { scenario ->
                fun open() {
                    select(scenario,Mode.PATTERN)
                    onView(withId(R.id.options)).perform(click())
                    onView(withText("Appearance")).perform(click())
                    onView(withText("Custom theme")).perform(scrollTo(),click())
                    if(android.os.Build.VERSION.SDK_INT>=26) {
                        Thread.sleep(420)
                        lateinit var window:android.view.Window
                        scenario.onActivity {
                            window=(it.supportFragmentManager.findFragmentByTag("settings") as SettingsDialog).pickerWindow!!
                        }
                        val dir=java.io.File(context.cacheDir,"readme").apply { mkdirs() }
                        ReadmeScreens().captureWindow(window,java.io.File(dir,"colour.png"))
                    }
                    onView(withText("Gradient header")).perform(scrollTo(),click())
                    onView(withText("AMOLED black")).perform(scrollTo(),click())
                    onView(withText("Preview")).perform(scrollTo(),click())
                }
                open()
                assertTrue(context.currentLook()==before)
                onView(withText("Cancel")).check(matches(isDisplayed())).perform(click())
                assertTrue(context.currentLook()==before)
                open()
                onView(withText("Apply")).check(matches(isDisplayed())).perform(click())
                waitFor(scenario) { it.currentLook().skin.custom && it.currentLook().skin.black }
                assertTrue(context.currentLook().skin.gradient)
            }
        } finally {
            before.save(context)
            check(context.look.edit().commit())
        }
    }

    @Test fun clueOpensOnMatchingMeaning() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            scenario.onActivity { it.replay(Search(text="bank",filters=WordFilters(clue="river"))) }
            waitFor(scenario) { current(it)?.page?.rows==listOf("bank") }
            onView(allOf(withId(R.id.word),withText("bank"),isDisplayed())).perform(click())
            fun see(text:String)=waitFor(scenario) {
                val root=(it.supportFragmentManager.findFragmentByTag("card") as? DialogFragment)?.dialog?.window?.decorView
                val views=ArrayList<View>()
                root?.findViewsWithText(views,text,View.FIND_VIEWS_WITH_TEXT)
                views.any { v -> v.isShown }
            }
            see("Matches your clue")
            onView(withText("Language")).perform(click())
            see("CMUdict")
            onView(withText("Explore")).perform(click())
            see("Find a meaning")
        }
    }

    @Test fun numberedSquaresStayEditable() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            onView(withHint("Word size")).perform(replaceText("5"),closeSoftKeyboard())
            onView(withText("Set size")).perform(click())
            onView(withContentDescription("Position 3, any letter")).perform(scrollTo(),click())
            onView(withHint("Include letters")).perform(replaceText("a,e"),closeSoftKeyboard())
            onView(withHint("Exclude letters")).perform(replaceText("b,c"),closeSoftKeyboard())
            onView(withText("Insert before")).perform(scrollTo(),click())
            onView(withContentDescription("Position 4, include ae, exclude bc")).check(matches(isDisplayed()))
            onView(withContentDescription("Position 3, any letter")).perform(scrollTo(),click())
            onView(withText("Remove this position")).perform(scrollTo(),click())
            submit(scenario)
            waitFor(scenario) { current(it)?.query?.text == "??[ae]??" }
            onView(withContentDescription("Position 3, include ae, exclude bc")).perform(scrollTo(),click())
            onView(withHint("Include letters")).perform(replaceText("a"),closeSoftKeyboard())
            onView(withText("Apply")).perform(click())
            waitFor(scenario) { current(it)?.query?.text == "??a??" && current(it)?.page?.counting == false }
            scenario.onActivity { activity ->
                val page = current(activity)!!.page
                assertTrue(page.total > 100 && page.rows.all { it.length == 5 && it[2] == 'a' })
                val root = activity.pane()!!
                val list = root.findViewById<RecyclerView>(R.id.words)
                assertTrue(list.adapter!!.itemCount == page.total)
                list.scrollToPosition(100)
            }
            waitFor(scenario) {
                val holder = it.pane()?.findViewById<RecyclerView>(R.id.words)?.findViewHolderForAdapterPosition(100)
                (holder as? WordAdapter.Holder)?.label?.text?.length == 5
            }
            var height = 0
            scenario.onActivity { height = it.pane()!!.findViewById<View>(R.id.scroll).height }
            onView(allOf(withId(R.id.grip),isDisplayed())).perform(swipeUp())
            waitFor(scenario) { it.pane()!!.findViewById<View>(R.id.scroll).height < height }
            scenario.onActivity { host ->
                val pane = host.pane()!!
                pane.findViewById<android.widget.ScrollView>(R.id.scroll).scrollTo(0,10000)
                val button = pane.findViewById<View>(R.id.submit)
                val bounds = android.graphics.Rect()
                assertTrue(button.getGlobalVisibleRect(bounds) && bounds.height()==button.height)
                assertTrue(pane.findViewById<View>(R.id.searchDock).bottom == pane.findViewById<View>(R.id.grip).top)
            }
            onView(allOf(withId(R.id.grip),isDisplayed())).perform(swipeDown())
            waitFor(scenario) { it.pane()!!.findViewById<View>(R.id.scroll).height >= height - 10 }
            onView(withId(R.id.sections)).perform(swipeLeft())
            waitFor(scenario) { it.vm.mode == Mode.ANAGRAM }
            onView(withId(R.id.sections)).perform(swipeRight())
            waitFor(scenario) { it.vm.mode == Mode.PATTERN && current(it)?.query?.text == "??a??" }
        }
    }

    @Test fun allGuideScriptsFindRealWordsWithoutTouchingMyLibrary() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            val done = java.util.concurrent.CountDownLatch(1)
            var failure: Throwable? = null
            scenario.onActivity { host ->
                host.lifecycleScope.launch {
                    try {
                        fun library() = listOf("history","favorites","patterns").map { host.vm.library.list(it) }
                        val before = library()
                        for (mode in Mode.entries) {
                            val stage = TourStage(host,mode)
                            try {
                                for (step in lessons(mode,host.upgrade.enabled)) {
                                    stage.perform(step,false)
                                    if (step.target in listOf("submit","Apply filters")) {
                                        val results = stage.findViewById<RecyclerView>(R.id.words)
                                        assertTrue(mode.title + " " + step.target,results.adapter!!.itemCount > 0)
                                    }
                                }
                            } finally { stage.release() }
                        }
                        assertTrue(library() == before)
                    } catch (t: Throwable) { failure = t }
                    finally { done.countDown() }
                }
            }
            assertTrue(done.await(90,java.util.concurrent.TimeUnit.SECONDS))
            failure?.let { throw it }
        }
    }

    @Test fun spotlightMatchesRenderedControlsInDialog() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            lateinit var dialog: android.app.Dialog
            lateinit var stage: TourStage
            scenario.onActivity { host ->
                stage = TourStage(host,Mode.PATTERN)
                dialog = android.app.Dialog(host).apply {
                    requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
                    val column = host.column()
                    column.setPadding(0,host.dp(52),0,host.dp(156))
                    column.addView(stage,android.widget.LinearLayout.LayoutParams(-1,-1))
                    setContentView(column)
                    window!!.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.WHITE))
                    show()
                    window!!.setLayout(-1,-1)
                }
            }
            try {
                val checkpoints = setOf("Word size","Include letters","Exclude letters","divider",
                    "More filters","Vowel count (a e i o u)","Max length")
                val steps = lessons(Mode.PATTERN,false)
                for (step in steps) {
                    val inspect = step.target in checkpoints
                    kotlinx.coroutines.runBlocking {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            stage.perform(step,inspect)
                        }
                    }
                    if (!inspect) continue
                    Thread.sleep(450)
                    val rect = android.graphics.Rect()
                    var color = 0
                    var margin = 0
                    scenario.onActivity { host ->
                        val control = if (step.target == "divider") stage.findViewById<View>(R.id.grip)
                            else stage.findViewWithTag<View>(step.target)
                        val view = if (control is android.widget.EditText)
                            generateSequence(control.parent) { it.parent }
                                .filterIsInstance<com.google.android.material.textfield.TextInputLayout>().first()
                            else control
                        val xy = IntArray(2)
                        view.getLocationOnScreen(xy)
                        rect.set(xy[0],xy[1],xy[0]+view.width,xy[1]+view.height)
                        margin = host.dp(4)
                        color = host.accent
                    }
                    // Compare actual display pixels against an independently measured screen position.
                    val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                    try {
                        fun assertRing(x: Int, y: Int) {
                            val tolerance = maxOf(2,margin/2)
                            val found = (-tolerance..tolerance).any { dx ->
                                (-tolerance..tolerance).any { dy ->
                                    val pixel = image.getPixel(x+dx,y+dy)
                                    listOf(0,8,16).all { shift ->
                                        kotlin.math.abs(((pixel shr shift) and 255)-((color shr shift) and 255)) <= 10
                                    }
                                }
                            }
                            assertTrue(step.target + " missing outline near ($x,$y) for $rect",found)
                        }
                        assertRing(rect.centerX(),rect.top-margin)
                        assertRing(rect.centerX(),rect.bottom+margin)
                        if (step.target != "divider") {
                            assertRing(rect.left-margin,rect.centerY())
                            assertRing(rect.right+margin,rect.centerY())
                        }
                    } finally { image.recycle() }
                    if (step.target == "Max length") break
                }
            } finally {
                scenario.onActivity { stage.release(); dialog.dismiss() }
            }
        }
    }

    @Test fun allFontFilesAndThemeContrasts() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            scenario.onActivity { host ->
                val fonts = host.faces()
                assertTrue(fonts.count { it.bundled } >= 76)
                fonts.forEach { face ->
                    val paint = android.graphics.Paint().apply { typeface = face.type(host); textSize = 32f }
                    assertTrue(face.name,paint.measureText("Letterly 0123") > 0f)
                    if (face.bundled) host.assets.open("fonts/" + face.key + ".txt").use {
                        assertTrue(it.available() > 1000)
                    }
                }
                for (i in palettes.values.indices) for (night in 1..2) {
                    val theme = Appearance(i,night,0,false).themed(host)
                    fun readable(a: Int, b: Int) {
                        assertTrue("palette $i night $night",androidx.core.graphics.ColorUtils.calculateContrast(a,b) >= 4.5)
                    }
                    readable(android.graphics.Color.WHITE,theme.barColor)
                    readable(theme.getColor(R.color.on_accent),theme.accent)
                    for (surface in listOf(R.color.canvas,R.color.surface)) {
                        val bg = theme.getColor(surface)
                        readable(theme.accent,bg)
                        readable(theme.getColor(R.color.ink),bg)
                        readable(theme.getColor(R.color.muted),bg)
                    }
                }
            }
        }
    }

    @Test fun previewIsTemporaryUntilApply() {
        val original = context.currentLook()
        val selection = if (original.palette == 1) 0 else 1
        val name = palettes.keys.elementAt(selection)
        try {
            ActivityScenario.launch(Letterly::class.java).use { scenario ->
                select(scenario,Mode.PATTERN)
                fun openAndChange() {
                    onView(withId(R.id.options)).perform(click())
                    onView(withText("Appearance")).perform(click())
                    onView(withText("Color")).perform(click())
                    onView(allOf(withText(name),isDisplayed())).perform(click())
                    scenario.onActivity { host ->
                        val header = host.findViewById<View>(R.id.header)
                        val preview = (header.background as android.graphics.drawable.ColorDrawable).color
                        assertTrue(preview == original.copy(palette=selection).themed(host).barColor)
                        assertTrue(host.currentLook() == original)
                    }
                }
                openAndChange()
                onView(withText("Cancel")).perform(click())
                waitFor(scenario) { it.supportFragmentManager.findFragmentByTag("settings") == null &&
                    it.currentLook() == original && (it.findViewById<View>(R.id.header).background as
                    android.graphics.drawable.ColorDrawable).color == it.barColor }
                openAndChange()
                pressBack()
                waitFor(scenario) { it.supportFragmentManager.findFragmentByTag("settings") == null &&
                    it.currentLook() == original && (it.findViewById<View>(R.id.header).background as
                    android.graphics.drawable.ColorDrawable).color == it.barColor }
                openAndChange()
                onView(withText("Apply")).perform(click())
                waitFor(scenario) { it.currentLook().palette == selection && it.pane() != null &&
                    it.barColor == original.copy(palette=selection).themed(it).barColor }
            }
        } finally {
            // Finish the disk write before the instrumentation process exits.
            check(context.look.edit().putInt("palette",original.palette).putInt("night",original.night)
                .putInt("font",original.font).putBoolean("reduce",original.reduce)
                .putString("skin",original.skin.code()).commit())
        }
    }

    @Test fun tourSignalsEndAndReplays() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.DICTIONARY)
            onView(withId(R.id.tour)).perform(click())
            fun shown(host: Letterly, title: String): Boolean {
                val guide = host.supportFragmentManager.findFragmentByTag("tour") as? SectionTour ?: return false
                val views = ArrayList<View>()
                guide.dialog?.window?.decorView?.findViewsWithText(views,title,View.FIND_VIEWS_WITH_TEXT)
                return views.any { it.isShown }
            }
            val steps = lessons(Mode.DICTIONARY,false)
            if (!context.motion) onView(withText("Play")).perform(click())
            waitFor(scenario) { shown(it,"Dictionary complete") }
            waitFor(scenario) { shown(it,"2 / " + steps.size) }
            repeat(steps.size-2) { onView(withText("Next")).perform(click()) }
            waitFor(scenario) { shown(it,"Dictionary tour complete") }
            onView(withText("Replay")).perform(click())
            waitFor(scenario) { shown(it,"1 / " + steps.size) }
            onView(withText("Skip tour")).perform(click())
        }
    }

    @Test fun cleanInstallProgressAndAllResultWindows() {
        // Some devices freeze background processes during the two large extractions.
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            waitFor(scenario) { it.vm.ready && it.hasWindowFocus() }
            verifyIsolatedInstall()
        }
    }

    private fun verifyIsolatedInstall() {
        val scratch = java.io.File(context.cacheDir,"install-test-" + java.util.UUID.randomUUID())
        check(scratch.mkdir())
        val sandbox = object : android.content.ContextWrapper(context) {
            override fun getNoBackupFilesDir() = scratch
        }
        val progress = mutableListOf<Int>()
        val repo = WordRepository(sandbox)
        try {
            kotlinx.coroutines.runBlocking {
                repo.open { progress.add(it) }
                try {
                    assertTrue(progress.last() == 100 && progress.zipWithNext().all { (a,b) -> a < b })
                    val plan = Matcher.compile(Search(text="s??????e",alphabetical=true))
                    val all = mutableListOf<String>()
                    var total: Int? = null
                    do {
                        val result = repo.page(plan,all.size,total)
                        assertTrue(result.rows.isNotEmpty())
                        total = result.total
                        all.addAll(result.rows)
                    } while (all.size < result.total)
                    assertTrue(all.size == total && all.size > 1000 && all == all.distinct().sorted())
                    assertTrue(all.all { it.length == 8 && it.startsWith("s") && it.endsWith("e") })
                    assertTrue("saleable" in all)
                    val personal=org.json.JSONArray("""[{"source":"personal","pos":"noun","senses":[{"meaning":"A test definition","synonyms":["book"]}]}]""")
                    val customSearch=Search(text="zzmoonle??")
                    assertTrue(repo.page(Matcher.compile(customSearch),0,null).rows.isEmpty())
                    assertTrue(repo.distribution(customSearch).all { it.isEmpty() })
                    repo.saveWord(null,"zzmoonleaf",personal)
                    assertTrue(repo.distribution(customSearch)[0]['z']==1)
                    assertTrue(repo.page(Matcher.compile(Search(text="zzmoonle??")),0,null).rows.contains("zzmoonleaf"))
                    assertTrue(repo.page(Matcher.compile(Search(Mode.ANAGRAM,"faelnoomzz")),0,null).rows.contains("zzmoonleaf"))
                    assertTrue(repo.page(Matcher.compile(Search(Mode.SYNONYM,"zzmoonleaf")),0,null).rows.contains("book"))
                    assertTrue(runCatching { repo.saveWord("zzmoonleaf","bank",personal) }.isFailure)
                    assertTrue(repo.myWords()==listOf("zzmoonleaf"))
                    repo.saveExample("zzmoonleaf","A personal sentence.")
                    repo.saveWord("zzmoonleaf","zzmoon-leaf",personal)
                    assertTrue(repo.exampleNote("zzmoon-leaf")=="A personal sentence.")
                    for (term in listOf("germinate","London","mother-in-law","ice cream","café")) {
                        assertTrue(repo.usage(term)!!.text.contains(term))
                    }
                    assertTrue(repo.myWords()==listOf("zzmoon-leaf"))
                    val counts=repo.distribution(Search(text="c?a?e"))
                    assertTrue(counts[1]['r']==10 && counts[3].size==15)
                    assertTrue("apple" in repo.suggestions("app",false))
                    assertTrue("bank" in repo.suggestions("ban",false))
                } finally { repo.close() }
                val reopened = WordRepository(sandbox)
                reopened.open { error("Already installed dictionary was extracted again") }
                try { assertTrue(reopened.details("bank").length() > 0) } finally { reopened.close() }

                // Damage only the disposable copy, keeping its length unchanged.
                val copy = scratch.listFiles()!!.single { it.name.endsWith(".db") }
                java.io.RandomAccessFile(copy,"rw").use { it.write(0) }
                val repaired = WordRepository(sandbox)
                progress.clear()
                try {
                    repaired.open { progress.add(it) }
                    assertTrue(progress.last() == 100)
                    assertTrue(repaired.myWords()==listOf("zzmoon-leaf"))
                    assertTrue(repaired.details("zzmoon-leaf").getJSONObject(0).getString("source")=="personal")
                    repaired.removeWord("zzmoon-leaf")
                    assertTrue(repaired.myWords().isEmpty())
                    assertTrue(repaired.exampleNote("zzmoon-leaf").isEmpty())
                    val longWord = "pneumonoultramicroscopicsilicovolcanoconiosis"
                    for (word in listOf("germinate","breathe","New York","don't","mother-in-law",
                        "café","Bangladesh","ice cream",longWord)) {
                        val result = repaired.page(Matcher.compile(Search(Mode.DICTIONARY,word)),0,null)
                        assertTrue(word,result.rows == listOf(word) && repaired.details(word).length()>0)
                    }
                    assertTrue("New York" in repaired.page(Matcher.compile(Search(Mode.DICTIONARY,"new york")),0,null).rows)
                    assertTrue(longWord in repaired.page(Matcher.compile(Search(text=longWord)),0,null).rows)
                    assertTrue("germinate" in repaired.suggestions("germinat",false))
                    assertTrue("germinate" in repaired.suggestions("germniate",true))
                    assertTrue(longWord in repaired.suggestions(longWord.dropLast(1)+"x",true))
                } finally { repaired.close() }
            }
        } finally {
            scratch.deleteRecursively()
        }
    }

    @Test fun loadingRingCompletesAndLogoPulses() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            lateinit var loader: LogoLoader
            scenario.onActivity { host ->
                val parent = host.findViewById<android.view.ViewGroup>(android.R.id.content)
                loader = LogoLoader(host)
                parent.addView(loader,android.widget.FrameLayout.LayoutParams(host.dp(112),host.dp(112),
                    android.view.Gravity.CENTER))
                loader.progressTo(100)
            }
            try {
                val opacity = mutableSetOf<Int>()
                repeat(24) {
                    Thread.sleep(100)
                    scenario.onActivity { opacity.add(loader.drawable.alpha) }
                }
                scenario.onActivity { host ->
                    if (host.motion) assertTrue(opacity.size > 2)
                    val bitmap = android.graphics.Bitmap.createBitmap(loader.width,loader.height,
                        android.graphics.Bitmap.Config.ARGB_8888)
                    loader.draw(android.graphics.Canvas(bitmap))
                    try {
                        val edge = loader.width
                        val radius = edge*0.46
                        for (i in 0 until 36) {
                            val theta = i * Math.PI / 18
                            val x = (edge/2 + radius*kotlin.math.cos(theta)).toInt()
                            val y = (edge/2 + radius*kotlin.math.sin(theta)).toInt()
                            assertTrue("ring at angle " + i*10,android.graphics.Color.alpha(bitmap.getPixel(x,y)) > 190)
                        }
                    } finally { bitmap.recycle() }
                }
            } finally {
                scenario.onActivity { (loader.parent as android.view.ViewGroup).removeView(loader) }
            }
        }
    }

    private fun verifyFirstTap(scenario: ActivityScenario<Letterly>, mode: Mode) {
        select(scenario,mode)
        onView(allOf(isAssignableFrom(android.widget.EditText::class.java),isDisplayed())).perform(click())
        // Cover the delayed guide, page settling and keyboard resize, then the first typed letter.
        val visible = mutableListOf<Boolean>()
        repeat(6) {
            Thread.sleep(160)
            scenario.onActivity { host ->
                assertTrue("$mode tour stole focus",host.supportFragmentManager.findFragmentByTag("tour") == null)
                val input = host.currentFocus as? android.widget.EditText
                assertTrue("$mode lost field focus",input != null && input.hasWindowFocus())
                val insets = androidx.core.view.ViewCompat.getRootWindowInsets(host.window.decorView)
                visible.add(insets?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true)
            }
        }
        // Keep the 640 ms deadline and show whether a failure is delayed startup or a bounce.
        assertTrue("$mode keyboard samples at 160 ms intervals: $visible", visible.drop(3).all { it })
        onView(allOf(isAssignableFrom(android.widget.EditText::class.java),hasFocus())).perform(typeText("r"))
        scenario.onActivity { host ->
            assertTrue((host.currentFocus as android.widget.EditText).text.toString().endsWith("r",true))
        }
    }

    @Test fun firstTapBeatsDelayedGuide() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            tours.edit().remove(Mode.ANAGRAM.name).commit()
            verifyFirstTap(scenario,Mode.ANAGRAM)
            assertTrue(!tours.getBoolean(Mode.ANAGRAM.name,false))
        }
    }

    @Test fun firstTapAfterChangingSections() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.PATTERN)
            for (mode in listOf(Mode.ANAGRAM, Mode.DICTIONARY, Mode.SYNONYM, Mode.ANTONYM,
                Mode.RHYME, Mode.HOMOPHONE, Mode.SOUND, Mode.CONSONANT)) {
                verifyFirstTap(scenario,mode)
            }
        }
    }

    @Test fun firstTourAndReplay() {
        tours.edit().remove(Mode.PATTERN.name).commit()
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            fun guideAction(label: String) {
                waitFor(scenario) { host ->
                    val guide = host.supportFragmentManager.findFragmentByTag("tour") as? SectionTour
                    guide?.dialog?.window?.decorView?.hasWindowFocus() == true
                }
                onView(withText(label)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(click())
            }
            guideAction("Next")
            guideAction("Back")
            guideAction("Skip tour")
            assertTrue(tours.getBoolean(Mode.PATTERN.name,false))
            waitFor(scenario) { it.hasWindowFocus() && it.supportFragmentManager.findFragmentByTag("tour") == null }
            onView(withId(R.id.tour)).perform(click())
            guideAction("Skip tour")
        }
    }

    @Test fun homophoneAndAnagram() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.HOMOPHONE)
            onView(allOf(withHint("Word, e.g. bank"),isDisplayed())).perform(replaceText("flower"),closeSoftKeyboard())
            submit(scenario)
            onView(allOf(withText("flour"),isDisplayed())).check(matches(isDisplayed()))
            select(scenario,Mode.ANAGRAM)
            onView(withHint("Letters, e.g. listen")).perform(replaceText("listen"),closeSoftKeyboard())
            submit(scenario)
            scenario.onActivity { assertTrue("silent" in current(it)!!.page.rows) }
        }
    }

    @Test fun spellingSuggestionsAndLinkedEntries() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.DICTIONARY)
            val field = onView(allOf(withHint("Word, e.g. bank"),isDisplayed()))
            field.perform(replaceText("germinat"),closeSoftKeyboard())
            waitFor(scenario) { current(it)?.hint=="Suggestions" && "germinate" in current(it)!!.page.rows }
            field.perform(replaceText("germniate"),closeSoftKeyboard())
            submit(scenario)
            waitFor(scenario) { current(it)?.hint?.contains("Did you mean")==true }
            onView(allOf(withId(R.id.word),withText("germinate"),isDisplayed())).perform(click())
            waitFor(scenario) { current(it)?.page?.rows==listOf("germinate") && current(it)?.hint==null }
            field.perform(replaceText("books"),closeSoftKeyboard())
            submit(scenario)
            onView(allOf(withId(R.id.word),withText("books"),isDisplayed())).perform(click())
            fun waitText(value: String) = waitFor(scenario) {
                val card = it.supportFragmentManager.findFragmentByTag("card") as? DialogFragment
                val views = ArrayList<View>()
                card?.dialog?.window?.decorView?.findViewsWithText(views,value,View.FIND_VIEWS_WITH_TEXT)
                views.any { v -> (v as? android.widget.TextView)?.text?.toString()==value }
            }
            waitText("Related")
            onView(withText("Related")).perform(click())
            waitText("book")
            scenario.onActivity {
                val views = ArrayList<View>()
                (it.supportFragmentManager.findFragmentByTag("card") as DialogFragment)
                    .requireDialog().window!!.decorView.findViewsWithText(views,"book",View.FIND_VIEWS_WITH_TEXT)
                views.first { v -> v is com.google.android.material.chip.Chip && v.text.toString()=="book" }.performClick()
            }
            waitText("Back")
            waitText("Meanings")
            pressBack()
            waitText("Base word")
            pressBack()
            onView(allOf(withId(R.id.word),withText("books"),isDisplayed())).check(matches(isDisplayed()))
        }
    }

    @Test fun wordOnlyResultThenDetails() {
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            select(scenario,Mode.DICTIONARY)
            onView(allOf(withHint("Word, e.g. bank"),isDisplayed())).perform(replaceText("bank"),closeSoftKeyboard())
            submit(scenario)
            onView(allOf(withId(R.id.word),isDisplayed())).check(matches(withText("bank")))
            scenario.recreate()
            waitFor(scenario) { current(it)?.query?.text == "bank" && it.pane() != null }
            onView(allOf(withId(R.id.word),isDisplayed())).perform(click())
            waitFor(scenario) {
                val card = it.supportFragmentManager.findFragmentByTag("card") as? DialogFragment
                val views = ArrayList<View>()
                card?.dialog?.window?.decorView?.findViewsWithText(views,"1.  ",View.FIND_VIEWS_WITH_TEXT)
                views.isNotEmpty()
            }
            pressBack()
            onView(allOf(withId(R.id.word),isDisplayed())).check(matches(withText("bank")))
        }
    }

    @Test fun flexibleSearchRestoresLimitsWithoutAnAsterisk() {
        val query = Search(text="??a??",minimum="5",maximum="5",variable=true)
        assertTrue(decode(query.encode()) == query)
        val legacy = org.json.JSONArray(query.encode()).apply { remove(17) }.toString()
        assertTrue(!decode(legacy).variable)
    }

    @Test fun allRelationIndexes() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val repo = WordRepository(context)
        kotlinx.coroutines.runBlocking {
            repo.open { }
            try {
                for ((mode, source, expected) in listOf(
                    Triple(Mode.SYNONYM, "saleable", "sellable"),
                    Triple(Mode.ANTONYM, "saleable", "unsaleable"),
                    Triple(Mode.HOMOPHONE, "flower", "flour"),
                    Triple(Mode.RHYME, "cat", "hat"),
                    Triple(Mode.SOUND, "cat", "bat"),
                    Triple(Mode.CONSONANT, "rat", "arty"),
                    Triple(Mode.CONSONANT, "cat", "coat")
                )) {
                    val plan = Matcher.compile(Search(mode,source))
                    val result = repo.page(plan,0,null)
                    assertTrue(mode.title,result.total > 0 && source !in result.rows)
                    val exact = plan.copy(where = "(" + plan.where + ") AND word=?",args = plan.args + expected)
                    assertTrue(mode.title,repo.page(exact,0,null).rows == listOf(expected))
                }
            } finally {
                repo.close()
            }
        }
    }

}
