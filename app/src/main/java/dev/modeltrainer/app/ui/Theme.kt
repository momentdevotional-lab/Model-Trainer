package dev.modeltrainer.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Pure White Light Theme (high-contrast, crisp, zero black)
val ObsidianBg = Color(0xFFFFFFFF)      // Pure crisp white background
val SlateSurface = Color(0xFFF8FAFC)    // Soft cool-white nav / input surface
val SlateCard = Color(0xFFF1F5F9)       // Subtle slate-white elevated card
val BorderSubtle = Color(0xFFCBD5E1)    // Clean light slate border
val CyanPrimary = Color(0xFF2563EB)     // Vibrant royal blue primary accent
val BlueAccent = Color(0xFF0284C7)      // Crisp sky blue secondary accent
val VioletAccent = Color(0xFF7C3AED)    // Rich violet accent
val EmeraldOk = Color(0xFF059669)       // Readable emerald green
val AmberWarn = Color(0xFFD97706)       // Readable amber
val RoseErr = Color(0xFFDC2626)         // Crisp coral red
val TextPrimary = Color(0xFF0F172A)     // Sharp dark navy-charcoal text
val TextMuted = Color(0xFF475569)       // Clean muted slate secondary text

private val LightWhiteScheme = lightColorScheme(
    primary = CyanPrimary,
    secondary = VioletAccent,
    tertiary = EmeraldOk,
    background = ObsidianBg,
    surface = SlateSurface,
    surfaceVariant = SlateCard,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted,
    outline = BorderSubtle
)

@Composable
fun ModelTrainerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightWhiteScheme,
        content = content
    )
}
