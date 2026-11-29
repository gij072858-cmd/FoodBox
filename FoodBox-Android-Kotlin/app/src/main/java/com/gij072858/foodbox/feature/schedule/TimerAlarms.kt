package com.gij072858.foodbox.feature.schedule

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.MainActivity
import com.gij072858.foodbox.R
import com.gij072858.foodbox.core.domain.RunSession
import com.gij072858.foodbox.core.service.schedule.SessionClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object TimerAlarms {
    const val ALERT_CHANNEL = "schedule_timer_alerts"
    private const val REQUEST_BASE = 18000

    fun canSchedule(context: Context): Boolean =
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    fun sync(context: Context, session: RunSession) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        session.lines.indices.forEach { i -> manager.cancel(pending(context, i)) }
        if (!canSchedule(context)) return
        val now = System.currentTimeMillis()
        for (timer in session.hang) {
            if (timer.paused || timer.notified || timer.endAtMs <= now) continue
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timer.endAtMs, pending(context, timer.line))
        }
    }

    fun cancelAll(context: Context, session: RunSession?) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        session?.lines?.indices?.forEach { manager.cancel(pending(context, it)) }
    }

    private fun pending(context: Context, line: Int): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_BASE + line,
        Intent(context, TimerAlarmReceiver::class.java).putExtra("line", line),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun alert(context: Context, title: String, line: Int, muted: Boolean) {
        val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifications.createNotificationChannel(NotificationChannel(ALERT_CHANNEL, "掌序到时提醒",
            NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        val content = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("$title · 时间到")
            .setContentText("第 ${line + 1} 步")
            .setContentIntent(content)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            notifications.notify(REQUEST_BASE + line, notification)
        }
        val vibrator = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibrator.defaultVibrator.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
        if (!muted) RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
    }

    /** The alarm receiver and foreground service may observe the same deadline. Claim once in Room. */
    suspend fun fireDue(app: FoodBoxApp, line: Int) {
        val timer = app.repository.transaction {
            val session = app.repository.loadRunSession() ?: return@transaction null
            val due = session.hang.firstOrNull { it.line == line && !it.paused && !it.notified &&
                SessionClock.remainingMs(it, System.currentTimeMillis()) == 0L } ?: return@transaction null
            app.repository.saveRunSession(session.copy(hang = session.hang.map {
                if (it.line == line) it.copy(notified = true) else it
            }))
            due
        } ?: return
        val muted = app.repository.metaGet("schedule_sound_muted") == "true"
        alert(app, timer.title, line, muted)
    }
}

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val line = intent.getIntExtra("line", -1)
        if (line < 0) return
        val async = goAsync()
        val app = context.applicationContext as FoodBoxApp
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                TimerAlarms.fireDue(app, line)
            } finally { async.finish() }
        }
    }
}
