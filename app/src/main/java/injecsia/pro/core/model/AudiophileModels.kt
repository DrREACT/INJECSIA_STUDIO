package injecsia.pro.core.model

enum class AudiophileOutputDeviceType(val labelAz: String) {
    BUILTIN_SPEAKER("Daxili Dinamik"),
    WIRED_HEADPHONES("Simli Qulaqlıq"),
    USB_C_DAC("USB-C DAC"),
    USB_AUDIO_DAC("USB Audio DAC"),
    BLUETOOTH_HEADPHONES("Bluetooth Qulaqlıq"),
    BLUETOOTH_SPEAKER("Bluetooth Dinamik"),
    HDMI_AUDIO("HDMI Audio"),
    OTHER_SYSTEM_OUTPUT("Digər Sistem Çıxışı"),
}

enum class MixerBehaviorMode(val labelAz: String) {
    DEFAULT("DEFAULT (Sistem Mikser)"),
    BIT_PERFECT("BIT_PERFECT (Birbaşa Çıxış)"),
}

enum class HiResMode(val labelAz: String, val descriptionAz: String) {
    AUTOMATIC("Automatic", "Mənbə tezliyi və cihaz imkanlarına görə avtomatik uyğunlaşma"),
    NATIVE_SOURCE_RATE("Native Source Rate", "Mənbənin orijinal sample rate-ini dəyişmədən qorumağa çalış"),
    DEVICE_PREFERRED_RATE("Device Preferred Rate", "Aktiv çıxış qurğusunun üstünlük verdiyi tezlikdən istifadə et"),
    MANUAL_OUTPUT_RATE("Manual Output Rate", "Yalnız cihazın təsdiqlədiyi seçilmiş manual sample rate"),
}

enum class ResamplerMode(val labelAz: String, val descriptionAz: String) {
    DISABLED("Disabled", "Resampling söndürülüb (orijinal tezlik saxlanılır)"),
    AUTOMATIC("Automatic", "Yalnız mənbə və çıxış tezliyi uyğun gəlmədikdə işləyir"),
    NATIVE_SOURCE_RATE("Native Source Rate", "Mənbə sample rate-ini qorumağa üstünlük verir"),
    MANUAL_SAMPLE_RATE("Manual Sample Rate", "Seçilmiş hədəf sample rate-ə çevirir"),
    HIGH_QUALITY("High Quality (Sinc)", "Windowed Sinc polyphase anti-aliasing filtrasiya"),
    HIGH_PERFORMANCE("High Performance", "Aşağı CPU yükü ilə sürətli xətti interpolasiya"),
}

enum class ResamplerAlgorithm(val labelAz: String) {
    WINDOWED_SINC_POLYPHASE("Windowed Sinc Polyphase + Anti-Aliasing"),
    LINEAR_INTERPOLATION("Linear Interpolation (High Performance)"),
}

enum class OutputBitDepthOption(val labelAz: String, val bits: Int) {
    AUTO_FOLLOW_STREAM("Auto (Axınla eyni)", 0),
    PCM_16("16-bit PCM", 16),
    PCM_24("24-bit PCM", 24),
    PCM_32("32-bit PCM", 32),
    PCM_FLOAT("32-bit Float", 32),
}

data class DitherConfig(
    val enabled: Boolean = false,
    val tpdfEnabled: Boolean = true,
    val noiseShapingEnabled: Boolean = false,
    val outputBitDepth: OutputBitDepthOption = OutputBitDepthOption.AUTO_FOLLOW_STREAM,
)

enum class BitPerfectStatusCode(val labelAz: String, val detailAz: String) {
    NOT_SUPPORTED(
        "NOT SUPPORTED",
        "Hazırkı çıxış yolu və ya konfiqurasiya Bit-Perfect rejimini dəstəkləmir.",
    ),
    DEVICE_NOT_CONNECTED(
        "DEVICE NOT CONNECTED",
        "Uyğun USB DAC qoşulmayıb.",
    ),
    API_NOT_AVAILABLE(
        "API NOT AVAILABLE",
        "Android 14+ (API 34) AudioMixerAttributes API bu sistemdə mövcud deyil.",
    ),
    HAL_NOT_SUPPORTED(
        "HAL NOT SUPPORTED",
        "Android Audio HAL və ya USB DAC BIT_PERFECT mikser davranışını dəstəkləmir.",
    ),
    FORMAT_NOT_SUPPORTED(
        "FORMAT NOT SUPPORTED",
        "Mənbənin sample rate / bit depth / kanal formatı cihazın BIT_PERFECT siyahısında yoxdur.",
    ),
    DSP_ACTIVE(
        "DSP ACTIVE",
        "EQ, DSP, software volume və ya resampler aktiv olduğu üçün siqnal dəyişdirilir.",
    ),
    REQUESTED(
        "REQUESTED",
        "Bit-Perfect rejimi tətbiq tərəfindən tələb olunub.",
    ),
    FRAMEWORK_ACCEPTED(
        "FRAMEWORK ACCEPTED",
        "Android AudioManager mixer sorğusunu qəbul etdi (fiziki DAC təsdiqi deyil).",
    ),
    NOT_VERIFIED(
        "NOT VERIFIED",
        "Fiziki USB DAC çıxışında bit-by-bit müstəqil aparat doğrulaması mümkün deyil.",
    ),
}

