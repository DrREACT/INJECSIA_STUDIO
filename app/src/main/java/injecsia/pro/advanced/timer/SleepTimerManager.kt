package injecsia.pro.advanced.timer

import injecsia.pro.core.model.SleepTimerMode
import injecsia.pro.core.model.SleepTimerState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates Audio Sleep Timer countdown, fade-out, and End-of-Track / End-of-Chapter modes.
 * Respects Audiophile Bit-Perfect lock by disallowing illegal software attenuation during Bit-Perfect.
 */
class SleepTimerManager(
    private val isBitPerfectLockedProvider: () -> Boolean = { false },
    private val onApplyFadeVolume: (Float) -> Unit = {},
    private val onExpireStopPlayback: () -> Unit = {},
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var dynamicApplyFade: ((Float) -> Unit)? = null
    private var dynamicExpireAction: (() -> Unit)? = null

    fun attachPlaybackCallbacks(
        applyFadeVolume: (Float) -> Unit,
        expireStopPlayback: () -> Unit,
    ) {
        dynamicApplyFade = applyFadeVolume
        dynamicExpireAction = expireStopPlayback
    }

    fun startMinutesTimer(
        minutes: Int,
        fadeOutEnabled: Boolean = _state.value.fadeOutEnabled,
        fadeDurationSeconds: Int = _state.value.fadeDurationSeconds,
    ) {
        val safeMinutes = minutes.coerceIn(1, 360)
        val totalMs = safeMinutes * 60_000L
        val bitPerfectLocked = isBitPerfectLockedProvider()
        tickerJob?.cancel()
        _state.value = SleepTimerState(
            isActive = true,
            mode = SleepTimerMode.DURATION_MINUTES,
            configuredMinutes = safeMinutes,
            remainingMillis = totalMs,
            totalMillis = totalMs,
            fadeOutEnabled = fadeOutEnabled,
            fadeDurationSeconds = fadeDurationSeconds.coerceIn(3, 30),
            isFadingOut = false,
            bitPerfectFadeWarning = fadeOutEnabled && bitPerfectLocked,
        )

        tickerJob = scope.launch {
            var remaining = totalMs
            while (isActive && remaining > 0L) {
                delay(500L)
                remaining = (remaining - 500L).coerceAtLeast(0L)
                val current = _state.value
                if (!current.isActive || current.mode != SleepTimerMode.DURATION_MINUTES) break

                val fadeMs = current.fadeDurationSeconds * 1000L
                val bitPerfectNow = isBitPerfectLockedProvider()
                val shouldFade = current.fadeOutEnabled && !bitPerfectNow && remaining <= fadeMs
                if (shouldFade && fadeMs > 0L) {
                    val factor = (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0.02f, 1.0f)
                    dispatchFadeVolume(factor)
                }

                _state.value = current.copy(
                    remainingMillis = remaining,
                    isFadingOut = shouldFade,
                    bitPerfectFadeWarning = current.fadeOutEnabled && bitPerfectNow,
                )
            }
            if (isActive && _state.value.isActive && _state.value.mode == SleepTimerMode.DURATION_MINUTES) {
                triggerExpiry()
            }
        }
    }

    fun startEndOfTrackTimer(fadeOutEnabled: Boolean = _state.value.fadeOutEnabled) {
        tickerJob?.cancel()
        _state.value = SleepTimerState(
            isActive = true,
            mode = SleepTimerMode.END_OF_TRACK,
            configuredMinutes = 0,
            remainingMillis = 0L,
            totalMillis = 0L,
            fadeOutEnabled = fadeOutEnabled,
            bitPerfectFadeWarning = fadeOutEnabled && isBitPerfectLockedProvider(),
        )
    }

    fun startEndOfChapterTimer(fadeOutEnabled: Boolean = _state.value.fadeOutEnabled) {
        tickerJob?.cancel()
        _state.value = SleepTimerState(
            isActive = true,
            mode = SleepTimerMode.END_OF_CHAPTER,
            configuredMinutes = 0,
            remainingMillis = 0L,
            totalMillis = 0L,
            fadeOutEnabled = fadeOutEnabled,
            bitPerfectFadeWarning = fadeOutEnabled && isBitPerfectLockedProvider(),
        )
    }

    fun addMinutes(deltaMinutes: Int) {
        val current = _state.value
        if (!current.isActive || current.mode != SleepTimerMode.DURATION_MINUTES) return
        val deltaMs = deltaMinutes * 60_000L
        val nextRem = (current.remainingMillis + deltaMs).coerceAtLeast(60_000L)
        val nextTotal = maxOf(current.totalMillis, nextRem)
        dispatchFadeVolume(1.0f)
        _state.value = current.copy(
            remainingMillis = nextRem,
            totalMillis = nextTotal,
            isFadingOut = false,
        )
    }

    fun setFadeOutEnabled(enabled: Boolean) {
        val bitPerfectNow = isBitPerfectLockedProvider()
        _state.value = _state.value.copy(
            fadeOutEnabled = enabled,
            bitPerfectFadeWarning = enabled && bitPerfectNow,
        )
    }

    fun onMediaItemNaturalEndedOrTransitioned(isChapterOrTrackEnd: Boolean) {
        if (!isChapterOrTrackEnd) return
        val current = _state.value
        if (!current.isActive) return
        if (current.mode == SleepTimerMode.END_OF_TRACK || current.mode == SleepTimerMode.END_OF_CHAPTER) {
            triggerExpiry()
        }
    }

    fun cancelTimer() {
        tickerJob?.cancel()
        tickerJob = null
        dispatchFadeVolume(1.0f)
        _state.value = SleepTimerState(
            isActive = false,
            fadeOutEnabled = _state.value.fadeOutEnabled,
            fadeDurationSeconds = _state.value.fadeDurationSeconds,
        )
    }

    private fun triggerExpiry() {
        tickerJob?.cancel()
        tickerJob = null
        dispatchExpire()
        // Restore unity volume right after pausing so next play starts cleanly at 1.0f
        dispatchFadeVolume(1.0f)
        _state.value = SleepTimerState(
            isActive = false,
            fadeOutEnabled = _state.value.fadeOutEnabled,
            fadeDurationSeconds = _state.value.fadeDurationSeconds,
        )
    }

    private fun dispatchFadeVolume(vol: Float) {
        dynamicApplyFade?.invoke(vol) ?: onApplyFadeVolume(vol)
    }

    private fun dispatchExpire() {
        dynamicExpireAction?.invoke() ?: onExpireStopPlayback()
    }
}
