package com.swipeclean.app.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swipeclean.app.R
import com.swipeclean.app.model.PhotoItem
import com.swipeclean.app.model.PhotoSource
import com.swipeclean.app.ui.theme.BorderSubtle
import com.swipeclean.app.ui.theme.DeleteRed
import com.swipeclean.app.ui.theme.GalleryViolet
import com.swipeclean.app.ui.theme.KeepGreen
import com.swipeclean.app.ui.theme.SurfaceDark
import com.swipeclean.app.ui.theme.TelegramBlue
import com.swipeclean.app.ui.theme.TextPrimary
import com.swipeclean.app.ui.theme.TextSecondary
import com.swipeclean.app.ui.theme.WhatsAppGreen
import com.swipeclean.app.util.VideoPreviewSampler
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class SwipeDirection {
    LEFT,
    RIGHT
}

@Composable
fun SwipeCardDeck(
    photos: List<PhotoItem>,
    imageLoader: ImageLoader,
    swipeCommands: SharedFlow<SwipeDirection>,
    onSwipeLeft: (PhotoItem) -> Unit,
    onSwipeRight: (PhotoItem) -> Unit,
    onPhotoClick: (PhotoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val swipeThresholdPx = screenWidthPx * 0.28f
    val dismissTargetPx = screenWidthPx * 1.45f

    // Preload next 3 thumbnails
    LaunchedEffect(photos.take(4).map { it.stableKey }) {
        photos.drop(1).take(3).forEach { nextPhoto ->
            val request = ImageRequest.Builder(context)
                .data(nextPhoto.uri)
                .size(1080, 1440)
                .build()
            imageLoader.enqueue(request)
        }
    }

    val topPhoto = photos.firstOrNull() ?: return
    val nextPhoto = photos.getOrNull(1)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        key(topPhoto.stableKey) {
            val scope = rememberCoroutineScope()
            val offsetX = remember { Animatable(0f) }
            val offsetY = remember { Animatable(0f) }
            var isDismissing by remember { mutableStateOf(false) }

            val dragProgress = (abs(offsetX.value) / swipeThresholdPx).coerceIn(0f, 1f)

            suspend fun animateDismiss(direction: SwipeDirection) {
                if (isDismissing) return
                isDismissing = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val targetX = if (direction == SwipeDirection.RIGHT) dismissTargetPx else -dismissTargetPx
                offsetX.animateTo(
                    targetValue = targetX,
                    animationSpec = tween(durationMillis = 220)
                )
                if (direction == SwipeDirection.RIGHT) {
                    onSwipeRight(topPhoto)
                } else {
                    onSwipeLeft(topPhoto)
                }
            }

            LaunchedEffect(topPhoto.stableKey) {
                swipeCommands.collect { direction ->
                    animateDismiss(direction)
                }
            }

            // Second card peeking underneath
            if (nextPhoto != null) {
                val nextScale = 0.93f + (0.07f * dragProgress)
                val nextTranslationY = (1f - dragProgress) * with(density) { 18.dp.toPx() }
                val nextAlpha = 0.65f + (0.35f * dragProgress)

                PhotoSwipeCard(
                    photo = nextPhoto,
                    imageLoader = imageLoader,
                    swipeFractionX = 0f,
                    isActiveCard = false,
                    onClick = {},
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .graphicsLayer {
                            scaleX = nextScale
                            scaleY = nextScale
                            translationY = nextTranslationY
                            alpha = nextAlpha
                        }
                )
            }

            // Active top swipeable card
            val swipeFractionX = (offsetX.value / swipeThresholdPx).coerceIn(-1.2f, 1.2f)
            val rotationDeg = (offsetX.value / screenWidthPx) * 18f

            PhotoSwipeCard(
                photo = topPhoto,
                imageLoader = imageLoader,
                swipeFractionX = swipeFractionX,
                isActiveCard = true,
                onClick = {
                    if (!isDismissing && abs(offsetX.value) < 12f) {
                        onPhotoClick(topPhoto)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .graphicsLayer {
                        translationX = offsetX.value
                        translationY = offsetY.value
                        rotationZ = rotationDeg
                    }
                    .pointerInput(topPhoto.stableKey) {
                        val velocityTracker = VelocityTracker()
                        detectDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                            },
                            onDragEnd = {
                                if (isDismissing) return@detectDragGestures
                                val velocityX = velocityTracker.calculateVelocity().x
                                val curX = offsetX.value
                                val shouldSwipeRight = curX > swipeThresholdPx || (velocityX > 950f && curX > 40f)
                                val shouldSwipeLeft = curX < -swipeThresholdPx || (velocityX < -950f && curX < -40f)

                                scope.launch {
                                    when {
                                        shouldSwipeRight -> animateDismiss(SwipeDirection.RIGHT)
                                        shouldSwipeLeft -> animateDismiss(SwipeDirection.LEFT)
                                        else -> {
                                            launch {
                                                offsetX.animateTo(
                                                    0f,
                                                    spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                            launch {
                                                offsetY.animateTo(
                                                    0f,
                                                    spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                if (isDismissing) return@detectDragGestures
                                scope.launch {
                                    launch { offsetX.animateTo(0f, spring()) }
                                    launch { offsetY.animateTo(0f, spring()) }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                if (isDismissing) return@detectDragGestures
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                scope.launch {
                                    offsetX.snapTo(offsetX.value + dragAmount.x)
                                    offsetY.snapTo((offsetY.value + dragAmount.y * 0.45f).coerceIn(-180f, 180f))
                                }
                            }
                        )
                    }
            )
        }
    }
}

@Composable
private fun PhotoSwipeCard(
    photo: PhotoItem,
    imageLoader: ImageLoader,
    swipeFractionX: Float,
    isActiveCard: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keepAlpha = swipeFractionX.coerceIn(0f, 1f)
    val deleteAlpha = (-swipeFractionX).coerceIn(0f, 1f)

    var previewFrames by remember(photo.stableKey) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var currentFrameIndex by remember(photo.stableKey) { mutableIntStateOf(0) }

    // When this video card is active in front of the user, sample 5 frames across the video and animate them!
    if (isActiveCard && photo.isVideo) {
        LaunchedEffect(photo.stableKey) {
            val frames = VideoPreviewSampler.loadPreviewFrames(
                context = context,
                uri = photo.uri,
                filePath = photo.filePath,
                durationMs = photo.durationMs,
                frameCount = 5
            )
            previewFrames = frames
        }

        if (previewFrames.isNotEmpty()) {
            LaunchedEffect(previewFrames) {
                while (true) {
                    delay(440) // Smooth ~2.3 FPS animated GIF preview
                    currentFrameIndex = (currentFrameIndex + 1) % previewFrames.size
                }
            }
        }
    }

    val borderColor = when {
        keepAlpha > 0.08f -> KeepGreen.copy(alpha = (keepAlpha * 0.9f).coerceIn(0f, 0.9f))
        deleteAlpha > 0.08f -> DeleteRed.copy(alpha = (deleteAlpha * 0.9f).coerceIn(0f, 0.9f))
        else -> BorderSubtle.copy(alpha = 0.65f)
    }

    Card(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        ),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(if (keepAlpha > 0.08f || deleteAlpha > 0.08f) 2.5.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val currentFrame = if (previewFrames.isNotEmpty()) {
                previewFrames.getOrNull(currentFrameIndex)
            } else null

            if (currentFrame != null) {
                // Animated multi-frame GIF preview
                Image(
                    bitmap = currentFrame.asImageBitmap(),
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.18f)
                )

                Image(
                    bitmap = currentFrame.asImageBitmap(),
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Initial scene screenshot (beginning of video / image)
                AsyncImage(
                    model = remember(photo.stableKey) {
                        ImageRequest.Builder(context)
                            .data(photo.uri)
                            .size(1200, 1600)
                            .crossfade(120)
                            .build()
                    },
                    imageLoader = imageLoader,
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.18f)
                )

                AsyncImage(
                    model = remember(photo.stableKey) {
                        ImageRequest.Builder(context)
                            .data(photo.uri)
                            .size(1200, 1600)
                            .crossfade(120)
                            .build()
                    },
                    imageLoader = imageLoader,
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Center Play Icon if it's a video
            if (photo.isVideo) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.50f),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Play,
                            contentDescription = stringResource(R.string.cd_play_full_video),
                            tint = Color.White,
                            modifier = Modifier
                                .size(28.dp)
                                .padding(start = 3.dp)
                        )
                    }
                }
            }

            // Directional color tint overlay while dragging
            if (keepAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(KeepGreen.copy(alpha = keepAlpha * 0.18f))
                )
            } else if (deleteAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DeleteRed.copy(alpha = deleteAlpha * 0.22f))
                )
            }

            // Top gradient scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                        )
                    )
            )

            // Top row: Source badge + Video Duration & GIF preview indicator + Zoom hint
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SourceBadge(source = photo.source, bucketName = photo.bucketName)
                    if (photo.isVideo) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.68f),
                            border = BorderStroke(
                                1.dp,
                                if (previewFrames.isNotEmpty()) KeepGreen.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.25f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AppIcons.Play,
                                    contentDescription = null,
                                    tint = if (previewFrames.isNotEmpty()) KeepGreen else Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (previewFrames.isNotEmpty()) {
                                        stringResource(R.string.badge_gif_preview, photo.formattedDuration)
                                    } else {
                                        photo.formattedDuration
                                    },
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = if (photo.isVideo) AppIcons.Play else AppIcons.ZoomIn,
                        contentDescription = stringResource(
                            if (photo.isVideo) R.string.cd_play_full_video else R.string.cd_inspect_fullscreen
                        ),
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp)
                    )
                }
            }

            // Frame dots indicator at bottom of preview for videos
            if (photo.isVideo && previewFrames.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 76.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    previewFrames.indices.forEach { index ->
                        Box(
                            modifier = Modifier
                                .size(if (index == currentFrameIndex) 6.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index == currentFrameIndex) KeepGreen else Color.White.copy(alpha = 0.4f)
                                )
                        )
                    }
                }
            }

            // KEEP Stamp (left side when swiping right)
            if (keepAlpha > 0.05f) {
                SwipeStamp(
                    label = stringResource(R.string.stamp_keep),
                    color = KeepGreen,
                    rotation = -14f,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 24.dp, top = 76.dp)
                        .alpha(keepAlpha)
                )
            }

            // DELETE Stamp (right side when swiping left)
            if (deleteAlpha > 0.05f) {
                SwipeStamp(
                    label = stringResource(R.string.stamp_delete),
                    color = DeleteRed,
                    rotation = 14f,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 24.dp, top = 76.dp)
                        .alpha(deleteAlpha)
                )
            }

            // Bottom metadata scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.90f)
                            )
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = photo.displayName,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val unknownDateText = stringResource(R.string.unknown_date)
                        val dateText = remember(photo.dateAddedSec, unknownDateText) {
                            formatPhotoDate(photo.dateAddedSec, unknownDateText)
                        }
                        val dims = if (photo.width > 0 && photo.height > 0) {
                            " • ${photo.width}×${photo.height}"
                        } else ""
                        val durationText = if (photo.isVideo) " • ${photo.formattedDuration}" else ""
                        Text(
                            text = "$dateText$dims$durationText",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = photo.formattedSize,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SourceBadge(
    source: PhotoSource,
    bucketName: String,
    modifier: Modifier = Modifier
) {
    val (accent, icon) = sourceVisuals(source)
    val sourceLabel = stringResource(source.labelRes)
    val label = if (bucketName.isNotBlank() && !bucketName.equals(sourceLabel, ignoreCase = true)) {
        "$sourceLabel • $bucketName"
    } else {
        sourceLabel
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = sourceLabel,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SwipeStamp(
    label: String,
    color: Color,
    rotation: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .rotate(rotation)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .border(3.5.dp, color, RoundedCornerShape(12.dp))
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 3.sp
        )
    }
}

fun sourceVisuals(source: PhotoSource): Pair<Color, ImageVector> {
    return when (source) {
        PhotoSource.WHATSAPP -> WhatsAppGreen to AppIcons.Chat
        PhotoSource.TELEGRAM -> TelegramBlue to AppIcons.Send
        PhotoSource.GALLERY -> GalleryViolet to AppIcons.Photo
        PhotoSource.ALL -> TextPrimary to AppIcons.Grid
    }
}

fun formatPhotoDate(epochSeconds: Long, unknownLabel: String = "Unknown date"): String {
    if (epochSeconds <= 0L) return unknownLabel
    val formatter = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault())
    return formatter.format(Date(epochSeconds * 1000L))
}