data class AudiophileMixerAttributeInfo(
    val sampleRateHz: Int,
    val encoding: Int,
    val encodingLabel: String,
    val channelMask: Int,
    val channelMaskLabel: String,
    val mixerBehavior: MixerBehaviorMode,
    val isPreferred: Boolean = false,
)

data class AudioFormatInfo(
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val channelCount: Int = 0,
    val encodingLabel: String = "Unknown",
    val isFloat: Boolean = false,
)

data class OutputDeviceInfo(
    val deviceId: Int,
    val deviceKey: String,
    val deviceName: String,
    val manufacturer: String = "Unknown",
    val productName: String = "Unknown",
    val deviceType: AudiophileOutputDeviceType,
    val isUsbDevice: Boolean = false,
    val supportedSampleRates: List<Int> = emptyList(),
    val supportedPcmEncodings: List<Int> = emptyList(),
    val supportedPcmLabels: List<String> = emptyList(),
    val supportedChannelCounts: List<Int> = emptyList(),
    val supportedChannelMasks: List<Int> = emptyList(),
    val supportedMixerAttributes: List<AudiophileMixerAttributeInfo> = emptyList(),
    val activeMixerAttribute: AudiophileMixerAttributeInfo? = null,
    val bitPerfectMixerSupported: Boolean = false,
    val hasFixedVolumeHint: Boolean = false,
)

data class OutputDeviceProfile(
    val deviceKey: String,
    val deviceName: String,
    val deviceType: AudiophileOutputDeviceType,
    val sampleRatePreferenceHz: Int? = null,
    val outputBitDepth: OutputBitDepthOption = OutputBitDepthOption.AUTO_FOLLOW_STREAM,
    val preferredMixerBehavior: MixerBehaviorMode = MixerBehaviorMode.DEFAULT,
    val hiResMode: HiResMode = HiResMode.AUTOMATIC,
    val bitPerfectRequested: Boolean = false,
    val resamplerMode: ResamplerMode = ResamplerMode.AUTOMATIC,
    val ditherConfig: DitherConfig = DitherConfig(),
    val lastUsedSampleRateHz: Int? = null,
    val lastUsedFormatLabel: String = "Auto",
    val updatedAtMillis: Long = 0L,
)

data class BitPerfectEvaluation(
    val status: BitPerfectStatusCode = BitPerfectStatusCode.DEVICE_NOT_CONNECTED,
    val secondaryVerificationStatus: BitPerfectStatusCode = BitPerfectStatusCode.NOT_VERIFIED,
    val isRequestedEnabled: Boolean = false,
    val isFrameworkAccepted: Boolean = false,
    val checklistItems: List<Pair<String, Boolean>> = emptyList(),
    val blockingReasons: List<String> = emptyList(),
    val hardwareVolumeNote: String = "Bit-Perfect rejimində tətbiqdaxili səs səviyyəsi dəyişdirilmir; aparat (DAC) səs idarəsi tələb oluna bilər.",
    val frameworkMessage: String = "",
)

enum class DsdFormatType(val label: String) {
    NONE("PCM / Qeyri-DSD"),
    DSF("DSF (Sony DSD Stream File)"),
    DFF_DSDIFF("DFF / DSDIFF"),
}

enum class DsdRateTier(val label: String, val rateHz: Long) {
    UNKNOWN("Unknown", 0L),
    DSD64("DSD64 (2.8224 MHz)", 2_822_400L),
    DSD128("DSD128 (5.6448 MHz)", 5_644_800L),
    DSD256("DSD256 (11.2896 MHz)", 11_289_600L),
    DSD512("DSD512 (22.5792 MHz)", 22_579_200L),
}

