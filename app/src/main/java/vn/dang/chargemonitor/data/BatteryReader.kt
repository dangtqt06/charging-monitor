package vn.dang.chargemonitor.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlin.math.abs
import kotlin.math.roundToInt

/** Một lần đọc thông số pin từ hệ thống. */
data class BatterySnapshot(
    val timeMs: Long,
    val plugged: Int,
    val status: Int,
    val levelPct: Float,
    val voltageV: Float,
    /** Dòng điện (A). Dương khi đang nạp vào pin. Null nếu máy không báo. */
    val currentA: Float?,
    val tempC: Float,
    /** Lượng điện còn trong pin (mAh), theo bộ đếm của chip quản lý pin. */
    val chargeCounterMah: Float?,
    val cycleCount: Int?,
    /** Thời gian còn lại đến khi đầy (ms) theo ước tính của Android. */
    val timeToFullMs: Long?,
) {
    val isPlugged: Boolean get() = plugged != 0
    val isFull: Boolean get() = status == BatteryManager.BATTERY_STATUS_FULL
    val powerW: Float? get() = currentA?.let { it * voltageV }
}

/**
 * Đọc số liệu mà chip quản lý pin (fuel gauge) báo lên qua hệ thống.
 * App không tự đo gì: mọi con số đến từ BatteryManager và ACTION_BATTERY_CHANGED.
 */
object BatteryReader {

    fun read(context: Context): BatterySnapshot {
        val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val levelPct = if (level >= 0 && scale > 0) level * 100f / scale
        else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).toFloat()

        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN

        // Điện áp thường tính bằng mV; vài máy báo bằng V.
        val rawV = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = if (rawV in 1..100) rawV.toFloat() else rawV / 1000f

        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

        val currentA = normalizeCurrent(context, bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW), plugged != 0)

        val rawCc = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeCounterMah = when {
            rawCc == Int.MIN_VALUE || rawCc <= 0 -> null
            rawCc > 200_000 -> rawCc / 1000f   // µAh (đúng chuẩn Android)
            else -> rawCc.toFloat()            // vài máy báo thẳng mAh
        }

        val cycleCount = if (Build.VERSION.SDK_INT >= 34) {
            (intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1).takeIf { it >= 0 }
        } else null

        val ttf = if (Build.VERSION.SDK_INT >= 28) bm.computeChargeTimeRemaining().takeIf { it > 0 } else null

        return BatterySnapshot(
            timeMs = System.currentTimeMillis(),
            plugged = plugged,
            status = status,
            levelPct = levelPct,
            voltageV = voltageV,
            currentA = currentA,
            tempC = tempC,
            chargeCounterMah = chargeCounterMah,
            cycleCount = cycleCount,
            timeToFullMs = ttf,
        )
    }

    /**
     * Android quy định CURRENT_NOW tính bằng µA, nhưng có máy báo mA và có máy báo số âm khi sạc.
     * Lần đầu thấy máy đang cắm sạc, app đoán đơn vị theo độ lớn rồi nhớ lại.
     */
    private fun normalizeCurrent(context: Context, raw: Int, plugged: Boolean): Float? {
        if (raw == Int.MIN_VALUE || raw == Int.MAX_VALUE) return null
        if (raw == 0) return 0f
        val prefs = Prefs(context)
        var unit = prefs.currentUnit
        if (unit == null && plugged) {
            unit = if (abs(raw) > 30_000) "uA" else "mA"
            prefs.currentUnit = unit
        }
        val amps = when (unit ?: "uA") {
            "mA" -> abs(raw) / 1_000f
            else -> abs(raw) / 1_000_000f
        }
        return if (plugged) amps else -amps
    }

    /** Thử đọc dung lượng thiết kế từ hồ sơ năng lượng của máy (API ẩn, có thể không đọc được). */
    fun readDesignCapacityMah(context: Context): Int? = try {
        val cls = Class.forName("com.android.internal.os.PowerProfile")
        val obj = cls.getConstructor(Context::class.java).newInstance(context)
        val cap = cls.getMethod("getBatteryCapacity").invoke(obj) as Double
        cap.roundToInt().takeIf { it in 1500..20000 }
    } catch (t: Throwable) {
        null
    }
}
