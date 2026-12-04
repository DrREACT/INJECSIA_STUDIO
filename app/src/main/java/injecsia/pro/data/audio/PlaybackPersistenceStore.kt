package injecsia.pro.data.audio

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.RepeatModeState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.audioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "injecsia_audio_state",
)

data class PersistedPlaybackState(
    val queue: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val positionMillis: Long = 0L,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val shuffleEnabled: Boolean = false,
)

class PlaybackPersistenceStore(context: Context) {

    private val appContext = context.applicationContext
    private val dataStore = appContext.audioDataStore

    val safTreeUrisFlow: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[KEY_SAF_TREE_URIS] ?: emptySet()
    }

    suspend fun getSafTreeUris(): Set<String> {
        return dataStore.data.first()[KEY_SAF_TREE_URIS] ?: emptySet()
    }

    suspend fun addSafTreeUri(uri: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_SAF_TREE_URIS] ?: emptySet()
            prefs[KEY_SAF_TREE_URIS] = current + uri
        }
    }

    suspend fun removeSafTreeUri(uri: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_SAF_TREE_URIS] ?: emptySet()
            prefs[KEY_SAF_TREE_URIS] = current - uri
        }
    }

    suspend fun savePlaybackSnapshot(
        queue: List<AudioTrack>,
        currentIndex: Int,
        positionMillis: Long,
        repeatMode: RepeatModeState,
        shuffleEnabled: Boolean,
    ) {
        val serializedQueue = serializeTracks(queue)
        dataStore.edit { prefs ->
            prefs[KEY_QUEUE_JSON] = serializedQueue
            prefs[KEY_CURRENT_INDEX] = currentIndex
            prefs[KEY_POSITION_MILLIS] = positionMillis.coerceAtLeast(0L)
            prefs[KEY_REPEAT_MODE] = repeatMode.name
            prefs[KEY_SHUFFLE_ENABLED] = shuffleEnabled
        }
    }

    suspend fun savePositionOnly(currentIndex: Int, positionMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_CURRENT_INDEX] = currentIndex
            prefs[KEY_POSITION_MILLIS] = positionMillis.coerceAtLeast(0L)
        }
    }

    suspend fun loadPlaybackSnapshot(): PersistedPlaybackState {
        val prefs = dataStore.data.first()
        val queue = deserializeTracks(prefs[KEY_QUEUE_JSON].orEmpty())
        val index = prefs[KEY_CURRENT_INDEX] ?: -1
        val position = prefs[KEY_POSITION_MILLIS] ?: 0L
        val repeatMode = prefs[KEY_REPEAT_MODE]
            ?.let { raw -> runCatching { RepeatModeState.valueOf(raw) }.getOrNull() }
            ?: RepeatModeState.OFF
        val shuffle = prefs[KEY_SHUFFLE_ENABLED] ?: false
        return PersistedPlaybackState(
            queue = queue,
            currentIndex = if (index in queue.indices) index else -1,
            positionMillis = position.coerceAtLeast(0L),
            repeatMode = repeatMode,
            shuffleEnabled = shuffle,
        )
    }

    internal fun serializeTracks(tracks: List<AudioTrack>): String {
        val array = JSONArray()
        tracks.forEach { track ->
            val obj = JSONObject()
                .put("id", track.id)
                .put("contentUri", track.contentUri)
                .put("title", track.title)
                .put("artist", track.artist)
                .put("album", track.album)
                .put("albumArtist", track.albumArtist)
                .put("genre", track.genre)
                .put("durationMillis", track.durationMillis)
                .put("fileSizeBytes", track.fileSizeBytes)
                .put("mimeType", track.mimeType)
                .put("displayName", track.displayName)
                .put("dateAddedSeconds", track.dateAddedSeconds)
                .put("trackNumber", track.trackNumber)
                .put("folderName", track.folderName)
                .put("folderKey", track.folderKey)
                .put("albumId", track.albumId ?: -1L)
                .put("sourceType", track.sourceType.name)
                .put("sourceRootUri", track.sourceRootUri ?: "")
                .put("composer", track.composer)
                .put("year", track.year)
            array.put(obj)
        }
        return array.toString()
    }

    internal fun deserializeTracks(rawJson: String): List<AudioTrack> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(rawJson)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uri = obj.optString("contentUri")
                    if (uri.isBlank()) continue
                    val albumIdRaw = obj.optLong("albumId", -1L)
                    val sourceRoot = obj.optString("sourceRootUri").takeIf { it.isNotBlank() }
                    val sourceType = runCatching {
                        AudioSourceType.valueOf(obj.optString("sourceType", AudioSourceType.MEDIA_STORE.name))
                    }.getOrDefault(AudioSourceType.MEDIA_STORE)

                    add(
                        AudioTrack(
                            id = obj.optString("id", uri),
                            contentUri = uri,
                            title = obj.optString("title"),
                            artist = obj.optString("artist"),
                            album = obj.optString("album"),
                            albumArtist = obj.optString("albumArtist"),
                            genre = obj.optString("genre"),
                            durationMillis = obj.optLong("durationMillis", 0L),
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                            mimeType = obj.optString("mimeType"),
                            displayName = obj.optString("displayName"),
                            dateAddedSeconds = obj.optLong("dateAddedSeconds", 0L),
                            trackNumber = obj.optInt("trackNumber", 0),
                            folderName = obj.optString("folderName"),
                            folderKey = obj.optString("folderKey"),
                            albumId = albumIdRaw.takeIf { it >= 0L },
                            sourceType = sourceType,
                            sourceRootUri = sourceRoot,
                            composer = obj.optString("composer", ""),
                            year = obj.optInt("year", 0),
                        ),
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private companion object {
        val KEY_SAF_TREE_URIS = stringSetPreferencesKey("saf_tree_uris")
        val KEY_QUEUE_JSON = stringPreferencesKey("queue_json")
        val KEY_CURRENT_INDEX = intPreferencesKey("current_index")
        val KEY_POSITION_MILLIS = longPreferencesKey("position_millis")
        val KEY_REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val KEY_SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
    }
}
