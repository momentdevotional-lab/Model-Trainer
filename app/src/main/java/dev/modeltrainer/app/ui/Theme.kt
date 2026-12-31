package dev.modeltrainer.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Super Ultra Vibrant Aurora Theme (rich royal sapphire + violet + electric cyan — NOT black!)
val ObsidianBg = Color(0xFF131B4D)      // Deep luminous royal sapphire backdrop
val SlateSurface = Color(0xFF1E2972)    // Vibrant indigo nav / input surface
val SlateCard = Color(0xFF28358C)       // Elevated electric royal-blue card
val BorderSubtle = Color(0xFF4F6BFF)    // Glowing royal-periwinkle border
val CyanPrimary = Color(0xFF22D3EE)     // Electric aqua cyan
val BlueAccent = Color(0xFF60A5FA)      // Vivid sky sapphire
val VioletAccent = Color(0xFFC084FC)    // Ultra neon amethyst
val EmeraldOk = Color(0xFF34D399)       // Crisp emerald green
val AmberWarn = Color(0xFFFCD34D)       // Bright solar gold
val RoseErr = Color(0xFFFB7185)         // Aurora coral rose
val TextPrimary = Color(0xFFFFFFFF)     // Pure crisp white
val TextMuted = Color(0xFFC7D2FE)       // Soft lavender-ice secondary

private val UltraScheme = darkColorScheme(
    primary = CyanPrimary,
    secondary = VioletAccent,
    tertiary = EmeraldOk,
    background = ObsidianBg,
    surface = SlateSurface,
    surfaceVariant = SlateCard,
    onPrimary = Color(0xFF0A1238),
    onSecondary = Color(0xFF1E0836),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted,
    outline = BorderSubtle
)

@Composable
fun ModelTrainerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = UltraScheme,
        content = content
    )
}
