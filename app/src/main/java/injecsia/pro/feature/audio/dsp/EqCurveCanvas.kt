package injecsia.pro.feature.audio.dsp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import injecsia.pro.core.model.ParametricEqBand
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln

/**
 * Logarithmic real-time frequency response graph (20 Hz .. 20 kHz, -18 .. +18 dB)
 * rendered strictly from calculated BiquadFilter coefficients.
 * Supports optional interactive drag-and-drop nodes for Parametric EQ editing.
 */
@Composable
fun EqFrequencyResponseCanvas(
    frequenciesHz: List<Double>,
    responseDb: List<Float>,
    isActive: Boolean,
    nyquistHz: Double,
    modifier: Modifier = Modifier,
    height: Dp = 176.dp,
    dbRange: Float = 18f,
    peqNodes: List<ParametricEqBand> = emptyList(),
    selectedNodeId: Long? = null,
    onSelectNode: ((Long) -> Unit)? = null,
    onDragNode: ((bandId: Long, newFreqHz: Float, newGainDb: Float) -> Unit)? = null,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val zeroLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerLowest

    val minLog = ln(20.0)
    val maxLog = ln(20_000.0)

    fun freqToX(freqHz: Double, width: Float): Float {
        val ratio = ((ln(freqHz.coerceIn(20.0, 20_000.0)) - minLog) / (maxLog - minLog)).toFloat()
        return ratio.coerceIn(0f, 1f) * width
    }

    fun xToFreq(x: Float, width: Float): Float {
        val ratio = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f).toDouble()
        return exp(minLog + ratio * (maxLog - minLog)).toFloat()
    }

    fun dbToY(db: Float, heightPx: Float): Float {
        val norm = (db.coerceIn(-dbRange, dbRange) + dbRange) / (2f * dbRange)
        return (1f - norm) * heightPx
    }

    fun yToDb(y: Float, heightPx: Float): Float {
        val norm = 1f - (y / heightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return (norm * 2f * dbRange - dbRange).coerceIn(-24f, 24f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("dsp_eq_curve_canvas"),
        shape = MaterialTheme.shapes.medium,
        color = surfaceBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp)) {
            var draggedBandId: Long? = null
            val interactiveModifier = if (onDragNode != null && peqNodes.isNotEmpty()) {
                Modifier
                    .fillMaxSize()
                    .pointerInput(peqNodes, selectedNodeId) {
                        detectTapGestures { offset ->
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val nearest = peqNodes.minByOrNull { node ->
                                val nx = freqToX(node.frequencyHz.toDouble(), w)
                                val ny = dbToY(node.gainDb, h)
                                hypot(nx - offset.x, ny - offset.y)
                            }
                            if (nearest != null) {
                                onSelectNode?.invoke(nearest.id)
                            }
                        }
                    }
                    .pointerInput(peqNodes) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val target = peqNodes.minByOrNull { node ->
                                    val nx = freqToX(node.frequencyHz.toDouble(), w)
                                    val ny = dbToY(node.gainDb, h)
                                    hypot(nx - startOffset.x, ny - startOffset.y)
                                }
                                draggedBandId = if (target != null) {
                                    val nx = freqToX(target.frequencyHz.toDouble(), w)
                                    val ny = dbToY(target.gainDb, h)
                                    if (hypot(nx - startOffset.x, ny - startOffset.y) <= 72f) target.id else null
                                } else {
                                    null
                                }
                                draggedBandId?.let { onSelectNode?.invoke(it) }
                            },
                            onDrag = { change, _ ->
                                val activeId = draggedBandId ?: return@detectDragGestures
                                change.consume()
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val newFreq = xToFreq(change.position.x, w)
                                val newDb = yToDb(change.position.y, h)
                                onDragNode.invoke(activeId, newFreq, newDb)
                            },
                            onDragEnd = { draggedBandId = null },
                            onDragCancel = { draggedBandId = null },
                        )
                    }
            } else {
                Modifier.fillMaxSize()
            }

            Canvas(modifier = interactiveModifier) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                // Vertical log-grid lines (31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k)
                val gridFreqs = listOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
                gridFreqs.forEach { f ->
                    val gx = freqToX(f, w)
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                }

                // Horizontal dB lines
                listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
                    val gy = dbToY(db, h)
                    drawLine(
                        color = if (db == 0f) zeroLineColor else gridColor,
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = if (db == 0f) 1.5f else 1f,
                    )
                }

                // Nyquist boundary indicator if < 20 kHz (e.g., 44.1kHz -> 22.05kHz)
                if (nyquistHz in 4000.0..19999.0) {
                    val nx = freqToX(nyquistHz, w)
                    drawLine(
                        color = errorColor.copy(alpha = 0.6f),
                        start = Offset(nx, 0f),
                        end = Offset(nx, h),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                    )
                }

                // Real computed frequency response curve
                if (frequenciesHz.size == responseDb.size && frequenciesHz.size >= 2) {
                    val linePath = Path()
                    val fillPath = Path()
                    val zeroY = dbToY(0f, h)

                    frequenciesHz.forEachIndexed { idx, freq ->
                        val px = freqToX(freq, w)
                        val py = dbToY(if (isActive) responseDb[idx] else 0f, h)
                        if (idx == 0) {
                            linePath.moveTo(px, py)
                            fillPath.moveTo(px, zeroY)
                            fillPath.lineTo(px, py)
                        } else {
                            linePath.lineTo(px, py)
                            fillPath.lineTo(px, py)
                        }
                        if (idx == frequenciesHz.lastIndex) {
                            fillPath.lineTo(px, zeroY)
                            fillPath.close()
                        }
                    }

                    val curveColor = if (isActive) primaryColor else zeroLineColor
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                curveColor.copy(alpha = 0.28f),
                                curveColor.copy(alpha = 0.03f),
                            ),
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = curveColor,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                // Parametric EQ interactive nodes
                peqNodes.forEach { node ->
                    val nx = freqToX(node.frequencyHz.toDouble(), w)
                    val ny = dbToY(node.gainDb, h)
                    val isSelected = node.id == selectedNodeId
                    val nodeColor = when {
                        !node.enabled -> zeroLineColor
                        isSelected -> secondaryColor
                        else -> primaryColor
                    }
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.35f),
                        radius = if (isSelected) 16f else 12f,
                        center = Offset(nx, ny),
                    )
                    drawCircle(
                        color = nodeColor,
                        radius = if (isSelected) 12f else 9f,
                        center = Offset(nx, ny),
                    )
                }
            }

            Text(
                text = "20 Hz",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomStart).background(surfaceBg.copy(alpha = 0.7f)),
            )
            Text(
                text = "1 kHz",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomCenter).background(surfaceBg.copy(alpha = 0.7f)),
            )
            Text(
                text = "20 kHz",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomEnd).background(surfaceBg.copy(alpha = 0.7f)),
            )
        }
    }
}

fun formatHzLabel(freqHz: Float): String {
    return when {
        freqHz >= 1000f -> {
            val k = freqHz / 1000f
            if (k % 1f < 0.05f) "${k.toInt()}k" else String.format(java.util.Locale.US, "%.1fk", k)
        }
        freqHz % 1f < 0.05f -> "${freqHz.toInt()}"
        else -> String.format(java.util.Locale.US, "%.1f", freqHz)
    }
}
