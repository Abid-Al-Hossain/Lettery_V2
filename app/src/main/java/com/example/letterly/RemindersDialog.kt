package com.example.letterly

import android.Manifest
import android.app.*
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment
import java.util.Calendar

class RemindersDialog: DialogFragment() {
    private val host get() = requireActivity() as Letterly
    private var minutes=0
    private var game=false
    private lateinit var status: TextView
    private lateinit var time: Button
    private lateinit var enable: Button
    private lateinit var sample: Button
    private lateinit var disable: Button
    private lateinit var system: Button
    private lateinit var word: Button
    private lateinit var five: Button
    private lateinit var caption: TextView
    private lateinit var pip:Pip
    private var timePicker: TimePickerDialog?=null

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(!isAdded) return@registerForActivityResult
        if(granted && PipReminders.allowed(host)) save()
        else {
            render()
            status.text="Notifications are blocked. You can allow them in Android settings."
        }
    }

    override fun onCreateDialog(savedInstanceState:Bundle?):Dialog {
        minutes=savedInstanceState?.getInt("time") ?: PipReminders.minutes(host)
        game=savedInstanceState?.getBoolean("game") ?: PipReminders.game(host)
        val body=host.column(16)
        val top=body.row()
        pip=top.pip(72,Pip.Mood.HELLO)
        top.label("Pip reminders",21,R.color.accent,true).apply {
            layoutParams=LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=host.dp(10) }
        }
        status=body.label("",15,R.color.muted)
        val options=body.row()
        word=options.action("Daily word") { game=false; render(); pip.react(Pip.Mood.GUIDE) }
        five=options.action("Five letters") { game=true; render(); pip.react(Pip.Mood.WINK) }
        caption=body.label("",16,bold=true)
        time=body.action("Choose time") {
            timePicker=TimePickerDialog(host,{ _,h,m -> minutes=h*60+m; render() },
                minutes/60,minutes%60,android.text.format.DateFormat.is24HourFormat(host)).also { it.show() }
        }
        body.label("One reminder a day in your local time. Android may delay it to save battery.",14,R.color.muted)
        enable=body.action("Enable reminders",true) {
            when {
                PipReminders.allowed(host) -> save()
                Build.VERSION.SDK_INT>=33 && host.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED ->
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> systemSettings()
            }
        }
        sample=body.action("Send test reminder") {
            if(PipReminders.post(host,true)) pip.react(Pip.Mood.SOLVED)
            else systemSettings()
        }
        disable=body.action("Turn off reminders") {
            PipReminders.prefs(host).edit().putBoolean("enabled",false).apply()
            PipReminders.schedule(host)
            render()
        }
        system=body.action("Android settings") { systemSettings() }
        body.action("Close") { dismiss() }
        return Dialog(host).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(ScrollView(host).apply { addView(body) })
            window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            body.background=android.graphics.drawable.GradientDrawable().apply {
                setColor(host.getColor(R.color.surface))
                cornerRadius=host.dp(22).toFloat()
            }
        }
    }

    private fun systemSettings() {
        val detail=Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+host.packageName))
        val target=if(Build.VERSION.SDK_INT>=26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,host.packageName) else detail
        startActivity(if(target.resolveActivity(host.packageManager)!=null) target else detail)
    }

    private fun save() {
        PipReminders.prefs(host).edit().putBoolean("enabled",true).putInt("minutes",minutes)
            .putBoolean("game",game).apply()
        PipReminders.schedule(host)
        pip.react(Pip.Mood.SOLVED)
        render()
    }

    private fun render() {
        val saved=PipReminders.enabled(host)
        val active=saved && PipReminders.allowed(host)
        val dirty=game!=PipReminders.game(host) || minutes!=PipReminders.minutes(host)
        word.text=if(!game) "✓ Daily word" else "Daily word"
        five.text=if(game) "✓ Five letters" else "Five letters"
        word.isSelected=!game
        five.isSelected=game
        fun formatted(n:Int)=android.text.format.DateFormat.getTimeFormat(host).format(Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY,n/60)
            set(Calendar.MINUTE,n%60)
        }.time)
        status.text=when {
            active -> "On · "+(if(PipReminders.game(host)) "Five letters" else "Daily word")+" · "+formatted(PipReminders.minutes(host))
            saved -> "Paused by Android. Allow notifications to resume."
            else -> "Off · Choose a reminder and time to get started."
        }
        time.text="Time · "+formatted(minutes)
        caption.text=PipReminders.copy(game)
        enable.text=if(active) "Save changes" else "Enable reminders"
        enable.isEnabled=!active || dirty
        sample.visibility=if(active) android.view.View.VISIBLE else android.view.View.GONE
        disable.visibility=if(saved) android.view.View.VISIBLE else android.view.View.GONE
        system.visibility=if(saved || !PipReminders.allowed(host)) android.view.View.VISIBLE else android.view.View.GONE
        sample.isEnabled=active && !dirty
    }

    override fun onResume() {
        super.onResume()
        dialog?.window?.setLayout(host.panelWidth(440),-2)
        if(PipReminders.enabled(host)) PipReminders.schedule(host)
        render()
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putInt("time",minutes)
        outState.putBoolean("game",game)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroyView() {
        timePicker?.dismiss()
        timePicker=null
        super.onDestroyView()
    }
}
