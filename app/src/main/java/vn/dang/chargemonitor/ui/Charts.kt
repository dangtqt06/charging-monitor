package vn.dang.chargemonitor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.dang.chargemonitor.data.Fmt
import vn.dang.chargemonitor.data.Sample
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

private val AXIS_W = 40.dp
private val TOP_PAD = 26.dp
private val BOTTOM_PAD = 22.dp
private val LEFT_PAD = 8.dp
private val RIGHT_PAD = 44.dp
private const val DP_PER_MIN = 9.6f   // 5 phút = 48 dp
private const val FIVE_MIN = 5 * 60_000L

private data class YScale(val min: Float, val max: Float, val step: Float, val decimals: Int)

private fun niceStep(range: Float, ticks: Int = 4): Float {
    val raw = (range / ticks).coerceAtLeast(1e-4f)
    val mag = 10f.pow(floor(log10(raw)))
    val n = raw / mag
    val s = when {
        n <= 1f -> 1f
        n <= 2f -> 2f
        n <= 2.5f -> 2.5f
        n <= 5f -> 5f
        else -> 10f
    }
    return s * mag
}

private fun yScale(lo: Float, hi: Float, fixedMin: Float?, includeLine: Float?): YScale {
    var a = fixedMin ?: lo
    var b = hi
    if (includeLine != null) b = max(b, includeLine)
    if (b - a < 1e-3f) b = a + 1f
    val step = niceStep(b - a)
    val min = if (fixedMin != null) fixedMin else floor(a / step) * step
    var maxV = ceil((b + (b - a) * 0.06f) / step) * step
    if (maxV <= min) maxV = min + step
    val decimals = when {
        step >= 1f -> 0
        step >= 0.1f -> 1
        else -> 2
    }
    return YScale(min, maxV, step, decimals)
}

/**
 * Biểu đồ theo thời gian: trục Y có số, trục X ghi giờ mỗi 5 phút,
 * nhãn trắng ở điểm mới nhất, chạm để xem giá trị và thời điểm, vuốt ngang khi phiên dài.
 */
