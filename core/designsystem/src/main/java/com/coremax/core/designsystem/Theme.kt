package com.coremax.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Paleta COREMAX: grafite profundo com acentos em ciano e azul elétrico. */
object CoreMaxColors {
    val Background = Color(0xFF0A0D11)
    val Surface = Color(0xFF11161C)
    val SurfaceHigh = Color(0xFF18202A)
    val Outline = Color(0xFF223040)
    val Cyan = Color(0xFF00D1FF)
    val ElectricBlue = Color(0xFF2F7BFF)
    val TextPrimary = Color(0xFFE6EDF3)
    val TextSecondary = Color(0xFF8B98A5)
    val Success = Color(0xFF2ED47A)
    val Warning = Color(0xFFFFB020)
    val Danger = Color(0xFFFF5470)
    val Muted = Color(0xFF8B98A5)
}

private val CoreMaxColorScheme = darkColorScheme(
    primary = CoreMaxColors.Cyan,
    onPrimary = Color(0xFF00131A),
    primaryContainer = Color(0xFF003A47),
    onPrimaryContainer = CoreMaxColors.Cyan,
    secondary = CoreMaxColors.ElectricBlue,
    onSecondary = Color.White,
    background = CoreMaxColors.Background,
    onBackground = CoreMaxColors.TextPrimary,
    surface = CoreMaxColors.Surface,
    onSurface = CoreMaxColors.TextPrimary,
    surfaceVariant = CoreMaxColors.SurfaceHigh,
    onSurfaceVariant = CoreMaxColors.TextSecondary,
    surfaceContainer = CoreMaxColors.Surface,
    outline = CoreMaxColors.Outline,
    error = CoreMaxColors.Danger,
)

val CoreMaxTypography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 1.5.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = 0.5.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.8.sp),
)

/** Estilos próprios que não fazem parte da escala do Material. */
object CoreMaxTextStyles {
    val brand = TextStyle(fontWeight = FontWeight.Black, fontSize = 20.sp, letterSpacing = 4.sp)
    val brandSubtitle = TextStyle(fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = 2.5.sp)
    val panelLabel = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 1.6.sp)
    val metricValue = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    val chip = TextStyle(fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
}

/** O COREMAX usa sempre o tema escuro, conforme a identidade visual do brief. */
@Composable
fun CoreMaxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CoreMaxColorScheme,
        typography = CoreMaxTypography,
        content = content,
    )
}
