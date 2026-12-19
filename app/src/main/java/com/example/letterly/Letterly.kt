package com.example.letterly

import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Letterly : AppCompatActivity() {
    internal val backups = BackupFiles(this)
    internal val speaker = OfflineSpeaker(this)
    val vm by viewModels<WordViewModel>()
    lateinit var upgrade: Upgrade
        private set
    private lateinit var sections: ViewPager2
    // A null range means the pager has settled and can prepare both neighbours.
    private val movingPages = kotlinx.coroutines.flow.MutableStateFlow<IntRange?>(null)
    internal suspend fun awaitPage(mode: Mode) {
        val index = vm.sections.indexOf(mode)
        movingPages.first { it == null || index in it }
    }
    private var interactedWithPage = false
    private var handledLaunch = false
    private val tourRequest = Runnable { showTour(false) }
    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val query = vm.exportQuery?.let(::decode)
        vm.exportQuery = null
        if (uri != null && query != null && upgrade.unlocked) lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val plan = Matcher.compile(query)
                    vm.words.export(plan, checkNotNull(contentResolver.openOutputStream(uri)))
                }
                toast("Word list exported")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Could not save the word list")
            }
        }
    }

    fun export(query: Search) {
        if (!upgrade.unlocked) { upgrade.show(); return }
        vm.exportQuery = query.encode()
        exportFile.launch("Letterly.txt")
    }

    override fun onCreate(state: Bundle?) {
        installAppearance()
        super.onCreate(state)
        handledLaunch = state?.getBoolean("handledLaunch") == true
        theme.applyStyle(palettes.values.elementAt(look.getInt("palette",0).coerceIn(0,palettes.size-1)),true)
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContentView(R.layout.activity_letterly)
        if(skin.black) findViewById<View>(R.id.root).setBackgroundColor(android.graphics.Color.BLACK)
        findViewById<View>(R.id.header).background=header()
        for(id in listOf(R.id.tabs,R.id.statusInset)) findViewById<View>(id).setBackgroundColor(barColor)
        findViewById<TextView>(R.id.brand).letterFont(true)
        findViewById<TextView>(R.id.tour).letterFont()
        sections = findViewById(R.id.sections)
        upgrade = Upgrade(this)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            view.setPadding(safe.left,0,safe.right,safe.bottom)
            val inset = findViewById<View>(R.id.statusInset)
            if (inset.layoutParams.height != safe.top) {
                inset.layoutParams = inset.layoutParams.apply { height = safe.top }
            }
            WindowInsetsCompat.CONSUMED
        }
        findViewById<View>(R.id.tour).setOnClickListener { showTour(true) }
        findViewById<View>(R.id.options).setOnClickListener { options() }
        findViewById<View>(R.id.playLearn).setOnClickListener {
            openPlay(false)
        }
        val status = findViewById<LinearLayout>(R.id.status)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.installation.collect { state ->
                    if (state is Screen.Loading && status.getChildAt(0) is LogoLoader) {
                        val percent = state.message.substringAfterLast(" ").removeSuffix("%").toIntOrNull()
                        if (percent != null) (status.getChildAt(0) as LogoLoader).progressTo(percent)
                        (status.getChildAt(1) as TextView).text = state.message
                        return@collect
                    }
                    if (vm.ready && status.getChildAt(0) is LogoLoader) {
                        (status.getChildAt(0) as LogoLoader).progressTo(100)
                    }
                    status.removeAllViews()
                    status.isVisible = !vm.ready
                    sections.isVisible = vm.ready
                    findViewById<View>(R.id.playLearn).isEnabled=vm.ready
                    findViewById<View>(R.id.tour).isEnabled = vm.ready
                    when (state) {
                        is Screen.Loading -> {
                            status.loader(112)
                            status.label(state.message,16,R.color.muted).gravity = android.view.Gravity.CENTER
                        }
                        is Screen.Problem -> {
                            status.label(state.message)
                            status.action("Retry") { vm.install() }
                        }
                        else -> if (sections.adapter == null) {
                            setupTabs()
                            sections.arrive()
                            handleLaunch(intent)
                            sections.post {
                                if (!isFinishing && !isDestroyed) {
                                    reportFullyDrawn()
                                    lifecycleScope.launch(Dispatchers.IO) { installPlayShortcuts(applicationContext) }
                                }
                            }
                            sections.postDelayed({ if (!isFinishing && !isDestroyed) speaker.prepare() }, 400)
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("handledLaunch", handledLaunch)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handledLaunch = false
        if(vm.ready) handleLaunch(intent)
    }

    private fun openPlay(five: Boolean) {
        if (!vm.ready || supportFragmentManager.isStateSaved ||
            supportFragmentManager.fragments.any { it is androidx.fragment.app.DialogFragment }) return
        interactedWithPage = true
        sections.removeCallbacks(tourRequest)
        hideKeyboard()
        PlayHub().apply {
            arguments = Bundle().apply { putBoolean("five", five) }
        }.showNow(supportFragmentManager,"play")
    }

    private fun handleLaunch(request:android.content.Intent) {
        // Preserve the incoming intent throughout the Android activity lifecycle.
        if (handledLaunch) return
        handledLaunch = true
        if (request.action == OPEN_PLAY || request.action == OPEN_FIVE) {
            val five = request.action == OPEN_FIVE
            openPlay(five)
            return
        }
        if(request.action=="com.example.letterly.DAILY") {
            openWord(dailyWord())
        }
    }

    private fun setupTabs() {
        val initial = vm.sections.indexOf(vm.mode)
        sections.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = vm.sections.size
            override fun createFragment(position: Int): Fragment = SectionFragment().apply {
                arguments = Bundle().apply { putString("section", vm.sections[position].name) }
            }
        }
        sections.setCurrentItem(initial,false)
        val tabs = findViewById<TabLayout>(R.id.tabs)
        vm.sections.forEachIndexed { index, mode ->
            tabs.addTab(tabs.newTab().setText(mode.title).setIcon(mode.icon), index == initial)
        }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val delta = tab.position - sections.currentItem
                if (delta == 0) return
                // Long jumps should never inflate or animate through intervening forms.
                val adjacent = kotlin.math.abs(delta) == 1
                sections.animate().cancel()
                sections.translationX = 0f
                sections.setCurrentItem(tab.position, motion && adjacent)
                if (motion && !adjacent) {
                    sections.translationX = dp(if (delta > 0) 16 else -16).toFloat()
                    sections.animate().translationX(0f).setStartDelay(0).setDuration(180)
                        .setInterpolator(ease()).start()
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        fun styleTab(view: View) {
            if (view is TextView) view.letterFont(true)
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) styleTab(view.getChildAt(i))
            }
        }
        styleTab(tabs)
        // Keep adjacent forms ready and let the pager slide opaque pages directly.
        sections.offscreenPageLimit = 1
        // Cache detached holders for this fixed set of tabs. Keep only neighbours
        // attached so keyboard insets and layout passes stay local.
        (sections.getChildAt(0) as? androidx.recyclerview.widget.RecyclerView)
            ?.setItemViewCacheSize(vm.sections.size)
        var settled = initial
        fun inTransit(target: Int) {
            movingPages.value = if (kotlin.math.abs(target-settled) > 1) target..target
                else minOf(settled,target)..maxOf(settled,target)
        }
        sections.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, offset: Float, pixels: Int) {
                if (sections.scrollState != ViewPager2.SCROLL_STATE_IDLE) {
                    tabs.setScrollPosition(position, offset, true, true)
                }
            }
            override fun onPageSelected(position: Int) {
                if (tabs.selectedTabPosition != position) tabs.selectTab(tabs.getTabAt(position))

                if (sections.scrollState != ViewPager2.SCROLL_STATE_IDLE) inTransit(position)
                else settled = position
                val destination = vm.sections[position]
                if (vm.mode != destination) {
                    interactedWithPage = false
                    val oldInput = currentFocus as? android.widget.EditText
                    val owner = generateSequence<View>(oldInput) { it.parent as? View }
                        .firstOrNull { it.id == R.id.workspace }?.tag
                    // Never enqueue a hide against a field in the incoming page.
                    if (oldInput != null && owner != destination) {
                        oldInput.clearFocus()
                        hideKeyboard()
                    } else if (oldInput == null && ViewCompat.getRootWindowInsets(sections)
                            ?.isVisible(WindowInsetsCompat.Type.ime()) == true) hideKeyboard()
                }
                vm.mode = destination
                scheduleTour()
            }
            override fun onPageScrollStateChanged(state: Int) {
                sections.removeCallbacks(tourRequest)
                if (state == ViewPager2.SCROLL_STATE_IDLE) {
                    settled = sections.currentItem
                    movingPages.value = null
                    scheduleTour()
                } else inTransit(sections.currentItem)
            }
        })
        scheduleTour()
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN &&
            ::sections.isInitialized && sections.isShown) {
            val area = android.graphics.Rect()
            if (sections.getGlobalVisibleRect(area) && area.contains(event.x.toInt(),event.y.toInt())) {
                // Cancel on DOWN, before a tap has finished requesting focus.
                interactedWithPage = true
                sections.removeCallbacks(tourRequest)
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private fun scheduleTour() {
        sections.removeCallbacks(tourRequest)
        if (!interactedWithPage) sections.postDelayed(tourRequest,650)
    }

    private fun showTour(replay: Boolean) {
        if (!vm.ready || sections.adapter == null || sections.scrollState != ViewPager2.SCROLL_STATE_IDLE ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            supportFragmentManager.isStateSaved ||
            supportFragmentManager.fragments.any { it is androidx.fragment.app.DialogFragment }) return
        val section = vm.sections[sections.currentItem]
        if (!replay && (interactedWithPage || currentFocus is android.widget.EditText ||
                getSharedPreferences("tours",0).getBoolean(section.name,false))) return
        hideKeyboard()
        SectionTour().apply {
            arguments = Bundle().apply { putString("section",section.name) }
        }.showNow(supportFragmentManager,"tour")
    }

    fun hideKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(sections.windowToken,0)
    }

    fun replay(query: Search) {
        vm.replay(query)
        sections.setCurrentItem(vm.sections.indexOf(query.mode),false)
    }

    override fun onResume() { super.onResume(); upgrade.start(); scheduleTour() }
    override fun onDestroy() {
        sections.removeCallbacks(tourRequest)
        speaker.close()
        upgrade.close()
        super.onDestroy()
    }

    fun openWord(word: String, query:Search? = null, index:Int = -1) {
        val manager = supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag("card") != null) return
        WordCard().apply { arguments = Bundle().apply { putInt("index",index); putString("word",word); putString("query",query?.encode()) } }.showNow(manager,"card")
    }

    fun refreshFavorites() {
        supportFragmentManager.fragments.filterIsInstance<SectionFragment>().forEach { it.refreshSaved() }
    }

    private fun options() {
        hideKeyboard()
        if (supportFragmentManager.findFragmentByTag("settings") == null)
            SettingsDialog().showNow(supportFragmentManager,"settings")
    }

    private fun toast(text: String) = Toast.makeText(this,text,Toast.LENGTH_LONG).show()
}
