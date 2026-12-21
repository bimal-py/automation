package com.yhh.autopost.feature.media.presentation.util

import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import java.util.Locale

/** 32_000 → "0:32", 3_723_000 → "1:02:03". */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

/** 24_300_000 → "24 MB", 1_400_000_000 → "1.4 GB". */
fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", bytes / 1e9)
    bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
    else -> "${(bytes / 1000).coerceAtLeast(1)} KB"
}

/** "0:32 · 1080×1920 · 24 MB", leaving out what is unknown. */
fun DeviceMediaEntity.details(): String = listOfNotNull(
    durationMs.takeIf { it > 0 }?.let(::formatDuration),
    if (width > 0 && height > 0) "$width×$height" else null,
    sizeBytes.takeIf { it > 0 }?.let(::formatSize),
).joinToString(" · ")
