package vn.dang.chargemonitor.ui

import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import vn.dang.chargemonitor.data.BatteryReader
import vn.dang.chargemonitor.data.Fmt
import vn.dang.chargemonitor.data.Health
import vn.dang.chargemonitor.data.Prefs
import vn.dang.chargemonitor.data.Sample
import vn.dang.chargemonitor.data.SessionState
import vn.dang.chargemonitor.data.SessionStore
import vn.dang.chargemonitor.service.ChargeScheduler
import vn.dang.chargemonitor.service.ChargeService

private val CardShape = RoundedCornerShape(16.dp)

@Composable
fun ChargeScreen() {
    val ctx = LocalContext.current
    val st by SessionStore.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var showSettings by remember { mutableStateOf(false) }

    // Chỉ đọc pin khi màn hình đang mở; rời app là vòng lặp này dừng.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var prev: Boolean? = null
            while (true) {
                val s = withContext(Dispatchers.Default) { SessionStore.tick(ctx) }
                if (prev == true && !s.charging) ChargeScheduler.schedule(ctx)
                prev = s.charging
                delay(1_000)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Header(st) { showSettings = true }

        val snap = st.snapshot
        val liveW = if (st.charging) (snap?.powerW ?: 0f).coerceAtLeast(0f) else 0f
        val liveA = if (st.charging) (snap?.currentA ?: 0f).coerceAtLeast(0f) else 0f
        PowerGauge(
            powerW = liveW,
            peakW = st.peakW,
            volts = snap?.voltageV ?: 0f,
            amps = liveA,
            inputW = if (st.charging) snap?.inputW else null,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        StatGrid(st)
        PowerChartCard(st.samples)
        TempChartCard(st.samples)
        HealthCard(st.health)

        Text(
            "Công suất ở đây là phần thực sự nạp vào pin, do chip quản lý pin báo lên. Củ sạc hiện công suất ở đầu ra của nó, gồm cả hao hụt trên dây, mạch sạc trong máy và phần máy đang dùng, nên thường cao hơn khoảng 15 đến 25%.",
            style = ts(11.sp, C.Axis2),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
    }

    if (showSettings) SettingsDialog(st.charging) { showSettings = false }
}

@Composable
private fun Header(st: SessionState, onSettings: () -> Unit) {
    val snap = st.snapshot
    val level = snap?.levelPct?.let { "${Fmt.num(it, 0)}%" } ?: ""
    val title = if (st.charging) "Đang sạc · $level" else "Không sạc · $level"
    val sub = when {
        st.charging -> {
            val kind = when (snap?.plugged) {
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Sạc không dây"
                BatteryManager.BATTERY_PLUGGED_USB -> "Sạc qua cổng USB"
                else -> if (st.peakW >= 20f) "Sạc nhanh" else "Sạc có dây"
            }
            val full = if (snap?.isFull == true) " · đã đầy" else ""
            "$kind · cắm lúc ${Fmt.clock(st.startMs)}$full"
        }
        st.startMs > 0 && st.endMs > 0 ->
            "Lần sạc trước ${Fmt.clock(st.startMs)}–${Fmt.clock(st.endMs)} · ${Fmt.num(st.startLevel, 0)}% → ${Fmt.num(st.samples.lastOrNull()?.level ?: st.startLevel, 0)}%"
        else -> "Cắm sạc để bắt đầu ghi"
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(22.sp, C.Text, FontWeight.Medium, (-0.3).sp))
            Spacer(Modifier.height(2.dp))
            Text(sub, style = ts(13.sp, C.Label))
        }
        IconButton(
            onClick = onSettings,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(C.Card)
                .border(1.dp, C.Border, RoundedCornerShape(12.dp)),
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = "Cài đặt", tint = C.Label, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(CardShape)
            .background(C.Card)
            .border(1.dp, C.Border, CardShape)
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun StatCard(label: String, value: String, unit: String, sub: String, modifier: Modifier) {
    AppCard(modifier) {
        Text(label, style = ts(12.sp, C.Label))
        Spacer(Modifier.height(8.dp))
        Row {
            Text(value, style = ts(26.sp, C.Text, FontWeight.Medium, (-0.5).sp), modifier = Modifier.alignByBaseline())
            if (unit.isNotEmpty()) Text(" $unit", style = ts(13.sp, C.Label), modifier = Modifier.alignByBaseline())
        }
        Spacer(Modifier.height(4.dp))
        Text(sub, style = ts(11.sp, C.Axis), maxLines = 1)
    }
}

@Composable
private fun StatGrid(st: SessionState) {
    val snap = st.snapshot
    val now = snap?.timeMs ?: System.currentTimeMillis()
    val elapsed = when {
        st.charging && st.startMs > 0 -> now - st.startMs
        st.endMs > st.startMs -> st.endMs - st.startMs
        else -> 0L
    }
    val (durV, durU) = Fmt.duration(elapsed)

    val ttf = snap?.timeToFullMs
    val (remV, remU, remSub) = when {
        !st.charging -> Triple("—", "", "Chưa cắm sạc")
        snap?.isFull == true || (snap?.levelPct ?: 0f) >= 100f -> Triple("Đầy", "", "Pin đã đầy")
        ttf != null -> {
            val (v, u) = Fmt.duration(ttf)
            Triple(v, u, "Đầy lúc ${Fmt.clock(now + ttf)}")
        }
        else -> Triple("—", "", "Android chưa ước tính")
    }
    val maxTemp = st.samples.maxOfOrNull { it.c }
    val endLevel = st.samples.lastOrNull()?.level ?: snap?.levelPct ?: 0f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                "Thời gian sạc", if (elapsed > 0) durV else "—", if (elapsed > 0) durU else "",
                if (st.startMs > 0) "${Fmt.num(st.startLevel, 0)}% → ${Fmt.num(endLevel, 0)}%" else "Chưa có phiên sạc",
                Modifier.weight(1f),
            )
            StatCard("Còn lại đến 100%", remV, remU, remSub, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                "Đỉnh vào pin", if (st.peakW > 0) Fmt.num(st.peakW) else "—", if (st.peakW > 0) "W" else "",
                if (st.peakMs > 0) "lúc ${Fmt.clock(st.peakMs)}" else "Chưa có",
                Modifier.weight(1f),
            )
            StatCard(
                "Nhiệt độ pin", snap?.let { Fmt.num(it.tempC) } ?: "—", "°C",
                maxTemp?.let { "Cao nhất ${Fmt.num(it)} °C" } ?: "Nhiệt độ ở pin",
                Modifier.weight(1f),
            )
        }
    }
}

