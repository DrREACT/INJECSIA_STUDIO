package injecsia.pro.feature.audio.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import injecsia.pro.core.model.VisualizerAnalysisFrame
import injecsia.pro.core.model.VisualizerMode
import injecsia.pro.core.model.VisualizerSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun VisualizerCanvas(
    frame: VisualizerAnalysisFrame,
    settings: VisualizerSettings,
    modifier: Modifier = Modifier,
) {
    val primary = Color(settings.customPrimaryArgb).copy(alpha = settings.alpha.coerceIn(0.2f, 1f))
    val secondary = Color(settings.customSecondaryArgb).copy(alpha = settings.alpha.coerceIn(0.2f, 1f))
    val accent = Color(settings.themePreset.accentColorArgb).copy(alpha = settings.alpha.coerceIn(0.2f, 1f))
    val bg = Color(settings.themePreset.backgroundArgb)

    var phaseAngle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(frame.timestampMs, settings.rotationSpeed, settings.animSpeed) {
        if (settings.enabled && frame.hasLiveSignal) {
            phaseAngle = (phaseAngle + 1.8f * settings.rotationSpeed * settings.animSpeed) % 360f
        }
    }

    Box(
        modifier = modifier.background(bg),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (settings.showGridAndLabels) {
                drawReferenceGrid()
            }
            when (settings.activeMode) {
                VisualizerMode.SPECTRUM_ANALYZER,
                VisualizerMode.BARS_VISUALIZER -> drawBarsSpectrum(frame, settings, primary, secondary, accent)

                VisualizerMode.FREQUENCY_SPECTRUM,
                VisualizerMode.FFT_ANALYZER -> drawSmoothFftCurve(frame, primary, secondary)

                VisualizerMode.WAVEFORM,
                VisualizerMode.SOUND_WAVE -> drawWaveform(frame.waveformLeft, primary, secondary, strokeWidth = 4f)

                VisualizerMode.OSCILLOSCOPE -> drawOscilloscope(frame, primary, accent)

                VisualizerMode.STEREO_WAVEFORM -> drawStereoWaveform(frame, primary, secondary)

                VisualizerMode.STEREO_SPECTRUM -> drawStereoSpectrum(frame, primary, secondary)

                VisualizerMode.MIRROR_SPECTRUM -> drawMirrorSpectrum(frame, primary, secondary)

                VisualizerMode.CIRCULAR_SPECTRUM,
                VisualizerMode.RADIAL_VISUALIZER,
                VisualizerMode.FREQUENCY_CIRCLE -> drawCircularSpectrum(frame, primary, secondary, accent, phaseAngle)

                VisualizerMode.VU_METER,
                VisualizerMode.DIGITAL_VU -> drawDigitalVuMeter(frame, primary, secondary, accent)

                VisualizerMode.PEAK_METER -> drawPeakRmsBars(frame, showPeak = true, primary, secondary, accent)

                VisualizerMode.RMS_METER -> drawPeakRmsBars(frame, showPeak = false, primary, secondary, accent)

                VisualizerMode.STEREO_VU -> drawStereoVuBlocks(frame, primary, secondary, accent)

                VisualizerMode.ANALOG_VU -> drawAnalogVuArc(frame, primary, secondary, accent)

                VisualizerMode.PARTICLE_VISUALIZER -> drawParticleField(frame, primary, secondary, accent, phaseAngle)

                VisualizerMode.AUDIO_REACTIVE_SHAPES,
                VisualizerMode.FULLSCREEN_VISUALIZER -> drawReactiveGeometry(frame, primary, secondary, accent, phaseAngle)
            }
        }

        if (settings.showGridAndLabels) {
            val lDb = toDbLabel(frame.rmsLeft)
            val rDb = toDbLabel(frame.rmsRight)
            Text(
                text = "${settings.activeMode.displayNameAz} • ${settings.minFreqHz}-${settings.maxFreqHz}Hz • RMS L:$lDb R:$rDb",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            )
        }
    }
}

