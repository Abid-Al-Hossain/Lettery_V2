package com.example.letterly

import android.app.Dialog
import android.content.DialogInterface
import android.graphics.*
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

internal class Spotlight(host: Letterly) : View(host) {
    var target: View? = null
        set(value) {
            if (field === value) return
            field = value
            slide?.cancel()
            if (value != null && !box.isEmpty && context.motion) {
                originBox.set(box)
                fraction = 0f
                slide = android.animation.ValueAnimator.ofFloat(0f,1f).apply {
                    duration = 620
                    interpolator = ease()
                    addUpdateListener { fraction = it.animatedValue as Float; invalidate() }
                    start()
                }
            } else fraction = 1f
            invalidate()
        }
    private val originBox = RectF()
    private var fraction = 1f
    private var slide: android.animation.ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val bounds = Rect()
    private val box = RectF()
    private val overlay = Rect()
    private val origin = Point()
    private val radius = host.dp(14).toFloat()
    private val margin = host.dp(4).toFloat()
    private val outline = host.dp(2).toFloat()
    private val observer = ViewTreeObserver.OnPreDrawListener {
        val view = target
        // Both rectangles and the origin must be in the same window's root coordinates.
        // A dialog can start below the status bar, even when the activity is edge to edge.
        val visible = view != null && view.isShown && view.rootView === rootView &&
            getGlobalVisibleRect(overlay,origin) && view.getGlobalVisibleRect(bounds) &&
            bounds.intersect(overlay)
        if (visible) {
            bounds.inset(-margin.toInt(),-margin.toInt())
            overlay.inset(outline.toInt(),outline.toInt())
            if (bounds.intersect(overlay)) bounds.offset(-origin.x,-origin.y)
            else bounds.setEmpty()
        } else bounds.setEmpty()
        if (box.left != bounds.left.toFloat() || box.top != bounds.top.toFloat() ||
            box.right != bounds.right.toFloat() || box.bottom != bounds.bottom.toFloat()) {
            if (bounds.isEmpty || fraction == 1f) box.set(bounds)
            else box.set(
                originBox.left + (bounds.left - originBox.left)*fraction,
                originBox.top + (bounds.top - originBox.top)*fraction,
                originBox.right + (bounds.right - originBox.right)*fraction,
                originBox.bottom + (bounds.bottom - originBox.bottom)*fraction)
            invalidate()
        }
        true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(observer)
    }
    override fun onDetachedFromWindow() {
        slide?.cancel()
        viewTreeObserver.removeOnPreDrawListener(observer)
        super.onDetachedFromWindow()
    }
    override fun onDraw(canvas: Canvas) {
        if (target == null || box.isEmpty) return
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRect(0f,0f,width.toFloat(),height.toFloat(),Path.Direction.CW)
        path.addRoundRect(box,radius,radius,Path.Direction.CW)
        paint.color = 0x7307182b
        paint.style = Paint.Style.FILL
        canvas.drawPath(path,paint)
        paint.style = Paint.Style.STROKE
        paint.color = context.accent
        paint.strokeWidth = outline
        canvas.drawRoundRect(box,radius,radius,paint)
    }
}

