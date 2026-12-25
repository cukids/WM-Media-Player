package com.appsonlab.watchmongplayer.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode

// Watchmong Brand Accents (identical across Dark & Light modes)
private val BrandCoral = Color(0xFFE94B2C)
val WmAccent: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.accent
private val BrandTeal = Color(0xFF0E8F83)
val WmTeal: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.teal
val WmGreen = Color(0xFF3FB97F)
val WmBlue = Color(0xFF5B8DEF)

val WmBg: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.bg
val WmBg2: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.bg2
val WmSurface: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.surface
val WmLine: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.line
val WmInk: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.ink
val WmMuted: Color @Composable @ReadOnlyComposable get() = LocalWatchmongPalette.current.muted

data class WatchmongPalette(
    val bg: Color,
    val bg2: Color,
    val surface: Color,
    val line: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color = BrandCoral,
    val teal: Color = BrandTeal
)

val DarkPalette = WatchmongPalette(
    bg = Color(0xFF12141A),
    bg2 = Color(0xFF16181D),
    surface = Color(0xFF1A1D23),
    line = Color(0xFF2B2F37),
    ink = Color(0xFFF4F5F7),
    muted = Color(0xFF9AA3AD)
)

val LightPalette = WatchmongPalette(
    bg = Color(0xFFF5F5F7),
    bg2 = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    line = Color(0xFFDDE1E7),
    ink = Color(0xFF12141A),
    muted = Color(0xFF5F6771)
)

internal val LocalChristmas = staticCompositionLocalOf { false }
internal val WinterGold = Color(0xFFF2CA82)
internal val WinterBerry = Color(0xFFA63249)
internal val WinterPalette = WatchmongPalette(
    bg = Color(0xFF102920), bg2 = Color(0xFF142F26), surface = Color(0xFF203F33),
    line = Color(0xFF61755F), ink = Color(0xFFFFF4DC), muted = Color(0xFFC4CEB9),
    accent = Color(0xFFFF9D9F), teal = WinterGold
)

val LocalWatchmongPalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun WatchmongPlayerTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    liquidGlass: Boolean = false,
    artworkEpoch: Long = 0L,
    updateWindow: Boolean = true,
    content: @Composable () -> Unit
) {
    val catalog = catalogStyles[themeMode]
    val glass = liquidGlass || themeMode == AppThemeMode.LIQUID_GLASS
    val palette = catalog?.palette ?: when (themeMode) {
        AppThemeMode.AIRY -> LightPalette.copy(
            bg = Color(0xFFF7F7F5), line = Color(0xFFE8E7E3), ink = Color(0xFF191B1F), muted = Color(0xFF83868C)
        )
        AppThemeMode.GALLERY, AppThemeMode.MINIMAL -> DarkPalette.copy(
            bg2 = Color(0xFF0D0F13), surface = Color(0xFF23262E), line = Color(0xFF23262E),
            ink = Color(0xFFF2F3F5), muted = Color(0xFF9A9EA7)
        )
        AppThemeMode.CHRISTMAS -> WinterPalette
        AppThemeMode.LIGHT -> LightPalette
        else -> DarkPalette
    }
    val colorScheme = if (themeMode.isLight) {
        lightColorScheme(
            primary = palette.accent,
            secondary = palette.teal,
            onPrimary = catalog?.onAccent ?: if (themeMode == AppThemeMode.CHRISTMAS) Color(0xFF35141C) else Color.White,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.bg2,
            onSurfaceVariant = palette.muted,
            outline = palette.line
        )
    } else {
        darkColorScheme(
            primary = palette.accent,
            secondary = palette.teal,
            onPrimary = catalog?.onAccent ?: if (themeMode == AppThemeMode.CHRISTMAS) Color(0xFF35141C) else Color.White,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.bg2,
            onSurfaceVariant = palette.muted,
            outline = palette.line,
            primaryContainer = if (themeMode == AppThemeMode.CHRISTMAS) WinterBerry else darkColorScheme().primaryContainer,
            onPrimaryContainer = if (themeMode == AppThemeMode.CHRISTMAS) WinterPalette.ink else darkColorScheme().onPrimaryContainer,
            secondaryContainer = if (themeMode == AppThemeMode.CHRISTMAS) Color(0xFF465440) else darkColorScheme().secondaryContainer,
            surfaceContainerHigh = if (themeMode == AppThemeMode.CHRISTMAS) WinterPalette.surface else darkColorScheme().surfaceContainerHigh
        )
    }

    val baseColors = if (catalog == null) colorScheme else colorScheme.copy(
        primaryContainer = palette.bg2, onPrimaryContainer = palette.ink,
        secondaryContainer = palette.bg2, onSecondaryContainer = palette.ink,
        onSecondary = catalog.onAccent, surfaceContainer = palette.surface,
        surfaceContainerHigh = palette.bg2, surfaceContainerHighest = palette.bg2
    )
    val colors = if (!glass) baseColors else {
        val liquidPopupSurface = (if (themeMode.isLight) Color.White else Color(0xFF10121A)).copy(alpha = 0.90f)
        baseColors.copy(
            surfaceContainer = liquidPopupSurface,
            surfaceContainerHigh = liquidPopupSurface,
            surfaceContainerHighest = liquidPopupSurface
        )
    }
    val view = LocalView.current
    if (updateWindow && !view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = palette.bg.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = palette.bg2.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                val isLight = themeMode.isLight
                controller.isAppearanceLightStatusBars = isLight
                controller.isAppearanceLightNavigationBars = isLight
            }
        }
    }

    CompositionLocalProvider(LocalCatalogStyle provides catalog, LocalChristmas provides (themeMode == AppThemeMode.CHRISTMAS), LocalWatchmongPalette provides palette, LocalLiquidGlass provides glass, LocalArtworkEpoch provides artworkEpoch) {
        MaterialTheme(colorScheme = colors) { LiquidGlassScene(glass, content) }
    }
}
