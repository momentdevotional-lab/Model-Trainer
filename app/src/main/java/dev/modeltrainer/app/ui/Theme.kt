package dev.modeltrainer.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF060B14)
val SlateSurface = Color(0xFF0E1628)
val SlateCard = Color(0xFF142038)
val BorderSubtle = Color(0xFF223354)
val CyanPrimary = Color(0xFF38BDF8)
val BlueAccent = Color(0xFF0EA5E9)
val EmeraldOk = Color(0xFF34D399)
val AmberWarn = Color(0xFFFBBF24)
val RoseErr = Color(0xFFFB7185)
val TextPrimary = Color(0xFFF1F5F9)
val TextMuted = Color(0xFF94A3B8)

private val DarkScheme = darkColorScheme(
    primary = CyanPrimary,
    secondary = BlueAccent,
    background = ObsidianBg,
    surface = SlateSurface,
    surfaceVariant = SlateCard,
    onPrimary = ObsidianBg,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted,
    outline = BorderSubtle
)

@Composable
fun ModelTrainerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        content = content
    )
}
