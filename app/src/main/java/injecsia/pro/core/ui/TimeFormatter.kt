package injecsia.pro.core.ui

import java.util.Locale

fun formatDurationMmSs(durationMillis: Long): String {
    if (durationMillis <= 0L) return "--:--"
    val totalSeconds = durationMillis / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

fun formatPositionMmSs(positionMillis: Long): String {
    val safeMillis = positionMillis.coerceAtLeast(0L)
    val totalSeconds = safeMillis / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