private fun DrawScope.drawReferenceGrid() {
    val gridColor = Color.White.copy(alpha = 0.08f)
    val rows = 4
    for (r in 1 until rows) {
        val y = size.height * r / rows
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
    val cols = 6
    for (c in 1 until cols) {
        val x = size.width * c / cols
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
    }
}

private fun DrawScope.drawBarsSpectrum(
    frame: VisualizerAnalysisFrame,
    settings: VisualizerSettings,
    primary: Color,
    secondary: Color,
    accent: Color,
) {
    val bins = frame.spectrumBins
    val peaks = frame.peakBins
    if (bins.isEmpty()) return
    val count = bins.size
    val gap = max(2f, size.width / (count * 5f))
    val barW = ((size.width - gap * (count + 1)) / count).coerceAtLeast(2f)
    val brush = if (settings.gradientEnabled) {
        Brush.verticalGradient(listOf(accent, secondary, primary))
    } else {
        Brush.verticalGradient(listOf(primary, primary))
    }

    for (i in 0 until count) {
        val x = gap + i * (barW + gap)
        val mag = bins[i].coerceIn(0f, 1f)
        val barH = (mag * size.height * 0.88f).coerceAtLeast(3f)
        drawRoundRect(
            brush = brush,
            topLeft = Offset(x, size.height - barH),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barW * 0.35f, barW * 0.35f),
        )
        val peakMag = peaks.getOrElse(i) { mag }.coerceIn(0f, 1f)
        val peakY = (size.height - peakMag * size.height * 0.88f - 4f).coerceIn(4f, size.height - 4f)
        drawRect(
            color = accent,
            topLeft = Offset(x, peakY),
            size = Size(barW, 3f),
        )
    }
}

