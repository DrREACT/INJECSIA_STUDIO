package injecsia.pro.data.audio

import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.PlaylistImportReport
import injecsia.pro.core.model.PlaylistTrackEntry
import injecsia.pro.data.local.PlaylistTrackEntity
import java.net.URI
import java.util.Locale

data class ParsedM3uEntry(
    val rawLocation: String,
    val titleHint: String,
    val artistHint: String,
    val durationMillisHint: Long,
)

data class ParsedM3uDocument(
    val playlistNameHint: String?,
    val entries: List<ParsedM3uEntry>,
)

object M3uPlaylistCodec {

    private const val MAX_ENTRIES = 10_000
    private const val MAX_LINE_LENGTH = 2048

    fun exportM3uContent(
        playlistName: String,
        entries: List<PlaylistTrackEntry>,
    ): String {
        val sb = StringBuilder()
        sb.append("#EXTM3U\n")
        val cleanName = sanitizeText(playlistName).ifBlank { "Playlist" }
        sb.append("#PLAYLIST:").append(cleanName).append('\n')

        for (entry in entries) {
            val durationMs = entry.track?.durationMillis ?: entry.durationMillisSnapshot
            val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else -1
            val artist = sanitizeText(entry.track?.artist ?: entry.artistSnapshot)
            val title = sanitizeText(entry.track?.title ?: entry.titleSnapshot).ifBlank {
                sanitizeText(entry.displayNameSnapshot)
            }
            val label = if (artist.isNotBlank()) "$artist - $title" else title
            sb.append("#EXTINF:").append(durationSec).append(',').append(label).append('\n')
            sb.append(entry.trackUri.replace('\n', ' ').replace('\r', ' ')).append('\n')
        }
        return sb.toString()
    }

    fun parseM3uLines(lines: List<String>): ParsedM3uDocument {
        var playlistNameHint: String? = null
        val entries = mutableListOf<ParsedM3uEntry>()

        var pendingDurationMs = 0L
        var pendingArtist = ""
        var pendingTitle = ""

        for (rawLine in lines) {
            if (entries.size >= MAX_ENTRIES) break
            val line = rawLine.trim().take(MAX_LINE_LENGTH)
            if (line.isEmpty()) continue

            if (line.startsWith("#")) {
                when {
                    line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                        val candidate = sanitizeText(line.substringAfter(':', "").trim())
                        if (candidate.isNotBlank()) playlistNameHint = candidate
                    }
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val payload = line.substringAfter(':', "")
                        val commaIdx = payload.indexOf(',')
                        val durPart = if (commaIdx >= 0) payload.substring(0, commaIdx) else payload
                        val sec = durPart.trim().toLongOrNull() ?: 0L
                        pendingDurationMs = if (sec > 0L) sec * 1000L else 0L

                        val label = if (commaIdx >= 0) {
                            sanitizeText(payload.substring(commaIdx + 1))
                        } else {
                            ""
                        }
                        if (label.contains(" - ")) {
                            pendingArtist = label.substringBefore(" - ").trim()
                            pendingTitle = label.substringAfter(" - ").trim()
                        } else {
                            pendingArtist = ""
                            pendingTitle = label
                        }
                    }
                }
                continue
            }

            if (!isSafeLocation(line)) {
                pendingDurationMs = 0L
                pendingArtist = ""
                pendingTitle = ""
                continue
            }

            entries.add(
                ParsedM3uEntry(
                    rawLocation = line,
                    titleHint = pendingTitle.ifBlank { extractFileName(line).substringBeforeLast('.') },
                    artistHint = pendingArtist,
                    durationMillisHint = pendingDurationMs,
                ),
            )
            pendingDurationMs = 0L
            pendingArtist = ""
            pendingTitle = ""
        }

        return ParsedM3uDocument(
            playlistNameHint = playlistNameHint,
            entries = entries,
        )
    }

    fun matchAndBuildEntities(
        playlistId: Long,
        parsedEntries: List<ParsedM3uEntry>,
        libraryTracks: List<AudioTrack>,
        nowMillis: Long,
    ): Pair<List<PlaylistTrackEntity>, PlaylistImportReport> {
        val byUri = libraryTracks.associateBy { it.contentUri }
        val byFileName = libraryTracks.groupBy { it.displayName.lowercase(Locale.US) }
        val byTitleArtist = libraryTracks.groupBy {
            "${it.title.trim().lowercase(Locale.US)}|${it.artist.trim().lowercase(Locale.US)}"
        }

        var matchedCount = 0
        var relinkedCount = 0
        var unavailableCount = 0

        val entities = parsedEntries.mapIndexed { idx, entry ->
            val directMatch = byUri[entry.rawLocation]
            val fileName = extractFileName(entry.rawLocation).lowercase(Locale.US)
            val fileMatch = if (directMatch == null && fileName.isNotBlank()) {
                byFileName[fileName]?.firstOrNull()
            } else {
                null
            }
            val tagKey = "${entry.titleHint.trim().lowercase(Locale.US)}|${entry.artistHint.trim().lowercase(Locale.US)}"
            val tagMatch = if (directMatch == null && fileMatch == null && entry.titleHint.isNotBlank()) {
                byTitleArtist[tagKey]?.firstOrNull()
            } else {
                null
            }

            val resolved = directMatch ?: fileMatch ?: tagMatch
            when {
                directMatch != null -> matchedCount++
                resolved != null -> {
                    matchedCount++
                    relinkedCount++
                }
                else -> unavailableCount++
            }

            PlaylistTrackEntity(
                playlistId = playlistId,
                trackUri = resolved?.contentUri ?: entry.rawLocation,
                position = idx,
                titleSnapshot = resolved?.title ?: entry.titleHint.ifBlank { extractFileName(entry.rawLocation) },
                artistSnapshot = resolved?.artist ?: entry.artistHint.ifBlank { "Naməlum ifaçı" },
                albumSnapshot = resolved?.album ?: "Naməlum albom",
                durationMillisSnapshot = resolved?.durationMillis ?: entry.durationMillisHint,
                displayNameSnapshot = resolved?.displayName ?: extractFileName(entry.rawLocation),
                addedAtMillis = nowMillis,
            )
        }

        val report = PlaylistImportReport(
            importedPlaylistId = playlistId,
            playlistName = "",
            totalEntries = parsedEntries.size,
            matchedCount = matchedCount,
            relinkedCount = relinkedCount,
            unavailableCount = unavailableCount,
        )
        return entities to report
    }

    internal fun isSafeLocation(location: String): Boolean {
        if (location.isBlank() || location.length > MAX_LINE_LENGTH) return false
        val lower = location.lowercase(Locale.US)
        if (lower.startsWith("javascript:") ||
            lower.startsWith("data:") ||
            lower.startsWith("vbscript:")
        ) {
            return false
        }
        if (location.contains('\u0000')) return false
        if (lower.contains("../") || lower.contains("..\\")) return false
        return true
    }

    internal fun extractFileName(location: String): String {
        val decoded = runCatching { URI.create(location).path }.getOrNull() ?: location
        val normalized = decoded.replace('\\', '/')
        val last = normalized.substringAfterLast('/')
        return last.substringAfterLast(':').ifBlank { location.take(80) }
    }

    private fun sanitizeText(input: String): String {
        return buildString(input.length) {
            for (ch in input) {
                if (ch >= ' ' && ch != '\u007F') append(ch)
            }
        }.trim()
    }
}
