package com.gij072858.foodbox.feature.schedule

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

class CookingForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val notifications by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "掌序进行中", NotificationManager.IMPORTANCE_LOW))
        val initial = ongoing(null, System.currentTimeMillis())
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, initial)
        val app = application as FoodBoxApp
        scope.launch {
            combine(app.repository.observeRunSession(), flow {
                while (true) { emit(System.currentTimeMillis()); delay(1000) }
            }) { session, now -> session to now }.collect { (session, now) ->
                if (session == null) {
                    stopSelf()
                    return@collect
                }
                notifications.notify(ID, ongoing(session, now))
                val due = session.hang.filter { !it.paused && !it.notified && SessionClock.remainingMs(it, now) == 0L }
                if (due.isNotEmpty()) {
                    scope.launch(Dispatchers.IO) {
                        due.forEach { TimerAlarms.fireDue(app, it.line) }
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun ongoing(session: RunSession?, now: Long): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val step = session?.lines?.getOrNull(session.step)
        val nearest = session?.hang?.filter { !it.paused && !it.notified }
            ?.minByOrNull { SessionClock.remainingMs(it, now) }
        val detail = buildString {
            append(step?.text ?: "掌序进行中")
            if (nearest != null) {
                append(" · ")
                append(nearest.title)
                append(" ")
                append(SessionClock.clockText((SessionClock.remainingMs(nearest, now) / 1000).toInt()))
            }
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("掌序 · ${session?.step?.plus(1) ?: 0}/${session?.lines?.size ?: 0}")
            .setContentText(detail)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "schedule_ongoing"
        private const val ID = 1201
        private const val ACTION_STOP = "com.gij072858.foodbox.STOP_COOKING"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, CookingForegroundService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CookingForegroundService::class.java))
        }
    }
}
