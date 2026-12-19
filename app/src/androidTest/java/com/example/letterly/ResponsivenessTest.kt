package com.example.letterly

import android.os.SystemClock
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager2.widget.ViewPager2
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ResponsivenessTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext

    @Test fun readyAndPlay() {
        assumeTrue(context.packageName.endsWith(".guide"))
        context.getSharedPreferences("tours",0).edit().apply {
            Mode.entries.forEach { putBoolean(it.name,true) }
        }.commit()
        val file = File(context.cacheDir, "response.txt")
        val start = SystemClock.elapsedRealtime()
        fun elapsed() = SystemClock.elapsedRealtime() - start
        ActivityScenario.launch(Letterly::class.java).use { scenario ->
            lateinit var host: Letterly
            scenario.onActivity { host = it }
            fun waitFor(predicate: () -> Boolean) {
                val until = elapsed()+90000
                do {
                    var ready = false
                    inst.runOnMainSync { ready = predicate() }
                    if (ready) return
                    Thread.sleep(10)
                } while (elapsed()<until)
                error("Screen timed out")
            }
            waitFor { host.vm.ready && host.findViewById<ViewPager2>(R.id.sections).adapter!=null }
            file.writeText("readyMs="+elapsed()+"\n")
            fun hub() = host.supportFragmentManager.findFragmentByTag("play") as? PlayHub
            fun shown(phrase:String):Boolean {
                val page=hub() ?: return false
                val views=ArrayList<View>()
                page.body.findViewsWithText(views,phrase,View.FIND_VIEWS_WITH_TEXT)
                return views.any { it.isShown && it.isLaidOut && it.width>0 }
            }
            // Re-open a real window for each sample. The first one includes the initial menu work.
            repeat(6) {
                Thread.sleep(320)
                val t=elapsed()
                inst.runOnMainSync { host.findViewById<View>(R.id.playLearn).performClick() }
                waitFor { shown("All games") }
                val menu=elapsed()
                inst.runOnMainSync { hub()!!.startGame(Game.GUESS,3) }
                waitFor { shown("Find a 5-letter word") }
                val game=elapsed()
                Thread.sleep(350)
                inst.runOnMainSync { hub()!!.dismissNow() }
                val query=elapsed()
                runBlocking { host.vm.words.page(Matcher.compile(Search(text="?????")),0,null,true) }
                file.appendText("menuMs="+(menu-t)+" boardMs="+(game-menu)+" firstPageMs="+(elapsed()-query)+"\n")
            }
        }
    }
}
