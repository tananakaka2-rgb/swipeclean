package com.swipeclean.app.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.swipeclean.app.model.PhotoItem
import com.swipeclean.app.model.detectPhotoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class DirectDeleteResult(
    val deleted: List<PhotoItem>,
    val remainingForMediaStoreRequest: List<PhotoItem>,
    val failed: List<PhotoItem>
)

class KeptPhotoStore(context: Context) {
    private val prefs = context.getSharedPreferences("swipeclean_prefs", Context.MODE_PRIVATE)

    fun loadKeptKeys(): Set<String> {
        return prefs.getStringSet(KEY_KEPT_URIS, emptySet())?.toSet() ?: emptySet()
    }

    fun saveKeptKeys(keys: Set<String>) {
        prefs.edit().putStringSet(KEY_KEPT_URIS, keys.toSet()).apply()
    }

    fun isInstantDeleteEnabled(): Boolean {
        return prefs.getBoolean(KEY_INSTANT_DELETE, false)
    }

    fun setInstantDeleteEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INSTANT_DELETE, enabled).apply()
    }

    fun clearKeptKeys() {
        prefs.edit().remove(KEY_KEPT_URIS).apply()
    }

    companion object {
        private const val KEY_KEPT_URIS = "kept_photo_uris"
        private const val KEY_INSTANT_DELETE = "instant_delete_enabled"
    }
}

class PhotoRepository(private val context: Context) {

    suspend fun loadAllMedia(): List<PhotoItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<PhotoItem>()
        val seenPaths = HashSet<String>()

        // 1. MediaStore Images
        loadMediaStoreImages(result, seenPaths)

        // 2. MediaStore Videos
        loadMediaStoreVideos(result, seenPaths)

        // 3. Fallback folder scan for WhatsApp & Telegram images (.nomedia, Sent, etc.)
        loadFallbackImages(result, seenPaths)

        // 4. Fallback folder scan for WhatsApp & Telegram videos
        loadFallbackVideos(result, seenPaths)

