package vn.dang.chargemonitor.service

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context

/**
 * Hẹn với Android một tác vụ chỉ chạy khi máy đang cắm sạc.
 * Lúc không sạc, app không có gì chạy nền: chỉ có lời hẹn nằm chờ trong hệ thống.
 */
object ChargeScheduler {
    private const val JOB_ID = 4201

    fun schedule(context: Context) {
        val js = context.getSystemService(JobScheduler::class.java) ?: return
        if (js.getPendingJob(JOB_ID) != null) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, ChargeJobService::class.java))
            .setRequiresCharging(true)
            .setPersisted(true)
            .build()
        runCatching { js.schedule(job) }
    }
}
