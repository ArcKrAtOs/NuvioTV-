package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.ui.screens.player.PlayerButtonLayout
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** The player buttons as the user arranged them, per profile, on this device only. */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerButtonLayoutStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    private val key = stringPreferencesKey("layout")

    val layout: Flow<PlayerButtonLayout> = profileManager.activeProfileId.flatMapLatest { profileId ->
        factory.get(profileId, FEATURE).data.map { PlayerButtonLayout.decode(it[key]) }
    }

    private val originalStyleKey = booleanPreferencesKey("original_style")

    /** Nuvio's own plain buttons instead of the filled, outlined discs. */
    val originalStyle: Flow<Boolean> = profileManager.activeProfileId.flatMapLatest { profileId ->
        factory.get(profileId, FEATURE).data.map { it[originalStyleKey] ?: false }
    }

    suspend fun toggleOriginalStyle() {
        factory.get(profileManager.activeProfileId.value, FEATURE).edit { prefs ->
            prefs[originalStyleKey] = !(prefs[originalStyleKey] ?: false)
        }
    }

    suspend fun update(change: (PlayerButtonLayout) -> PlayerButtonLayout) {
        factory.get(profileManager.activeProfileId.value, FEATURE).edit { prefs ->
            prefs[key] = change(PlayerButtonLayout.decode(prefs[key])).encode()
        }
    }

    suspend fun reset() {
        factory.get(profileManager.activeProfileId.value, FEATURE).edit { it.remove(key) }
    }

    private companion object {
        const val FEATURE = "player_buttons"
    }
}
