package vn.dang.chargemonitor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import vn.dang.chargemonitor.R

object C {
    val Bg = Color(0xFF0B0B0B)
    val Card = Color(0xFF141414)
    val Border = Color(0xFF262626)
    val Grid = Color(0xFF1C1C1C)
    val Text = Color(0xFFEFEFEF)
    val Label = Color(0xFF878787)
    val Axis = Color(0xFF6B6B6B)
    val Axis2 = Color(0xFF5E5E5E)
    val Teal = Color(0xFF5DCAA5)
    val Amber = Color(0xFFEF9F27)
    val Warn = Color(0xFFE2574C)
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
)

/** Kiểu chữ Inter với số đều độ rộng, để số nhảy không làm chữ xô lệch. */
fun ts(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal, letter: TextUnit = 0.sp) = TextStyle(
    fontFamily = Inter,
    fontSize = size,
    color = color,
    fontWeight = weight,
    letterSpacing = letter,
    fontFeatureSettings = "tnum",
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Teal,
            onPrimary = C.Bg,
            background = C.Bg,
            onBackground = C.Text,
            surface = C.Card,
            onSurface = C.Text,
            surfaceVariant = C.Border,
            onSurfaceVariant = C.Label,
            outline = C.Border,
        ),
        content = content,
    )
}
