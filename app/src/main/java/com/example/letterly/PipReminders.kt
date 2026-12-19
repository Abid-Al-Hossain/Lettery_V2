package com.example.letterly

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

/** One local alarm at a time. Recompute in local civil time across DST and clock changes. */
internal object PipReminders {
    const val CHANNEL = "practice"
    const val ID = 714
    const val FIRE = "com.example.letterly.PIP_REMINDER"
    private const val LAST = "lastDay"
    fun prefs(context:Context) = context.getSharedPreferences("pip_reminders",0)
    fun enabled(context:Context) = prefs(context).getBoolean("enabled",false)
    fun minutes(context:Context) = prefs(context).getInt("minutes",18*60)
    fun game(context:Context) = prefs(context).getBoolean("game",false)

    fun next(now:Calendar, minutes:Int):Long {
        val at = now.clone() as Calendar
        at.set(Calendar.HOUR_OF_DAY,minutes/60)
        at.set(Calendar.MINUTE,minutes%60)
        at.set(Calendar.SECOND,0)
        at.set(Calendar.MILLISECOND,0)
        if (!at.after(now)) at.add(Calendar.DAY_OF_YEAR,1)
        return at.timeInMillis
    }

    fun allowed(c:Context):Boolean {
        val manager = c.getSystemService(NotificationManager::class.java) ?: return false
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) return false
        if(Build.VERSION.SDK_INT>=24 && !manager.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT<26 || manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun schedule(c:Context) {
        val alarms=c.getSystemService(AlarmManager::class.java) ?: return
        val intent=Intent(c,PipReceiver::class.java).setAction(FIRE)
        val token=PendingIntent.getBroadcast(c,ID,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if(!enabled(c) || !allowed(c)) {
            alarms.cancel(token)
            c.getSystemService(NotificationManager::class.java)?.cancel(ID)
            return
        }
        alarms.set(AlarmManager.RTC_WAKEUP,next(Calendar.getInstance(),minutes(c)),token)
    }

    fun copy(game:Boolean) = if(game) "Five letters, six tries. Ready for a round?"
        else "Today’s word is “${dailyWord()}”. Tap to explore its meanings."

    @SuppressLint("MissingPermission")
    fun post(c:Context, preview:Boolean=false):Boolean {
        if(!allowed(c) || (!preview && !enabled(c))) return false
        val manager=c.getSystemService(NotificationManager::class.java) ?: return false
        if(Build.VERSION.SDK_INT>=26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL,"Pip reminders",NotificationManager.IMPORTANCE_DEFAULT).apply {
                description="A daily word or five-letter challenge at your chosen time"
                setShowBadge(false)
            })
        }
        val game=game(c)
        val launch=Intent(c,Letterly::class.java).setAction(if(game) OPEN_FIVE else "com.example.letterly.DAILY")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if(!game) launch.putExtra("dailyWord",dailyWord())
        val pending=PendingIntent.getActivity(c,ID,launch,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val theme=c.currentLook().themed(c)
        val icon=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888)
        Pip(theme).apply {
            layout(0,0,192,192)
            poseAt(if(game) Pip.Mood.WINK else Pip.Mood.HELLO, .55f)
            draw(Canvas(icon))
        }
        val message=copy(game)
        val notification=NotificationCompat.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.ic_pip_notification)
            .setLargeIcon(icon).setColor(theme.barColor)
            .setContentTitle(if(game) "Play with Pip" else "Pip’s word of the day")
            .setContentText(message).setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pending).setAutoCancel(true).setOnlyAlertOnce(true)
            .setTimeoutAfter(8*60*60*1000L).build()
        return try {
            manager.notify(ID,notification)
            true
        } catch (_:SecurityException) { false }
    }

    fun deliver(c:Context) {
        if(!enabled(c)) return
        val today=calendarDay()
        if(prefs(c).getInt(LAST,-1)!=today && post(c)) prefs(c).edit().putInt(LAST,today).apply()
    }
}

class PipReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        if(!PipReminders.enabled(context)) return
        if(intent.action==PipReminders.FIRE) PipReminders.deliver(context)
        PipReminders.schedule(context)
    }
}
