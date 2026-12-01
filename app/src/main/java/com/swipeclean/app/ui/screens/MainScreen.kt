package com.swipeclean.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import com.swipeclean.app.R
import com.swipeclean.app.model.MediaFilterType
import com.swipeclean.app.model.PhotoItem
import com.swipeclean.app.model.PhotoSource
import com.swipeclean.app.model.SortOrder
import com.swipeclean.app.model.formatBytes
import com.swipeclean.app.ui.components.AppIcons
import com.swipeclean.app.ui.components.SwipeCardDeck
import com.swipeclean.app.ui.components.SwipeDirection
import com.swipeclean.app.ui.components.sourceVisuals
import com.swipeclean.app.ui.theme.BgDark
import com.swipeclean.app.ui.theme.BorderSubtle
import com.swipeclean.app.ui.theme.DeleteRed
import com.swipeclean.app.ui.theme.KeepGreen
import com.swipeclean.app.ui.theme.SurfaceDark
import com.swipeclean.app.ui.theme.SurfaceElevated
import com.swipeclean.app.ui.theme.TextPrimary
import com.swipeclean.app.ui.theme.TextSecondary
import com.swipeclean.app.ui.theme.UndoAmber
import com.swipeclean.app.viewmodel.SwipeCleanUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    state: SwipeCleanUiState,
    hasMediaPermission: Boolean,
    imageLoader: ImageLoader,
    onRequestMediaPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onSelectMediaType: (MediaFilterType) -> Unit,
    onSelectSource: (PhotoSource) -> Unit,
    onSelectSortOrder: (SortOrder) -> Unit,
    onSwipeLeft: (PhotoItem) -> Unit,
    onSwipeRight: (PhotoItem) -> Unit,
    onUndo: () -> Unit,
    onRestoreFromTrash: (PhotoItem) -> Unit,
    onRestoreAllTrash: () -> Unit,
    onEmptyTrash: () -> Unit,
    onToggleInstantDelete: (Boolean) -> Unit,
    onResetKeptHistory: () -> Unit,
    onRefresh: () -> Unit,
    onClearSnackbar: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val swipeCommands = remember { MutableSharedFlow<SwipeDirection>(extraBufferCapacity = 2) }
    val scope = rememberCoroutineScope()

    var showTrashSheet by remember { mutableStateOf(false) }
    var inspectingPhoto by remember { mutableStateOf<PhotoItem?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearSnackbar()
        }
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (!hasMediaPermission) {
                PermissionOnboarding(
                    onRequestPermission = onRequestMediaPermission,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Top Header Bar
                TopBar(
                    state = state,
                    showMenu = showMenu,
                    showSortMenu = showSortMenu,
                    onOpenTrash = { showTrashSheet = true },
                    onToggleMenu = { showMenu = it },
                    onToggleSortMenu = { showSortMenu = it },
                    onSelectSortOrder = {
                        showSortMenu = false
                        onSelectSortOrder(it)
                    },
                    onToggleInstantDelete = { enabled ->
                        if (enabled && !state.hasAllFilesAccess) {
                            showMenu = false
                            onRequestAllFilesAccess()
                        } else {
                            onToggleInstantDelete(enabled)
                        }
                    },
                    onRequestAllFilesAccess = {
                        showMenu = false
                        onRequestAllFilesAccess()
                    },
                    onResetHistory = {
                        showMenu = false
                        onResetKeptHistory()
                    },
                    onRefresh = {
                        showMenu = false
                        onRefresh()
                    }
                )

                // Primary Mode Toggle: Photos vs Videos (Never mixed!)
                MediaTypeSegmentedToggle(
                    selectedType = state.selectedMediaType,
                    photosCount = state.unreviewedPhotosCount,
                    videosCount = state.unreviewedVideosCount,
                    onSelectType = onSelectMediaType
                )

                // Source Filter Row (All / WhatsApp / Telegram / Gallery) within selected mode
                SourceFilterRow(
                    selectedSource = state.selectedSource,
                    counts = state.countsBySource,
                    onSelectSource = onSelectSource
                )

                // Main Deck Area
                val deck = state.currentDeck
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.isLoading -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = KeepGreen)
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.loading_scanning),
                                    color = TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        deck.isEmpty() -> {
                            EmptyDeckView(
                                selectedMediaType = state.selectedMediaType,
                                selectedSource = state.selectedSource,
                                otherTypeCount = if (state.selectedMediaType == MediaFilterType.PHOTOS) {
                                    state.unreviewedVideosCount
                                } else {
                                    state.unreviewedPhotosCount
                                },
                                trashCount = state.trashQueue.size,
                                keptCount = state.keptKeys.size,
                                onOpenTrash = { showTrashSheet = true },
                                onSwitchToAll = { onSelectSource(PhotoSource.ALL) },
                                onSwitchMediaType = {
                                    onSelectMediaType(
                                        if (state.selectedMediaType == MediaFilterType.PHOTOS) {
                                            MediaFilterType.VIDEOS
                                        } else {
                                            MediaFilterType.PHOTOS
                                        }
                                    )
                                },
                                onResetHistory = onResetKeptHistory
                            )
                        }

                        else -> {
                            SwipeCardDeck(
                                photos = deck,
                                imageLoader = imageLoader,
                                swipeCommands = swipeCommands,
                                onSwipeLeft = onSwipeLeft,
                                onSwipeRight = onSwipeRight,
                                onPhotoClick = { inspectingPhoto = it }
                            )
                        }
                    }
                }

                // Bottom Action Buttons + Hint
                BottomActionDock(
                    canSwipe = !state.isLoading && deck.isNotEmpty(),
                    canUndo = state.undoStack.isNotEmpty(),
                    instantDeleteActive = state.instantDeleteEnabled && state.hasAllFilesAccess,
                    onDeleteClick = {
                        scope.launch { swipeCommands.emit(SwipeDirection.LEFT) }
                    },
                    onUndoClick = onUndo,
                    onKeepClick = {
                        scope.launch { swipeCommands.emit(SwipeDirection.RIGHT) }
                    }
                )
            }
        }
    }

    if (showTrashSheet) {
        TrashReviewSheet(
            trashQueue = state.trashQueue,
            imageLoader = imageLoader,
            onDismiss = { showTrashSheet = false },
            onRestorePhoto = onRestoreFromTrash,
            onRestoreAll = onRestoreAllTrash,
            onConfirmDeleteAll = onEmptyTrash
        )
    }

    inspectingPhoto?.let { photo ->
        FullScreenPhotoDialog(
            photo = photo,
            imageLoader = imageLoader,
            onDismiss = { inspectingPhoto = null }
        )
    }
}

