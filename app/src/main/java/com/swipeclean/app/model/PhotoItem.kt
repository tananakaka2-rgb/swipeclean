package com.swipeclean.app.model

import android.net.Uri
import androidx.annotation.StringRes
import com.swipeclean.app.R
import java.util.Locale

enum class MediaFilterType(@StringRes val labelRes: Int) {
    PHOTOS(R.string.media_type_photos),
    VIDEOS(R.string.media_type_videos)
}

enum class PhotoSource(@StringRes val labelRes: Int) {
    ALL(R.string.source_all),
    WHATSAPP(R.string.source_whatsapp),
    TELEGRAM(R.string.source_telegram),
    GALLERY(R.string.source_gallery)
}

enum class SortOrder(@StringRes val labelRes: Int) {
    NEWEST(R.string.sort_newest),
    OLDEST(R.string.sort_oldest),
    LARGEST(R.string.sort_largest),
    SHUFFLE(R.string.sort_shuffle)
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