        result.sortByDescending { it.dateAddedSec }
        result
    }

    private fun loadMediaStoreImages(result: MutableList<PhotoItem>, seenPaths: MutableSet<String>) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            add(MediaStore.Images.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            add(MediaStore.Images.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = buildString {
            append("${MediaStore.Images.Media.SIZE} > 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                append(" AND ${MediaStore.MediaColumns.IS_TRASHED} = 0")
                append(" AND ${MediaStore.MediaColumns.IS_PENDING} = 0")
            }
        }

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Image" else "Image"
                    val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "Gallery" else "Gallery"
                    val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "image/*" else "image/*"
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relativePath = if (relCol >= 0) cursor.getString(relCol) ?: "" else ""

                    val lowerPath = "${relativePath} ${filePath.orEmpty()}".lowercase(Locale.ROOT)
                    if (lowerPath.contains("/.thumbnails") || lowerPath.contains("whatsapp stickers")) {
                        continue
                    }

                    if (!filePath.isNullOrBlank()) {
                        seenPaths.add(filePath.lowercase(Locale.ROOT))
                    }

                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val source = detectPhotoSource(relativePath, filePath, bucketName)

                    result.add(
                        PhotoItem(
                            id = id,
                            uri = uri,
                            filePath = filePath,
                            displayName = displayName,
                            bucketName = bucketName,
                            relativePath = relativePath,
                            dateAddedSec = dateAdded,
                            sizeBytes = size,
                            width = width,
                            height = height,
                            mimeType = mimeType,
                            source = source,
                            isMediaStore = true,
                            isVideo = false,
                            durationMs = 0L
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
        }
    }

    private fun loadMediaStoreVideos(result: MutableList<PhotoItem>, seenPaths: MutableSet<String>) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DURATION)
            @Suppress("DEPRECATION")
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = buildString {
            append("${MediaStore.Video.Media.SIZE} > 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                append(" AND ${MediaStore.MediaColumns.IS_TRASHED} = 0")
                append(" AND ${MediaStore.MediaColumns.IS_PENDING} = 0")
            }
        }

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Video" else "Video"
                    val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "Videos" else "Videos"
                    val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "video/*" else "video/*"
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relativePath = if (relCol >= 0) cursor.getString(relCol) ?: "" else ""

                    if (!filePath.isNullOrBlank()) {
                        seenPaths.add(filePath.lowercase(Locale.ROOT))
                    }

                    val uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val source = detectPhotoSource(relativePath, filePath, bucketName)

                    result.add(
                        PhotoItem(
                            id = id,
                            uri = uri,
                            filePath = filePath,
                            displayName = displayName,
                            bucketName = bucketName,
                            relativePath = relativePath,
                            dateAddedSec = dateAdded,
                            sizeBytes = size,
                            width = width,
                            height = height,
                            mimeType = mimeType,
                            source = source,
                            isMediaStore = true,
                            isVideo = true,
                            durationMs = duration
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
        }
    }

    private fun loadFallbackImages(result: MutableList<PhotoItem>, seenPaths: MutableSet<String>) {
        val extRoot = Environment.getExternalStorageDirectory()
        val extraDirs = listOf(
            File(extRoot, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images"),
            File(extRoot, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent"),
            File(extRoot, "WhatsApp/Media/WhatsApp Images"),
            File(extRoot, "Android/media/org.telegram.messenger/Telegram/Telegram Images"),
            File(extRoot, "Telegram/Telegram Images"),
            File(extRoot, "Pictures/Telegram"),
            File(extRoot, "Pictures/WhatsApp")
        )

        val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")

        for (dir in extraDirs) {
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) continue
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (!file.isFile || file.length() <= 0L) continue
                val ext = file.extension.lowercase(Locale.ROOT)
                if (ext !in imageExtensions) continue

                val normPath = file.absolutePath.lowercase(Locale.ROOT)
                if (normPath in seenPaths) continue
                seenPaths.add(normPath)

                val relative = file.parentFile?.absolutePath
                    ?.removePrefix(extRoot.absolutePath)
                    ?.trimStart('/')
                    ?: dir.name
                val bucket = dir.name
                val source = detectPhotoSource(relative, file.absolutePath, bucket)
                val syntheticId = -kotlin.math.abs(file.absolutePath.hashCode().toLong()) - 1L

                result.add(
                    PhotoItem(
                        id = syntheticId,
                        uri = Uri.fromFile(file),
                        filePath = file.absolutePath,
                        displayName = file.name,
                        bucketName = bucket,
                        relativePath = relative,
                        dateAddedSec = file.lastModified() / 1000L,
                        sizeBytes = file.length(),
                        width = 0,
                        height = 0,
                        mimeType = "image/$ext",
                        source = source,
                        isMediaStore = false,
                        isVideo = false,
                        durationMs = 0L
                    )
                )
            }
        }
    }

    private fun loadFallbackVideos(result: MutableList<PhotoItem>, seenPaths: MutableSet<String>) {
        val extRoot = Environment.getExternalStorageDirectory()
        val extraDirs = listOf(
            File(extRoot, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video"),
            File(extRoot, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/Sent"),
            File(extRoot, "WhatsApp/Media/WhatsApp Video"),
            File(extRoot, "Android/media/org.telegram.messenger/Telegram/Telegram Video"),
            File(extRoot, "Telegram/Telegram Video"),
            File(extRoot, "Movies/Telegram"),
            File(extRoot, "Movies/WhatsApp")
        )

        val videoExtensions = setOf("mp4", "mkv", "webm", "avi", "3gp", "mov", "m4v")

        for (dir in extraDirs) {
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) continue
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (!file.isFile || file.length() <= 0L) continue
                val ext = file.extension.lowercase(Locale.ROOT)
                if (ext !in videoExtensions) continue

                val normPath = file.absolutePath.lowercase(Locale.ROOT)
                if (normPath in seenPaths) continue
                seenPaths.add(normPath)

                val relative = file.parentFile?.absolutePath
                    ?.removePrefix(extRoot.absolutePath)
                    ?.trimStart('/')
                    ?: dir.name
                val bucket = dir.name
                val source = detectPhotoSource(relative, file.absolutePath, bucket)
                val syntheticId = -kotlin.math.abs(file.absolutePath.hashCode().toLong()) - 1000000L

                var durationMs = 0L
                try {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(file.absolutePath)
                    val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    durationMs = durStr?.toLongOrNull() ?: 0L
                    retriever.release()
                } catch (_: Exception) {
                }

                result.add(
                    PhotoItem(
                        id = syntheticId,
                        uri = Uri.fromFile(file),
                        filePath = file.absolutePath,
                        displayName = file.name,
                        bucketName = bucket,
                        relativePath = relative,
                        dateAddedSec = file.lastModified() / 1000L,
                        sizeBytes = file.length(),
                        width = 0,
                        height = 0,
                        mimeType = "video/$ext",
                        source = source,
                        isMediaStore = false,
                        isVideo = true,
                        durationMs = durationMs
                    )
                )
            }
        }
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    suspend fun attemptDirectDelete(photos: List<PhotoItem>): DirectDeleteResult =
        withContext(Dispatchers.IO) {
            val deleted = mutableListOf<PhotoItem>()
            val needsMediaStorePrompt = mutableListOf<PhotoItem>()
            val failed = mutableListOf<PhotoItem>()
            val pathsToRescan = mutableListOf<String>()

            val canUseAllFiles = hasAllFilesAccess()

            for (photo in photos) {
                if (canUseAllFiles && !photo.filePath.isNullOrBlank()) {
                    val file = File(photo.filePath)
                    val fileRemoved = !file.exists() || file.delete()
                    if (fileRemoved) {
                        if (photo.isMediaStore) {
                            try {
                                context.contentResolver.delete(photo.uri, null, null)
                            } catch (_: Exception) {
                            }
                        }
                        pathsToRescan.add(photo.filePath)
                        deleted.add(photo)
                    } else if (photo.isMediaStore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        needsMediaStorePrompt.add(photo)
                    } else {
                        failed.add(photo)
                    }
                } else if (!photo.isMediaStore && !photo.filePath.isNullOrBlank()) {
                    val file = File(photo.filePath)
                    if (!file.exists() || file.delete()) {
                        pathsToRescan.add(photo.filePath)
                        deleted.add(photo)
                    } else {
                        failed.add(photo)
                    }
                } else if (photo.isMediaStore) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        needsMediaStorePrompt.add(photo)
                    } else {
                        try {
                            val rows = context.contentResolver.delete(photo.uri, null, null)
                            if (rows > 0) deleted.add(photo) else failed.add(photo)
                        } catch (_: Exception) {
                            failed.add(photo)
                        }
                    }
                } else {
                    failed.add(photo)
                }
            }

            if (pathsToRescan.isNotEmpty()) {
                try {
                    MediaScannerConnection.scanFile(
                        context,
                        pathsToRescan.toTypedArray(),
                        null,
                        null
                    )
                } catch (_: Exception) {
                }
            }

            DirectDeleteResult(
                deleted = deleted,
                remainingForMediaStoreRequest = needsMediaStorePrompt,
                failed = failed
            )
        }
}
