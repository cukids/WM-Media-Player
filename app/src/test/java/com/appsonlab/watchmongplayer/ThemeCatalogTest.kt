package com.appsonlab.watchmongplayer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.domain.model.AppThemeMode
import com.appsonlab.watchmongplayer.ui.theme.catalogStyles
import com.appsonlab.watchmongplayer.ui.theme.settingsThemeOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCatalogTest {
    @Test fun eachThemeAppearsOnceAndExistingCinemaKeepsItsIdentity() {
        assertEquals(16, settingsThemeOrder.size)
        assertEquals(AppThemeMode.entries.toSet(), settingsThemeOrder.toSet())
        assertEquals(AppThemeMode.CINEMA, settingsThemeOrder.first())
        assertEquals("cinema", AppThemeMode.CINEMA.template)
    }

    @Test fun catalogUsesTheSuppliedAccentAndRadiusForEachMode() {
        val accents = listOf(0xFFFF5A4E,0xFFFF5A4E,0xFF38BDF8,0xFFA3E635,0xFFFFFFFF,
            0xFFFF9E45,0xFFC2542F,0xFF7C5CD6,0xFF0B8A84,0xFFFF5C7A)
        assertEquals(accents.map { Color(it) },catalogStyles.values.map { it.palette.accent })
        assertEquals(listOf(12,16,12,14,6,12,12,16,14,12).map { it.dp },catalogStyles.values.map { it.radius })
        assertEquals(setOf(AppThemeMode.WARM_SAND, AppThemeMode.MIST_LAVENDER, AppThemeMode.ICE_MINT),
            catalogStyles.keys.filter { it.isLight }.toSet())
        assertTrue(catalogStyles.getValue(AppThemeMode.LIQUID_GLASS).palette.surface.alpha < .11f)
    }
}
