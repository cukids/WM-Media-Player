package com.appsonlab.watchmongplayer.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode

internal data class CatalogStyle(val palette: WatchmongPalette, val onAccent: Color, val radius: Dp)
internal val LocalCatalogStyle = staticCompositionLocalOf<CatalogStyle?> { null }
internal val catalogStyles = mapOf(
    AppThemeMode.CINEMA to CatalogStyle(
        WatchmongPalette(bg = Color(0xFF12141A), bg2 = Color(0xFF262A35), surface = Color(0xFF1B1E26),
            ink = Color(0xFFF2F3F5), muted = Color(0xFF9BA1AB), line = Color(0x17FFFFFF),
            accent = Color(0xFFFF5A4E), teal = Color(0xFFFF5A4E)), Color(0xFFFFFFFF), 12.dp
    ),
    AppThemeMode.LIQUID_GLASS to CatalogStyle(
        WatchmongPalette(bg = Color(0xFF12141A), bg2 = Color(0x2BFFFFFF), surface = Color(0x1AFFFFFF),
            ink = Color(0xFFF2F3F5), muted = Color(0xFFB9BDC7), line = Color(0x42FFFFFF),
            accent = Color(0xFFFF5A4E), teal = Color(0xFFFF5A4E)), Color(0xFFFFFFFF), 16.dp
    ),
    AppThemeMode.MIDNIGHT_NAVY to CatalogStyle(
        WatchmongPalette(bg = Color(0xFF0A1120), bg2 = Color(0xFF1B2947), surface = Color(0xFF111A2E),
            ink = Color(0xFFEDF2FA), muted = Color(0xFF8FA3C0), line = Color(0x17FFFFFF),
            accent = Color(0xFF38BDF8), teal = Color(0xFF38BDF8)), Color(0xFF06131F), 12.dp
    ),
    AppThemeMode.FOREST to CatalogStyle(
        WatchmongPalette(bg = Color(0xFF0C130E), bg2 = Color(0xFF1E2D21), surface = Color(0xFF141D16),
            ink = Color(0xFFEFF5EC), muted = Color(0xFF93A892), line = Color(0x17FFFFFF),
            accent = Color(0xFFA3E635), teal = Color(0xFFA3E635)), Color(0xFF16220A), 14.dp
    ),
    AppThemeMode.MONOCHROME to CatalogStyle(
        WatchmongPalette(bg = Color(0xFF0A0A0A), bg2 = Color(0xFF222222), surface = Color(0xFF141414),
            ink = Color(0xFFFAFAFA), muted = Color(0xFFA3A3A3), line = Color(0x29FFFFFF),
            accent = Color(0xFFFFFFFF), teal = Color(0xFFFFFFFF)), Color(0xFF0A0A0A), 6.dp
    ),
    AppThemeMode.SUNSET_AMBER to CatalogStyle(
        WatchmongPalette(bg = Color(0xFF140F0B), bg2 = Color(0xFF2C2013), surface = Color(0xFF1F1710),
            ink = Color(0xFFFAF3EA), muted = Color(0xFFB39B83), line = Color(0x17FFFFFF),
            accent = Color(0xFFFF9E45), teal = Color(0xFFFF9E45)), Color(0xFF241305), 12.dp
    ),
    AppThemeMode.WARM_SAND to CatalogStyle(
        WatchmongPalette(bg = Color(0xFFF4EFE7), bg2 = Color(0xFFEAE1CF), surface = Color(0xFFFFFFFF),
            ink = Color(0xFF221D16), muted = Color(0xFF7A6F5E), line = Color(0x1F221D16),
            accent = Color(0xFFC2542F), teal = Color(0xFFC2542F)), Color(0xFFFFFFFF), 12.dp
    ),
    AppThemeMode.MIST_LAVENDER to CatalogStyle(
        WatchmongPalette(bg = Color(0xFFEFEDF7), bg2 = Color(0xFFE0DBF1), surface = Color(0xFFFFFFFF),
            ink = Color(0xFF262038), muted = Color(0xFF7C7396), line = Color(0x1F262038),
            accent = Color(0xFF7C5CD6), teal = Color(0xFF7C5CD6)), Color(0xFFFFFFFF), 16.dp
    ),
    AppThemeMode.ICE_MINT to CatalogStyle(
        WatchmongPalette(bg = Color(0xFFEAF6F2), bg2 = Color(0xFFD5ECE2), surface = Color(0xFFFFFFFF),
            ink = Color(0xFF122B25), muted = Color(0xFF5F7A72), line = Color(0x1F122B25),
            accent = Color(0xFF0B8A84), teal = Color(0xFF0B8A84)), Color(0xFFFFFFFF), 14.dp
    ),
    AppThemeMode.BURGUNDY_ROSE to CatalogStyle(
        WatchmongPalette(bg = Color(0xFF160B10), bg2 = Color(0xFF301A24), surface = Color(0xFF221118),
            ink = Color(0xFFF9EEF2), muted = Color(0xFFB08D9C), line = Color(0x17FFFFFF),
            accent = Color(0xFFFF5C7A), teal = Color(0xFFFF5C7A)), Color(0xFFFFFFFF), 12.dp
    )
)

internal val settingsThemeOrder = catalogStyles.keys.toList() + AppThemeMode.entries.filterNot(catalogStyles::containsKey)
