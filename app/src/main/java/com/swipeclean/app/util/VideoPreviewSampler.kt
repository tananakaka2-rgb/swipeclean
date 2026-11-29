package com.swipeclean.app.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object VideoPreviewSampler {
    // Keep up to 15 video preview frame sets in memory (cache key: uri string)
    private val memoryCache = object : LruCache<String, List<Bitmap>>(15) {}

    suspend fun loadPreviewFrames(
        context: Context,
        uri: Uri,
        filePath: String?,
        durationMs: Long,
        frameCount: Int = 5
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val cacheKey = uri.toString()
        val cached = memoryCache.get(cacheKey)
        if (cached != null && cached.isNotEmpty()) {
            return@withContext cached
        }

        val retriever = MediaMetadataRetriever()
        try {
            if (!filePath.isNullOrBlank() && File(filePath).canRead()) {
                retriever.setDataSource(filePath)
            } else {
                retriever.setDataSource(context, uri)
            }

            val totalDurationUs = if (durationMs > 0) {
                durationMs * 1000L
            } else {
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                (durStr?.toLongOrNull() ?: 3000L) * 1000L
            }.coerceAtLeast(1_000_000L)

            val targetWidth = 540
            val targetHeight = 960

            val stepUs = totalDurationUs / (frameCount + 1)
            val frames = mutableListOf<Bitmap>()

            for (i in 1..frameCount) {
                val timeUs = stepUs * i
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    try {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            targetWidth,
                            targetHeight
                        )
                    } catch (_: Exception) {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (frame != null) {
                    frames.add(frame)
                }
            }

            // Fallback: at least extract initial beginning scene frame
            if (frames.isEmpty()) {
                val firstFrame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (firstFrame != null) {
                    frames.add(firstFrame)
                }
            }

            if (frames.isNotEmpty()) {
                memoryCache.put(cacheKey, frames)
            }
            frames
        } catch (_: Exception) {
            emptyList()
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}
