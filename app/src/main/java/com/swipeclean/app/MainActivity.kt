package com.swipeclean.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import com.swipeclean.app.ui.screens.MainScreen
import com.swipeclean.app.ui.theme.SwipeCleanTheme
import com.swipeclean.app.viewmodel.DeleteEvent
import com.swipeclean.app.viewmodel.SwipeCleanViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SwipeCleanViewModel by viewModels()
    private val hasPermissionState = mutableStateOf(false)

    private val mediaPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = checkMediaPermission()
        hasPermissionState.value = granted
        if (granted) {
            viewModel.refreshAccessAndLoad()
        }
    }

    private val allFilesAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshAccessAndLoad()
    }

    private val mediaStoreDeleteLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onMediaStoreDeleteResult(result.resultCode == Activity.RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        hasPermissionState.value = checkMediaPermission()
        if (hasPermissionState.value) {
            viewModel.refreshAccessAndLoad()
        }

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val hasPermission by hasPermissionState

            val imageLoader = remember {
                ImageLoader.Builder(applicationContext)
                    .components {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            add(ImageDecoderDecoder.Factory())
                        } else {
                            add(GifDecoder.Factory())
                        }
                        add(VideoFrameDecoder.Factory())
                    }
                    .crossfade(true)
                    .build()
            }

            LaunchedEffect(Unit) {
                viewModel.deleteEvents.collect { event ->
                    when (event) {
                        is DeleteEvent.RequestMediaStoreDelete -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && event.uris.isNotEmpty()) {
                                val pendingIntent = MediaStore.createDeleteRequest(
                                    contentResolver,
                                    event.uris
                                )
                                val request = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                mediaStoreDeleteLauncher.launch(request)
                            }
                        }
                    }
                }
            }

            SwipeCleanTheme {
                MainScreen(
                    state = uiState,
                    hasMediaPermission = hasPermission,
                    imageLoader = imageLoader,
                    onRequestMediaPermission = { requestMediaPermissions() },
                    onRequestAllFilesAccess = { openAllFilesAccessSettings() },
                    onSelectMediaType = viewModel::selectMediaType,
                    onSelectSource = viewModel::selectSource,
                    onSelectSortOrder = viewModel::selectSortOrder,
                    onSwipeLeft = viewModel::swipeLeftDelete,
                    onSwipeRight = viewModel::swipeRightKeep,
                    onUndo = viewModel::undoLastSwipe,
                    onRestoreFromTrash = viewModel::restoreFromTrash,
                    onRestoreAllTrash = viewModel::restoreAllFromTrash,
                    onEmptyTrash = viewModel::executeEmptyTrash,
                    onToggleInstantDelete = viewModel::setInstantDeleteEnabled,
                    onResetKeptHistory = viewModel::resetKeptHistory,
                    onRefresh = viewModel::refreshAccessAndLoad,
                    onClearSnackbar = viewModel::clearSnackbar
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = checkMediaPermission()
        val wasGranted = hasPermissionState.value
        hasPermissionState.value = granted
        if (granted && !wasGranted) {
            viewModel.refreshAccessAndLoad()
        }
    }

    private fun checkMediaPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val img = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            val vid = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            val partial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
            } else false
            (img && vid) || partial
        } else {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestMediaPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        mediaPermissionLauncher.launch(perms)
    }

    private fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                allFilesAccessLauncher.launch(intent)
            } catch (_: Exception) {
                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                allFilesAccessLauncher.launch(intent)
            }
        }
    }
}
