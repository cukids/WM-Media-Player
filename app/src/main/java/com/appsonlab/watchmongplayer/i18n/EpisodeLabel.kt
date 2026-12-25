package com.appsonlab.watchmongplayer.i18n

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.domain.model.SeriesEpisode

internal val SeriesEpisode.displayLabel: String
    get() = if (number == null) appText(R.string.ui_season, season)
            else appText(R.string.ui_season_episode, season, number)
