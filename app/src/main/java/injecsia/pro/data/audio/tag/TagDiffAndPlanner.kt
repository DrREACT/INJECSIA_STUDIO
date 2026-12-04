package injecsia.pro.data.audio.tag

import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.BatchFieldEdit
import injecsia.pro.core.model.BatchFieldMode
import injecsia.pro.core.model.BatchFileResultStatus
import injecsia.pro.core.model.BatchTrackPlan
import injecsia.pro.core.model.CoverArtCandidate
import injecsia.pro.core.model.CoverArtSourceType
import injecsia.pro.core.model.FieldDiffItem
import injecsia.pro.core.model.FormatSupportProfile
import injecsia.pro.core.model.TagField
import java.util.Locale

object TagDiffAndPlanner {

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp")

    fun extractFieldsFromPropertyMap(rawMap: Map<String, List<String>>): Map<TagField, String> {
        val result = linkedMapOf<TagField, String>()
        val normalized = HashMap<String, List<String>>(rawMap.size)
        for ((k, v) in rawMap) {
            normalized[k.uppercase(Locale.US)] = v
        }

        fun firstOf(vararg keys: String): String {
            for (key in keys) {
                val values = normalized[key.uppercase(Locale.US)]
                val joined = values?.filter { it.isNotBlank() }?.joinToString("; ")
                if (!joined.isNullOrBlank()) return joined
            }
            return ""
        }

        val trackRaw = firstOf("TRACKNUMBER", "TRACK", "TRCK")
        val (trackNum, trackTotalFromSlash) = splitSlashNumber(trackRaw)
        val totalTracks = firstOf("TOTALTRACKS", "TRACKTOTAL").ifBlank { trackTotalFromSlash }

        val discRaw = firstOf("DISCNUMBER", "DISC", "TPOS")
        val (discNum, discTotalFromSlash) = splitSlashNumber(discRaw)
        val totalDiscs = firstOf("TOTALDISCS", "DISCTOTAL").ifBlank { discTotalFromSlash }

        val dateRaw = firstOf("DATE", "RELEASEDATE", "YEAR", "TDRC", "TYER")
        val yearOnly = dateRaw.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()

        result[TagField.TITLE] = firstOf("TITLE", "TIT2")
        result[TagField.ARTIST] = firstOf("ARTIST", "TPE1")
        result[TagField.ALBUM] = firstOf("ALBUM", "TALB")
        result[TagField.ALBUM_ARTIST] = firstOf("ALBUMARTIST", "ALBUM ARTIST", "TPE2")
        result[TagField.GENRE] = firstOf("GENRE", "TCON")
        result[TagField.COMPOSER] = firstOf("COMPOSER", "TCOM")
        result[TagField.CONDUCTOR] = firstOf("CONDUCTOR", "TPE3")
        result[TagField.YEAR] = yearOnly
        result[TagField.RELEASE_DATE] = dateRaw
        result[TagField.TRACK_NUMBER] = trackNum
        result[TagField.TOTAL_TRACKS] = totalTracks
        result[TagField.DISC_NUMBER] = discNum
        result[TagField.TOTAL_DISCS] = totalDiscs
        result[TagField.COMMENT] = firstOf("COMMENT", "COMMENTS", "COMM")
        result[TagField.DESCRIPTION] = firstOf("DESCRIPTION", "PODCASTDESC", "TIT3")
        result[TagField.COPYRIGHT] = firstOf("COPYRIGHT", "TCOP")
        result[TagField.PUBLISHER] = firstOf("PUBLISHER", "TPUB", "ORGANIZATION")
        result[TagField.RECORD_LABEL] = firstOf("LABEL", "RECORDLABEL", "TPUB")
        result[TagField.GROUPING] = firstOf("GROUPING", "CONTENTGROUP", "TIT1")
        result[TagField.BPM] = firstOf("BPM", "TBPM")
        result[TagField.RATING] = firstOf("RATING", "POPM")

        return result
    }

    /**
     * Merges only modified/explicitly cleared fields onto rawPropertyMap so all unmodified or
     * unknown custom frames remain untouched.
     */
    fun mergeFieldsOntoRawPropertyMap(
        existingRaw: Map<String, List<String>>,
        originalFields: Map<TagField, String>,
        editedFields: Map<TagField, String>,
        supportedFields: Set<TagField>,
    ): Map<String, List<String>> {
        val merged = linkedMapOf<String, List<String>>()
        for ((k, v) in existingRaw) {
            merged[k] = v.toList()
        }

        val diffs = computeFieldDiffs(originalFields, editedFields, supportedFields)
        if (diffs.isEmpty()) return merged

        val diffSet = diffs.associateBy { it.field }

        fun applyKey(key: String, value: String) {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) {
                merged.remove(key)
                merged.remove(key.lowercase(Locale.US))
            } else {
                merged[key] = listOf(trimmed)
            }
        }

