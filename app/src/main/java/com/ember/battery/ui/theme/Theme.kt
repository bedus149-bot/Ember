package com.ember.battery.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.ember.battery.R
import com.ember.battery.data.ThemeMode

/* Claude-inspired palette: warm clay accent on cream (light) and charcoal (dark). */
object Clay {
    val Clay = Color(0xFFD97757)
    val ClayDeep = Color(0xFFC15F3C)
    val Cream = Color(0xFFFAF9F5)
    val Ink = Color(0xFF141413)
    val Charcoal = Color(0xFF262624)
    val Good = Color(0xFF5E8C61)
    val Warn = Color(0xFFD4A03A)
    val Bad = Color(0xFFC6463A)
}

private val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFFC15F3C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF4DDD2),
    onPrimaryContainer = Color(0xFF5A2412),
    inversePrimary = Color(0xFFFFB59A),
    secondary = Color(0xFF6B6A63),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDEBE3),
    onSecondaryContainer = Color(0xFF2F2E2A),
    tertiary = Color(0xFF5E7D6A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDCE8DE),
    onTertiaryContainer = Color(0xFF1C3326),
    background = Color(0xFFFAF9F5),
    onBackground = Color(0xFF141413),
    surface = Color(0xFFFAF9F5),
    onSurface = Color(0xFF141413),
    surfaceVariant = Color(0xFFF0EEE6),
    onSurfaceVariant = Color(0xFF5E5D59),
    surfaceTint = Color(0xFFC15F3C),
    inverseSurface = Color(0xFF30302E),
    inverseOnSurface = Color(0xFFF5F4EE),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = Color(0xFFB4B2A7),
    outlineVariant = Color(0xFFE3E1D7),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE4E2D8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F4EE),
    surfaceContainer = Color(0xFFF0EEE6),
    surfaceContainerHigh = Color(0xFFEAE8DF),
    surfaceContainerHighest = Color(0xFFE4E2D8),
)

private val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFD97757),
    onPrimary = Color(0xFF3A1608),
    primaryContainer = Color(0xFF6E3420),
    onPrimaryContainer = Color(0xFFFFDBCD),
    inversePrimary = Color(0xFFC15F3C),
    secondary = Color(0xFFC2C0B6),
    onSecondary = Color(0xFF2B2A27),
    secondaryContainer = Color(0xFF3D3D3A),
    onSecondaryContainer = Color(0xFFE8E6DC),
    tertiary = Color(0xFF9CC2A8),
    onTertiary = Color(0xFF13291C),
    tertiaryContainer = Color(0xFF2E4A39),
    onTertiaryContainer = Color(0xFFD5EBDB),
    background = Color(0xFF262624),
    onBackground = Color(0xFFF5F4EE),
    surface = Color(0xFF262624),
    onSurface = Color(0xFFF5F4EE),
    surfaceVariant = Color(0xFF3A3A37),
    onSurfaceVariant = Color(0xFFC2C0B6),
    surfaceTint = Color(0xFFD97757),
    inverseSurface = Color(0xFFF0EEE6),
    inverseOnSurface = Color(0xFF30302E),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = Color(0xFF8A8880),
    outlineVariant = Color(0xFF45453F),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF42423E),
    surfaceDim = Color(0xFF1A1A18),
    surfaceContainerLowest = Color(0xFF1A1A18),
    surfaceContainerLow = Color(0xFF1F1E1D),
    surfaceContainer = Color(0xFF30302E),
    surfaceContainerHigh = Color(0xFF383835),
    surfaceContainerHighest = Color(0xFF42423E),
)

val fontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private val SerifDisplay = FontFamily(
    Font(googleFont = GoogleFont("Source Serif 4"), fontProvider = fontProvider, weight = FontWeight.Normal),
    Font(googleFont = GoogleFont("Source Serif 4"), fontProvider = fontProvider, weight = FontWeight.Medium),
    Font(googleFont = GoogleFont("Source Serif 4"), fontProvider = fontProvider, weight = FontWeight.SemiBold),
)

private val Sans = FontFamily(
    Font(googleFont = GoogleFont("Inter"), fontProvider = fontProvider, weight = FontWeight.Normal),
    Font(googleFont = GoogleFont("Inter"), fontProvider = fontProvider, weight = FontWeight.Medium),
    Font(googleFont = GoogleFont("Inter"), fontProvider = fontProvider, weight = FontWeight.SemiBold),
)

private val base = Typography()

private val EmberTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = SerifDisplay),
    displayMedium = base.displayMedium.copy(fontFamily = SerifDisplay),
    displaySmall = base.displaySmall.copy(fontFamily = SerifDisplay),
    headlineLarge = base.headlineLarge.copy(fontFamily = SerifDisplay),
    headlineMedium = base.headlineMedium.copy(fontFamily = SerifDisplay),
    headlineSmall = base.headlineSmall.copy(fontFamily = SerifDisplay),
    titleLarge = base.titleLarge.copy(fontFamily = SerifDisplay, fontWeight = FontWeight.Medium),
    titleMedium = base.titleMedium.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontFamily = Sans),
    bodyMedium = base.bodyMedium.copy(fontFamily = Sans),
    bodySmall = base.bodySmall.copy(fontFamily = Sans),
    labelLarge = base.labelLarge.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
    labelMedium = base.labelMedium.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
)

val NumberStyle = TextStyle(fontFamily = SerifDisplay, fontWeight = FontWeight.Medium, fontSize = 22.sp)

@Composable
fun isAppInDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun EmberTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = isAppInDarkTheme(mode)
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = EmberTypography,
        content = content,
    )
}
