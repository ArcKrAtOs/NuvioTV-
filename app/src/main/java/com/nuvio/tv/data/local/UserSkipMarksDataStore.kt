package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.ui.screens.player.UserSkipMarks
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Hand-made intro and ending marks, per profile, show and season. Kept on this device only. */
@Singleton
class UserSkipMarksDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    private fun store() = factory.get(profileManager.activeProfileId.value, FEATURE)

    private fun key(field: String, contentId: String, season: Int) =
        doublePreferencesKey("$field|$contentId|$season")

    suspend fun load(contentId: String, season: Int): UserSkipMarks? {
        val prefs: Preferences = store().data.first()
        return UserSkipMarks(
            introStartSec = prefs[key(INTRO_START, contentId, season)],
            introEndSec = prefs[key(INTRO_END, contentId, season)],
            endingBeforeEndSec = prefs[key(ENDING_BEFORE_END, contentId, season)]
        ).takeUnless { it.isEmpty }
    }

    /** Saving empty marks removes the season's entry. */
    suspend fun save(contentId: String, season: Int, marks: UserSkipMarks) {
        store().edit { prefs ->
            prefs.set(key(INTRO_START, contentId, season), marks.introStartSec)
            prefs.set(key(INTRO_END, contentId, season), marks.introEndSec)
            prefs.set(key(ENDING_BEFORE_END, contentId, season), marks.endingBeforeEndSec)
        }
    }

    private fun MutablePreferences.set(key: Preferences.Key<Double>, value: Double?) {
        if (value != null) this[key] = value else remove(key)
    }

    private companion object {
        const val FEATURE = "user_skip_marks"
        const val INTRO_START = "intro_start"
        const val INTRO_END = "intro_end"
        const val ENDING_BEFORE_END = "ending_before_end"
    }
}