@Composable
private fun MediaTypeSegmentedToggle(
    selectedType: MediaFilterType,
    photosCount: Int,
    videosCount: Int,
    onSelectType: (MediaFilterType) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Photos Segment
            val photosSelected = selectedType == MediaFilterType.PHOTOS
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectType(MediaFilterType.PHOTOS) },
                shape = RoundedCornerShape(12.dp),
                color = if (photosSelected) SurfaceElevated else Color.Transparent,
                border = if (photosSelected) BorderStroke(1.dp, KeepGreen.copy(alpha = 0.7f)) else null
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Photo,
                        contentDescription = null,
                        tint = if (photosSelected) KeepGreen else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.media_type_photos),
                        color = if (photosSelected) TextPrimary else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (photosSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (photosSelected) KeepGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f)
                    ) {
                        Text(
                            text = photosCount.toString(),
                            color = if (photosSelected) KeepGreen else TextSecondary.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            // Videos Segment
            val videosSelected = selectedType == MediaFilterType.VIDEOS
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectType(MediaFilterType.VIDEOS) },
                shape = RoundedCornerShape(12.dp),
                color = if (videosSelected) SurfaceElevated else Color.Transparent,
                border = if (videosSelected) BorderStroke(1.dp, KeepGreen.copy(alpha = 0.7f)) else null
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Video,
                        contentDescription = null,
                        tint = if (videosSelected) KeepGreen else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.media_type_videos),
                        color = if (videosSelected) TextPrimary else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (videosSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (videosSelected) KeepGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f)
                    ) {
                        Text(
                            text = videosCount.toString(),
                            color = if (videosSelected) KeepGreen else TextSecondary.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    state: SwipeCleanUiState,
    showMenu: Boolean,
    showSortMenu: Boolean,
    onOpenTrash: () -> Unit,
    onToggleMenu: (Boolean) -> Unit,
    onToggleSortMenu: (Boolean) -> Unit,
    onSelectSortOrder: (SortOrder) -> Unit,
    onToggleInstantDelete: (Boolean) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onResetHistory: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.app_name),
                    color = TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                )
                if (state.instantDeleteEnabled && state.hasAllFilesAccess) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = DeleteRed.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, DeleteRed.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.Bolt,
                                contentDescription = null,
                                tint = DeleteRed,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = stringResource(R.string.badge_instant),
                                color = DeleteRed,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            if (state.totalDeletedCountSession > 0) {
                Text(
                    text = stringResource(
                        R.string.session_freed,
                        formatBytes(state.totalFreedBytesSession),
                        state.totalDeletedCountSession
                    ),
                    color = KeepGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            // Trash Queue Pill
            val trashCount = state.trashQueue.size
            Surface(
                shape = RoundedCornerShape(50),
                color = if (trashCount > 0) DeleteRed.copy(alpha = 0.18f) else SurfaceElevated,
                border = BorderStroke(
                    1.dp,
                    if (trashCount > 0) DeleteRed.copy(alpha = 0.7f) else BorderSubtle
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenTrash)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.cd_trash_queue),
                        tint = if (trashCount > 0) DeleteRed else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (trashCount > 0) {
                            stringResource(R.string.trash_count_size, trashCount, formatBytes(state.trashTotalBytes))
                        } else {
                            stringResource(R.string.trash_label)
                        },
                        color = if (trashCount > 0) Color.White else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Sort Button
            Box {
                IconButton(onClick = { onToggleSortMenu(true) }) {
                    Icon(
                        imageVector = AppIcons.Sort,
                        contentDescription = stringResource(R.string.cd_sort_media),
                        tint = TextPrimary
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { onToggleSortMenu(false) },
                    containerColor = SurfaceElevated
                ) {
                    SortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(order.labelRes),
                                    color = if (state.sortOrder == order) KeepGreen else TextPrimary,
                                    fontWeight = if (state.sortOrder == order) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            trailingIcon = {
                                if (state.sortOrder == order) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = KeepGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            onClick = { onSelectSortOrder(order) }
                        )
                    }
                }
            }

            // Overflow Options Menu
            Box {
                IconButton(onClick = { onToggleMenu(true) }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = TextPrimary
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { onToggleMenu(false) },
                    containerColor = SurfaceElevated
                ) {
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(end = 12.dp)) {
                                    Text(
                                        text = stringResource(R.string.menu_instant_delete),
                                        color = TextPrimary,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = stringResource(
                                            if (state.hasAllFilesAccess) {
                                                R.string.menu_instant_delete_desc
                                            } else {
                                                R.string.menu_instant_delete_requires_access
                                            }
                                        ),
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = state.instantDeleteEnabled && state.hasAllFilesAccess,
                                    onCheckedChange = { onToggleInstantDelete(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = DeleteRed)
                                )
                            }
                        },
                        onClick = {
                            onToggleInstantDelete(!(state.instantDeleteEnabled && state.hasAllFilesAccess))
                        }
                    )
                    HorizontalDivider(color = BorderSubtle)
                    if (!state.hasAllFilesAccess) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_enable_all_files), color = TextPrimary) },
                            leadingIcon = {
                                Icon(AppIcons.Folder, contentDescription = null, tint = UndoAmber)
                            },
                            onClick = onRequestAllFilesAccess
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_refresh_media), color = TextPrimary) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TextSecondary)
                        },
                        onClick = onRefresh
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_reset_history), color = TextPrimary) },
                        leadingIcon = {
                            Icon(AppIcons.Undo, contentDescription = null, tint = TextSecondary)
                        },
                        onClick = onResetHistory
                    )
                    HorizontalDivider(color = BorderSubtle)
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_buy_coffee), color = TextPrimary) },
                        onClick = {
                            onToggleMenu(false)
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://buymeacoffee.com/rendor")).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceFilterRow(
    selectedSource: PhotoSource,
    counts: Map<PhotoSource, Int>,
    onSelectSource: (PhotoSource) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PhotoSource.entries.forEach { source ->
            val selected = selectedSource == source
            val (accent, icon) = sourceVisuals(source)
            val count = counts[source] ?: 0

            Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) accent.copy(alpha = 0.2f) else SurfaceDark,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accent else BorderSubtle
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelectSource(source) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) accent else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(source.labelRes),
                        color = if (selected) TextPrimary else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = count.toString(),
                        color = if (selected) accent else TextSecondary.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomActionDock(
    canSwipe: Boolean,
    canUndo: Boolean,
    instantDeleteActive: Boolean,
    onDeleteClick: () -> Unit,
    onUndoClick: () -> Unit,
    onKeepClick: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Delete button (Swipe Left)
            ActionCircleButton(
                icon = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cd_delete_item),
                accent = DeleteRed,
                sizeDp = 66,
                iconSizeDp = 32,
                enabled = canSwipe,
                onClick = onDeleteClick
            )

            // Undo button
            ActionCircleButton(
                icon = AppIcons.Undo,
                contentDescription = stringResource(R.string.cd_undo_swipe),
                accent = UndoAmber,
                sizeDp = 50,
                iconSizeDp = 24,
                enabled = canUndo,
                onClick = onUndoClick
            )

            // Keep button (Swipe Right)
            ActionCircleButton(
                icon = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.cd_keep_item),
                accent = KeepGreen,
                sizeDp = 66,
                iconSizeDp = 32,
                enabled = canSwipe,
                onClick = onKeepClick
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        AnimatedVisibility(visible = canSwipe, enter = fadeIn(), exit = fadeOut()) {
            Text(
                text = stringResource(
                    if (instantDeleteActive) R.string.hint_swipe_instant else R.string.hint_swipe_trash
                ),
                color = TextSecondary.copy(alpha = 0.75f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.04f),
            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.4f)),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://buymeacoffee.com/rendor")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {}
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.menu_buy_coffee),
                    color = TextSecondary.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ActionCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accent: Color,
    sizeDp: Int,
    iconSizeDp: Int,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val activeAccent = if (enabled) accent else TextSecondary.copy(alpha = 0.35f)
    Surface(
        shape = CircleShape,
        color = if (enabled) accent.copy(alpha = 0.14f) else SurfaceDark,
        border = BorderStroke(1.5.dp, if (enabled) accent.copy(alpha = 0.75f) else BorderSubtle.copy(alpha = 0.5f)),
        shadowElevation = if (enabled) 6.dp else 0.dp,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = activeAccent,
                modifier = Modifier.size(iconSizeDp.dp)
            )
        }
    }
}

