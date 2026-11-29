package com.swipeclean.app.model

import android.net.Uri
import java.util.Locale

enum class MediaFilterType(val label: String) {
    PHOTOS("Photos"),
    VIDEOS("Videos")
}

enum class PhotoSource(val label: String) {
    ALL("All"),
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram"),
    GALLERY("Gallery")
}

enum class SortOrder(val label: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    LARGEST("Largest First"),
    SHUFFLE("Shuffle")
}

data class PhotoItem(
    val id: Long,
    val uri: Uri,
    val filePath: String?,
    val displayName: String,
    val bucketName: String,
    val relativePath: String,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val source: PhotoSource,
    val isMediaStore: Boolean,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L
) {
    val stableKey: String
        get() = uri.toString()

    val formattedSize: String
        get() = formatBytes(sizeBytes)

    val formattedDuration: String
        get() = formatDuration(durationMs)
}

fun detectPhotoSource(relativePath: String, filePath: String?, bucketName: String): PhotoSource {
    val combined = "$relativePath ${filePath.orEmpty()} $bucketName".lowercase(Locale.ROOT)
    return when {
        combined.contains("whatsapp") -> PhotoSource.WHATSAPP
        combined.contains("telegram") -> PhotoSource.TELEGRAM
        else -> PhotoSource.GALLERY
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    val hr = min / 60
    return if (hr > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hr, min % 60, sec)
    } else {
        String.format(Locale.US, "%d:%02d", min, sec)
    }
}
