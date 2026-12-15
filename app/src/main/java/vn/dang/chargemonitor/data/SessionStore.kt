package vn.dang.chargemonitor.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

/** Một điểm đo trong phiên sạc. */
data class Sample(
    val t: Long,
    val w: Float,
    val a: Float,
    val v: Float,
    val c: Float,
    val level: Float,
)

/** Số liệu về độ chai pin. */
data class Health(
    val designMah: Int?,
    val estimatedMah: Float?,
    val measurements: Int,
    val cycles: Int?,
    val quickMah: Float?,
) {
    val healthPct: Float?
        get() = if (designMah != null && designMah > 0 && estimatedMah != null)
            (estimatedMah / designMah * 100f).coerceIn(0f, 120f) else null
}

data class SessionState(
    val snapshot: BatterySnapshot? = null,
    val charging: Boolean = false,
    val startMs: Long = 0L,
    val startLevel: Float = 0f,
    val endMs: Long = 0L,
    val peakW: Float = 0f,
    val peakMs: Long = 0L,
    val samples: List<Sample> = emptyList(),
    val health: Health? = null,
)

/**
 * Giữ phiên sạc hiện tại (hoặc phiên vừa xong).
 * Ai đang mở (màn hình, dịch vụ thông báo, tác vụ hệ thống) thì gọi tick() định kỳ.
 * Không ai gọi thì không có gì chạy.
 */
object SessionStore {
    private const val SAMPLE_MS = 2_000L
    private const val MIN_LEVEL_DELTA = 15f

    private val lock = Any()
    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private var loaded = false
    private val samples = ArrayList<Sample>()
    private var active = false
    private var startMs = 0L
    private var startLevel = 0f
    private var endMs = 0L
    private var peakW = 0f
    private var peakMs = 0L
    private var integratedMah = 0.0
    private var lastIntegrateMs = 0L
    private var lastSampleMs = 0L

    private var designChecked = false
    private var designFromSystem: Int? = null

    fun tick(context: Context): SessionState {
        val app = context.applicationContext
        val snap = BatteryReader.read(app)
        synchronized(lock) {
            if (!loaded) load(app)
            val now = snap.timeMs
            if (snap.isPlugged) {
                if (!active) startSession(app, snap)
                val a = (snap.currentA ?: 0f).coerceAtLeast(0f)
                val w = a * snap.voltageV
                if (lastIntegrateMs > 0L) {
                    val dt = now - lastIntegrateMs
                    if (dt in 1..60_000) integratedMah += a * 1000.0 * dt / 3_600_000.0
                }
                lastIntegrateMs = now
                if (w > peakW) {
                    peakW = w
                    peakMs = now
                }
                if (now - lastSampleMs >= SAMPLE_MS) {
                    val s = Sample(now, w, a, snap.voltageV, snap.tempC, snap.levelPct)
                    samples.add(s)
                    lastSampleMs = now
                    appendSample(app, s)
                    saveMeta(app)
                }
            } else if (active) {
                finishSession(app, snap)
            }
            val st = SessionState(
                snapshot = snap,
                charging = snap.isPlugged,
                startMs = startMs,
                startLevel = startLevel,
                endMs = endMs,
                peakW = peakW,
                peakMs = peakMs,
                samples = ArrayList(samples),
                health = health(app, snap),
            )
            _state.value = st
            return st
        }
    }

    private fun startSession(app: Context, snap: BatterySnapshot) {
        samples.clear()
        sessionFile(app).delete()
        active = true
        startMs = snap.timeMs
        startLevel = snap.levelPct
        endMs = 0L
        peakW = 0f
        peakMs = 0L
        integratedMah = 0.0
        lastIntegrateMs = 0L
        lastSampleMs = 0L
        saveMeta(app)
    }

    private fun finishSession(app: Context, snap: BatterySnapshot) {
        active = false
        endMs = if (lastSampleMs > 0) lastSampleMs else snap.timeMs
        val endLevel = samples.lastOrNull()?.level ?: snap.levelPct
        val delta = endLevel - startLevel
        if (delta >= MIN_LEVEL_DELTA && integratedMah > 0) {
            val est = (integratedMah / (delta / 100.0)).toFloat()
            if (est in 1000f..30000f) {
                val prefs = Prefs(app)
                prefs.capacityEstimates = prefs.capacityEstimates + est
            }
        }
        lastIntegrateMs = 0L
        saveMeta(app)
    }

    private fun health(app: Context, snap: BatterySnapshot): Health {
        val prefs = Prefs(app)
        if (!designChecked) {
            designFromSystem = BatteryReader.readDesignCapacityMah(app)
            designChecked = true
        }
        val design = prefs.designMahUser.takeIf { it > 0 } ?: designFromSystem
        val est = prefs.capacityEstimates
        val quick = snap.chargeCounterMah?.let { cc ->
            if (snap.levelPct >= 20f) cc / (snap.levelPct / 100f) else null
        }
        return Health(
            designMah = design,
            estimatedMah = if (est.isEmpty()) null else est.average().toFloat(),
            measurements = est.size,
            cycles = snap.cycleCount,
            quickMah = quick,
        )
    }

    // ---- Lưu và nạp lại, để phiên không mất khi Android tắt app giữa chừng ----

    private fun sessionFile(app: Context) = File(app.filesDir, "session.csv")

    private fun appendSample(app: Context, s: Sample) {
        runCatching {
            sessionFile(app).appendText(
                String.format(Locale.US, "%d,%.3f,%.4f,%.4f,%.1f,%.1f\n", s.t, s.w, s.a, s.v, s.c, s.level)
            )
        }
    }

    private fun saveMeta(app: Context) {
        app.getSharedPreferences("session", Context.MODE_PRIVATE).edit()
            .putBoolean("active", active)
            .putLong("start_ms", startMs)
            .putFloat("start_level", startLevel)
            .putLong("end_ms", endMs)
            .putFloat("peak_w", peakW)
            .putLong("peak_ms", peakMs)
            .putFloat("mah", integratedMah.toFloat())
            .apply()
    }

    private fun load(app: Context) {
        loaded = true
        val sp = app.getSharedPreferences("session", Context.MODE_PRIVATE)
        active = sp.getBoolean("active", false)
        startMs = sp.getLong("start_ms", 0L)
        startLevel = sp.getFloat("start_level", 0f)
        endMs = sp.getLong("end_ms", 0L)
        peakW = sp.getFloat("peak_w", 0f)
        peakMs = sp.getLong("peak_ms", 0L)
        integratedMah = sp.getFloat("mah", 0f).toDouble()
        samples.clear()
        runCatching {
            val f = sessionFile(app)
            if (f.exists()) f.forEachLine { line ->
                val p = line.split(',')
                if (p.size >= 6) {
                    val t = p[0].toLongOrNull()
                    val w = p[1].toFloatOrNull()
                    val a = p[2].toFloatOrNull()
                    val v = p[3].toFloatOrNull()
                    val c = p[4].toFloatOrNull()
                    val l = p[5].toFloatOrNull()
                    if (t != null && w != null && a != null && v != null && c != null && l != null) {
                        samples.add(Sample(t, w, a, v, c, l))
                    }
                }
            }
        }
        lastSampleMs = samples.lastOrNull()?.t ?: 0L
    }
}
