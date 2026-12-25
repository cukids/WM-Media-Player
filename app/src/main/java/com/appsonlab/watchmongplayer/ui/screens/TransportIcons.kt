package com.appsonlab.watchmongplayer.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** High-contrast transport symbols on a 32-unit grid, drawn independently of the movie. */
internal object TransportIcons {
    private fun icon(name: String, fill: String? = null, line: String? = null, weight: Float = 2.4f): ImageVector {
        val vector = ImageVector.Builder(name,32.dp,32.dp,32f,32f)
        val ink = SolidColor(Color.White)
        if (fill != null) vector.addPath(PathParser().parsePathString(fill).toNodes(),
            pathFillType = PathFillType.EvenOdd, fill = ink)
        if (line != null) vector.addPath(PathParser().parsePathString(line).toNodes(), stroke = ink,
            strokeLineWidth = weight, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        return vector.build()
    }

    val previous = icon("Previous","M3,5h3v22H3z M26,5L9,16l17,11z")
    val next = icon("Next","M26,5h3v22h-3z M6,5l17,11L6,27z")
    val play = icon("Play","M8,4Q8,2.3 10,3.5L28,14.6Q30,16 28,17.4L10,28.5Q8,29.7 8,28z")
    val pause = icon("Pause","M7,4h6v24H7z M19,4h6v24h-6z")
    val backStep = icon("Rewind",fill="M2,3l8,5-8,4z",line="M5,8a12,12 0,1 1-1,12")
    val forwardStep = icon("Forward",fill="M30,3l-8,5 8,4z",line="M27,8a12,12 0,1 0 1,12")
    val ratio = icon("Fit","M3,2h26q1,0 1,1v26q0,1-1,1H3q-1,0-1-1V3q0-1 1-1z "+
        "M5,5h8l-2.5,2.5 4.5,4.5-3,3-4.5-4.5L5,13z M27,27h-8l2.5-2.5-4.5-4.5 3-3 4.5,4.5L27,19z")
    val floating = icon("PictureInPicture",fill="M16,17h12v9H16z M7,8l7,2-2,2 4,4-2,2-4-4-2,2z",
        line="M3,5h26v22H3z",weight=2.5f)
    val moon = icon("Night",line="M14,3a11.6,11.6 0,0 0 13.4,17.3A12,12 0,1 1 14,3z")
    val lock = icon("Lock",line="M10,13V9a6,6 0,0 1 12,0v4 M6,13h20q2,0 2,2v11q0,2-2,2H6q-2,0-2-2V15q0-2 2-2z M16,18a2,2 0,1 1 0,4a2,2 0,1 1 0,-4z")
    val sound = icon("Sound",line="M6,11h5l10-7v24l-10-7H6z M25,11q5,5 0,10")
    val mute = icon("Mute",line="M6,19v-8h5l10-7v6 M21,16v12l-7-5 M3,28L28,3")
    val headphones = icon("Audio",line="M3,19v-4a13,13 0,0 1 26,0v4 M4,17h5v11H5q-2,0-2-3v-5q0-3 1-3z M28,17h-5v11h4q2,0 2-3v-5q0-3-1-3z")
    val captions = icon("Captions","M2,4h28v24H2z M6,16h5v2H6z M14,16h12v2H14z M6,21h13v2H6z M21,21h5v2h-5z")
    val queue = icon("Queue","M2,5h24v3H2z M2,13h13v3H2z M2,21h9v3H2z", "M21,16l8,6-8,6z")
}
