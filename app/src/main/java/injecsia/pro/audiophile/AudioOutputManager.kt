package injecsia.pro.audiophile

import android.content.Context
import android.media.AudioDeviceInfo
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import injecsia.pro.core.model.AudioFormatInfo
import injecsia.pro.core.model.AudioPathInspection
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.BitPerfectEvaluation
import injecsia.pro.core.model.BitPerfectStatusCode
import injecsia.pro.core.model.DecoderAudioDetails
import injecsia.pro.core.model.DsdFileAnalysis
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.HiResMode
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.OutputDeviceProfile
import injecsia.pro.core.model.ResamplerAlgorithm
import injecsia.pro.core.model.ResamplerMode
import injecsia.pro.core.model.SourceAudioDetails
import injecsia.pro.dsp.DspEngine
import injecsia.pro.dsp.DspProfileManager
import injecsia.pro.dsp.InjecsiaMedia3AudioProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Central Phase 5.0 coordinator bridging:
 * - AudioDeviceManager & AudioCapabilitiesRepository
 * - UsbAudioController (strict deviceKey-isolated profiles)
 * - MixerAttributesManager (API 34+ preferred mixer attributes & BIT_PERFECT requests)
 * - HiResPlaybackController & BitPerfectController
 * - ResamplerManager & DitherProcessor via InjecsiaMedia3AudioProcessor
 * - DspEngine Bit-Perfect lock (preserves & restores user DSP presets cleanly)
 * - AudioPathInspector real-time diagnostics
 */
