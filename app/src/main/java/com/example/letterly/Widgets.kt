package com.example.letterly


import android.content.Context
import android.os.Build
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.view.setPadding
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

fun Context.dp(n: Int) = (resources.displayMetrics.density * n).toInt()

// Bound dialogs to the current activity window, including split screen.
internal fun android.app.Activity.panelWidth(maxDp:Int):Int {
    val decor=window.decorView
    val width=decor.width.takeIf { it>0 } ?: dp(resources.configuration.screenWidthDp)
    val safe=androidx.core.view.ViewCompat.getRootWindowInsets(decor)?.getInsets(
        androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
    return (width-(safe?.left ?: 0)-(safe?.right ?: 0)-dp(if(width<dp(380)) 12 else 28))
        .coerceIn(1,dp(maxDp))
}

internal fun android.app.Activity.panelHeight(fraction:Float):Int {
    val decor=window.decorView
    val h=decor.height.takeIf { it>0 } ?: dp(resources.configuration.screenHeightDp)
    val safe=androidx.core.view.ViewCompat.getRootWindowInsets(decor)?.getInsets(
        androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
    val usable=h-(safe?.top ?: 0)-(safe?.bottom ?: 0)
    return (usable*if(usable<dp(500)) .97f else fraction).toInt().coerceAtLeast(1)
}

fun Context.column(padding: Int = 0) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(padding))
}

fun LinearLayout.label(value: String, size: Int = 16, color: Int = R.color.ink,
                       bold: Boolean = false): TextView = TextView(context).also {
    it.text = value
    it.textSize = size.toFloat()
    it.setTextColor(if (color == R.color.accent) context.accent else context.getColor(color))
    it.setPadding(0, context.dp(5), 0, context.dp(5))
    it.letterFont(bold)
    addView(it)
}

fun LinearLayout.row(): LinearLayout = LinearLayout(context).also {
    it.gravity = Gravity.CENTER_VERTICAL
    addView(it, LinearLayout.LayoutParams(-1, -2))
}

fun LinearLayout.action(value: String, primary: Boolean = false, click: () -> Unit): MaterialButton {
    val button = if (primary) MaterialButton(context)
        else MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
    button.letterFont()
    button.tag = value
    button.text = value
    button.isAllCaps = false
    button.minHeight = context.dp(52)
    button.paintSkin(context.skin,primary)
    button.setPadding(context.dp(10), context.dp(8), context.dp(10), context.dp(8))
    button.setOnClickListener { click() }
    val params = if (orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0,-2,1f)
        else LinearLayout.LayoutParams(-1,-2)
    params.setMargins(context.dp(2),context.dp(2),context.dp(2),context.dp(2))
    addView(button, params)
    return button
}

internal fun LinearLayout.resultAction(value: String, icon: Int, click: () -> Unit) =
    action(value,click=click).apply {
        strokeWidth = 0
        minHeight = context.dp(48)
        minWidth = context.dp(48)
        setPadding(context.dp(4),context.dp(6),context.dp(4),context.dp(6))
        iconPadding = context.dp(5)
        iconSize = context.dp(18)
        iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
        if (resources.configuration.screenWidthDp / resources.configuration.fontScale >= 350) {
            setIconResource(icon)
        }
    }

fun LinearLayout.field(title: String, initial: String, numeric: Boolean = false): TextInputEditText {
    val box = TextInputLayout(context, null, com.google.android.material.R.attr.textInputOutlinedStyle)
    box.hint = title
    val input = TextInputEditText(box.context).apply {
        isSingleLine = true
        inputType = if (numeric) InputType.TYPE_CLASS_NUMBER
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        filters = arrayOf(InputFilter.LengthFilter(if (numeric) 3 else 960))
        tag = title
        letterFont()
        // An incoming field can receive its first tap during the outgoing IME hide.
        setOnClickListener {
            val ime=androidx.core.view.WindowInsetsCompat.Type.ime()
            fun visible()=androidx.core.view.ViewCompat.getRootWindowInsets(this)?.isVisible(ime)==true
            fun show() {
                if (isAttachedToWindow && hasFocus() && hasWindowFocus() && isShown && showSoftInputOnFocus && !visible()) {
                    androidx.core.view.ViewCompat.getWindowInsetsController(this)?.show(ime)
                }
            }
            post {
                if(!visible()) {
                    show()
                    postDelayed({ show() },180)
                }
            }
        }
        setText(initial)
        if (Build.VERSION.SDK_INT >= 26) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    }
    box.addView(input, LinearLayout.LayoutParams(-1,-2))
    val params = if (orientation == LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0,-2,1f)
        else LinearLayout.LayoutParams(-1,-2)
    params.setMargins(context.dp(3),context.dp(7),context.dp(3),context.dp(4))
    addView(box, params)
    return input
}

fun LinearLayout.choice(values: List<String>, selected: Int) = Spinner(context).also {
    it.adapter = ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,values)
    it.minimumHeight = context.dp(48)
    it.setSelection(selected)
    addView(it, LinearLayout.LayoutParams(-1,-2))
}

fun LinearLayout.check(title: String, checked: Boolean) = CheckBox(context).also {
    it.letterFont()
    it.tag = title
    it.text = title
    it.isChecked = checked
    it.minHeight = context.dp(48)
    addView(it)
}
