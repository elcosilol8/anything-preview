package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens for the studio (Hallmark/Impeccable floor: every colour
 * comes from here, no gradients, no card inside a card, sentence-case
 * labels). Utilitarian technical direction: warm neutral surfaces, one
 * deep turquoise primary, amber reserved for state, dark code surface in
 * both themes so syntax colours never change meaning.
 */
public object StudioTokens {
    public val CodeSurface: Color = Color(0xFF11161D)
    public val CodeText: Color = Color(0xFFE8EEF7)
    public val CodeMuted: Color = Color(0xFF8FA3B8)
    public val CodeKeyword: Color = Color(0xFF7FD1C0)
    public val CodeString: Color = Color(0xFFF2C879)
    public val CodeNumber: Color = Color(0xFF9ECBFF)
    public val CodeComment: Color = Color(0xFF7A8A99)
    public val CodeTag: Color = Color(0xFF7FD1C0)
    public val CodeAttribute: Color = Color(0xFFC4B5FD)
    public val StatusOk: Color = Color(0xFF1E7A46)
    public val StatusWarn: Color = Color(0xFFB7791F)
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF006B5E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE8E1),
    onPrimaryContainer = Color(0xFF0B2E28),
    secondary = Color(0xFF5A6B62),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE7DF),
    onSecondaryContainer = Color(0xFF1C2A22),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7E3BC),
    onTertiaryContainer = Color(0xFF3A2A08),
    background = Color(0xFFF4F5F3),
    onBackground = Color(0xFF17201C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17201C),
    surfaceVariant = Color(0xFFE7EAE6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F2EF),
    surfaceContainer = Color(0xFFEAEEEA),
    surfaceContainerHigh = Color(0xFFE4E9E4),
    surfaceContainerHighest = Color(0xFFDEE5DE),
    onSurfaceVariant = Color(0xFF52605A),
    outline = Color(0xFF7A877F),
    outlineVariant = Color(0xFFB9C2BB),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD1C0),
    onPrimary = Color(0xFF06332B),
    primaryContainer = Color(0xFF14544A),
    onPrimaryContainer = Color(0xFFD7F2EA),
    secondary = Color(0xFFB7C9BE),
    onSecondary = Color(0xFF24352B),
    secondaryContainer = Color(0xFF39493F),
    onSecondaryContainer = Color(0xFFDCE7DF),
    tertiary = Color(0xFFE3B341),
    onTertiary = Color(0xFF3A2A08),
    tertiaryContainer = Color(0xFF5A4310),
    onTertiaryContainer = Color(0xFFF7E3BC),
    background = Color(0xFF101512),
    onBackground = Color(0xFFE6ECE8),
    surface = Color(0xFF171D1A),
    onSurface = Color(0xFFE6ECE8),
    surfaceVariant = Color(0xFF242D29),
    surfaceContainerLowest = Color(0xFF0C100E),
    surfaceContainerLow = Color(0xFF141916),
    surfaceContainer = Color(0xFF1A211D),
    surfaceContainerHigh = Color(0xFF222A26),
    surfaceContainerHighest = Color(0xFF2A332E),
    onSurfaceVariant = Color(0xFFAAB8B1),
    outline = Color(0xFF6B7A72),
    outlineVariant = Color(0xFF46524B),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

/**
 * Designed type scale (M3 baseline, tightened for a dev tool):
 * semibold titles, 15sp body, label styles for chrome. Default
 * platform family on purpose: no downloadable-font dependency.
 */
private fun studioText(weight: FontWeight, size: Int, line: Int): TextStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
)

private val StudioTypography = Typography(
    displaySmall = studioText(FontWeight.SemiBold, 34, 40),
    headlineMedium = studioText(FontWeight.SemiBold, 26, 32),
    headlineSmall = studioText(FontWeight.SemiBold, 22, 28),
    titleLarge = studioText(FontWeight.SemiBold, 20, 26),
    titleMedium = studioText(FontWeight.SemiBold, 16, 22),
    titleSmall = studioText(FontWeight.SemiBold, 14, 20),
    bodyLarge = studioText(FontWeight.Normal, 16, 24),
    bodyMedium = studioText(FontWeight.Normal, 15, 22),
    bodySmall = studioText(FontWeight.Normal, 13, 18),
    labelLarge = studioText(FontWeight.Medium, 14, 20),
    labelMedium = studioText(FontWeight.Medium, 12, 16),
    labelSmall = studioText(FontWeight.Medium, 11, 16),
)

/** [mode] comes from settings; [ThemeMode.System] follows the platform. */
@Composable
public fun StudioTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        shapes = StudioShapes,
        typography = StudioTypography,
        content = content,
    )
}