@OptIn(UnstableApi::class)
class AudioOutputManager(
    context: Context,
    private val deviceManager: AudioDeviceManager,
    private val capabilitiesRepository: AudioCapabilitiesRepository,
    private val mixerAttributesManager: MixerAttributesManager,
    private val usbAudioController: UsbAudioController,
    private val hiResPlaybackController: HiResPlaybackController,
    private val bitPerfectController: BitPerfectController,
    private val pathInspector: AudioPathInspector,
    private val ditherProcessor: DitherProcessor,
    private val preferencesStore: AudiophilePreferencesStore,
    private val dspEngine: DspEngine,
    private val dspProfileManager: DspProfileManager,
    private val media3AudioProcessor: InjecsiaMedia3AudioProcessor,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _configuration = MutableStateFlow(AudiophileConfiguration())
    val configuration: StateFlow<AudiophileConfiguration> = _configuration.asStateFlow()

    val outputDevices: StateFlow<List<OutputDeviceInfo>> = deviceManager.outputDevices
    val activeDevice: StateFlow<OutputDeviceInfo?> = deviceManager.activeDevice
    val connectedUsbDacs: StateFlow<List<OutputDeviceInfo>> = deviceManager.connectedUsbDacs
    val savedDeviceProfiles: Flow<List<OutputDeviceProfile>> = usbAudioController.allDeviceProfilesFlow

    private val _lastMixerOutcome = MutableStateFlow<MixerApplyOutcome?>(null)
    val lastMixerOutcome: StateFlow<MixerApplyOutcome?> = _lastMixerOutcome.asStateFlow()

    private val _outputPlan = MutableStateFlow(
        ResolvedOutputPlan(
            requestedSampleRateHz = 44100,
            requestedBitDepthOption = OutputBitDepthOption.AUTO_FOLLOW_STREAM,
            requestedAndroidEncoding = android.media.AudioFormat.ENCODING_PCM_16BIT,
            requestedBitDepthNumber = 16,
            resamplingWillRun = false,
            ditherWillRun = false,
            explanationAz = "Standart çıxış gözlənilir",
        ),
    )
    val outputPlan: StateFlow<ResolvedOutputPlan> = _outputPlan.asStateFlow()

    private val _bitPerfectEvaluation = MutableStateFlow(BitPerfectEvaluation())
    val bitPerfectEvaluation: StateFlow<BitPerfectEvaluation> = _bitPerfectEvaluation.asStateFlow()

    private val _pathInspection = MutableStateFlow(AudioPathInspection())
    val pathInspection: StateFlow<AudioPathInspection> = _pathInspection.asStateFlow()

    private val _dsdAnalysis = MutableStateFlow<DsdFileAnalysis?>(null)
    val dsdAnalysis: StateFlow<DsdFileAnalysis?> = _dsdAnalysis.asStateFlow()

    private val _diagnosticsNotice = MutableStateFlow<String?>(null)
    val diagnosticsNotice: StateFlow<String?> = _diagnosticsNotice.asStateFlow()

    private val _preferredAudioDeviceRoute = MutableStateFlow<AudioDeviceInfo?>(null)
    val preferredAudioDeviceRoute: StateFlow<AudioDeviceInfo?> = _preferredAudioDeviceRoute.asStateFlow()

    private val _requiresPcmProcessorPipeline = MutableStateFlow(false)
    val requiresPcmProcessorPipeline: StateFlow<Boolean> = _requiresPcmProcessorPipeline.asStateFlow()

    private val _sinkConfigVersion = MutableStateFlow(0L)
    val sinkConfigVersion: StateFlow<Long> = _sinkConfigVersion.asStateFlow()

    private var currentSourceDetails = SourceAudioDetails()
    private var currentDecoderDetails = DecoderAudioDetails()
    private var currentPlayerVolume: Float = 1.0f
    private var lastAppliedUsbProfileKey: String? = null
    private var lastSinkSignature: Pair<Int, OutputBitDepthOption>? = null

    init {
        scope.launch {
            val loaded = preferencesStore.loadConfiguration()
            _configuration.value = loaded
            if (!loaded.automaticOutputEnabled && !loaded.manualDeviceKey.isNullOrBlank()) {
                deviceManager.setManualDeviceSelection(loaded.manualDeviceKey)
            }
            if (loaded.bitPerfectRequested) {
                dspEngine.setAudiophileBitPerfectLock(true)
            }
            recomputeAllState(triggerSinkReconfigureIfChanged = false)
        }

        deviceManager.addOnDeviceChangedListener { newDevice ->
            scope.launch {
                handleDeviceRouteChanged(newDevice)
            }
        }

        scope.launch {
            dspProfileManager.configuration.collect {
                recomputeAllState(triggerSinkReconfigureIfChanged = false)
            }
        }
    }

    fun isApi34Available(): Boolean = mixerAttributesManager.isApi34Available()

    fun availableSampleRatesForActiveDevice(): List<Int> {
        return hiResPlaybackController.availableSampleRatesForDevice(activeDevice.value)
    }

    fun availableBitDepthOptionsForActiveDevice(): List<OutputBitDepthOption> {
        return hiResPlaybackController.availableBitDepthOptionsForDevice(activeDevice.value)
    }

    fun refreshDevicesAndCapabilities() {
        deviceManager.refreshDevices()
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    fun setAutomaticOutputEnabled(enabled: Boolean) {
        val next = _configuration.value.copy(
            automaticOutputEnabled = enabled,
            manualDeviceKey = if (enabled) null else _configuration.value.manualDeviceKey,
        )
        deviceManager.setManualDeviceSelection(if (enabled) null else next.manualDeviceKey)
        updateConfig(next, triggerSinkReconfigure = true)
    }

    fun selectOutputDeviceManually(deviceKey: String) {
        val next = _configuration.value.copy(
            automaticOutputEnabled = false,
            manualDeviceKey = deviceKey,
        )
        deviceManager.setManualDeviceSelection(deviceKey)
        updateConfig(next, triggerSinkReconfigure = true)
    }

    fun setHiResMode(mode: HiResMode) {
        updateConfig(_configuration.value.copy(hiResMode = mode), triggerSinkReconfigure = true)
    }

    fun setManualOutputSampleRate(rateHz: Int?) {
        val valid = rateHz?.let { chosen ->
            val supported = availableSampleRatesForActiveDevice()
            if (supported.isEmpty() || chosen in supported) chosen else null
        }
        updateConfig(
            _configuration.value.copy(
                hiResMode = if (valid != null) HiResMode.MANUAL_OUTPUT_RATE else _configuration.value.hiResMode,
                manualOutputSampleRateHz = valid,
            ),
            triggerSinkReconfigure = true,
        )
    }

    fun setPreferredMixerBehavior(behavior: MixerBehaviorMode) {
        updateConfig(_configuration.value.copy(preferredMixerBehavior = behavior), triggerSinkReconfigure = false)
        if (behavior == MixerBehaviorMode.BIT_PERFECT) {
            applyMixerAttributesNow()
        } else {
            resetPreferredMixerAttributes()
        }
    }

    fun setBitPerfectEnabled(enabled: Boolean) {
        scope.launch {
            if (enabled) {
                val existingSnapshot = preferencesStore.loadPreBitPerfectDspSnapshot()
                if (existingSnapshot == null) {
                    preferencesStore.savePreBitPerfectDspSnapshot(dspProfileManager.configuration.value)
                }
                dspEngine.setAudiophileBitPerfectLock(true)
                val next = _configuration.value.copy(
                    bitPerfectRequested = true,
                    preferredMixerBehavior = MixerBehaviorMode.BIT_PERFECT,
                )
                updateConfig(next, triggerSinkReconfigure = true)
                applyMixerAttributesInternal(next)
            } else {
                dspEngine.setAudiophileBitPerfectLock(false)
                val restoredDsp = preferencesStore.loadPreBitPerfectDspSnapshot()
                if (restoredDsp != null) {
                    dspProfileManager.updateConfiguration(restoredDsp)
                    preferencesStore.savePreBitPerfectDspSnapshot(null)
                }
                val rawDevice = deviceManager.getRawActiveDevice()
                if (rawDevice != null && mixerAttributesManager.isApi34Available()) {
                    mixerAttributesManager.clearPreferredMixerAttributes(rawDevice)
                }
                _lastMixerOutcome.value = null
                val next = _configuration.value.copy(
                    bitPerfectRequested = false,
                    preferredMixerBehavior = MixerBehaviorMode.DEFAULT,
                )
                updateConfig(next, triggerSinkReconfigure = true)
                deviceManager.refreshDevices()
            }
        }
    }

    fun setResamplerMode(mode: ResamplerMode) {
        updateConfig(_configuration.value.copy(resamplerMode = mode), triggerSinkReconfigure = true)
    }

    fun setResamplerAlgorithm(algorithm: ResamplerAlgorithm) {
        updateConfig(_configuration.value.copy(resamplerAlgorithm = algorithm), triggerSinkReconfigure = false)
    }

    fun setDitherEnabled(enabled: Boolean) {
        val cur = _configuration.value
        updateConfig(cur.copy(ditherConfig = cur.ditherConfig.copy(enabled = enabled)), triggerSinkReconfigure = true)
    }

    fun setTpdfEnabled(enabled: Boolean) {
        val cur = _configuration.value
        updateConfig(cur.copy(ditherConfig = cur.ditherConfig.copy(tpdfEnabled = enabled)), triggerSinkReconfigure = false)
    }

    fun setNoiseShapingEnabled(enabled: Boolean) {
        val cur = _configuration.value
        updateConfig(cur.copy(ditherConfig = cur.ditherConfig.copy(noiseShapingEnabled = enabled)), triggerSinkReconfigure = false)
    }

    fun setOutputBitDepth(option: OutputBitDepthOption) {
        val supported = availableBitDepthOptionsForActiveDevice()
        val chosen = if (option in supported) option else OutputBitDepthOption.AUTO_FOLLOW_STREAM
        val cur = _configuration.value
        updateConfig(cur.copy(ditherConfig = cur.ditherConfig.copy(outputBitDepth = chosen)), triggerSinkReconfigure = true)
    }

    fun setDopRequestedWhenSupported(enabled: Boolean) {
        updateConfig(_configuration.value.copy(dopRequestedWhenSupported = enabled), triggerSinkReconfigure = false)
    }

    fun applyMixerAttributesNow() {
        applyMixerAttributesInternal(_configuration.value)
    }

    private fun applyMixerAttributesInternal(cfg: AudiophileConfiguration) {
        val rawDevice = deviceManager.getRawActiveDevice()
        if (rawDevice == null) {
            _lastMixerOutcome.value = MixerApplyOutcome(
                apiSupported = isApi34Available(),
                hasModifyAudioPermission = mixerAttributesManager.hasModifyAudioSettingsPermission(),
                frameworkAccepted = false,
                appliedAttribute = null,
                message = "Aktiv çıxış cihazı tapılmadı.",
            )
            recomputeAllState(triggerSinkReconfigureIfChanged = false)
            return
        }
        val plan = _outputPlan.value
        val outcome = mixerAttributesManager.applyPreferredMixerAttributes(
            device = rawDevice,
            targetSampleRateHz = plan.requestedSampleRateHz,
            targetEncoding = plan.requestedAndroidEncoding,
            preferredBehavior = cfg.preferredMixerBehavior,
        )
        _lastMixerOutcome.value = outcome
        _diagnosticsNotice.value = outcome.message
        deviceManager.refreshDevices()
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    fun resetPreferredMixerAttributes() {
        val rawDevice = deviceManager.getRawActiveDevice()
        if (rawDevice != null && mixerAttributesManager.isApi34Available()) {
            mixerAttributesManager.clearPreferredMixerAttributes(rawDevice)
        }
        _lastMixerOutcome.value = null
        _diagnosticsNotice.value = "Preferred mixer attributes sıfırlandı."
        deviceManager.refreshDevices()
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    fun saveCurrentConfigAsDeviceProfile() {
        val dev = activeDevice.value ?: return
        scope.launch {
            val plan = _outputPlan.value
            usbAudioController.saveProfileForDevice(
                device = dev,
                config = _configuration.value,
                activeSampleRateHz = plan.requestedSampleRateHz,
                activeFormatLabel = "${plan.requestedBitDepthNumber}-bit",
            )
            _diagnosticsNotice.value = "\"${dev.deviceName}\" üçün cihaz profili saxlanıldı."
        }
    }

    fun deleteDeviceProfile(deviceKey: String) {
        scope.launch {
            usbAudioController.deleteProfile(deviceKey)
            _diagnosticsNotice.value = "Cihaz profili silindi."
        }
    }

    fun dismissNotice() {
        _diagnosticsNotice.value = null
    }

    fun analyzeExternalDsdUri(contentUri: String, displayName: String) {
        scope.launch(Dispatchers.IO) {
            val analysis = DsdAnalyzerAndDopPacketizer.analyzeUri(appContext, contentUri, displayName)
                ?: DsdFileAnalysis(
                    isDsdFile = true,
                    validationNote = "Seçilmiş fayl .dsf və ya .dff deyil.",
                )
            _dsdAnalysis.value = analysis
            recomputeAllState(triggerSinkReconfigureIfChanged = false)
        }
    }

    fun reportActiveTrack(track: AudioTrack?) {
        if (track == null) {
            currentSourceDetails = SourceAudioDetails()
            currentDecoderDetails = DecoderAudioDetails()
            _dsdAnalysis.value = null
            recomputeAllState(triggerSinkReconfigureIfChanged = false)
            return
        }

        val container = track.fileFormat.ifBlank { "Unknown" }
        currentSourceDetails = currentSourceDetails.copy(
            fileName = track.displayName.ifBlank { track.title },
            sourceContainer = container,
            sourceCodec = if (currentSourceDetails.sourceCodec == "Unknown") container else currentSourceDetails.sourceCodec,
        )

        val lowerName = track.displayName.lowercase()
        if (lowerName.endsWith(".dsf") || lowerName.endsWith(".dff")) {
            analyzeExternalDsdUri(track.contentUri, track.displayName)
        } else {
            _dsdAnalysis.value = null
        }
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    fun reportTrackFormat(format: Format) {
        val codec = format.codecs?.takeIf { it.isNotBlank() }
            ?: format.sampleMimeType?.substringAfter('/')?.uppercase()
            ?: currentSourceDetails.sourceCodec
        val container = format.containerMimeType?.substringAfter('/')?.uppercase()
            ?: currentSourceDetails.sourceContainer
        val bitrateKbps = format.bitrate.takeIf { it > 0 }?.div(1000)
        val sr = format.sampleRate.takeIf { it > 0 }
        val ch = format.channelCount.takeIf { it > 0 }
        val bits = pcmEncodingToBitDepth(format.pcmEncoding)

        currentSourceDetails = currentSourceDetails.copy(
            sourceCodec = codec,
            sourceContainer = container,
            sourceBitrateKbps = bitrateKbps ?: currentSourceDetails.sourceBitrateKbps,
            sourceSampleRateHz = sr ?: currentSourceDetails.sourceSampleRateHz,
            sourceBitDepth = bits ?: currentSourceDetails.sourceBitDepth,
            sourceChannels = ch ?: currentSourceDetails.sourceChannels,
        )
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    fun reportDecoderName(decoderName: String) {
        currentDecoderDetails = currentDecoderDetails.copy(
            decoderName = decoderName.ifBlank { "Unknown" },
            decoderStatus = "Aktiv ($decoderName)",
        )
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    fun reportDecoderInputFormat(format: Format) {
        val sr = format.sampleRate.takeIf { it > 0 }
        val bits = pcmEncodingToBitDepth(format.pcmEncoding) ?: 16
        val pcmLabel = when (format.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> "PCM 16-bit"
            C.ENCODING_PCM_24BIT -> "PCM 24-bit"
            C.ENCODING_PCM_32BIT -> "PCM 32-bit Int"
            C.ENCODING_PCM_FLOAT -> "PCM 32-bit Float"
            else -> format.sampleMimeType ?: "PCM"
        }
        currentDecoderDetails = currentDecoderDetails.copy(
            decodedPcmFormat = pcmLabel,
            decodedSampleRateHz = sr,
            decodedBitDepth = bits,
            decoderStatus = if (currentDecoderDetails.decoderName != "Unknown") "Dekodlanır" else "Media3 AudioTrack",
        )
        currentSourceDetails = currentSourceDetails.copy(
            sourceSampleRateHz = sr ?: currentSourceDetails.sourceSampleRateHz,
            sourceBitDepth = currentSourceDetails.sourceBitDepth ?: bits,
            sourceChannels = format.channelCount.takeIf { it > 0 } ?: currentSourceDetails.sourceChannels,
            sourceBitrateKbps = format.bitrate.takeIf { it > 0 }?.div(1000) ?: currentSourceDetails.sourceBitrateKbps,
        )
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    fun reportPlayerVolume(volume: Float) {
        currentPlayerVolume = volume
        recomputeAllState(triggerSinkReconfigureIfChanged = false)
    }

    private suspend fun handleDeviceRouteChanged(newDevice: OutputDeviceInfo?) {
        if (newDevice != null && newDevice.isUsbDevice && newDevice.deviceKey != lastAppliedUsbProfileKey) {
            lastAppliedUsbProfileKey = newDevice.deviceKey
            // Strictly restore saved profile ONLY for this exact deviceKey
            val profiles = usbAudioController.getOrCreateProfileForDevice(newDevice)
            if (profiles.updatedAtMillis > 0L) {
                val merged = usbAudioController.applyProfileOntoConfig(profiles, _configuration.value)
                _configuration.value = merged
                dspEngine.setAudiophileBitPerfectLock(merged.bitPerfectRequested)
                preferencesStore.saveConfiguration(merged)
            }
        } else if (newDevice == null || !newDevice.isUsbDevice) {
            lastAppliedUsbProfileKey = null
        }

        // Update preferred AudioDeviceInfo for ExoPlayer routing when manual override or USB DAC is active
        _preferredAudioDeviceRoute.value = if (newDevice != null) {
            deviceManager.getRawDeviceByKey(newDevice.deviceKey)
        } else {
            null
        }
        recomputeAllState(triggerSinkReconfigureIfChanged = true)
    }

    private fun updateConfig(next: AudiophileConfiguration, triggerSinkReconfigure: Boolean) {
        _configuration.value = next
        scope.launch(Dispatchers.IO) {
            preferencesStore.saveConfiguration(next)
        }
        recomputeAllState(triggerSinkReconfigureIfChanged = triggerSinkReconfigure)
    }

    private fun recomputeAllState(triggerSinkReconfigureIfChanged: Boolean) {
        val cfg = _configuration.value
        val dspCfg: DspConfiguration = dspProfileManager.configuration.value
        val activeDev = activeDevice.value
        val bitPerfectLockActive = cfg.bitPerfectRequested || dspEngine.isAudiophileBitPerfectLockActive()

        val sourceFmt = AudioFormatInfo(
            sampleRateHz = currentSourceDetails.sourceSampleRateHz
                ?: currentDecoderDetails.decodedSampleRateHz
                ?: 44100,
            bitDepth = currentSourceDetails.sourceBitDepth
                ?: currentDecoderDetails.decodedBitDepth
                ?: 16,
            channelCount = currentSourceDetails.sourceChannels ?: 2,
            encodingLabel = currentDecoderDetails.decodedPcmFormat,
            isFloat = currentDecoderDetails.decodedPcmFormat.contains("Float", ignoreCase = true),
        )

        val plan = hiResPlaybackController.resolveOutputPlan(
            sourceFormat = sourceFmt,
            activeDevice = activeDev,
            config = cfg,
            bitPerfectActive = bitPerfectLockActive,
            ditherProcessor = ditherProcessor,
        )
        _outputPlan.value = plan

        media3AudioProcessor.updateAudiophileOutputSettings(
            targetSampleRateHz = plan.requestedSampleRateHz,
            resamplerMode = cfg.resamplerMode,
            resamplerAlgorithm = cfg.resamplerAlgorithm,
            ditherConfig = cfg.ditherConfig,
            bitPerfectLock = bitPerfectLockActive,
        )

        val bpEval = bitPerfectController.evaluate(
            config = cfg,
            dspConfig = dspCfg,
            activeDevice = activeDev,
            sourceFormat = sourceFmt,
            playerVolume = currentPlayerVolume,
            lastMixerOutcome = _lastMixerOutcome.value,
        )
        _bitPerfectEvaluation.value = bpEval

        val dspTelemetry = dspEngine.getTelemetrySnapshot()
        _pathInspection.value = pathInspector.buildInspection(
            source = currentSourceDetails,
            decoder = currentDecoderDetails,
            dspConfig = dspCfg,
            dspTelemetry = dspTelemetry,
            audiophileConfig = cfg,
            outputPlan = plan,
            activeDevice = activeDev,
            bitPerfectEvaluation = bpEval,
            lastMixerOutcome = _lastMixerOutcome.value,
            dsdAnalysis = _dsdAnalysis.value,
            bitPerfectLockActive = bitPerfectLockActive,
        )

        val needsPcmPipeline = (!bitPerfectLockActive && dspCfg.dspEnabled && !dspCfg.bypassActive) ||
            plan.resamplingWillRun ||
            plan.ditherWillRun ||
            (bitPerfectLockActive && bpEval.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED)
        _requiresPcmProcessorPipeline.value = needsPcmPipeline

        _preferredAudioDeviceRoute.value = if (!cfg.automaticOutputEnabled && !cfg.manualDeviceKey.isNullOrBlank()) {
            deviceManager.getRawDeviceByKey(cfg.manualDeviceKey)
        } else if (activeDev?.isUsbDevice == true) {
            deviceManager.getRawDeviceByKey(activeDev.deviceKey)
        } else {
            null
        }

        val sig = plan.requestedSampleRateHz to plan.requestedBitDepthOption
        if (triggerSinkReconfigureIfChanged && lastSinkSignature != null && lastSinkSignature != sig) {
            _sinkConfigVersion.value = _sinkConfigVersion.value + 1L
        }
        lastSinkSignature = sig
    }

    private fun pcmEncodingToBitDepth(encoding: Int): Int? = when (encoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT -> 16
        C.ENCODING_PCM_24BIT -> 24
        C.ENCODING_PCM_32BIT,
        C.ENCODING_PCM_FLOAT -> 32
        else -> null
    }
}
