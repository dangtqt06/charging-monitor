package vn.dang.chargemonitor.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import vn.dang.chargemonitor.MainActivity
import vn.dang.chargemonitor.R
import vn.dang.chargemonitor.data.Fmt
import vn.dang.chargemonitor.data.SessionState

object Notifications {
    const val CHANNEL = "charging"
    const val ID = 1

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val ch = NotificationChannel(CHANNEL, "Đang sạc", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Công suất và nhiệt độ trong lúc sạc"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun build(context: Context, st: SessionState): Notification {
        val snap = st.snapshot
        val title = if (snap != null) "Đang sạc · ${Fmt.num(snap.levelPct, 0)}%" else "Đang sạc"
        val text = if (snap != null) {
            val w = snap.powerW?.coerceAtLeast(0f) ?: 0f
            "${Fmt.num(w)} W · ${Fmt.num(snap.tempC)} °C · đỉnh ${Fmt.num(st.peakW)} W"
        } else "Đang ghi thông số sạc"
        val pi = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bolt)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(pi)
            .build()
    }

    fun update(context: Context, st: SessionState) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            NotificationManagerCompat.from(context).notify(ID, build(context, st))
        } catch (_: SecurityException) {
        }
    }
}
