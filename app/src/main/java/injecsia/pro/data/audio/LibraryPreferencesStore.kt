package injecsia.pro.data.audio

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import injecsia.pro.core.model.AudioCategoryTab
import injecsia.pro.core.model.AudioSortField
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.LibraryViewMode
import injecsia.pro.core.model.SortDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.libraryPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "injecsia_library_prefs",
)

class LibraryPreferencesStore(context: Context) {

    private val dataStore = context.applicationContext.libraryPrefsDataStore

    val viewModeFlow: Flow<LibraryViewMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_VIEW_MODE]
        runCatching { raw?.let(LibraryViewMode::valueOf) }.getOrNull() ?: LibraryViewMode.LIST
    }

    val historyRetentionDaysFlow: Flow<Int> = dataStore.data.map { prefs ->
        prefs[KEY_HISTORY_RETENTION_DAYS] ?: DEFAULT_RETENTION_DAYS
    }

    val categorySortsFlow: Flow<Map<AudioCategoryTab, AudioSortOption>> = dataStore.data.map { prefs ->
        AudioCategoryTab.entries.associateWith { tab ->
            val fieldRaw = prefs[sortFieldKey(tab)]
            val dirRaw = prefs[sortDirKey(tab)]
            val defaultSort = defaultSortFor(tab)
            val field = runCatching { fieldRaw?.let(AudioSortField::valueOf) }.getOrNull()
                ?: defaultSort.field
            val dir = runCatching { dirRaw?.let(SortDirection::valueOf) }.getOrNull()
                ?: defaultSort.direction
            AudioSortOption(field = field, direction = dir)
        }
    }

    suspend fun setViewMode(mode: LibraryViewMode) {
        dataStore.edit { prefs ->
            prefs[KEY_VIEW_MODE] = mode.name
        }
    }

    suspend fun setCategorySort(category: AudioCategoryTab, option: AudioSortOption) {
        dataStore.edit { prefs ->
            prefs[sortFieldKey(category)] = option.field.name
            prefs[sortDirKey(category)] = option.direction.name
        }
    }

    suspend fun setHistoryRetentionDays(days: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_HISTORY_RETENTION_DAYS] = days.coerceIn(7, 3650)
        }
    }

    companion object {
        const val DEFAULT_RETENTION_DAYS = 90
        private val KEY_VIEW_MODE = stringPreferencesKey("library_view_mode")
        private val KEY_HISTORY_RETENTION_DAYS = intPreferencesKey("history_retention_days")

        private fun sortFieldKey(tab: AudioCategoryTab): Preferences.Key<String> =
            stringPreferencesKey("sort_field_${tab.name.lowercase()}")

        private fun sortDirKey(tab: AudioCategoryTab): Preferences.Key<String> =
            stringPreferencesKey("sort_dir_${tab.name.lowercase()}")

        fun defaultSortFor(tab: AudioCategoryTab): AudioSortOption {
            return when (tab) {
                AudioCategoryTab.RECENTLY_PLAYED ->
                    AudioSortOption(AudioSortField.LAST_PLAYED, SortDirection.DESCENDING)
                AudioCategoryTab.MOST_PLAYED ->
                    AudioSortOption(AudioSortField.PLAY_COUNT, SortDirection.DESCENDING)
                AudioCategoryTab.LEAST_PLAYED ->
                    AudioSortOption(AudioSortField.PLAY_COUNT, SortDirection.ASCENDING)
                AudioCategoryTab.RECENTLY_ADDED ->
                    AudioSortOption(AudioSortField.DATE_ADDED, SortDirection.DESCENDING)
                else ->
                    AudioSortOption(AudioSortField.TITLE, SortDirection.ASCENDING)
            }
        }
    }
}
