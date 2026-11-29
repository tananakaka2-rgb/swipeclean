package com.swipeclean.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0D12)
val SurfaceDark = Color(0xFF151923)
val SurfaceElevated = Color(0xFF1E2433)
val BorderSubtle = Color(0xFF2A3245)

val KeepGreen = Color(0xFF22C55E)
val DeleteRed = Color(0xFFF43F5E)
val UndoAmber = Color(0xFFF59E0B)

val WhatsAppGreen = Color(0xFF25D366)
val TelegramBlue = Color(0xFF2AABEE)
val GalleryViolet = Color(0xFFA855F7)

val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val SwipeCleanColorScheme = darkColorScheme(
    primary = KeepGreen,
    secondary = TelegramBlue,
    tertiary = GalleryViolet,
    error = DeleteRed,
    background = BgDark,
    surface = SurfaceDark,
    surfaceVariant = SurfaceElevated,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle
)

@Composable
fun SwipeCleanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SwipeCleanColorScheme,
        content = content
    )
}
