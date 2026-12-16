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
                .putInt("font",original.font).putBoolean("reduce",original.reduce).commit())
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
                    repo.saveWord(null,"zzmoonleaf",personal)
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
                    assertTrue(counts[1]['r'-'a']==10 && counts[3].count { it>0 }==15)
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
        repeat(6) { sample ->
            Thread.sleep(160)
            scenario.onActivity { host ->
                assertTrue("$mode tour stole focus",host.supportFragmentManager.findFragmentByTag("tour") == null)
                val input = host.currentFocus as? android.widget.EditText
                assertTrue("$mode lost field focus",input != null && input.hasWindowFocus())
                if (sample >= 3) {
                    val insets = androidx.core.view.ViewCompat.getRootWindowInsets(host.window.decorView)
                    assertTrue("$mode keyboard hidden at sample $sample",
                        insets?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true)
                }
            }
        }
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