class SectionTour : DialogFragment() {
    private val host get() = requireActivity() as Letterly
    private val mode by lazy { Mode.valueOf(requireArguments().getString("section")!!) }
    private val steps by lazy { lessons(mode,host.upgrade.enabled) }
    private lateinit var stage: TourStage
    private lateinit var heading: TextView
    private lateinit var tip: TextView
    private lateinit var back: Button
    private lateinit var next: Button
    private lateinit var pause: Button
    private var index = 0
    private var paused = false
    private var job: Job? = null
    private var completed = -1
    private lateinit var chapter: TextView
    private lateinit var guide: Pip
    private lateinit var progress: ProgressBar
    private var ended = false
    private val chapters by lazy {
        val starts = mapOf("Word size" to "Word length", "slot0" to "Position rules",
            "Insert before" to "Changing the length", "submit" to "Search and results",
            "card" to "Word cards", "save" to "Save and export", "More filters" to "Letter filters",
            "Vowel count (a e i o u)" to "Vowels and repeats", "vocabulary" to "Vocabulary and order",
            "Use a variable length instead of squares" to "Flexible patterns",
            "Min length" to "Length limits", "Searches" to "Saved searches", "History" to "History",
            "navigation" to "Finding your way")
        var name = mode.title
        steps.map { step -> starts[step.target]?.let { name = it }; name }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        index = savedInstanceState?.getInt("index") ?: 0
        paused = savedInstanceState?.getBoolean("paused") ?: !host.motion
        val content = host.column()
        content.setBackgroundResource(R.color.surface)
        val bar = content.row()
        bar.setBackgroundColor(host.barColor)
        val config=resources.configuration
        val sideBySide=config.screenWidthDp>=840 ||
            (config.screenHeightDp<510 && config.screenWidthDp>=580)
        guide=bar.pip(if(config.screenWidthDp<360 || config.screenHeightDp<480) 46 else 56,Pip.Mood.HELLO)
        heading = bar.label("",16,bold=true).apply {
            setTextColor(Color.WHITE)
            setPadding(host.dp(5),0,0,0)
            layoutParams = LinearLayout.LayoutParams(0,-2,1f)
        }
        bar.action("Skip tour") { finish() }.apply {
            setTextColor(Color.WHITE)
            strokeWidth = 0
            layoutParams = LinearLayout.LayoutParams(-2,-2)
        }
        progress = ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal).apply {
            max = steps.size
            progressTintList = android.content.res.ColorStateList.valueOf(host.accent)
        }
        content.addView(progress,LinearLayout.LayoutParams(-1,host.dp(5)))
        stage = TourStage(host,mode)
        val demo=if(sideBySide) content.row().apply {
            layoutParams=LinearLayout.LayoutParams(-1,0,1f)
        } else content
        demo.addView(stage,if(sideBySide) LinearLayout.LayoutParams(0,-1,1.65f)
            else LinearLayout.LayoutParams(-1,0,1f))
        val notes = host.column(12)
        chapter = notes.label("",15,R.color.accent,true)
        tip = notes.label("",16).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val caption = ScrollView(host).apply { addView(notes) }
        demo.addView(caption,if(sideBySide) LinearLayout.LayoutParams(0,-1,1f)
            else LinearLayout.LayoutParams(-1,host.dp((config.screenHeightDp/4).coerceIn(72,158))))
        val buttons = content.row()
        back = buttons.action("Back") { move(index-1) }
        pause = buttons.action("Pause") {
            if (ended) {
                paused = false
                move(0)
                return@action
            }
            paused = !paused
            guide.react(if(paused) Pip.Mood.THINK else Pip.Mood.WINK)
            updateButtons()
        }
        next = buttons.action("Next",true) {
            if (index == steps.lastIndex) finish() else move(index+1)
        }
        return Dialog(host).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            setCanceledOnTouchOutside(false)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        }
    }

    private fun updateButtons() {
        back.isEnabled = index > 0
        if (android.os.Build.VERSION.SDK_INT >= 24) progress.setProgress(index+1,host.motion)
        else progress.progress = index+1
        pause.text = if (ended) "Replay" else if (paused) "Play" else "Pause"
        next.text = if (index == steps.lastIndex) "Done" else "Next"
        heading.text = mode.title + "   " + (index+1) + " / " + steps.size
    }

    private fun move(position: Int) {
        ended = false
        val advance = completed == index && position == index + 1
        job?.cancel()
        completed = -1
        index = position.coerceIn(steps.indices)
        updateButtons()
        job = lifecycleScope.launch {
            try {
                host.vm.installation.first { host.vm.ready || it is Screen.Problem }
                if (!advance) {
                    stage.reset()
                    for (i in 0 until index) stage.perform(steps[i],false)
                }
                while (isActive) {
                    val step = steps[index]
                    guide.react(when {
                        index==0 -> Pip.Mood.HELLO
                        step.target=="submit" || step.target=="save" -> Pip.Mood.WINK
                        step.target=="More filters" || step.target=="slot0" -> Pip.Mood.THINK
                        else -> Pip.Mood.GUIDE
                    })
                    chapter.text = chapters[index]
                    chapter.arrive()
                    tip.text = step.tip
                    (tip.parent.parent as ScrollView).scrollTo(0,0)
                    tip.arrive()
                    updateButtons()
                    stage.perform(step,true)
                    completed = index
                    hold(maxOf(6500,step.tip.length*78))
                    if (index == steps.lastIndex) {
                        ended = true
                        guide.react(Pip.Mood.SOLVED)
                        chapter.text = "✓  " + mode.title + " tour complete"
                        tip.text = "Choose Done to try it yourself, or Replay to see this guide again."
                        (tip.parent.parent as ScrollView).scrollTo(0,0)
                        chapter.arrive()
                        tip.arrive(100)
                        updateButtons()
                        break
                    }
                    if (chapters[index+1] != chapters[index]) {
                        guide.react(Pip.Mood.SOLVED)
                        chapter.text = "✓  " + chapters[index] + " complete"
                        tip.text = "Up next  ·  " + chapters[index+1]
                        (tip.parent.parent as ScrollView).scrollTo(0,0)
                        chapter.arrive()
                        tip.arrive(100)
                        hold(2600)
                    }
                    index++
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                android.util.Log.e("SectionTour","Demo failed at $mode step $index",error)
                tip.text = "This example could not load. Go back to retry or skip the tour."
            }
        }
    }

    private suspend fun hold(millis: Int) {
        var left = millis
        while (left > 0) {
            delay(100)
            if (!paused) left -= 100
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(if(resources.configuration.screenWidthDp>1100) host.dp(1080) else -1,-1)
    }
    override fun onResume() { super.onResume(); move(index) }
    override fun onPause() { job?.cancel(); super.onPause() }
    override fun onDestroyView() {
        job?.cancel()
        if (::stage.isInitialized) stage.release()
        super.onDestroyView()
    }
    private fun complete() {
        host.getSharedPreferences("tours",0).edit().putBoolean(mode.name,true).apply()
    }
    private fun finish() {
        job?.cancel()
        complete()
        dismiss()
    }
    override fun onCancel(dialog: DialogInterface) { complete(); super.onCancel(dialog) }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("index",index)
        outState.putBoolean("paused",paused)
        super.onSaveInstanceState(outState)
    }
}
