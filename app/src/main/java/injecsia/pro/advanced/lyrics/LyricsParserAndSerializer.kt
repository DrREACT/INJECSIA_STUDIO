package injecsia.pro.advanced.lyrics

import injecsia.pro.core.model.LyricsDocument
import injecsia.pro.core.model.LyricsFormatType
import injecsia.pro.core.model.LyricsLine
import injecsia.pro.core.model.LyricsWordToken
import java.util.Locale
import kotlin.math.abs

object LyricsParserAndSerializer {

    private val LRC_LINE_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val LRC_META_REGEX = Regex("""^\[(ti|ar|al|by|offset)\s*:\s*(.*)]$""", RegexOption.IGNORE_CASE)
    private val ENHANCED_WORD_REGEX = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val SRT_TIME_REGEX = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""",
    )
    private val VTT_TIME_REGEX = Regex(
        """(?:(\d{1,2}):)?(\d{2}):(\d{2})\.(\d{1,3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})\.(\d{1,3})""",
    )

    fun detectFormat(rawText: String, fileNameOrExt: String? = null): LyricsFormatType {
        val ext = fileNameOrExt?.substringAfterLast('.', "")?.trim()?.lowercase(Locale.US).orEmpty()
        val normalized = rawText.replace("\uFEFF", "").trim()
        if (ext == "srt" || SRT_TIME_REGEX.containsMatchIn(normalized)) return LyricsFormatType.SRT
        if (ext == "vtt" || normalized.startsWith("WEBVTT", ignoreCase = true) || VTT_TIME_REGEX.containsMatchIn(normalized)) {
            return LyricsFormatType.VTT
        }
        if (ENHANCED_WORD_REGEX.containsMatchIn(normalized) && LRC_LINE_TAG_REGEX.containsMatchIn(normalized)) {
            return LyricsFormatType.ENHANCED_LRC
        }
        if (ext == "lrc" || LRC_LINE_TAG_REGEX.containsMatchIn(normalized)) {
            return LyricsFormatType.LRC
        }
        return LyricsFormatType.TXT
    }

    fun parse(
        trackUri: String,
        rawText: String,
        formatHint: LyricsFormatType? = null,
        fileNameOrExt: String? = null,
        sourceLabel: String = "Lokal",
        fallbackTitle: String = "",
        fallbackArtist: String = "",
    ): LyricsDocument {
        val cleaned = rawText.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n')
        val detected = formatHint ?: detectFormat(cleaned, fileNameOrExt)

        return when (detected) {
            LyricsFormatType.LRC,
            LyricsFormatType.ENHANCED_LRC -> parseLrc(
                trackUri = trackUri,
                text = cleaned,
                sourceLabel = sourceLabel,
                fallbackTitle = fallbackTitle,
                fallbackArtist = fallbackArtist,
            )
            LyricsFormatType.SRT -> parseSrt(
                trackUri = trackUri,
                text = cleaned,
                sourceLabel = sourceLabel,
                fallbackTitle = fallbackTitle,
                fallbackArtist = fallbackArtist,
            )
            LyricsFormatType.VTT -> parseVtt(
                trackUri = trackUri,
                text = cleaned,
                sourceLabel = sourceLabel,
                fallbackTitle = fallbackTitle,
                fallbackArtist = fallbackArtist,
            )
            LyricsFormatType.TXT -> parsePlainText(
                trackUri = trackUri,
                text = cleaned,
                sourceLabel = sourceLabel,
                fallbackTitle = fallbackTitle,
                fallbackArtist = fallbackArtist,
            )
        }
    }

    private fun parseLrc(
        trackUri: String,
        text: String,
        sourceLabel: String,
        fallbackTitle: String,
        fallbackArtist: String,
    ): LyricsDocument {
        var title = fallbackTitle
        var artist = fallbackArtist
        var offsetMs = 0L
        val timedEntries = mutableListOf<LyricsLine>()
        var hasWordTiming = false

        val lines = text.lines()
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val metaMatch = LRC_META_REGEX.matchEntire(trimmed)
            if (metaMatch != null) {
                val key = metaMatch.groupValues[1].lowercase(Locale.US)
                val value = metaMatch.groupValues[2].trim()
                when (key) {
                    "ti" -> if (value.isNotEmpty()) title = value
                    "ar" -> if (value.isNotEmpty()) artist = value
                    "offset" -> offsetMs = value.toLongOrNull() ?: offsetMs
                }
                continue
            }

            val tags = LRC_LINE_TAG_REGEX.findAll(trimmed).toList()
            if (tags.isEmpty()) continue

            val lastEnd = tags.last().range.last + 1
            val payload = trimmed.substring(lastEnd).trim()
            val wordTokens = parseEnhancedWordTokens(payload)
            if (wordTokens.isNotEmpty()) {
                hasWordTiming = true
            }
            val displayLineText = if (wordTokens.isNotEmpty()) {
                wordTokens.joinToString("") { it.text }.trim()
            } else {
                payload
            }

            for (tag in tags) {
                val min = tag.groupValues[1].toLongOrNull() ?: 0L
                val sec = tag.groupValues[2].toLongOrNull() ?: 0L
                val fracStr = tag.groupValues[3]
                val ms = parseFractionMs(fracStr)
                val startMs = (min * 60_000L) + (sec * 1_000L) + ms
                timedEntries.add(
                    LyricsLine(
                        index = 0,
                        startMs = startMs,
                        endMs = null,
                        text = displayLineText,
                        words = wordTokens,
                        isTimed = true,
                    ),
                )
            }
        }

        if (timedEntries.isEmpty()) {
            return parsePlainText(trackUri, text, sourceLabel, title, artist)
        }

        val sorted = timedEntries
            .sortedBy { it.startMs }
            .mapIndexed { idx, item ->
                item.copy(index = idx)
            }
        val withEnds = sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.startMs
            line.copy(endMs = nextStart)
        }

        return LyricsDocument(
            trackUri = trackUri,
            title = title,
            artist = artist,
            sourceLabel = sourceLabel,
            format = if (hasWordTiming) LyricsFormatType.ENHANCED_LRC else LyricsFormatType.LRC,
            offsetMs = offsetMs,
            isSynchronized = true,
            hasWordTiming = hasWordTiming,
            lines = withEnds,
            rawContent = text,
        )
    }

    private fun parseEnhancedWordTokens(payload: String): List<LyricsWordToken> {
        val matches = ENHANCED_WORD_REGEX.findAll(payload).toList()
        if (matches.isEmpty()) return emptyList()

        val tokens = mutableListOf<LyricsWordToken>()
        for (i in matches.indices) {
            val match = matches[i]
            val min = match.groupValues[1].toLongOrNull() ?: 0L
            val sec = match.groupValues[2].toLongOrNull() ?: 0L
            val ms = parseFractionMs(match.groupValues[3])
            val startMs = (min * 60_000L) + (sec * 1_000L) + ms
            val textStart = match.range.last + 1
            val textEnd = matches.getOrNull(i + 1)?.range?.first ?: payload.length
            val wordText = payload.substring(textStart, textEnd)
            val nextTime = matches.getOrNull(i + 1)?.let { next ->
                val nm = next.groupValues[1].toLongOrNull() ?: 0L
                val ns = next.groupValues[2].toLongOrNull() ?: 0L
                val nms = parseFractionMs(next.groupValues[3])
                (nm * 60_000L) + (ns * 1_000L) + nms
            }
            if (wordText.isNotEmpty()) {
                tokens.add(LyricsWordToken(startMs = startMs, endMs = nextTime, text = wordText))
            }
        }
        return tokens
    }

    private fun parseSrt(
        trackUri: String,
        text: String,
        sourceLabel: String,
        fallbackTitle: String,
        fallbackArtist: String,
    ): LyricsDocument {
        val blocks = text.trim().split(Regex("""\n\s*\n"""))
        val parsed = mutableListOf<LyricsLine>()
        for (block in blocks) {
            val blockLines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (blockLines.isEmpty()) continue
            val timeLineIndex = blockLines.indexOfFirst { SRT_TIME_REGEX.containsMatchIn(it) }
            if (timeLineIndex < 0) continue
            val match = SRT_TIME_REGEX.find(blockLines[timeLineIndex]) ?: continue
            val startMs = hmsMs(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4],
            )
            val endMs = hmsMs(
                match.groupValues[5],
                match.groupValues[6],
                match.groupValues[7],
                match.groupValues[8],
            )
            val caption = blockLines.drop(timeLineIndex + 1)
                .joinToString("\n") { stripHtmlTags(it) }
                .trim()
            if (caption.isNotEmpty()) {
                parsed.add(
                    LyricsLine(
                        index = parsed.size,
                        startMs = startMs,
                        endMs = endMs,
                        text = caption,
                        isTimed = true,
                    ),
                )
            }
        }
        if (parsed.isEmpty()) {
            return parsePlainText(trackUri, text, sourceLabel, fallbackTitle, fallbackArtist)
        }
        return LyricsDocument(
            trackUri = trackUri,
            title = fallbackTitle,
            artist = fallbackArtist,
            sourceLabel = sourceLabel,
            format = LyricsFormatType.SRT,
            offsetMs = 0L,
            isSynchronized = true,
            hasWordTiming = false,
            lines = parsed.sortedBy { it.startMs }.mapIndexed { i, l -> l.copy(index = i) },
            rawContent = text,
        )
    }

    private fun parseVtt(
        trackUri: String,
        text: String,
        sourceLabel: String,
        fallbackTitle: String,
        fallbackArtist: String,
    ): LyricsDocument {
        val blocks = text.trim().split(Regex("""\n\s*\n"""))
        val parsed = mutableListOf<LyricsLine>()
        for (block in blocks) {
            val blockLines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (blockLines.isEmpty()) continue
            if (blockLines.first().startsWith("WEBVTT", ignoreCase = true) ||
                blockLines.first().startsWith("NOTE", ignoreCase = true)
            ) {
                continue
            }
            val timeLineIndex = blockLines.indexOfFirst { VTT_TIME_REGEX.containsMatchIn(it) }
            if (timeLineIndex < 0) continue
            val match = VTT_TIME_REGEX.find(blockLines[timeLineIndex]) ?: continue
            val startMs = hmsMs(
                match.groupValues[1].ifBlank { "0" },
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4],
            )
            val endMs = hmsMs(
                match.groupValues[5].ifBlank { "0" },
                match.groupValues[6],
                match.groupValues[7],
                match.groupValues[8],
            )
            val caption = blockLines.drop(timeLineIndex + 1)
                .joinToString("\n") { stripHtmlTags(it) }
                .trim()
            if (caption.isNotEmpty()) {
                parsed.add(
                    LyricsLine(
                        index = parsed.size,
                        startMs = startMs,
                        endMs = endMs,
                        text = caption,
                        isTimed = true,
                    ),
                )
            }
        }
        if (parsed.isEmpty()) {
            return parsePlainText(trackUri, text, sourceLabel, fallbackTitle, fallbackArtist)
        }
        return LyricsDocument(
            trackUri = trackUri,
            title = fallbackTitle,
            artist = fallbackArtist,
            sourceLabel = sourceLabel,
            format = LyricsFormatType.VTT,
            offsetMs = 0L,
            isSynchronized = true,
            hasWordTiming = false,
            lines = parsed.sortedBy { it.startMs }.mapIndexed { i, l -> l.copy(index = i) },
            rawContent = text,
        )
    }

    private fun parsePlainText(
        trackUri: String,
        text: String,
        sourceLabel: String,
        fallbackTitle: String,
        fallbackArtist: String,
    ): LyricsDocument {
        val lines = text.lines()
            .mapIndexed { idx, lineText ->
                LyricsLine(
                    index = idx,
                    startMs = 0L,
                    endMs = null,
                    text = lineText.trimEnd(),
                    isTimed = false,
                )
            }
            .filter { it.text.isNotBlank() }
            .mapIndexed { idx, item -> item.copy(index = idx) }

        return LyricsDocument(
            trackUri = trackUri,
            title = fallbackTitle,
            artist = fallbackArtist,
            sourceLabel = sourceLabel,
            format = LyricsFormatType.TXT,
            offsetMs = 0L,
            isSynchronized = false,
            hasWordTiming = false,
            lines = lines,
            rawContent = text,
        )
    }

    fun serialize(document: LyricsDocument, targetFormat: LyricsFormatType = document.format): String {
        return when (targetFormat) {
            LyricsFormatType.TXT -> document.lines.joinToString("\n") { it.text }
            LyricsFormatType.LRC,
            LyricsFormatType.ENHANCED_LRC -> buildString {
                if (document.title.isNotBlank()) appendLine("[ti:${document.title}]")
                if (document.artist.isNotBlank()) appendLine("[ar:${document.artist}]")
                if (document.offsetMs != 0L) appendLine("[offset:${document.offsetMs}]")
                document.lines.forEach { line ->
                    val tag = formatLrcTimestamp(line.startMs)
                    if (targetFormat == LyricsFormatType.ENHANCED_LRC && line.words.isNotEmpty()) {
                        val wordsPart = line.words.joinToString("") { word ->
                            "${formatEnhancedWordTimestamp(word.startMs)}${word.text}"
                        }
                        appendLine("$tag$wordsPart")
                    } else {
                        appendLine("$tag${line.text}")
                    }
                }
            }.trimEnd()
            LyricsFormatType.SRT -> buildString {
                document.lines.forEachIndexed { idx, line ->
                    val start = line.startMs.coerceAtLeast(0L)
                    val end = (line.endMs ?: (start + 3_000L)).coerceAtLeast(start + 300L)
                    appendLine(idx + 1)
                    appendLine("${formatSrtTimestamp(start)} --> ${formatSrtTimestamp(end)}")
                    appendLine(line.text)
                    appendLine()
                }
            }.trimEnd()
            LyricsFormatType.VTT -> buildString {
                appendLine("WEBVTT")
                appendLine()
                document.lines.forEach { line ->
                    val start = line.startMs.coerceAtLeast(0L)
                    val end = (line.endMs ?: (start + 3_000L)).coerceAtLeast(start + 300L)
                    appendLine("${formatVttTimestamp(start)} --> ${formatVttTimestamp(end)}")
                    appendLine(line.text)
                    appendLine()
                }
            }.trimEnd()
        }
    }

    fun formatLrcTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1_000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        val cs = (safe % 1_000L) / 10L
        return String.format(Locale.US, "[%02d:%02d.%02d]", min, sec, cs)
    }

    private fun formatEnhancedWordTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1_000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        val cs = (safe % 1_000L) / 10L
        return String.format(Locale.US, "<%02d:%02d.%02d>", min, sec, cs)
    }

    private fun formatSrtTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val rem = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, rem)
    }

    private fun formatVttTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3_600_000L
        val m = (safe % 3_600_000L) / 60_000L
        val s = (safe % 60_000L) / 1_000L
        val rem = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, rem)
    }

    private fun parseFractionMs(fracStr: String): Long {
        if (fracStr.isBlank()) return 0L
        val clean = fracStr.take(3)
        return when (clean.length) {
            1 -> (clean.toLongOrNull() ?: 0L) * 100L
            2 -> (clean.toLongOrNull() ?: 0L) * 10L
            else -> clean.toLongOrNull() ?: 0L
        }
    }

    private fun hmsMs(h: String, m: String, s: String, ms: String): Long {
        val hh = abs(h.toLongOrNull() ?: 0L)
        val mm = abs(m.toLongOrNull() ?: 0L)
        val ss = abs(s.toLongOrNull() ?: 0L)
        val rem = parseFractionMs(ms.padEnd(3, '0'))
        return (hh * 3_600_000L) + (mm * 60_000L) + (ss * 1_000L) + rem
    }

    private fun stripHtmlTags(line: String): String {
        return line.replace(Regex("""<[^>]*>"""), "")
    }
}
