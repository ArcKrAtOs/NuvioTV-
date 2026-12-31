package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.ui.screens.player.CachedChapters
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Chapters of titles already played, per profile, on this device only. */
@Singleton
class ChapterCacheStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    private fun store() = factory.get(profileManager.activeProfileId.value, FEATURE)

    suspend fun load(key: String): CachedChapters? =
        CachedChapters.decode(store().data.first()[stringPreferencesKey(key)])

    suspend fun save(key: String, chapters: CachedChapters) {
        store().edit { prefs ->
            val name = stringPreferencesKey(key)
            // Old entries make way once the file is full; which ones does not matter much.
            if (name !in prefs.asMap() && prefs.asMap().size >= MAX_ENTRIES) {
                prefs.asMap().keys.firstOrNull()?.let { prefs.remove(it) }
            }
            prefs[name] = chapters.encode()
        }
    }

    private companion object {
        const val FEATURE = "chapter_cache"
        const val MAX_ENTRIES = 300
    }
}