@Composable
fun TimeChart(
    points: List<Sample>,
    value: (Sample) -> Float,
    unit: String,
    decimals: Int,
    color: Color,
    fixedMin: Float?,
    warnLine: Float? = null,
    modifier: Modifier = Modifier,
) {
    if (points.size < 2) {
        Box(modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
            Text("Biểu đồ hiện khi có dữ liệu sạc", style = ts(13.sp, C.Axis))
        }
        return
    }
    val tm = rememberTextMeasurer()
    val axisStyle = ts(10.sp, C.Axis)
    val t0 = points.first().t
    val t1 = points.last().t
    val minutes = (t1 - t0) / 60_000f

    var lo = Float.MAX_VALUE
    var hi = -Float.MAX_VALUE
    for (s in points) {
        val v = value(s)
        if (v < lo) lo = v
        if (v > hi) hi = v
    }
    val ys = yScale(lo, hi, fixedMin, warnLine)

    val scroll = rememberScrollState()
    var selected by remember(t0) { mutableStateOf<Sample?>(null) }
    val latestPoints by rememberUpdatedState(points)

    BoxWithConstraints(modifier.fillMaxWidth().height(190.dp)) {
        val viewW = maxWidth - AXIS_W
        val wanted = (minutes * DP_PER_MIN).dp + LEFT_PAD + RIGHT_PAD
        val contentW = if (wanted > viewW) wanted else viewW

        LaunchedEffect(contentW) {
            if (scroll.maxValue - scroll.value < 200) scroll.scrollTo(scroll.maxValue)
        }

        Row {
            Canvas(Modifier.width(AXIS_W).fillMaxHeight()) {
                val top = TOP_PAD.toPx()
                val plotH = size.height - top - BOTTOM_PAD.toPx()
                var v = ys.min
                while (v <= ys.max + ys.step * 0.01f) {
                    val y = top + plotH * (1f - (v - ys.min) / (ys.max - ys.min))
                    val lr = tm.measure(Fmt.num(v, ys.decimals), axisStyle)
                    drawText(lr, topLeft = Offset(size.width - lr.size.width - 6.dp.toPx(), y - lr.size.height / 2f))
                    v += ys.step
                }
            }
            Box(Modifier.width(viewW).fillMaxHeight().horizontalScroll(scroll)) {
                Canvas(
                    Modifier
                        .width(contentW)
                        .fillMaxHeight()
                        .pointerInput(t0, contentW) {
                            detectTapGestures { off ->
                                val pts = latestPoints
                                if (pts.isEmpty()) return@detectTapGestures
                                val pxPerMs = DP_PER_MIN.dp.toPx() / 60_000f
                                val t = pts.first().t + ((off.x - LEFT_PAD.toPx()) / pxPerMs).toLong()
                                val near = pts.minByOrNull { abs(it.t - t) }
                                selected = if (near != null && near.t == selected?.t) null else near
                            }
                        }
                ) {
                    val top = TOP_PAD.toPx()
                    val plotH = size.height - top - BOTTOM_PAD.toPx()
                    val left = LEFT_PAD.toPx()
                    val pxPerMs = DP_PER_MIN.dp.toPx() / 60_000f
                    fun xOf(t: Long) = left + (t - t0) * pxPerMs
                    fun yOf(v: Float) = top + plotH * (1f - ((v - ys.min) / (ys.max - ys.min)).coerceIn(0f, 1f))

                    // Lưới ngang
                    var gv = ys.min
                    while (gv <= ys.max + ys.step * 0.01f) {
                        val y = yOf(gv)
                        drawLine(C.Grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        gv += ys.step
                    }

                    // Trục X: giờ đồng hồ mỗi 5 phút
                    val tzOff = TimeZone.getDefault().getOffset(t0).toLong()
                    var tick = ((t0 + tzOff + FIVE_MIN - 1) / FIVE_MIN) * FIVE_MIN - tzOff
                    val tickEnd = t0 + ((size.width - left) / pxPerMs).toLong()
                    while (tick <= tickEnd) {
                        val x = xOf(tick)
                        drawLine(C.Grid, Offset(x, top), Offset(x, top + plotH), 1.dp.toPx())
                        val lr = tm.measure(Fmt.clock(tick), axisStyle)
                        val lx = (x - lr.size.width / 2f).coerceIn(0f, size.width - lr.size.width)
                        drawText(lr, topLeft = Offset(lx, top + plotH + 5.dp.toPx()))
                        tick += FIVE_MIN
                    }

                    // Vạch cảnh báo
                    if (warnLine != null) {
                        val y = yOf(warnLine)
                        drawLine(
                            C.Warn.copy(alpha = 0.8f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                        )
                        val lr = tm.measure("${Fmt.num(warnLine, 0)} °C", ts(10.sp, C.Warn))
                        drawText(lr, topLeft = Offset(4.dp.toPx(), y - lr.size.height - 2.dp.toPx()))
                    }

                    // Đường dữ liệu (rút bớt điểm nếu quá dày)
                    val stride = max(1, points.size / max(1, (size.width / 1.5f).toInt()))
                    val line = Path()
                    var first = true
                    var lastX = 0f
                    var i = 0
                    while (i < points.size) {
                        val s = points[i]
                        val x = xOf(s.t)
                        val y = yOf(value(s))
                        if (first) { line.moveTo(x, y); first = false } else line.lineTo(x, y)
                        lastX = x
                        i = if (i + stride >= points.size && i != points.size - 1) points.size - 1 else i + stride
                    }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(lastX, top + plotH)
                        lineTo(xOf(t0), top + plotH)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)), top, top + plotH))
                    drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

                    // Nhãn trắng ở điểm mới nhất
                    val last = points.last()
                    val lp = Offset(xOf(last.t), yOf(value(last)))
                    drawCircle(color, 3.5.dp.toPx(), lp)
                    pill(tm, "${Fmt.num(value(last), decimals)} $unit", lp, top)

                    // Điểm đang chạm
                    val sel = selected
                    if (sel != null) {
                        val sp = Offset(xOf(sel.t), yOf(value(sel)))
                        drawLine(C.Label.copy(alpha = 0.6f), Offset(sp.x, top), Offset(sp.x, top + plotH), 1.dp.toPx())
                        drawCircle(C.Bg, 5.dp.toPx(), sp)
                        drawCircle(C.Text, 3.5.dp.toPx(), sp)
                        pill(tm, "${Fmt.num(value(sel), decimals)} $unit · ${Fmt.clock(sel.t)}", sp, top)
                    }
                }
            }
        }
    }
}

private fun DrawScope.pill(tm: TextMeasurer, text: String, at: Offset, top: Float) {
    val style = TextStyle(
        fontFamily = Inter, fontSize = 11.sp, fontWeight = FontWeight.Medium,
        color = C.Bg, fontFeatureSettings = "tnum",
    )
    val lr = tm.measure(text, style)
    val padH = 7.dp.toPx()
    val padV = 3.dp.toPx()
    val w = lr.size.width + padH * 2
    val h = lr.size.height + padV * 2
    val x = (at.x - w / 2f).coerceIn(0f, size.width - w)
    val y = (at.y - h - 8.dp.toPx()).coerceAtLeast(top - h - 2.dp.toPx()).coerceAtLeast(0f)
    drawRoundRect(C.Text, Offset(x, y), Size(w, h), CornerRadius(h / 2f))
    drawText(lr, topLeft = Offset(x + padH, y + padV))
}
