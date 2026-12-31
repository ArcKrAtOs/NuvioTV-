@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.tmdb.TmdbTitleExtras
import com.nuvio.tv.ui.theme.NuvioTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "$950", "$1.5M", "$2.1B"; null for the zero TMDB reports when it does not know. */
internal fun formatMoney(amount: Long?): String? {
    if (amount == null || amount <= 0) return null
    val (divisor, suffix) = when {
        amount >= 1_000_000_000L -> 1_000_000_000.0 to "B"
        amount >= 1_000_000L -> 1_000_000.0 to "M"
        amount >= 1_000L -> 1_000.0 to "K"
        else -> 1.0 to ""
    }
    return "$" + String.format(Locale.US, "%.1f", amount / divisor).removeSuffix(".0") + suffix
}

/** The original title says something new only for a title that was not made in English. */
internal fun shownOriginalTitle(extras: TmdbTitleExtras, title: String): String? {
    if (extras.originalLanguage.isNullOrBlank() || extras.originalLanguage.equals("en", ignoreCase = true)) return null
    return extras.originalTitle?.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
}

/** "25 November", with the year when it is not this one. */
internal fun formatReleaseDay(iso: String?, today: LocalDate, locale: Locale): Pair<LocalDate, String>? {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
    val pattern = if (date.year == today.year) "d MMMM" else "d MMMM yyyy"
    return date to DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/** TMDB's score out of 100, with the number of votes behind it when known. */
internal fun tmdbRatingText(rating: Float, votes: String?): String =
    listOfNotNull((rating * 10).toInt().toString(), votes?.let { "($it)" }).joinToString(" ")

internal fun formatVotes(count: Int?): String? = when {
    count == null || count <= 0 -> null
    count >= 1_000 -> String.format(Locale.US, "%.1f", count / 1_000.0).removeSuffix(".0") + "K"
    else -> count.toString()
}

/** "In cinemas 31 July · At home since 6 October", under the title's details in the hero. */
@Composable
internal fun HeroReleaseDates(extras: TmdbTitleExtras?) {
    if (extras == null) return
    val today = LocalDate.now()
    val locale = Locale.getDefault()
    val cinema = formatReleaseDay(extras.theatricalReleaseDate, today, locale)
    val home = formatReleaseDay(extras.digitalReleaseDate ?: extras.physicalReleaseDate, today, locale)
    val dates = listOfNotNull(
        cinema?.let { stringResource(R.string.hero_in_cinemas, it.second) },
        home?.let { (date, text) ->
            stringResource(if (date.isAfter(today)) R.string.hero_home_from else R.string.hero_home_since, text)
        }
    )
    if (dates.isEmpty()) return
    Text(
        text = dates.joinToString("  •  "),
        style = MaterialTheme.typography.labelLarge,
        color = NuvioTheme.extendedColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = NuvioTheme.spacing.xs)
    )
}

/** Extra facts, below the hero so its text block keeps its height. Nothing in it takes focus. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeroInfoSection(extras: TmdbTitleExtras?, title: String) {
    if (extras == null) return
    val tagline = extras.tagline?.takeIf { it.isNotBlank() }
    val facts = listOfNotNull(
        // JustWatch is the source of TMDB's providers and has to be named with them.
        extras.watchProviders.takeIf { it.isNotEmpty() }
            ?.let { stringResource(R.string.hero_watch_providers, it.joinToString(", ")) },
        shownOriginalTitle(extras, title),
        formatMoney(extras.budget)?.let { stringResource(R.string.hero_budget, it) },
        formatMoney(extras.revenue)?.let { stringResource(R.string.hero_revenue, it) }
    )
    if (tagline == null && facts.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.xxxl, vertical = NuvioTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        tagline?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = NuvioTheme.extendedColors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.6f)
            )
        }
        if (facts.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
            ) {
                facts.forEach { fact ->
                    Text(
                        text = fact,
                        style = MaterialTheme.typography.labelMedium,
                        color = NuvioTheme.extendedColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.xs)
                    )
                }
            }
        }
    }
}
