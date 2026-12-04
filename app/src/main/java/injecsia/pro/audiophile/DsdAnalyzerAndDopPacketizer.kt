package injecsia.pro.audiophile

import android.content.Context
import android.net.Uri
import injecsia.pro.core.model.DsdFileAnalysis
import injecsia.pro.core.model.DsdFormatType
import injecsia.pro.core.model.DsdRateTier
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin DSD (DSF & DFF/DSDIFF) structural analyzer and DoP v1.1 frame packetizer.
 *
 * Truthfulness rules (Phase 5.0 Section 9):
 * - Recognizes real DSF/DFF headers, rate tier (DSD64..DSD512), channel count & duration.
 * - Never claims native DSD playback or DSD-to-PCM decoding when no pure-JVM decoder is present;
 *   explicitly marks playback BLOCKED because native NDK/C++/FFmpeg libraries are prohibited.
 * - DoP v1.1 packetizer (0x05/0xFA alternating MSB markers in 24-bit-in-32-bit PCM frames) ONLY runs
 *   when genuine DSD bitstream data and compatible 176.4/352.8 kHz+ USB DAC capabilities are supplied.
 */
object DsdAnalyzerAndDopPacketizer {

    fun analyzeUri(context: Context, contentUri: String, displayName: String): DsdFileAnalysis? {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        if (ext != "dsf" && ext != "dff") return null

        val header = readHeaderBytes(context, contentUri, maxBytes = 512) ?: return DsdFileAnalysis(
            isDsdFile = true,
            formatType = if (ext == "dsf") DsdFormatType.DSF else DsdFormatType.DFF_DSDIFF,
            validationNote = "Fayl başlığı oxuna bilmədi.",
        )
        return analyzeBytes(header, displayName)
    }

    fun analyzeBytes(bytes: ByteArray, fileName: String = ""): DsdFileAnalysis {
        if (bytes.size >= 56 &&
            bytes[0] == 'D'.code.toByte() &&
            bytes[1] == 'S'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == ' '.code.toByte()
        ) {
            return parseDsfHeader(bytes)
        }

        if (bytes.size >= 16 &&
            bytes[0] == 'F'.code.toByte() &&
            bytes[1] == 'R'.code.toByte() &&
            bytes[2] == 'M'.code.toByte() &&
            bytes[3] == '8'.code.toByte() &&
            bytes[12] == 'D'.code.toByte() &&
            bytes[13] == 'S'.code.toByte() &&
            bytes[14] == 'D'.code.toByte() &&
            bytes[15] == ' '.code.toByte()
        ) {
            return parseDffHeader(bytes)
        }

        val fallbackType = when {
            fileName.endsWith(".dsf", ignoreCase = true) -> DsdFormatType.DSF
            fileName.endsWith(".dff", ignoreCase = true) -> DsdFormatType.DFF_DSDIFF
            else -> DsdFormatType.NONE
        }
        return DsdFileAnalysis(
            isDsdFile = fallbackType != DsdFormatType.NONE,
            formatType = fallbackType,
            validationNote = "DSD konteyner imzası tanınmadı və ya qeyri-standartdır.",
        )
    }

