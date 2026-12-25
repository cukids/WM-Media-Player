package com.appsonlab.watchmongplayer.ui.screens

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.appsonlab.watchmongplayer.ui.theme.WinterGold
import kotlin.math.cos
import kotlin.math.sin

/** Stationary evergreen sprigs in the margins of the Christmas program. */
internal fun Modifier.winterFoliage(): Modifier = drawWithCache {
    val shade = Brush.verticalGradient(listOf(Color(0x3F4E5841), Color.Transparent, Color(0x33230D14)))
    val pine = Color(0xFF598167)
    val berry = Color(0xFFBA5462)
    val length = 136.dp.toPx()
    val needle = 1.1.dp.toPx()
    onDrawBehind {
        drawRect(shade)
        for (side in listOf(-1f, 1f)) {
            val margin = if (side < 0) size.width else 0f
            for (branch in 0..2) {
                val y = if (branch == 0) 5.dp.toPx() else size.height * (.40f * branch)
                val tip = Offset(margin + side * length * .67f, y)
                val root = Offset(margin - side * 9.dp.toPx(), y + length * .57f)
                drawLine(pine.copy(alpha = .72f), root, tip, needle)
                for (n in 1..18) {
                    val t = n / 19f
                    val p = root + (tip - root) * t
                    val span = length * (.15f - .10f * t)
                    drawLine(pine.copy(alpha = .60f), p, p + Offset(side * span * .10f, -span), needle)
                    drawLine(pine.copy(alpha = .72f), p, p + Offset(side * span, -span * .14f), needle)
                }
                val cluster = root + (tip-root) * .35f
                for (n in 0..2) drawCircle(berry, 2.8.dp.toPx(),
                    cluster + Offset(cos(n * 2.1f), sin(n * 2.1f)) * 3.2.dp.toPx())
                drawCircle(WinterGold.copy(alpha = .8f), 1.4.dp.toPx(), tip)
            }
        }
    }
}
