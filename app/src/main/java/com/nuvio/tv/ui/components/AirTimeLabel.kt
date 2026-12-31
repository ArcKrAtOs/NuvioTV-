package com.nuvio.tv.ui.components

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.core.calendar.TvMazeAirTimes
import com.nuvio.tv.core.calendar.airingLaterToday
import com.nuvio.tv.core.calendar.mayAirToday
import com.nuvio.tv.ui.screens.home.NextUpInfo
import com.nuvio.tv.ui.util.parseEpisodeReleaseDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

private const val EVENING_HOUR = 17

/** "Tonight 21:00" for an episode that airs later today; null otherwise or until it is known. */
@Composable
internal fun rememberAirTimeLabel(info: NextUpInfo?): String? {
    val today = LocalDate.now()
    val airsAt by produceState<Instant?>(null, info?.contentId, info?.season, info?.episode, info?.released, today) {
        value = null
        val due = info != null && info.contentId.startsWith("tt") &&
            mayAirToday(parseEpisodeReleaseDate(info.released), today)
        if (due) value = TvMazeAirTimes.airsAt(info!!.contentId, info.season, info.episode)
    }
    val local = airingLaterToday(airsAt, Instant.now(), ZoneId.systemDefault()) ?: return null
    val time = DateFormat.getTimeFormat(LocalContext.current).format(Date.from(local.toInstant()))
    return stringResource(if (local.hour >= EVENING_HOUR) R.string.cw_tonight_at else R.string.cw_today_at, time)
}
