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
import com.google.android.material.tabs.TabLayoutMediator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Letterly : AppCompatActivity() {
    val vm by viewModels<WordViewModel>()
    lateinit var upgrade: Upgrade
        private set
    private lateinit var sections: ViewPager2
    private var mediator: TabLayoutMediator? = null
    private var interactedWithPage = false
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
        theme.applyStyle(palettes.values.elementAt(look.getInt("palette",0).coerceIn(0,palettes.size-1)),true)
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContentView(R.layout.activity_letterly)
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
                        if (motion && (status.getChildAt(1) as TextView).text.contains("%"))
                            kotlinx.coroutines.delay(360)
                    }
                    status.removeAllViews()
                    status.isVisible = !vm.ready
                    sections.isVisible = vm.ready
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
                        else -> if (sections.adapter == null) { setupTabs(); sections.arrive() }
                    }
                }
            }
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
        mediator = TabLayoutMediator(tabs,sections,true,motion) { tab,index ->
            tab.text = vm.sections[index].title
            tab.setIcon(vm.sections[index].icon)
        }.also { it.attach() }
        fun styleTab(view: View) {
            if (view is TextView) view.letterFont(true)
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) styleTab(view.getChildAt(i))
            }
        }
        styleTab(tabs)
        if (motion) sections.setPageTransformer { page, distance ->
            page.alpha = 1f - 0.36f * kotlin.math.abs(distance).coerceAtMost(1f)
        }
        sections.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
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
                if (state == ViewPager2.SCROLL_STATE_IDLE) scheduleTour()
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
        mediator?.detach()
        upgrade.close()
        super.onDestroy()
    }

    fun openWord(word: String) {
        val manager = supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag("card") != null) return
        WordCard().apply { arguments = Bundle().apply { putString("word",word) } }.showNow(manager,"card")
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
