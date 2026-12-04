package injecsia.pro.advanced.cue

import injecsia.pro.core.model.CueSheetDocument
import injecsia.pro.core.model.CueTrackEntry
import java.util.Locale
import kotlin.math.roundToLong

object CueParserAndSerializer {

    private val REM_GENRE_REGEX = Regex("""^REM\s+GENRE\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val REM_DATE_REGEX = Regex("""^REM\s+DATE\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val FILE_REGEX = Regex("""^FILE\s+"?([^"]+)"?\s+(\S+)$""", RegexOption.IGNORE_CASE)
    private val TRACK_REGEX = Regex("""^TRACK\s+(\d+)\s+(\S+)$""", RegexOption.IGNORE_CASE)
    private val INDEX_REGEX = Regex("""^INDEX\s+(\d+)\s+(\d+):(\d+):(\d+)$""", RegexOption.IGNORE_CASE)
    private val PREGAP_REGEX = Regex("""^PREGAP\s+(\d+):(\d+):(\d+)$""", RegexOption.IGNORE_CASE)
    private val POSTGAP_REGEX = Regex("""^POSTGAP\s+(\d+):(\d+):(\d+)$""", RegexOption.IGNORE_CASE)
    private val TITLE_REGEX = Regex("""^TITLE\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val PERFORMER_REGEX = Regex("""^PERFORMER\s+(.+)$""", RegexOption.IGNORE_CASE)

    fun parse(
        sourceUri: String,
        displayName: String,
        rawText: String,
        audioDurationMs: Long = 0L,
        resolvedAudioFileUri: String? = null,
    ): CueSheetDocument {
        var sheetTitle = displayName.substringBeforeLast('.')
        var sheetPerformer = "Naməlum ifaçı"
        var genre = ""
        var date = ""
        var primaryFileRef = ""

        data class MutableCueTrack(
            val trackNumber: Int,
            var title: String = "Trek $trackNumber",
            var performer: String = "",
            var fileName: String = "",
            var trackType: String = "AUDIO",
            var index00Ms: Long? = null,
            var index01Ms: Long? = null,
            var pregapMs: Long? = null,
            var postgapMs: Long? = null,
        )

        val tracks = mutableListOf<MutableCueTrack>()
        var currentFile = ""
        var currentTrack: MutableCueTrack? = null

        val lines = rawText.replace("\uFEFF", "").replace("\r\n", "\n").lines()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            REM_GENRE_REGEX.matchEntire(line)?.let {
                genre = unquote(it.groupValues[1])
                continue
            }
            REM_DATE_REGEX.matchEntire(line)?.let {
                date = unquote(it.groupValues[1])
                continue
            }
            FILE_REGEX.matchEntire(line)?.let {
                currentFile = unquote(it.groupValues[1])
                if (primaryFileRef.isBlank()) primaryFileRef = currentFile
                continue
            }
            TRACK_REGEX.matchEntire(line)?.let {
                currentTrack?.let { prev -> tracks.add(prev) }
                val num = it.groupValues[1].toIntOrNull() ?: (tracks.size + 1)
                currentTrack = MutableCueTrack(
                    trackNumber = num,
                    fileName = currentFile,
                    trackType = it.groupValues[2].uppercase(Locale.US),
                )
                continue
            }
            TITLE_REGEX.matchEntire(line)?.let {
                val value = unquote(it.groupValues[1])
                val active = currentTrack
                if (active == null) {
                    sheetTitle = value
                } else {
                    active.title = value
                }
                continue
            }
            PERFORMER_REGEX.matchEntire(line)?.let {
                val value = unquote(it.groupValues[1])
                val active = currentTrack
                if (active == null) {
                    sheetPerformer = value
                } else {
                    active.performer = value
                }
                continue
            }
            INDEX_REGEX.matchEntire(line)?.let {
                val active = currentTrack ?: continue
                val idxNum = it.groupValues[1].toIntOrNull() ?: 1
                val ms = cueTimeToMillis(
                    it.groupValues[2].toLongOrNull() ?: 0L,
                    it.groupValues[3].toLongOrNull() ?: 0L,
                    it.groupValues[4].toLongOrNull() ?: 0L,
                )
                if (idxNum == 0) {
                    active.index00Ms = ms
                } else if (idxNum == 1) {
                    active.index01Ms = ms
                }
                continue
            }
            PREGAP_REGEX.matchEntire(line)?.let {
                currentTrack?.pregapMs = cueTimeToMillis(
                    it.groupValues[1].toLongOrNull() ?: 0L,
                    it.groupValues[2].toLongOrNull() ?: 0L,
                    it.groupValues[3].toLongOrNull() ?: 0L,
                )
                continue
            }
            POSTGAP_REGEX.matchEntire(line)?.let {
                currentTrack?.postgapMs = cueTimeToMillis(
                    it.groupValues[1].toLongOrNull() ?: 0L,
                    it.groupValues[2].toLongOrNull() ?: 0L,
                    it.groupValues[3].toLongOrNull() ?: 0L,
                )
                continue
            }
        }
        currentTrack?.let { tracks.add(it) }

        val sortedRaw = tracks.sortedBy { it.trackNumber }
        val finalized = sortedRaw.mapIndexed { idx, item ->
            val start = item.index01Ms ?: item.index00Ms ?: 0L
            val nextTrack = sortedRaw.getOrNull(idx + 1)
            val end = if (nextTrack != null && nextTrack.fileName == item.fileName) {
                nextTrack.index00Ms ?: nextTrack.index01Ms
            } else {
                audioDurationMs.takeIf { it > start }
            }
            CueTrackEntry(
                trackNumber = item.trackNumber,
                title = item.title,
                performer = item.performer.ifBlank { sheetPerformer },
                album = sheetTitle,
                fileName = item.fileName.ifBlank { primaryFileRef },
                trackType = item.trackType,
                index00Ms = item.index00Ms,
                index01Ms = start,
                pregapMs = item.pregapMs,
                postgapMs = item.postgapMs,
                endMs = end?.coerceAtLeast(start),
            )
        }

        return CueSheetDocument(
            sourceUri = sourceUri,
            displayName = displayName,
            title = sheetTitle,
            performer = sheetPerformer,
            genre = genre,
            date = date,
            audioFileReference = primaryFileRef,
            audioFileUri = resolvedAudioFileUri,
            audioDurationMs = audioDurationMs,
            tracks = finalized,
        )
    }

    fun recomputeTrackBoundaries(
        tracks: List<CueTrackEntry>,
        audioDurationMs: Long,
        albumTitle: String,
        albumPerformer: String,
        fileRef: String,
    ): List<CueTrackEntry> {
        val sorted = tracks.sortedBy { it.index01Ms }
        return sorted.mapIndexed { idx, entry ->
            val next = sorted.getOrNull(idx + 1)
            val end = if (next != null) {
                next.index00Ms ?: next.index01Ms
            } else {
                audioDurationMs.takeIf { it > entry.index01Ms }
            }
            entry.copy(
                trackNumber = idx + 1,
                album = albumTitle,
                performer = entry.performer.ifBlank { albumPerformer },
                fileName = entry.fileName.ifBlank { fileRef },
                endMs = end?.coerceAtLeast(entry.index01Ms),
            )
        }
    }

    fun serialize(doc: CueSheetDocument): String {
        return buildString {
            if (doc.genre.isNotBlank()) appendLine("""REM GENRE "${doc.genre}"""")
            if (doc.date.isNotBlank()) appendLine("""REM DATE ${doc.date}""")
            if (doc.performer.isNotBlank()) appendLine("""PERFORMER "${doc.performer}"""")
            if (doc.title.isNotBlank()) appendLine("""TITLE "${doc.title}"""")
            val fileRef = doc.audioFileReference.ifBlank { "audio.flac" }
            val fileType = when {
                fileRef.endsWith(".mp3", ignoreCase = true) -> "MP3"
                else -> "WAVE"
            }
            appendLine("""FILE "$fileRef" $fileType""")
            doc.tracks.forEach { track ->
                appendLine(String.format(Locale.US, "  TRACK %02d %s", track.trackNumber, track.trackType.ifBlank { "AUDIO" }))
                appendLine("""    TITLE "${track.title}"""")
                if (track.performer.isNotBlank()) {
                    appendLine("""    PERFORMER "${track.performer}"""")
                }
                track.pregapMs?.let { appendLine("    PREGAP ${millisToCueTime(it)}") }
                track.index00Ms?.let { appendLine("    INDEX 00 ${millisToCueTime(it)}") }
                appendLine("    INDEX 01 ${millisToCueTime(track.index01Ms)}")
                track.postgapMs?.let { appendLine("    POSTGAP ${millisToCueTime(it)}") }
            }
        }.trimEnd()
    }

    fun cueTimeToMillis(minutes: Long, seconds: Long, frames: Long): Long {
        val frameMs = (frames.coerceIn(0L, 74L) * 1000.0 / 75.0).roundToLong()
        return (minutes.coerceAtLeast(0L) * 60_000L) +
            (seconds.coerceIn(0L, 59L) * 1_000L) +
            frameMs
    }

    fun millisToCueTime(millis: Long): String {
        val safe = millis.coerceAtLeast(0L)
        val totalSeconds = safe / 1_000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val frames = (((safe % 1_000L) * 75.0) / 1000.0).roundToLong().coerceIn(0L, 74L)
        return String.format(Locale.US, "%02d:%02d:%02d", minutes, seconds, frames)
    }

    private fun unquote(raw: String): String {
        return raw.trim().removePrefix("\"").removeSuffix("\"").trim()
    }
}
