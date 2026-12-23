package vn.dang.chargemonitor.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.dang.chargemonitor.data.Fmt
import kotlin.math.cos
import kotlin.math.sin

private const val GAUGE_MAX_W = 100f
private const val START_DEG = 135f
private const val SWEEP_DEG = 270f

/** Đồng hồ cung 270° từ 0 đến 100 W, vạch mỗi 2 W, chấm cam là công suất đỉnh. */
@Composable
fun PowerGauge(powerW: Float, peakW: Float, volts: Float, amps: Float, inputW: Float? = null, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(powerW, tween(700), label = "power")
    val v by animateFloatAsState(volts, tween(700), label = "volt")
    val a by animateFloatAsState(amps, tween(700), label = "amp")
    val tm = rememberTextMeasurer()
    val arcColor = lerp(C.Teal, C.Amber, ((p - 40f) / 40f).coerceIn(0f, 1f))
    val labelStyle = ts(11.sp, C.Axis)

    Box(modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val pad = 36.dp.toPx()
            val d = size.minDimension - 2 * pad
            val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
            val arcSize = Size(d, d)
            val r = d / 2f
            val c = center

            drawArc(C.Border, START_DEG, SWEEP_DEG, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            val sweep = SWEEP_DEG * (p / GAUGE_MAX_W).coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                drawArc(arcColor, START_DEG, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }

            for (i in 0..50) {
                val w = i * 2f
                val rad = Math.toRadians((START_DEG + SWEEP_DEG * w / GAUGE_MAX_W).toDouble())
                val cs = cos(rad).toFloat()
                val sn = sin(rad).toFloat()
                val major = i % 10 == 0
                val r1 = r + stroke / 2f + 6.dp.toPx()
                val r2 = r1 + if (major) 8.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = if (w <= p) C.Label else C.Axis2.copy(alpha = 0.55f),
                    start = c + Offset(cs * r1, sn * r1),
                    end = c + Offset(cs * r2, sn * r2),
                    strokeWidth = if (major) 1.5.dp.toPx() else 1.dp.toPx(),
                )
                if (major) {
                    val lr = tm.measure(w.toInt().toString(), labelStyle)
                    val rl = r2 + 9.dp.toPx()
                    drawText(
                        lr,
                        topLeft = Offset(c.x + cs * rl - lr.size.width / 2f, c.y + sn * rl - lr.size.height / 2f),
                    )
                }
            }

            if (peakW > 0.5f) {
                val rad = Math.toRadians((START_DEG + SWEEP_DEG * (peakW / GAUGE_MAX_W).coerceIn(0f, 1f)).toDouble())
                val pos = c + Offset(cos(rad).toFloat() * r, sin(rad).toFloat() * r)
                drawCircle(C.Bg, stroke * 0.75f, pos)
                drawCircle(C.Amber, stroke * 0.5f, pos)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Công suất vào pin", style = ts(13.sp, C.Label))
            Row {
                Text(Fmt.num(p), style = ts(60.sp, C.Text, FontWeight.Medium, (-1.5).sp), modifier = Modifier.alignByBaseline())
                Text(" W", style = ts(20.sp, C.Label), modifier = Modifier.alignByBaseline())
            }
            Text("${Fmt.num(v, 2)} V · ${Fmt.num(a, 2)} A", style = ts(14.sp, C.Label))
            if (inputW != null) {
                Text("Từ cổng sạc ${Fmt.num(inputW)} W", style = ts(12.sp, C.Axis))
            }
        }
    }
}