private fun DrawScope.drawSmoothFftCurve(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
) {
    val mags = frame.fftMagnitudes
    if (mags.isEmpty()) return
    val points = min(128, mags.size)
    val path = Path()
    val fillPath = Path()
    fillPath.moveTo(0f, size.height)
    for (i in 0 until points) {
        val x = (i.toFloat() / (points - 1)) * size.width
        val mag = mags[i].coerceIn(0f, 1f)
        val y = size.height - (mag * size.height * 0.85f)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        fillPath.lineTo(x, y)
    }
    fillPath.lineTo(size.width, size.height)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(listOf(primary.copy(alpha = 0.45f), Color.Transparent)),
    )
    drawPath(
        path = path,
        brush = Brush.horizontalGradient(listOf(primary, secondary)),
        style = Stroke(width = 3.5f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawWaveform(
    wave: FloatArray,
    primary: Color,
    secondary: Color,
    strokeWidth: Float,
) {
    if (wave.isEmpty()) return
    val centerY = size.height / 2f
    val path = Path()
    for (i in wave.indices) {
        val x = (i.toFloat() / (wave.size - 1)) * size.width
        val y = centerY - wave[i].coerceIn(-1f, 1f) * (size.height * 0.42f)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
        path = path,
        brush = Brush.horizontalGradient(listOf(primary, secondary)),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawOscilloscope(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    accent: Color,
) {
    drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1f)
    drawWaveform(frame.waveformLeft, primary, accent, strokeWidth = 3f)
}

private fun DrawScope.drawStereoWaveform(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
) {
    val q1 = size.height * 0.28f
    val q3 = size.height * 0.72f
    val amp = size.height * 0.20f
    val pathL = Path()
    val pathR = Path()
    val lWave = frame.waveformLeft
    val rWave = frame.waveformRight
    for (i in lWave.indices) {
        val x = (i.toFloat() / (lWave.size - 1)) * size.width
        val yl = q1 - lWave[i].coerceIn(-1f, 1f) * amp
        val yr = q3 - rWave[i].coerceIn(-1f, 1f) * amp
        if (i == 0) {
            pathL.moveTo(x, yl)
            pathR.moveTo(x, yr)
        } else {
            pathL.lineTo(x, yl)
            pathR.lineTo(x, yr)
        }
    }
    drawPath(pathL, color = primary, style = Stroke(2.8f, cap = StrokeCap.Round))
    drawPath(pathR, color = secondary, style = Stroke(2.8f, cap = StrokeCap.Round))
}

private fun DrawScope.drawStereoSpectrum(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
) {
    val bins = frame.spectrumBins
    if (bins.isEmpty()) return
    val halfH = size.height / 2f
    val gap = 3f
    val barW = ((size.width - gap * (bins.size + 1)) / bins.size).coerceAtLeast(2f)
    for (i in bins.indices) {
        val x = gap + i * (barW + gap)
        val hL = (bins[i] * (frame.rmsLeft + 0.35f) * halfH).coerceIn(2f, halfH - 4f)
        val hR = (bins[i] * (frame.rmsRight + 0.35f) * halfH).coerceIn(2f, halfH - 4f)
        drawRect(primary, Offset(x, halfH - hL), Size(barW, hL))
        drawRect(secondary, Offset(x, halfH + 2f), Size(barW, hR))
    }
}

private fun DrawScope.drawMirrorSpectrum(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
) {
    val bins = frame.spectrumBins
    if (bins.isEmpty()) return
    val midY = size.height / 2f
    val gap = 3f
    val barW = ((size.width - gap * (bins.size + 1)) / bins.size).coerceAtLeast(2f)
    for (i in bins.indices) {
        val x = gap + i * (barW + gap)
        val h = (bins[i] * midY * 0.88f).coerceAtLeast(3f)
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(secondary, primary, secondary)),
            topLeft = Offset(x, midY - h),
            size = Size(barW, h * 2f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
        )
    }
}

private fun DrawScope.drawCircularSpectrum(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
    accent: Color,
    phaseAngle: Float,
) {
    val bins = frame.spectrumBins
    if (bins.isEmpty()) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val baseRadius = min(size.width, size.height) * 0.24f
    val maxReach = min(size.width, size.height) * 0.22f
    drawCircle(
        color = primary.copy(alpha = 0.25f),
        radius = baseRadius * (1f + frame.bassEnergy * 0.2f),
        center = center,
        style = Stroke(width = 3f),
    )
    for (i in bins.indices) {
        val angleDeg = (360f * i / bins.size) + phaseAngle
        val rad = angleDeg * (PI / 180.0)
        val innerR = baseRadius
        val outerR = baseRadius + (bins[i].coerceIn(0f, 1f) * maxReach)
        val start = Offset(
            center.x + (innerR * cos(rad)).toFloat(),
            center.y + (innerR * sin(rad)).toFloat(),
        )
        val end = Offset(
            center.x + (outerR * cos(rad)).toFloat(),
            center.y + (outerR * sin(rad)).toFloat(),
        )
        drawLine(
            color = if (i % 3 == 0) accent else if (i % 2 == 0) primary else secondary,
            start = start,
            end = end,
            strokeWidth = 4.5f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawDigitalVuMeter(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
    accent: Color,
) {
    val segs = 24
    val padX = size.width * 0.08f
    val usableW = size.width - padX * 2
    val segW = (usableW - (segs - 1) * 4f) / segs
    val barH = size.height * 0.22f
    val channels = listOf(frame.peakLeft to size.height * 0.24f, frame.peakRight to size.height * 0.56f)
    for ((level, yTop) in channels) {
        val activeCount = (level.coerceIn(0f, 1f) * segs).toInt()
        for (s in 0 until segs) {
            val x = padX + s * (segW + 4f)
            val segColor = when {
                s >= segs * 0.85 -> accent
                s >= segs * 0.6 -> secondary
                else -> primary
            }
            drawRoundRect(
                color = if (s < activeCount) segColor else segColor.copy(alpha = 0.14f),
                topLeft = Offset(x, yTop),
                size = Size(segW, barH),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
    }
}

private fun DrawScope.drawPeakRmsBars(
    frame: VisualizerAnalysisFrame,
    showPeak: Boolean,
    primary: Color,
    secondary: Color,
    accent: Color,
) {
    val lVal = if (showPeak) frame.peakLeft else frame.rmsLeft
    val rVal = if (showPeak) frame.peakRight else frame.rmsRight
    val midVal = frame.midEnergy
    val values = listOf(lVal, rVal, frame.bassEnergy, midVal, frame.highEnergy)
    val gap = size.width * 0.05f
    val w = (size.width - gap * (values.size + 1)) / values.size
    values.forEachIndexed { idx, v ->
        val x = gap + idx * (w + gap)
        val h = (v.coerceIn(0f, 1f) * size.height * 0.82f).coerceAtLeast(6f)
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(accent, secondary, primary)),
            topLeft = Offset(x, size.height - h - 16f),
            size = Size(w, h),
            cornerRadius = CornerRadius(12f, 12f),
        )
    }
}

private fun DrawScope.drawStereoVuBlocks(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
    accent: Color,
) {
    val halfW = size.width / 2f
    val lH = (frame.rmsLeft.coerceIn(0f, 1f) * size.height * 0.8f).coerceAtLeast(8f)
    val rH = (frame.rmsRight.coerceIn(0f, 1f) * size.height * 0.8f).coerceAtLeast(8f)
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(accent, primary)),
        topLeft = Offset(halfW * 0.25f, size.height - lH - 12f),
        size = Size(halfW * 0.5f, lH),
        cornerRadius = CornerRadius(12f, 12f),
    )
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(accent, secondary)),
        topLeft = Offset(halfW + halfW * 0.25f, size.height - rH - 12f),
        size = Size(halfW * 0.5f, rH),
        cornerRadius = CornerRadius(12f, 12f),
    )
}

private fun DrawScope.drawAnalogVuArc(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
    accent: Color,
) {
    val centers = listOf(
        Offset(size.width * 0.28f, size.height * 0.85f) to frame.rmsLeft,
        Offset(size.width * 0.72f, size.height * 0.85f) to frame.rmsRight,
    )
    val radius = min(size.width * 0.22f, size.height * 0.65f)
    centers.forEach { (pivot, level) ->
        drawArc(
            color = primary.copy(alpha = 0.35f),
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(pivot.x - radius, pivot.y - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = 8f, cap = StrokeCap.Round),
        )
        drawArc(
            color = accent,
            startAngle = 310f,
            sweepAngle = 30f,
            useCenter = false,
            topLeft = Offset(pivot.x - radius, pivot.y - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = 8f, cap = StrokeCap.Round),
        )
        val needleDeg = 200f + (level.coerceIn(0f, 1f) * 140f)
        val rad = needleDeg * (PI / 180.0)
        val tip = Offset(
            pivot.x + (radius * 0.92f * cos(rad)).toFloat(),
            pivot.y + (radius * 0.92f * sin(rad)).toFloat(),
        )
        drawLine(secondary, pivot, tip, strokeWidth = 5f, cap = StrokeCap.Round)
        drawCircle(accent, radius = 8f, center = pivot)
    }
}

private fun DrawScope.drawParticleField(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
    accent: Color,
    phaseAngle: Float,
) {
    val bins = frame.spectrumBins
    if (bins.isEmpty()) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val maxR = min(size.width, size.height) * 0.45f
    bins.forEachIndexed { idx, energy ->
        val angle = ((idx * 137.5f + phaseAngle) % 360f) * (PI / 180.0)
        val dist = maxR * (0.2f + 0.8f * ((idx % 7) / 6f)) * (0.6f + energy * 0.7f)
        val pos = Offset(
            center.x + (dist * cos(angle)).toFloat(),
            center.y + (dist * sin(angle)).toFloat(),
        )
        val r = 4f + energy * 16f
        val col = if (idx % 4 == 0) accent else if (idx % 2 == 0) primary else secondary
        drawCircle(col.copy(alpha = 0.78f), radius = r, center = pos)
    }
}

private fun DrawScope.drawReactiveGeometry(
    frame: VisualizerAnalysisFrame,
    primary: Color,
    secondary: Color,
    accent: Color,
    phaseAngle: Float,
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val maxR = min(size.width, size.height) * 0.42f
    val rings = listOf(
        frame.bassEnergy to primary,
        frame.midEnergy to secondary,
        frame.highEnergy to accent,
    )
    rings.forEachIndexed { ringIdx, (energy, col) ->
        val sides = 5 + ringIdx * 2
        val radius = maxR * (0.35f + ringIdx * 0.22f) * (0.75f + energy * 0.55f)
        val path = Path()
        for (s in 0 until sides) {
            val ang = ((360f * s / sides) + phaseAngle * (if (ringIdx % 2 == 0) 1f else -1f)) * (PI / 180.0)
            val pt = Offset(
                center.x + (radius * cos(ang)).toFloat(),
                center.y + (radius * sin(ang)).toFloat(),
            )
            if (s == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        path.close()
        drawPath(path, col, style = Stroke(width = 4f + energy * 4f))
    }
}

private fun toDbLabel(rms: Float): String {
    if (rms <= 1e-4f) return "-inf dB"
    val db = 20f * kotlin.math.log10(rms)
    return String.format("%.1fdB", db)
}
