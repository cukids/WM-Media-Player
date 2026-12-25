package com.appsonlab.watchmongplayer.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

internal val LocalLiquidGlass = staticCompositionLocalOf { false }
internal val LocalArtworkEpoch = staticCompositionLocalOf { 0L }

private val LocalGlassState = staticCompositionLocalOf<HazeState?> { null }
private enum class GlassLayer { Backdrop, Artwork }

@Composable
internal fun LiquidGlassScene(enabled: Boolean, content: @Composable () -> Unit) {
    val state = remember { HazeState() }
    CompositionLocalProvider(LocalGlassState provides if (enabled) state else null) {
        Box(Modifier.fillMaxSize()) {
            if (enabled) {
                Spacer(Modifier.matchParentSize().hazeSource(state, key = GlassLayer.Backdrop).liquidBackdrop())
            }
            content()
        }
    }
}

@Composable
internal fun Modifier.liquidArtwork(): Modifier {
    val state = LocalGlassState.current ?: return this
    return hazeSource(state, zIndex = 1f, key = GlassLayer.Artwork)
}

private val glassFill = Brush.verticalGradient(listOf(.20f, .10f, .065f).map { Color.White.copy(alpha = it) })
private val glassEdge = Brush.verticalGradient(listOf(.45f, .28f, .14f).map { Color.White.copy(alpha = it) })

private val lightGlassEdge = Brush.verticalGradient(listOf(Color.White, Color(0x36546278), Color(0x46546278)))

@Composable
private fun Modifier.liquidBackdrop(): Modifier {
    if (!LocalLiquidGlass.current) return this
    val light = WmBg.luminance() > .5f
    val holiday = LocalChristmas.current
    val catalog = LocalCatalogStyle.current
    val top = if (light || holiday || catalog != null) WmBg else Color(0xFF12141A)
    val bottom = if (catalog != null) WmBg else if (light || holiday) WmBg2 else Color(0xFF0D0F13)
    return drawWithCache {
        fun orb(color: Color, x: Float, y: Float, radius: Float) = Brush.radialGradient(
            listOf(color, Color.Transparent), Offset(size.width * x, size.height * y),
            (size.width * radius).coerceAtLeast(1f))
        val base = Brush.verticalGradient(listOf(top, bottom))
        val teal = orb(if (holiday) Color(0x67528462) else if(catalog != null) Color(0x803D6BFF) else Color(0x470E8F83), .12f, .14f, .84f)
        val violet = orb(if (holiday) Color(0x5772193B) else if(catalog != null) Color(0x8022B8A6) else Color(0x407C3AED), .99f, .50f, .83f)
        val coral = orb(if (holiday) Color(0x3EA88141) else if(catalog != null) Color(0x80FF5A4E) else Color(0x29E94B2C), .24f, .94f, .64f)
        onDrawBehind {
            drawRect(base)
            drawRect(teal)
            drawRect(violet)
            drawRect(coral)
        }
    }
}

@OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)
@Composable
internal fun Modifier.liquidSurface(
    background: Color, shape: Shape = RectangleShape, outline: Color? = null, floating: Boolean = false
): Modifier {
    val clipped = clip(shape)
    if (!LocalLiquidGlass.current) {
        val filled = clipped.background(background)
        return if (outline == null) filled else filled.border(1.dp, outline, shape)
    }
    val state = LocalGlassState.current ?: return clipped.background(background)
    val light = WmBg.luminance() > .5f
    val backdrop = WmBg
    val style = remember(light, floating, backdrop) {
        val ink = if (light) Color.White else Color(0xFF10121A)
        HazeStyle(
            backgroundColor = backdrop,
            tint = HazeTint(ink.copy(alpha = if (floating) .90f else .13f)),
            blurRadius = if (floating) 26.dp else 22.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(ink.copy(alpha = if (floating) .90f else .20f))
        )
    }
    val edge = if (light) lightGlassEdge else glassEdge
    return clipped.hazeEffect(state, style) {
        canDrawArea = { area -> area.key == GlassLayer.Backdrop || floating && area.key == GlassLayer.Artwork }
    }.background(glassFill).border(1.dp, edge, shape)
}

@Composable
internal fun Modifier.liquidPopup(
    background: Color,
    shape: Shape = RectangleShape,
    outline: Color? = null
): Modifier {
    val clipped = clip(shape)
    if (!LocalLiquidGlass.current) {
        val filled = clipped.background(background)
        return if (outline == null) filled else filled.border(1.dp, outline, shape)
    }
    val light = WmBg.luminance() > .5f
    val popupTint = (if (light) Color.White else Color(0xFF10121A)).copy(alpha = 0.90f)
    val edge = if (light) lightGlassEdge else glassEdge
    return clipped.background(popupTint).border(1.dp, edge, shape)
}

@Composable
internal fun WatchmongSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) {
    val colors = if (WmBg.luminance() > .5f) SwitchDefaults.colors(
        checkedTrackColor = Color(0xFFA9341C), checkedBorderColor = Color(0xFF89250F),
        checkedThumbColor = Color.White, uncheckedTrackColor = Color(0xFFE1E6ED),
        uncheckedThumbColor = Color(0xFF435267), uncheckedBorderColor = Color(0xFF586678)
    ) else SwitchDefaults.colors()
    Switch(checked = checked, onCheckedChange = onCheckedChange, colors = colors)
}
