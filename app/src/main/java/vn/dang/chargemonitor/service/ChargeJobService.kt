package vn.dang.chargemonitor.service

import android.app.job.JobParameters
import android.app.job.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.dang.chargemonitor.data.BatteryReader
import vn.dang.chargemonitor.data.Prefs
import vn.dang.chargemonitor.data.SessionStore

/**
 * Android gọi tác vụ này khi máy bắt đầu sạc.
 * Nếu được, nó mở dịch vụ có thông báo; nếu hệ thống chặn, nó tự đo cho đến khi rút sạc.
 */
class ChargeJobService : JobService() {

    private var scope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (ChargeService.running) return false
        val prefs = Prefs(this)
        if (prefs.notifyEnabled && System.currentTimeMillis() > prefs.fgsBlockedUntil && ChargeService.start(this)) {
            return false
        }
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = sc
        sc.launch {
            while (isActive) {
                val st = SessionStore.tick(this@ChargeJobService)
                if (!st.charging || ChargeService.running) {
                    jobFinished(params, false)
                    if (!st.charging) ChargeScheduler.schedule(this@ChargeJobService)
                    break
                }
                delay(3_000)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope?.cancel()
        scope = null
        // Còn cắm sạc thì nhờ Android chạy lại sau.
        return BatteryReader.read(this).isPlugged
    }
}
