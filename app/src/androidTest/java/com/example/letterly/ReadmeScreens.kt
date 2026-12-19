package com.example.letterly

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Opt-in captures from app windows only. Never capture the system UI or the Saved section. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 26)
class ReadmeScreens {
    @Test fun capture() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("captureReadme") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // The disposable guide build always captures the same default style.
        if(context.packageName.endsWith(".guide")) check(context.look.edit().clear().commit())
        val tours = context.getSharedPreferences("tours",0)
        val previous = tours.all
        val output = File(context.cacheDir,"readme").apply { mkdirs() }
        try {
            tours.edit().apply { Mode.entries.forEach { putBoolean(it.name,true) } }.commit()
            val samples = listOf(
                Search(text="c?a?e"),
                Search(mode=Mode.ANAGRAM,text="listen"),
                Search(mode=Mode.HOMOPHONE,text="flower"),
                Search(mode=Mode.RHYME,text="light"),
                Search(mode=Mode.DICTIONARY,text="bank")
            )
            ActivityScenario.launch(Letterly::class.java).use { scenario ->
                fun awaitReady(test: (Letterly) -> Boolean) {
                    repeat(400) {
                        var ready = false
                        scenario.onActivity { ready = test(it) }
                        if (ready) return
                        Thread.sleep(100)
                    }
                    error("Timed out waiting for sample")
                }
                awaitReady { it.vm.ready && it.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.sections).adapter != null }
                // Exercise real tab transitions before taking stills. Leave the pager at
                // the far end so the first form is created with its sample already set.
                val frames = mutableListOf<Long>()
                val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                    val time = metrics.getMetric(android.view.FrameMetrics.TOTAL_DURATION)
                    if (time > 0) frames.add(time)
                }
                var pages = 0
                scenario.onActivity {
                    pages = it.vm.sections.size
                    it.window.addOnFrameMetricsAvailableListener(listener,Handler(Looper.getMainLooper()))
                }
                for (index in (1 until pages) + (pages-2 downTo 0) + (1 until pages)) {
                    scenario.onActivity { host ->
                        host.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.sections).setCurrentItem(index,true)
                    }
                    awaitReady { host ->
                        val pager = host.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.sections)
                        pager.currentItem == index && pager.scrollState == 0 && host.vm.mode == host.vm.sections[index]
                    }
                }
                scenario.onActivity {
                    it.window.removeOnFrameMetricsAvailableListener(listener)
                    if (frames.isNotEmpty()) {
                        frames.sort()
                        File(output,"frames.txt").writeText("frames=${frames.size} p50=${frames[frames.size/2]/1000000.0} " +
                            "p95=${frames[frames.size*95/100]/1000000.0} max=${frames.last()/1000000.0} ms")
                    }
                }
                for (query in samples) {
                    scenario.onActivity { host ->
                        host.vm.revision[query.mode] = (host.vm.revision[query.mode] ?: 0) + 1
                        host.vm.split(query.mode, if (query.mode == Mode.PATTERN) 0.60f else 0.48f)
                        host.vm.search(query, remember=false)
                        host.findViewById<androidx.viewpager2.widget.ViewPager2>(R.id.sections)
                            .setCurrentItem(host.vm.sections.indexOf(query.mode),false)
                    }
                    awaitReady { host ->
                        val match = host.vm.screen.value as? Screen.Matches
                        host.hasWindowFocus() && match?.query == query && match.page.total > 0 &&
                            host.supportFragmentManager.fragments.filterIsInstance<SectionFragment>().any {
                                it.isResumed && it.arguments?.getString("section") == query.mode.name
                            }
                    }
                    Thread.sleep(1200)
                    var window: Window? = null
                    scenario.onActivity { window = it.window }
                    captureWindow(checkNotNull(window),File(output,query.mode.name.lowercase()+".png"))
                    if (query.mode == Mode.DICTIONARY) {
                        scenario.onActivity { it.openWord(query.text) }
                        awaitReady {
                            val card = it.supportFragmentManager.findFragmentByTag("card") as? DialogFragment
                            window = card?.dialog?.window
                            window?.decorView?.hasWindowFocus() == true
                        }
                        Thread.sleep(1300)
                        captureWindow(checkNotNull(window),File(output,"entry.png"))
                        for ((word,section) in listOf("condom" to "Meanings","germinate" to "Meanings","acarologies" to "Meanings","breathe" to "Meanings",
                            "books" to "Related","pneumonoultramicroscopicsilicovolcanoconiosis" to "Meanings")) {
                            scenario.onActivity { host ->
                                (host.supportFragmentManager.findFragmentByTag("card") as DialogFragment).dismissNow()
                                host.openWord(word)
                            }
                            awaitReady {
                                val card = it.supportFragmentManager.findFragmentByTag("card") as? DialogFragment
                                window = card?.dialog?.window
                                val views = ArrayList<android.view.View>()
                                window?.decorView?.findViewsWithText(views,section,android.view.View.FIND_VIEWS_WITH_TEXT)
                                window?.decorView?.hasWindowFocus() == true && views.isNotEmpty()
                            }
                            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(section))
                                .perform(androidx.test.espresso.action.ViewActions.click())
                            Thread.sleep(800)
                            captureWindow(checkNotNull(window),File(output,word.take(10)+".png"))
                        }
                    }
                }
            }
        } finally {
            tours.edit().apply {
                Mode.entries.forEach {
                    if (it.name in previous) putBoolean(it.name,previous[it.name] == true) else remove(it.name)
                }
            }.commit()
        }
    }

    internal fun captureWindow(window: Window, file: File) {
        val latch = CountDownLatch(1)
        var result = -1
        lateinit var bitmap: Bitmap
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val decor = window.decorView
            val bars = checkNotNull(ViewCompat.getRootWindowInsets(decor))
                .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val rect = Rect(bars.left,bars.top,decor.width-bars.right,decor.height-bars.bottom)
            bitmap = Bitmap.createBitmap(rect.width(),rect.height(),Bitmap.Config.ARGB_8888)
            PixelCopy.request(window,rect,bitmap,{ result = it; latch.countDown() },Handler(Looper.getMainLooper()))
        }
        assertTrue(latch.await(10,TimeUnit.SECONDS))
        assertEquals(PixelCopy.SUCCESS,result)
        file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
        bitmap.recycle()
    }
}