        for ((field, diff) in diffSet) {
            when (field) {
                TagField.TRACK_NUMBER, TagField.TOTAL_TRACKS -> {
                    val num = (editedFields[TagField.TRACK_NUMBER] ?: originalFields[TagField.TRACK_NUMBER]).orEmpty().trim()
                    val tot = (editedFields[TagField.TOTAL_TRACKS] ?: originalFields[TagField.TOTAL_TRACKS]).orEmpty().trim()
                    if (num.isEmpty() && tot.isEmpty()) {
                        merged.remove("TRACKNUMBER")
                        merged.remove("TOTALTRACKS")
                    } else if (tot.isNotEmpty()) {
                        val combined = if (num.isNotEmpty()) "$num/$tot" else "0/$tot"
                        merged["TRACKNUMBER"] = listOf(combined)
                        merged["TOTALTRACKS"] = listOf(tot)
                    } else {
                        merged["TRACKNUMBER"] = listOf(num)
                        merged.remove("TOTALTRACKS")
                    }
                }

                TagField.DISC_NUMBER, TagField.TOTAL_DISCS -> {
                    val num = (editedFields[TagField.DISC_NUMBER] ?: originalFields[TagField.DISC_NUMBER]).orEmpty().trim()
                    val tot = (editedFields[TagField.TOTAL_DISCS] ?: originalFields[TagField.TOTAL_DISCS]).orEmpty().trim()
                    if (num.isEmpty() && tot.isEmpty()) {
                        merged.remove("DISCNUMBER")
                        merged.remove("TOTALDISCS")
                    } else if (tot.isNotEmpty()) {
                        val combined = if (num.isNotEmpty()) "$num/$tot" else "0/$tot"
                        merged["DISCNUMBER"] = listOf(combined)
                        merged["TOTALDISCS"] = listOf(tot)
                    } else {
                        merged["DISCNUMBER"] = listOf(num)
                        merged.remove("TOTALDISCS")
                    }
                }

                TagField.YEAR, TagField.RELEASE_DATE -> {
                    val releaseEdited = editedFields[TagField.RELEASE_DATE]?.trim().orEmpty()
                    val yearEdited = editedFields[TagField.YEAR]?.trim().orEmpty()
                    val target = when {
                        diff.field == TagField.RELEASE_DATE -> releaseEdited
                        releaseEdited.startsWith(yearEdited) && yearEdited.isNotEmpty() -> releaseEdited
                        else -> yearEdited
                    }
                    applyKey("DATE", target)
                    if (yearEdited.isEmpty() && releaseEdited.isEmpty()) {
                        merged.remove("YEAR")
                    }
                }

                else -> applyKey(field.propertyKey, diff.newValue)
            }
        }
        return merged
    }

    fun computeFieldDiffs(
        original: Map<TagField, String>,
        edited: Map<TagField, String>,
        supportedFields: Set<TagField>,
    ): List<FieldDiffItem> {
        val diffs = mutableListOf<FieldDiffItem>()
        for (field in TagField.entries) {
            if (field !in supportedFields) continue
            val before = original[field].orEmpty().trim()
            val after = edited[field].orEmpty().trim()
            if (before != after) {
                diffs.add(FieldDiffItem(field = field, oldValue = before, newValue = after))
            }
        }
        return diffs
    }

    fun buildBatchPlanForTrack(
        track: AudioTrack,
        originalFields: Map<TagField, String>,
        batchEdits: List<BatchFieldEdit>,
        supportProfile: FormatSupportProfile,
    ): BatchTrackPlan {
        if (!supportProfile.canWriteTags) {
            return BatchTrackPlan(
                track = track,
                diffs = emptyList(),
                unsupportedRequestedFields = emptyList(),
                statusPreview = BatchFileResultStatus.SKIPPED,
                reason = "${supportProfile.containerType.displayLabel} yazmanı dəstəkləmir.",
            )
        }

        val activeEdits = batchEdits.filter { it.mode != BatchFieldMode.KEEP_UNCHANGED }
        if (activeEdits.isEmpty()) {
            return BatchTrackPlan(
                track = track,
                diffs = emptyList(),
                unsupportedRequestedFields = emptyList(),
                statusPreview = BatchFileResultStatus.SKIPPED,
                reason = "Dəyişdiriləcək sahə seçilməyib.",
            )
        }

        val targetFields = originalFields.toMutableMap()
        val unsupported = mutableListOf<TagField>()

        for (edit in activeEdits) {
            if (edit.field !in supportProfile.supportedFields) {
                unsupported.add(edit.field)
                continue
            }
            when (edit.mode) {
                BatchFieldMode.KEEP_UNCHANGED -> Unit
                BatchFieldMode.SET_VALUE -> {
                    val v = edit.value.trim()
                    if (v.isNotEmpty()) {
                        targetFields[edit.field] = v
                    }
                }
                BatchFieldMode.CLEAR_VALUE -> {
                    targetFields[edit.field] = ""
                }
            }
        }

        val diffs = computeFieldDiffs(originalFields, targetFields, supportProfile.supportedFields)
        val status = when {
            diffs.isEmpty() && unsupported.isNotEmpty() -> BatchFileResultStatus.SKIPPED
            diffs.isEmpty() -> BatchFileResultStatus.SKIPPED
            unsupported.isNotEmpty() -> BatchFileResultStatus.PARTIAL
            else -> BatchFileResultStatus.SUCCESS
        }
        val reason = when {
            diffs.isEmpty() && unsupported.isNotEmpty() -> "Seçilmiş sahələr bu formatda dəstəklənmir."
            diffs.isEmpty() -> "Mövcud dəyərlər artıq eynidir."
            unsupported.isNotEmpty() -> "Bəzi sahələr (${unsupported.joinToString { it.labelAz }}) ötürüləcək."
            else -> null
        }

        return BatchTrackPlan(
            track = track,
            diffs = diffs,
            unsupportedRequestedFields = unsupported,
            statusPreview = status,
            reason = reason,
        )
    }

    /**
     * Resolves folder image candidates into Section 3 priority order:
     * 1. folder.jpg
     * 2. cover.jpg
     * 3. front.jpg
     * 4. album.jpg
     * 5. any other image file in folder
     */
    fun sortFolderCoverCandidates(
        fileNameAndUriList: List<Pair<String, String>>,
    ): List<CoverArtCandidate> {
        val candidates = mutableListOf<CoverArtCandidate>()
        for ((name, uri) in fileNameAndUriList) {
            val lower = name.trim().lowercase(Locale.US)
            val ext = lower.substringAfterLast('.', "")
            if (ext !in IMAGE_EXTENSIONS) continue
            val baseName = lower.substringBeforeLast('.')
            val sourceType = when (baseName) {
                "folder" -> CoverArtSourceType.FOLDER_JPG
                "cover" -> CoverArtSourceType.COVER_JPG
                "front" -> CoverArtSourceType.FRONT_JPG
                "album" -> CoverArtSourceType.ALBUM_JPG
                else -> CoverArtSourceType.FOLDER_OTHER
            }
            candidates.add(
                CoverArtCandidate(
                    id = "folder_$uri",
                    sourceType = sourceType,
                    label = name,
                    uriString = uri,
                ),
            )
        }
        return candidates.sortedWith(
            compareBy<CoverArtCandidate> { it.sourceType.priorityOrder }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
        )
    }

    fun buildSafeRenamedFileName(
        requestedBaseOrFullName: String,
        originalDisplayName: String,
    ): Result<String> {
        val trimmed = requestedBaseOrFullName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Fayl adı boş ola bilməz."))
        }
        val illegalChars = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
        if (illegalChars.containsMatchIn(trimmed)) {
            return Result.failure(IllegalArgumentException("Fayl adında qadağan olunmuş simvollar var."))
        }
        if (trimmed == "." || trimmed == "..") {
            return Result.failure(IllegalArgumentException("Yanlış fayl adı."))
        }

        val originalExt = originalDisplayName.substringAfterLast('.', "")
        if (originalExt.isBlank()) return Result.success(trimmed)

        val withoutSameExt = if (trimmed.endsWith(".$originalExt", ignoreCase = true)) {
            trimmed.dropLast(originalExt.length + 1).trim()
        } else {
            trimmed
        }
        if (withoutSameExt.isBlank()) {
            return Result.failure(IllegalArgumentException("Fayl adı boş ola bilməz."))
        }
        return Result.success("$withoutSameExt.$originalExt")
    }

    fun resolveConflictAutoRename(desiredName: String, existingNamesLower: Set<String>): String {
        if (desiredName.lowercase(Locale.US) !in existingNamesLower) return desiredName
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var counter = 1
        while (counter < 10_000) {
            val candidate = "$stem ($counter)$ext"
            if (candidate.lowercase(Locale.US) !in existingNamesLower) return candidate
            counter++
        }
        return "${stem}_${System.currentTimeMillis()}$ext"
    }

    fun serializeFieldMap(fields: Map<TagField, String>): String {
        val sb = StringBuilder("{")
        var first = true
        for ((field, value) in fields) {
            if (!first) sb.append(',')
            first = false
            sb.append('"').append(escapeJson(field.name)).append("\":\"")
                .append(escapeJson(value)).append('"')
        }
        sb.append('}')
        return sb.toString()
    }

    fun deserializeFieldMap(json: String): Map<TagField, String> {
        if (json.isBlank()) return emptyMap()
        val parsed = parseFlatJsonObject(json)
        if (parsed.isEmpty()) return emptyMap()
        val map = linkedMapOf<TagField, String>()
        for (field in TagField.entries) {
            parsed[field.name]?.let { map[field] = it }
        }
        return map
    }

    fun serializeDiffSummary(diffs: List<FieldDiffItem>, coverNote: String? = null): String {
        val items = buildList {
            for (diff in diffs) {
                add(Triple(diff.field.labelAz, diff.oldValue, diff.newValue))
            }
            if (!coverNote.isNullOrBlank()) {
                add(Triple("Üz qabığı", "", coverNote))
            }
        }
        val sb = StringBuilder("[")
        items.forEachIndexed { index, (f, o, n) ->
            if (index > 0) sb.append(',')
            sb.append("{\"field\":\"").append(escapeJson(f))
                .append("\",\"old\":\"").append(escapeJson(o))
                .append("\",\"new\":\"").append(escapeJson(n)).append("\"}")
        }
        sb.append(']')
        return sb.toString()
    }

    fun summarizeAuditChanges(changedFieldsJson: String): String {
        if (changedFieldsJson.isBlank()) return "Dəyişiklik qeydi yoxdur"
        val entries = parseFlatJsonObjectArray(changedFieldsJson)
        if (entries.isEmpty()) {
            return if (changedFieldsJson.trim().startsWith("[")) "Metadata əməliyyatı" else changedFieldsJson
        }
        return entries.joinToString(", ") { obj ->
            val f = obj["field"].orEmpty()
            val n = obj["new"].orEmpty()
            if (n.isNotBlank()) "$f -> $n" else "$f (silindi)"
        }
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private fun parseFlatJsonObjectArray(json: String): List<Map<String, String>> {
        val result = mutableListOf<Map<String, String>>()
        val trimmed = json.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        var i = 1
        while (i < trimmed.length) {
            while (i < trimmed.length && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
            if (i >= trimmed.length || trimmed[i] == ']') break
            if (trimmed[i] == '{') {
                val endIdx = findMatchingBrace(trimmed, i)
                if (endIdx < 0) break
                result.add(parseFlatJsonObject(trimmed.substring(i, endIdx + 1)))
                i = endIdx + 1
            } else {
                i++
            }
        }
        return result
    }

    private fun findMatchingBrace(text: String, start: Int): Int {
        var inString = false
        var escaped = false
        for (idx in start until text.length) {
            val ch = text[idx]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString && ch == '}') return idx
        }
        return -1
    }

    private fun parseFlatJsonObject(json: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val trimmed = json.trim()
        if (!trimmed.startsWith("{")) return emptyMap()
        var i = 1
        while (i < trimmed.length) {
            while (i < trimmed.length && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
            if (i >= trimmed.length || trimmed[i] == '}') break
            if (trimmed[i] != '"') {
                i++
                continue
            }
            val (key, afterKey) = readJsonString(trimmed, i)
            i = afterKey
            while (i < trimmed.length && (trimmed[i].isWhitespace() || trimmed[i] == ':')) i++
            if (i < trimmed.length && trimmed[i] == '"') {
                val (value, afterVal) = readJsonString(trimmed, i)
                result[key] = value
                i = afterVal
            } else {
                while (i < trimmed.length && trimmed[i] != ',' && trimmed[i] != '}') i++
            }
        }
        return result
    }

    private fun readJsonString(text: String, startQuoteIdx: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startQuoteIdx + 1
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> return sb.toString() to (i + 1)
                ch == '\\' && i + 1 < text.length -> {
                    val next = text[i + 1]
                    when (next) {
                        '"', '\\', '/' -> sb.append(next)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 5 < text.length) {
                                val code = text.substring(i + 2, i + 6).toIntOrNull(16)
                                if (code != null) {
                                    sb.append(code.toChar())
                                    i += 4
                                }
                            }
                        }
                        else -> sb.append(next)
                    }
                    i += 2
                }
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString() to text.length
    }

    private fun splitSlashNumber(raw: String): Pair<String, String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "" to ""
        return if ('/' in trimmed) {
            val left = trimmed.substringBefore('/').trim()
            val right = trimmed.substringAfter('/').trim()
            left to right
        } else {
            trimmed to ""
        }
    }
}