private enum class PowerMode(val label: String, val unit: String, val decimals: Int) {
    W("W", "W", 1), A("A", "A", 2), V("V", "V", 2)
}

@Composable
private fun ChartHeader(title: String, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = ts(14.sp, C.Text, FontWeight.Medium), modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun ChartFooter(unit: String, right: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("Đơn vị: $unit", style = ts(11.sp, C.Axis), modifier = Modifier.weight(1f))
        Text(right, style = ts(11.sp, C.Label))
    }
}

@Composable
private fun PowerChartCard(samples: List<Sample>) {
    var mode by remember { mutableStateOf(PowerMode.W) }
    val pick: (Sample) -> Float = when (mode) {
        PowerMode.W -> { s -> s.w }
        PowerMode.A -> { s -> s.a }
        PowerMode.V -> { s -> s.v }
    }
    AppCard(Modifier.fillMaxWidth()) {
        ChartHeader("Công suất theo thời gian") {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(C.Bg).border(1.dp, C.Border, RoundedCornerShape(10.dp)).padding(2.dp)
            ) {
                PowerMode.entries.forEach { m ->
                    val on = m == mode
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) C.Border else C.Bg)
                            .clickable { mode = m }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(m.label, style = ts(12.sp, if (on) C.Text else C.Label, FontWeight.Medium))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        TimeChart(samples, pick, mode.unit, mode.decimals, C.Teal, fixedMin = if (mode == PowerMode.V) null else 0f)
        val vals = samples.map(pick)
        val right = if (vals.isEmpty()) "" else
            "Cao nhất ${Fmt.num(vals.max(), mode.decimals)} · Trung bình ${Fmt.num(vals.average().toFloat(), mode.decimals)}"
        ChartFooter(mode.unit, right)
    }
}

@Composable
private fun TempChartCard(samples: List<Sample>) {
    AppCard(Modifier.fillMaxWidth()) {
        ChartHeader("Nhiệt độ pin theo thời gian")
        Spacer(Modifier.height(10.dp))
        TimeChart(samples, { it.c }, "°C", 1, C.Amber, fixedMin = null, warnLine = 42f)
        val right = if (samples.isEmpty()) "" else
            "Thấp nhất ${Fmt.num(samples.minOf { it.c })} · Cao nhất ${Fmt.num(samples.maxOf { it.c })}"
        ChartFooter("°C", right)
    }
}

