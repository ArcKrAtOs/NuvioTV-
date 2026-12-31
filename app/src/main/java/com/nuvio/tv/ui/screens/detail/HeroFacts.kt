@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.tmdb.TmdbTitleExtras
import com.nuvio.tv.ui.theme.NuvioTheme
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

@Composable
internal fun HeroTagline(tagline: String?) {
    if (tagline.isNullOrBlank()) return
    Text(
        text = tagline,
        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
        color = NuvioTheme.extendedColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(0.6f).padding(bottom = NuvioTheme.spacing.sm)
    )
}

@Composable
internal fun HeroFacts(extras: TmdbTitleExtras?, title: String) {
    if (extras == null) return
    val facts = listOfNotNull(
        extras.originalTitle?.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) },
        extras.voteCount?.takeIf { it > 0 }?.let { stringResource(R.string.hero_vote_count, it) },
        formatMoney(extras.budget)?.let { stringResource(R.string.hero_budget, it) },
        formatMoney(extras.revenue)?.let { stringResource(R.string.hero_revenue, it) }
    )
    // JustWatch is the source of TMDB's providers and has to be named with them.
    val providers = extras.watchProviders.takeIf { it.isNotEmpty() }
        ?.let { stringResource(R.string.hero_watch_providers, it.joinToString(", ")) }
    providers?.let { HeroFactLine(it) }
    if (facts.isNotEmpty()) HeroFactLine(facts.joinToString("  •  "))
}

@Composable
private fun HeroFactLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = NuvioTheme.extendedColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(0.6f).padding(top = NuvioTheme.spacing.xs)
    )
}
