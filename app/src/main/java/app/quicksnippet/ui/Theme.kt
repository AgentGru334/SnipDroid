package app.quicksnippet.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.quicksnippet.R

val SignatureTeal = Color(0xFF00B8B8)
val AbyssalTeal = Color(0xFF063D43)
val DeepReef = Color(0xFF0B5359)
val LagoonTeal = Color(0xFF14777A)
val SunkenGold = Color(0xFFFFCC33)
val AntiqueGold = Color(0xFFD9A928)
val Ink = Color(0xFF071416)
val Panel = Color(0xFF0E2E34)
val PanelRaised = Color(0xFF12383F)
val OnInk = Color(0xFFE7F6F6)
val Muted = Color(0xFF8FB0B3)
val Line = Color(0xFF1C4C52)

private fun outfit(weight: FontWeight) = Font(
    resId = R.font.outfit,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private val Outfit = FontFamily(
    outfit(FontWeight.Normal),
    outfit(FontWeight.Medium),
    outfit(FontWeight.SemiBold),
    outfit(FontWeight.Bold),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, color = OnInk),
    headlineSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, color = OnInk),
    titleLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = OnInk),
    titleMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = OnInk),
    titleSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = OnInk),
    bodyLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 16.sp, color = OnInk),
    bodyMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = OnInk),
    bodySmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 12.sp, color = Muted),
    labelLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = OnInk),
    labelMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = OnInk),
)

private val AppColors = darkColorScheme(
    primary = SignatureTeal,
    onPrimary = Ink,
    primaryContainer = DeepReef,
    onPrimaryContainer = OnInk,
    secondary = SunkenGold,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF3A3110),
    onSecondaryContainer = Color(0xFFFFE7A3),
    tertiary = AntiqueGold,
    onTertiary = Ink,
    background = Ink,
    onBackground = OnInk,
    surface = AbyssalTeal,
    onSurface = OnInk,
    surfaceVariant = LagoonTeal,
    onSurfaceVariant = Color(0xFFC5DEDF),
    outline = Line,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun QuickSnippetTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColors,
        typography = AppTypography,
        content = content,
    )
}
