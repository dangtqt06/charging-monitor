package vn.dang.chargemonitor.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.dang.chargemonitor.data.Prefs
import vn.dang.chargemonitor.data.SessionStore

/**
 * Dịch vụ có thông báo, chỉ chạy trong lúc cắm sạc.
 * Mỗi 2 giây đọc pin một lần; rút sạc là tự dừng.
 */
class ChargeService : Service() {

    companion object {
        @Volatile
        var running = false
            private set

        private const val BLOCK_MS = 6 * 60 * 60 * 1000L

        /** Trả về false nếu hệ thống không cho mở dịch vụ lúc này. */
        fun start(context: Context): Boolean = try {
            ContextCompat.startForegroundService(context, Intent(context, ChargeService::class.java))
            true
        } catch (t: Throwable) {
            Prefs(context).fgsBlockedUntil = System.currentTimeMillis() + BLOCK_MS
            false
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ChargeService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            Notifications.ensureChannel(this)
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, Notifications.ID, Notifications.build(this, SessionStore.state.value), type)
        } catch (t: Throwable) {
            Prefs(this).fgsBlockedUntil = System.currentTimeMillis() + BLOCK_MS
            stopSelf()
            ChargeScheduler.schedule(this)
            return START_NOT_STICKY
        }
        running = true
        if (loop == null) {
            loop = scope.launch {
                var n = 0
                while (isActive) {
                    val st = SessionStore.tick(this@ChargeService)
                    if (!st.charging) {
                        ChargeScheduler.schedule(this@ChargeService)
                        stopSelf()
                        break
                    }
                    if (n++ % 3 == 0) Notifications.update(this@ChargeService, st)
                    delay(2_000)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        super.onDestroy()
    }
}
