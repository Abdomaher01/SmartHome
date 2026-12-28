package com.smarthome.app.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.smarthome.app.R
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class SmartRoomNotifier(private val context: Context) {

    private val nextId = AtomicInteger(1000)
    private val lastSentByKey = ConcurrentHashMap<String, Long>()

    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SmartRoom Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Motion detection, temperature/humidity thresholds, and ESP32 connection alerts"
        }
        manager.createNotificationChannel(channel)
    }

    fun notify(key: String, title: String, message: String, cooldownMs: Long = 10_000L) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val now = System.currentTimeMillis()
        val last = lastSentByKey[key] ?: 0L
        if (now - last < cooldownMs) return
        lastSentByKey[key] = now

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(nextId.incrementAndGet(), notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "smartroom_alerts"
    }
}