@Composable
private fun HealthCard(h: Health?) {
    AppCard(Modifier.fillMaxWidth()) {
        Text("Độ chai pin", style = ts(14.sp, C.Text, FontWeight.Medium))
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pct = h?.healthPct
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(76.dp)) {
                    val sw = 7.dp.toPx()
                    val d = size.minDimension - sw
                    val tl = Offset(sw / 2, sw / 2)
                    drawArc(C.Border, 0f, 360f, false, tl, Size(d, d), style = Stroke(sw))
                    if (pct != null) {
                        drawArc(C.Teal, -90f, 360f * (pct / 100f).coerceIn(0f, 1f), false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
                    }
                }
                Row {
                    Text(pct?.let { Fmt.num(it, 0) } ?: "—", style = ts(20.sp, C.Text, FontWeight.Medium), modifier = Modifier.alignByBaseline())
                    if (pct != null) Text("%", style = ts(11.sp, C.Label), modifier = Modifier.alignByBaseline())
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val est = h?.estimatedMah
                val design = h?.designMah
                when {
                    est != null && design != null -> {
                        val wear = (100f - est / design * 100f).coerceAtLeast(0f)
                        Text("${Fmt.int(est.toInt())} / ${Fmt.int(design)} mAh · hao hụt ${Fmt.num(wear, 0)}%", style = ts(13.sp, C.Text))
                    }
                    est != null -> Text("Ước tính đầy: ${Fmt.int(est.toInt())} mAh", style = ts(13.sp, C.Text))
                    else -> Text("Cần một lần sạc liền từ 15% pin trở lên để ước tính", style = ts(13.sp, C.Text))
                }
                val cycles = h?.cycles?.let { "$it chu kỳ sạc" } ?: "Máy không báo số chu kỳ"
                val count = h?.measurements ?: 0
                Text(if (count > 0) "$cycles · từ $count lần đo" else cycles, style = ts(12.sp, C.Label))
                val quick = h?.quickMah
                when {
                    design == null -> Text("Nhập dung lượng thiết kế trong Cài đặt", style = ts(11.sp, C.Axis))
                    quick != null -> Text("Ước tính nhanh từ bộ đếm: ${Fmt.int(quick.toInt())} mAh", style = ts(11.sp, C.Axis))
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(charging: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val sysDesign = remember { BatteryReader.readDesignCapacityMah(ctx) }
    var text by remember { mutableStateOf(if (prefs.designMahUser > 0) prefs.designMahUser.toString() else "") }
    var notify by remember { mutableStateOf(prefs.notifyEnabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Card,
        title = { Text("Cài đặt", style = ts(18.sp, C.Text, FontWeight.Medium)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Dung lượng thiết kế của pin (mAh)", style = ts(13.sp, C.Label))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(5) },
                    placeholder = { Text(sysDesign?.toString() ?: "Ví dụ 7500") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = ts(16.sp, C.Text),
                )
                Text(
                    if (sysDesign != null) "Máy báo $sysDesign mAh. Để trống để dùng số này."
                    else "Máy không báo số này. Bạn xem thông số pin của máy rồi nhập vào.",
                    style = ts(11.sp, C.Axis),
                )
                val raw = SessionStore.state.value.snapshot
                if (raw != null) {
                    Text(
                        "Số thô: dòng ${raw.rawCurrent} (${raw.currentUnit.ifEmpty { "chưa rõ đơn vị" }}), " +
                            "điện áp ${Fmt.num(raw.voltageV, 3)} V (${if (raw.voltageSource == "sysfs") "đọc trực tiếp" else "bản tin pin"}), " +
                            "cổng sạc ${raw.inputW?.let { Fmt.num(it) + " W" } ?: "máy không cho đọc"}",
                        style = ts(11.sp, C.Axis),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Thông báo khi sạc", style = ts(14.sp, C.Text))
                        Text("Ghi liên tục cả khi tắt màn hình", style = ts(11.sp, C.Axis))
                    }
                    Switch(checked = notify, onCheckedChange = { notify = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                prefs.designMahUser = text.toIntOrNull()?.takeIf { it in 1000..30000 } ?: 0
                prefs.notifyEnabled = notify
                if (!notify) ChargeService.stop(ctx)
                else if (charging && !ChargeService.running) ChargeService.start(ctx)
                onDismiss()
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ", color = C.Label) } },
    )
}
