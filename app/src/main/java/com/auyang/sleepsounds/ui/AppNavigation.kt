package com.auyang.sleepsounds.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun SleepSoundsApp(
    viewModel: SleepSoundsViewModel,
    onRequestPermissions: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = context.findActivity()

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearMessage()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { contentPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(contentPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    state = state,
                    onRequestPermissions = onRequestPermissions,
                    onOpenAppSettings = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    },
                    onStartRecording = {
                        viewModel.startRecording()
                        navController.navigate(Routes.RECORDING)
                    },
                    onOpenRecording = {
                        navController.navigate(Routes.RECORDING)
                    },
                    onOpenSession = { sessionId ->
                        viewModel.selectSession(sessionId)
                        navController.navigate("${Routes.SESSION}/$sessionId")
                    },
                    onToggleAudition = viewModel::startOrFinishAudition,
                    onToggleTaggedFilter = viewModel::toggleTaggedFilter,
                    onLeave = viewModel::cancelAuditionForNavigation,
                )
            }

            composable(Routes.RECORDING) {
                RecordingScreen(
                    state = state,
                    onStop = {
                        viewModel.stopRecording()
                        navController.popBackStack(Routes.HOME, inclusive = false)
                    },
                    onBack = {
                        navController.popBackStack(Routes.HOME, inclusive = false)
                    },
                )
            }

            composable(
                route = "${Routes.SESSION}/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) { entry ->
                val sessionId = entry.arguments?.getLong("sessionId") ?: return@composable
                LaunchedEffect(sessionId) {
                    viewModel.selectSession(sessionId)
                }
                SessionScreen(
                    state = state,
                    onSaveStages = viewModel::saveStages,
                    onRemoveStages = viewModel::removeStages,
                    onToggleStages = viewModel::toggleStages,
                    onBack = { navController.popBackStack() },
                    onSetThreshold = viewModel::setThresholdLevel,
                    onSetContinuousSoundGap = viewModel::setContinuousSoundGapMs,
                    onSeekPlayhead = viewModel::seekPlayhead,
                    onTogglePlayback = viewModel::togglePlayback,
                    onPausePlayback = viewModel::pausePlayback,
                    onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                    onAddTagAtPlayhead = viewModel::addTagAtPlayhead,
                    onJumpToTag = viewModel::jumpToTag,
                    onDeleteTag = viewModel::deleteTag,
                    onPrepareExport = viewModel::prepareSelectedSessionExport,
                    onConsumeExportReady = viewModel::consumeExportReady,
                    onSaveExport = viewModel::savePreparedSessionExport,
                    onCancelExport = viewModel::cancelPreparedSessionExport,
                    onDelete = {
                        viewModel.deleteSelectedSession {
                            navController.popBackStack(Routes.HOME, inclusive = false)
                        }
                    },
                    onOpenLandscape = {
                        navController.navigate("${Routes.WAVEFORM}/$sessionId")
                        activity?.requestedOrientation =
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    },
                )
            }

            composable(
                route = "${Routes.WAVEFORM}/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) { entry ->
                val sessionId = entry.arguments?.getLong("sessionId") ?: return@composable
                LaunchedEffect(sessionId) {
                    viewModel.selectSession(sessionId)
                }
                BackHandler {
                    navController.popBackStack()
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                WaveformLandscapeScreen(
                    state = state,
                    onBack = {
                        navController.popBackStack()
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    },
                    onSetThreshold = viewModel::setThresholdLevel,
                    onSeekPlayhead = viewModel::seekPlayhead,
                    onTogglePlayback = viewModel::togglePlayback,
                    onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                    onJumpToTag = viewModel::jumpToTag,
                    onDeleteTag = viewModel::deleteTag,
                )
            }
        }
    }
}

private object Routes {
    const val HOME = "home"
    const val RECORDING = "recording"
    const val SESSION = "session"
    const val WAVEFORM = "waveform"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
