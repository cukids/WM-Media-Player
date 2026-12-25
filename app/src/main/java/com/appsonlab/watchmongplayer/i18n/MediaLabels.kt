package com.appsonlab.watchmongplayer.i18n

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.domain.model.MediaItem
import com.appsonlab.watchmongplayer.domain.model.MediaSourceType

internal fun displayDuration(milliseconds: Long): String {
    if (milliseconds <= 0L) return ""
    val minutes = milliseconds / 60_000L
    return if (minutes >= 60) appText(R.string.ui_duration_hours, minutes / 60, minutes % 60)
           else appText(R.string.ui_duration_minutes, minutes)
}

internal val MediaItem.displaySource: String
    get() {
        if (sourceType != MediaSourceType.LOCAL || !AppLanguage.isEnglish) return sourceLabel
        val prefix = "이 기기 · "
        return if (sourceLabel == "이 기기 · 파일 열기") localizedLabel(sourceLabel)
               else if (sourceLabel.startsWith(prefix)) localizedLabel(prefix) + sourceLabel.removePrefix(prefix)
               else localizedLabel(sourceLabel)
    }