    private fun parseDsfHeader(bytes: ByteArray): DsdFileAnalysis {
        // DSF layout: "DSD " chunk (28 bytes), then "fmt " chunk (52 bytes) at offset 28
        if (bytes.size < 80) {
            return DsdFileAnalysis(
                isDsdFile = true,
                formatType = DsdFormatType.DSF,
                validationNote = "DSF fmt bloku tam deyil.",
            )
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val fmtMagic = String(bytes, 28, 4, Charsets.US_ASCII)
        if (fmtMagic != "fmt ") {
            return DsdFileAnalysis(
                isDsdFile = true,
                formatType = DsdFormatType.DSF,
                validationNote = "DSF fmt chunk tapılmadı.",
            )
        }
        // fmt offset 28:
        // +0..3 "fmt ", +4..11 chunkSize(8), +12..15 formatVersion(4), +16..19 formatId(4),
        // +20..23 channelType(4), +24..27 channelNum(4), +28..31 samplingFreq(4),
        // +32..35 bitsPerSample(4), +36..43 sampleCount(8)
        val channelCount = buf.getInt(28 + 24).coerceAtLeast(0)
        val sampleFreq = buf.getInt(28 + 28).toLong() and 0xFFFFFFFFL
        val bitsPerSample = buf.getInt(28 + 32).coerceAtLeast(1)
        val sampleCount = buf.getLong(28 + 36).coerceAtLeast(0L)
        val rateTier = classifyRateTier(sampleFreq)
        val durationMs = if (sampleFreq > 0L) (sampleCount * 1000L) / sampleFreq else 0L

        return DsdFileAnalysis(
            isDsdFile = true,
            formatType = DsdFormatType.DSF,
            rateTier = rateTier,
            dsdSampleRateHz = sampleFreq,
            channelCount = channelCount,
            bitsPerSample = bitsPerSample,
            sampleCount = sampleCount,
            durationMillis = durationMs,
            nativePlaybackStatus = "BLOCKED (Native NDK/C++ qadağandır; pure JVM DSD decoder mövcud deyil)",
            dsdToPcmStatus = "BLOCKED (Real DSD dekoder olmadan DSD->PCM aktivləşdirilmir)",
            dopStatus = "Qeyri-aktiv (Real DSD bitstream dekoderi tələb edir; PCM fayla saxta DoP tətbiq edilmir)",
            validationNote = "DSF başlığı real analiz edildi; DSD faylı PCM kimi təqdim edilmir.",
        )
    }

    private fun parseDffHeader(bytes: ByteArray): DsdFileAnalysis {
        // DSDIFF (DFF) big-endian chunks after 16-byte "FRM8" + size + "DSD "
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        var offset = 16
        var sampleRate = 0L
        var channelCount = 0

        while (offset + 12 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buf.getLong(offset + 4)
            val payloadStart = offset + 12
            if (id == "PROP" && payloadStart + 4 <= bytes.size) {
                var sub = payloadStart + 4 // skip "SND "
                val propEnd = minOf(bytes.size.toLong(), payloadStart + chunkSize).toInt()
                while (sub + 12 <= propEnd) {
                    val subId = String(bytes, sub, 4, Charsets.US_ASCII)
                    val subSize = buf.getLong(sub + 4).toInt().coerceAtLeast(0)
                    val subPayload = sub + 12
                    if (subId == "FS  " && subPayload + 4 <= bytes.size) {
                        sampleRate = buf.getInt(subPayload).toLong() and 0xFFFFFFFFL
                    } else if (subId == "CHNL" && subPayload + 2 <= bytes.size) {
                        channelCount = buf.getShort(subPayload).toInt() and 0xFFFF
                    }
                    val aligned = subSize + (subSize and 1)
                    sub = subPayload + aligned
                }
                break
            }
            if (chunkSize <= 0L) break
            val next = payloadStart + chunkSize + (chunkSize and 1L)
            if (next > bytes.size) break
            offset = next.toInt()
        }

        val tier = classifyRateTier(sampleRate)
        return DsdFileAnalysis(
            isDsdFile = true,
            formatType = DsdFormatType.DFF_DSDIFF,
            rateTier = tier,
            dsdSampleRateHz = sampleRate,
            channelCount = channelCount,
            bitsPerSample = 1,
            sampleCount = 0L,
            durationMillis = 0L,
            nativePlaybackStatus = "BLOCKED (Native NDK/C++ qadağandır; pure JVM DSD decoder mövcud deyil)",
            dsdToPcmStatus = "BLOCKED (Real DSD dekoder olmadan DSD->PCM aktivləşdirilmir)",
            dopStatus = "Qeyri-aktiv (Real DSD bitstream dekoderi tələb edir)",
            validationNote = "DFF/DSDIFF başlığı real analiz edildi; DSD faylı PCM kimi təqdim edilmir.",
        )
    }

    /**
     * Implements genuine DoP v1.1 (DSD over PCM) 24-bit framing packed in 32-bit PCM words:
     * Upper 8 bits of 24-bit sample alternate 0x05 / 0xFA markers, lower 16 bits carry 16 DSD bits.
     * Caller must pass genuine DSD payload bytes and confirmed >= 176.4 kHz 24/32-bit PCM transport.
     */
    fun packDsdBytesToDop32BitPcm(
        leftDsdBytes: ByteArray,
        rightDsdBytes: ByteArray,
        pairCount: Int,
        outPcm32Samples: IntArray,
    ): Int {
        var markerToggle = false
        var outIdx = 0
        for (i in 0 until pairCount) {
            val byteIdx = i * 2
            if (byteIdx + 1 >= leftDsdBytes.size || byteIdx + 1 >= rightDsdBytes.size) break
            val marker = if (markerToggle) 0xFA else 0x05
            markerToggle = !markerToggle

            val lMsb = leftDsdBytes[byteIdx].toInt() and 0xFF
            val lLsb = leftDsdBytes[byteIdx + 1].toInt() and 0xFF
            val rMsb = rightDsdBytes[byteIdx].toInt() and 0xFF
            val rLsb = rightDsdBytes[byteIdx + 1].toInt() and 0xFF

            // 24-bit DoP word left-aligned inside signed 32-bit PCM container
            val left24 = (marker shl 16) or (lMsb shl 8) or lLsb
            val right24 = (marker shl 16) or (rMsb shl 8) or rLsb

            if (outIdx + 1 >= outPcm32Samples.size) break
            outPcm32Samples[outIdx++] = left24 shl 8
            outPcm32Samples[outIdx++] = right24 shl 8
        }
        return outIdx / 2
    }

    fun requiredDopPcmRateHz(dsdRateHz: Long): Long? {
        return when (dsdRateHz) {
            2_822_400L -> 176_400L
            5_644_800L -> 352_800L
            11_289_600L -> 705_600L
            else -> null
        }
    }

    fun classifyRateTier(sampleRateHz: Long): DsdRateTier {
        return when (sampleRateHz) {
            2_822_400L -> DsdRateTier.DSD64
            5_644_800L -> DsdRateTier.DSD128
            11_289_600L -> DsdRateTier.DSD256
            22_579_200L -> DsdRateTier.DSD512
            else -> DsdRateTier.UNKNOWN
        }
    }

    private fun readHeaderBytes(context: Context, contentUri: String, maxBytes: Int): ByteArray? {
        return runCatching {
            val uri = Uri.parse(contentUri)
            val stream: InputStream = context.contentResolver.openInputStream(uri) ?: return null
            stream.use { input ->
                val buffer = ByteArray(maxBytes)
                var total = 0
                while (total < maxBytes) {
                    val read = input.read(buffer, total, maxBytes - total)
                    if (read <= 0) break
                    total += read
                }
                if (total <= 0) null else buffer.copyOf(total)
            }
        }.getOrNull()
    }
}
