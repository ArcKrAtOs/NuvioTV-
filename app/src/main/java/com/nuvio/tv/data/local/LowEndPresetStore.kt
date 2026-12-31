package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** What the low-end preset changes, as it was before the preset was switched on. */
data class LowEndPresetSnapshot(
    val posterExpand: Boolean,
    val posterTrailer: Boolean,
    val posterTrailerMuted: Boolean,
    val seasonPosters: Boolean,
    val rgb565: Boolean
) {
    fun encode(): String =
        listOf(posterExpand, posterTrailer, posterTrailerMuted, seasonPosters, rgb565).joinToString(",")

    companion object {
        fun decode(value: String?): LowEndPresetSnapshot? {
            val parts = value?.split(",")?.map { it.toBooleanStrictOrNull() ?: return null } ?: return null
            if (parts.size != 5) return null
            return LowEndPresetSnapshot(parts[0], parts[1], parts[2], parts[3], parts[4])
        }
    }
}

/** A stored snapshot means the preset is on for this profile. */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class LowEndPresetStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    private val key = stringPreferencesKey("previous_settings")

    private fun store() = factory.get(profileManager.activeProfileId.value, FEATURE)

    val snapshot: Flow<LowEndPresetSnapshot?> = profileManager.activeProfileId.flatMapLatest { profileId ->
        factory.get(profileId, FEATURE).data.map { LowEndPresetSnapshot.decode(it[key]) }
    }

    suspend fun save(snapshot: LowEndPresetSnapshot) {
        store().edit { it[key] = snapshot.encode() }
    }

    suspend fun clear() {
        store().edit { it.remove(key) }
    }

    private companion object {
        const val FEATURE = "low_end_preset"
    }
}
