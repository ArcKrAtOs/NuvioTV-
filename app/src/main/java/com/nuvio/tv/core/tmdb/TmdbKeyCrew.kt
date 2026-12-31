package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbCrewMember

private const val MAX_PER_ROLE = 2

/** Composer and cinematographer, at most two of each, paired with the role shown under the name. */
internal fun selectKeyCrew(crew: List<TmdbCrewMember>): List<Pair<TmdbCrewMember, String>> {
    fun pick(role: String, vararg jobs: String) = crew
        .filter { member -> member.id != null && jobs.any { it.equals(member.job, ignoreCase = true) } }
        .distinctBy { it.id }
        .take(MAX_PER_ROLE)
        .map { it to role }

    return pick("Composer", "Original Music Composer", "Composer") +
        pick("Cinematographer", "Director of Photography")
}
