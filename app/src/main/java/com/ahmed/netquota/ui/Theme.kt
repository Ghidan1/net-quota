package com.ahmed.netquota.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ahmed.netquota.R

// Net Quota palette: deep blue / sky (distinct from GeoRemind's ocean teal)
val PrimaryBlue = Color(0xFF154A8C)
val PrimaryDark = Color(0xFF0E3566)
val SkyAccent = Color(0xFF0284C7)
val SkyTint = Color(0xFFE0F2FE)
val GreenOk = Color(0xFF059669)
val GreenTint = Color(0xFFD1FAE5)
val RedBlock = Color(0xFFDC2626)
val RedTint = Color(0xFFFEE2E2)
val AmberWarn = Color(0xFFD97706)
val AmberTint = Color(0xFFFEF3C7)
val BgCool = Color(0xFFF4F7FB)
val Ink = Color(0xFF16232E)
val Muted = Color(0xFF5B6B7A)
val CardWhite = Color(0xFFFFFFFF)
val LineColor = Color(0xFFE2E8F0)

private val scheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    secondary = SkyAccent,
    onSecondary = Color.White,
    background = BgCool,
    onBackground = Ink,
    surface = CardWhite,
    onSurface = Ink,
    surfaceVariant = SkyTint,
    onSurfaceVariant = Muted,
    outline = LineColor,
    error = RedBlock
)

val CairoFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold)
)

private val typography = Typography(
    headlineMedium = TextStyle(fontFamily = CairoFamily, fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = CairoFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = CairoFamily, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = CairoFamily, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = CairoFamily, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = CairoFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontFamily = CairoFamily, fontSize = 11.sp)
)

@Composable
fun NetQuotaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
