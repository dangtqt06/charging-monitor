package vn.dang.chargemonitor.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import java.io.File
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
    /** Công suất phía cổng sạc (W), chỉ có khi máy cho app đọc. Null nếu không đọc được. */
    val inputW: Float? = null,
    /** Số thô để kiểm tra: dòng điện máy báo, đơn vị app hiểu, nguồn điện áp. */
    val rawCurrent: Int = 0,
    val currentUnit: String = "",
    val voltageSource: String = "",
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

        // Điện áp: ưu tiên số đọc trực tiếp từ hệ thống (mới theo từng giây) nếu máy cho đọc,
        // vì số trong bản tin pin chỉ cập nhật vài giây đến vài phút một lần.
        val rawV = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val broadcastV = if (rawV in 1..100) rawV.toFloat() else rawV / 1000f
        val sysV = readVolts("/sys/class/power_supply/battery/voltage_now")?.takeIf { it in 2.5f..10f }
        val voltageV = sysV ?: broadcastV
        val voltageSource = if (sysV != null) "sysfs" else "broadcast"

        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

        val rawI = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentA = normalizeCurrent(context, rawI, plugged != 0)

        // Phía cổng sạc: nhiều máy chặn app đọc; đọc được thì hiện thêm để so với củ sạc.
        val inputW = if (plugged != 0) readInputWatts() else null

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
            inputW = inputW,
            rawCurrent = rawI,
            currentUnit = Prefs(context).currentUnit ?: "",
            voltageSource = voltageSource,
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
        val mag = abs(raw)
        var unit = prefs.currentUnit
        // Không máy nào nạp tới 30 A, nên số từ 30.000 trở lên chắc chắn là µA.
        // Luật này cũng tự sửa nếu lần đầu app đoán nhầm là mA.
        if (mag >= 30_000) {
            if (unit != "uA") { unit = "uA"; prefs.currentUnit = unit }
        } else if (unit == null && plugged && mag >= 300) {
            unit = "mA"
            prefs.currentUnit = unit
        }
        val amps = if ((unit ?: "uA") == "mA") mag / 1_000f else mag / 1_000_000f
        return if (plugged) amps else -amps
    }

    private fun readLong(path: String): Long? = try {
        File(path).takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull()
    } catch (t: Throwable) {
        null
    }

    /** Đọc điện áp (V) từ một tệp hệ thống, tự nhận µV hay mV. */
    private fun readVolts(path: String): Float? {
        val v = readLong(path) ?: return null
        return when {
            v > 100_000 -> v / 1_000_000f
            v > 100 -> v / 1_000f
            else -> null
        }
    }

    private fun readInputWatts(): Float? {
        val v = readVolts("/sys/class/power_supply/usb/voltage_now")?.takeIf { it in 3f..25f } ?: return null
        val rawI = readLong("/sys/class/power_supply/usb/current_now")
            ?: readLong("/sys/class/power_supply/usb/input_current_now")
            ?: return null
        val mag = abs(rawI)
        val a = if (mag >= 30_000) mag / 1_000_000f else mag / 1_000f
        if (a !in 0.05f..12f) return null
        return v * a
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
