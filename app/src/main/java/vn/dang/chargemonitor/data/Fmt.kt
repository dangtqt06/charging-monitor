package vn.dang.chargemonitor.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Định dạng số kiểu Việt Nam: 27,4 W · 6.900 mAh · 16:18. */
object Fmt {
    val vi: Locale = Locale.forLanguageTag("vi-VN")

    fun num(v: Float, decimals: Int = 1): String = String.format(vi, "%.${decimals}f", v)

    fun int(v: Int): String = String.format(vi, "%,d", v)

    fun clock(ms: Long): String = SimpleDateFormat("HH:mm", vi).format(Date(ms))

    /** Trả về (số, đơn vị), ví dụ ("1:05", "giờ") hoặc ("42", "phút"). */
    fun duration(ms: Long): Pair<String, String> {
        val totalMin = (ms / 60_000L).coerceAtLeast(0L)
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "%d:%02d".format(h, m) to "giờ" else "$m" to "phút"
    }
}