@Composable
private fun EmptyDeckView(
    selectedMediaType: MediaFilterType,
    selectedSource: PhotoSource,
    otherTypeCount: Int,
    trashCount: Int,
    keptCount: Int,
    onOpenTrash: () -> Unit,
    onSwitchToAll: () -> Unit,
    onSwitchMediaType: () -> Unit,
    onResetHistory: () -> Unit
) {
    val isPhotos = selectedMediaType == MediaFilterType.PHOTOS
    val sourceLabel = stringResource(selectedSource.labelRes)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = KeepGreen.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, KeepGreen.copy(alpha = 0.5f)),
            modifier = Modifier.size(74.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = KeepGreen,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = when {
                selectedSource == PhotoSource.ALL && isPhotos -> stringResource(R.string.empty_all_photos)
                selectedSource == PhotoSource.ALL && !isPhotos -> stringResource(R.string.empty_all_videos)
                isPhotos -> stringResource(R.string.empty_source_photos, sourceLabel)
                else -> stringResource(R.string.empty_source_videos, sourceLabel)
            },
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (trashCount > 0) {
                stringResource(R.string.empty_trash_waiting, trashCount)
            } else {
                stringResource(R.string.empty_all_reviewed)
            },
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        if (trashCount > 0) {
            Button(
                onClick = onOpenTrash,
                colors = ButtonDefaults.buttonColors(containerColor = DeleteRed, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
            ) {
                Text(stringResource(R.string.action_review_empty_trash, trashCount), fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (otherTypeCount > 0) {
            Button(
                onClick = onSwitchMediaType,
                colors = ButtonDefaults.buttonColors(containerColor = KeepGreen, contentColor = Color.Black),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = stringResource(
                        if (isPhotos) R.string.action_review_videos_remaining else R.string.action_review_photos_remaining,
                        otherTypeCount
                    ),
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (selectedSource != PhotoSource.ALL) {
            OutlinedButton(
                onClick = onSwitchToAll,
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = stringResource(if (isPhotos) R.string.action_view_all_photos else R.string.action_view_all_videos),
                    color = TextPrimary
                )
            }
        } else if (keptCount > 0) {
            OutlinedButton(
                onClick = onResetHistory,
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.action_review_kept_again, keptCount), color = TextPrimary)
            }
        }
    }
}

@Composable
private fun PermissionOnboarding(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = KeepGreen.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, KeepGreen.copy(alpha = 0.45f)),
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = AppIcons.Photo,
                    contentDescription = null,
                    tint = KeepGreen,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.onboarding_title),
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.onboarding_subtitle),
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(containerColor = KeepGreen, contentColor = Color.Black),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(
                text = stringResource(R.string.onboarding_allow_button),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