data class DsdFileAnalysis(
    val isDsdFile: Boolean = false,
    val formatType: DsdFormatType = DsdFormatType.NONE,
    val rateTier: DsdRateTier = DsdRateTier.UNKNOWN,
    val dsdSampleRateHz: Long = 0L,
    val channelCount: Int = 0,
    val bitsPerSample: Int = 1,
    val sampleCount: Long = 0L,
    val durationMillis: Long = 0L,
    val nativePlaybackStatus: String = "BLOCKED (Pure JVM mühitdə native DSD decoder yoxdur; NDK/C++ qadağandır)",
    val dsdToPcmStatus: String = "BLOCKED (Real DSD dekoder tələb edir)",
    val dopStatus: String = "Qeyri-aktiv (Real DSD bitstream və uyğun USB DAC tələb olunur)",
    val validationNote: String = "",
)

data class AudiophileConfiguration(
    val automaticOutputEnabled: Boolean = true,
    val manualDeviceKey: String? = null,
    val hiResMode: HiResMode = HiResMode.AUTOMATIC,
    val manualOutputSampleRateHz: Int? = null,
    val preferredMixerBehavior: MixerBehaviorMode = MixerBehaviorMode.DEFAULT,
    val bitPerfectRequested: Boolean = false,
    val resamplerMode: ResamplerMode = ResamplerMode.AUTOMATIC,
    val resamplerAlgorithm: ResamplerAlgorithm = ResamplerAlgorithm.WINDOWED_SINC_POLYPHASE,
    val ditherConfig: DitherConfig = DitherConfig(),
    val dopRequestedWhenSupported: Boolean = false,
)

data class SourceAudioDetails(
    val fileName: String = "Unknown",
    val sourceCodec: String = "Unknown",
    val sourceContainer: String = "Unknown",
    val sourceBitrateKbps: Int? = null,
    val sourceSampleRateHz: Int? = null,
    val sourceBitDepth: Int? = null,
    val sourceChannels: Int? = null,
)

data class DecoderAudioDetails(
    val decoderName: String = "Unknown",
    val decodedPcmFormat: String = "Unknown",
    val decodedSampleRateHz: Int? = null,
    val decodedBitDepth: Int? = null,
    val decoderStatus: String = "Gözləmədə",
)

data class DspChainDetails(
    val dspActive: Boolean = false,
    val graphicEqSummary: String = "Deaktiv",
    val parametricEqSummary: String = "Deaktiv",
    val preampSummary: String = "0.0 dB",
    val resamplerSummary: String = "Bypass",
    val dynamicsSummary: String = "Deaktiv",
    val ditherSummary: String = "Deaktiv",
)

data class OutputRouteDetails(
    val selectedAudioDevice: String = "Unknown",
    val outputDeviceType: String = "Unknown",
    val requestedSampleRateHz: Int? = null,
    val requestedBitDepth: String = "Unknown",
    val requestedChannelConfig: String = "Unknown",
    val preferredMixerAttributes: String = "Mövcud deyil / Təyin edilməyib",
    val mixerBehavior: String = MixerBehaviorMode.DEFAULT.labelAz,
    val audioOutputStatus: String = "Standart Android Audio Yolu",
)

data class DacDetails(
    val dacDeviceName: String = "Qoşulmayıb / Unknown",
    val manufacturer: String = "Unknown",
    val productName: String = "Unknown",
    val supportedOutputFormats: String = "Unknown",
    val supportedSampleRates: String = "Unknown",
    val bitPerfectAvailability: String = "Mövcud deyil",
    val currentMixerConfiguration: String = "Unknown",
)

data class AudioPathNode(
    val stageTitle: String,
    val summary: String,
    val isActiveOrModified: Boolean,
)

data class AudioPathInspection(
    val source: SourceAudioDetails = SourceAudioDetails(),
    val decoder: DecoderAudioDetails = DecoderAudioDetails(),
    val dsp: DspChainDetails = DspChainDetails(),
    val output: OutputRouteDetails = OutputRouteDetails(),
    val dac: DacDetails = DacDetails(),
    val bitPerfectEvaluation: BitPerfectEvaluation = BitPerfectEvaluation(),
    val dsdAnalysis: DsdFileAnalysis? = null,
    val pathNodes: List<AudioPathNode> = emptyList(),
)

enum class AudiophileSettingsSection(val order: Int, val titleAz: String) {
    AUTOMATIC_OUTPUT(1, "Automatic Output"),
    HI_RES_PCM(2, "Hi-Res PCM"),
    USB_DAC(3, "USB DAC"),
    BIT_PERFECT(4, "Bit-Perfect"),
    RESAMPLER(5, "Resampler"),
    DITHER(6, "Dither"),
    OUTPUT_DIAGNOSTICS(7, "Output Diagnostics"),
}

object HiResPcmCatalog {
    val ALL_STANDARD_SAMPLE_RATES_HZ: List<Int> = listOf(
        44_100,
        48_000,
        88_200,
        96_000,
        176_400,
        192_000,
        352_800,
        384_000,
        705_600,
        768_000,
    )
}
