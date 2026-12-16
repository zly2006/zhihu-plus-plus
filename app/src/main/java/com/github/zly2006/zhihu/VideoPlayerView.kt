/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu

import android.app.DownloadManager
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.view.TextureView
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.HostStrings
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.runtime.platform.saveBitmapToGallery
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.platform.rememberMediaWritePermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortraitOverlay(toolbarColor: Color, onBack: () -> Unit) {
    val c = if (toolbarColor.luminance() > 0.5f) Color.Black else Color.White
    TopAppBar(
        title = { Text(HostStrings.videoTitle, color = c) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, HostStrings.menuBack, tint = c) } },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = toolbarColor, navigationIconContentColor = c, titleContentColor = c),
        modifier = Modifier.statusBarsPadding().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
    )
}

@Composable
private fun LandscapeOverlay(onBack: () -> Unit) {
    Surface(onClick = onBack, modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp).size(40.dp), shape = CircleShape, color = Color.Black.copy(alpha = 0.5f)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, HostStrings.menuBack, tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

private suspend fun saveVideoFrame(context: Context, url: String, position: Long) {
    val retriever = MediaMetadataRetriever()
    val bitmap = try {
        retriever.setDataSource(url, emptyMap())
        retriever.getFrameAtTime(position * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } finally {
        retriever.release()
    }
    checkNotNull(bitmap)
    try {
        saveBitmapToGallery(context, "zhihu_${System.currentTimeMillis()}.jpg", bitmap, album = "Zhihu", jpegQuality = 95)
    } finally {
        bitmap.recycle()
    }
}

private fun enqueueVideoDownload(context: Context, url: String) {
    val manager = checkNotNull(context.getSystemService(DownloadManager::class.java))
    val request = DownloadManager.Request(url.toUri()).apply {
        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "zhihu_video_${System.currentTimeMillis()}.mp4")
        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
    }
    check(manager.enqueue(request) > 0)
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun VideoPlayerView(
    videoUrl: String,
    videoId: Long,
    isFastForwardingState: MutableState<Boolean>,
    isLandscape: Boolean,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val session = remember(videoUrl, videoId) { VideoPlayerSession(app, videoUrl, videoId) }
    val scope = rememberCoroutineScope()
    val withPermission = rememberMediaWritePermission {
        Toast.makeText(app, HostStrings.videoStoragePermissionDenied, Toast.LENGTH_SHORT).show()
    }

    fun saveMedia(success: String, failure: String, write: suspend () -> Unit) {
        withPermission {
            scope.launch {
                val message = try {
                    withContext(Dispatchers.IO) { write() }
                    success
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    failure
                }
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val playback = session.playback
    val isPlaying = playback == Playback.Playing
    val duration = session.duration
    var controlsVisible by remember { mutableStateOf(false) }
    var videoHasFocus by remember { mutableStateOf(false) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var screenLocked by remember { mutableStateOf(false) }
    var lockHintVisible by remember { mutableStateOf(false) }
    var dragSeekPreview by remember { mutableLongStateOf(0L) }
    val accessibilityManager = remember(ctx) {
        ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    }
    var touchExplorationEnabled by remember(accessibilityManager) {
        mutableStateOf(accessibilityManager.isTouchExplorationEnabled)
    }
    DisposableEffect(accessibilityManager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener {
            touchExplorationEnabled = it
        }
        accessibilityManager.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibilityManager.removeTouchExplorationStateChangeListener(listener) }
    }

    LifecycleStartEffect(session) {
        session.start()
        onStopOrDispose { session.stop() }
    }
    LaunchedEffect(playback) {
        if (!isPlaying) isFastForwardingState.value = false
        if (playback == Playback.Failed) {
            screenLocked = false
            speedMenuExpanded = false
            lockHintVisible = false
            dragSeekPreview = 0L
        }
    }
    if (playback == Playback.Failed) {
        AppDialog(
            title = HostStrings.videoTitle,
            summary = HostStrings.videoFailed,
            confirmText = ContentStrings.retry,
            dismissText = HostStrings.menuBack,
            onConfirm = session::retry,
            onDismissRequest = onBack,
        )
        return
    }

    fun togglePlayback(): Boolean {
        controlsVisible = true
        return session.toggle()
    }

    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            while (true) {
                session.readPosition()
                delay(200)
            }
        }
    }
    LaunchedEffect(isPlaying, screenLocked, touchExplorationEnabled, videoHasFocus, speedMenuExpanded) {
        if (!screenLocked && (!isPlaying || touchExplorationEnabled || videoHasFocus || speedMenuExpanded)) {
            controlsVisible = true
        }
    }
    LaunchedEffect(controlsVisible, isPlaying, touchExplorationEnabled, videoHasFocus, speedMenuExpanded) {
        if (controlsVisible && isPlaying && !touchExplorationEnabled && !videoHasFocus && !speedMenuExpanded) {
            delay(3000)
            controlsVisible = false
        }
    }
    LaunchedEffect(lockHintVisible) {
        if (lockHintVisible) {
            delay(3000)
            lockHintVisible = false
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onFocusChanged { videoHasFocus = it.hasFocus }
            .focusGroup(),
    ) {
        Box(Modifier.align(Alignment.Center).aspectRatio(session.aspectRatio)) {
            AndroidView(
                factory = { TextureView(it).apply { surfaceTextureListener = session } },
                onRelease = {
                    it.surfaceTextureListener = null
                    session.detach()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (playback == Playback.Preparing) {
            if (isLandscape) LandscapeOverlay(onBack = onBack) else PortraitOverlay(Color.Black, onBack = onBack)
            Text(ContentStrings.loading, color = Color.White, modifier = Modifier.align(Alignment.Center))
            return@Box
        }

        val screenW = LocalResources.current.displayMetrics.widthPixels
            .toFloat()
        val viewCfg = LocalViewConfiguration.current
        var fingerDown by remember { mutableStateOf(false) }

        LaunchedEffect(fingerDown) {
            if (!fingerDown) return@LaunchedEffect
            delay(viewCfg.longPressTimeoutMillis + 150L)
            if (fingerDown && !screenLocked && session.playback == Playback.Playing) {
                session.setPlaybackSpeed(2f, temporary = true)
                isFastForwardingState.value = true
            }
        }
        LaunchedEffect(fingerDown, isFastForwardingState.value) {
            if (!fingerDown && isFastForwardingState.value) {
                session.setPlaybackSpeed(session.speed)
                isFastForwardingState.value = false
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = HostStrings.videoSurface
                    stateDescription = if (screenLocked) {
                        HostStrings.videoLocked
                    } else if (isPlaying) {
                        HostStrings.videoPlaying
                    } else {
                        HostStrings.videoPaused
                    }
                    onClick(label = HostStrings.videoShowControls) {
                        if (screenLocked) lockHintVisible = true else controlsVisible = true
                        true
                    }
                    customActions = if (screenLocked) {
                        listOf(
                            CustomAccessibilityAction(HostStrings.videoUnlock) {
                                screenLocked = false
                                controlsVisible = true
                                lockHintVisible = false
                                true
                            },
                        )
                    } else {
                        listOf(CustomAccessibilityAction(if (isPlaying) HostStrings.videoPause else HostStrings.videoPlay) { togglePlayback() })
                    }
                }.onKeyEvent { event ->
                    if (event.key != Key.Enter && event.key != Key.Spacebar) {
                        false
                    } else {
                        if (event.type == KeyEventType.KeyUp) {
                            if (screenLocked) {
                                screenLocked = false
                                controlsVisible = true
                                lockHintVisible = false
                            } else {
                                togglePlayback()
                            }
                        }
                        true
                    }
                }.focusable()
                .pointerInput(screenLocked) {
                    var lastTapTime = 0L
                    var tapCount = 0
                    awaitPointerEventScope {
                        while (true) {
                            var down: PointerInputChange? = null
                            while (down == null) {
                                val e = awaitPointerEvent(PointerEventPass.Main)
                                down = e.changes.firstOrNull { it.pressed }
                            }
                            val downPos = down.position
                            var totalDragX = 0f
                            var isDragging = false
                            if (!screenLocked) fingerDown = true
                            var done = false
                            while (!done) {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                val ch = ev.changes.firstOrNull() ?: break
                                if (ch.changedToUp()) {
                                    done = true
                                    fingerDown = false
                                    if (screenLocked) {
                                        lockHintVisible = true
                                    } else if (isDragging) {
                                        val ms = (totalDragX / screenW * 15 * 1000).toLong()
                                        session.seekTo(session.readPosition() + ms)
                                        dragSeekPreview = 0
                                        controlsVisible = true
                                    } else {
                                        val now = System.currentTimeMillis()
                                        if (now - lastTapTime < 300) tapCount++ else tapCount = 1
                                        lastTapTime = now
                                        if (tapCount >= 2) {
                                            togglePlayback()
                                            tapCount = 0
                                        } else {
                                            controlsVisible = !controlsVisible || touchExplorationEnabled || videoHasFocus || speedMenuExpanded
                                        }
                                    }
                                } else if (!ch.pressed) {
                                    done = true
                                    fingerDown = false
                                } else {
                                    if (!isDragging && !isFastForwardingState.value && !screenLocked) {
                                        val dx = ch.position.x - downPos.x
                                        totalDragX = dx
                                        if (abs(dx) > viewConfiguration.touchSlop) {
                                            isDragging = true
                                            session.readPosition()
                                            fingerDown = false
                                            ch.consume()
                                        }
                                    }
                                    if (isDragging) {
                                        ch.consume()
                                        totalDragX = ch.position.x - downPos.x
                                        dragSeekPreview = (totalDragX / screenW * 15 * 1000).toLong()
                                    }
                                }
                            }
                        }
                    }
                },
        )

        AnimatedVisibility(visible = controlsVisible, enter = EnterTransition.None, exit = ExitTransition.None, modifier = Modifier.align(Alignment.TopStart)) {
            if (isLandscape) {
                LandscapeOverlay(onBack = onBack)
            } else {
                PortraitOverlay(Color(0xFF1A1A2E).copy(alpha = 0.85f), onBack = onBack)
            }
        }

        VideoPlayerControls(
            visible = controlsVisible,
            isPlaying = isPlaying,
            timeText = { "${formatTime(session.position)} / ${formatTime(duration)}" },
            playbackSpeed = session.speed,
            speedMenuExpanded = speedMenuExpanded,
            onTogglePlayback = { togglePlayback() },
            onScreenshot = {
                val position = session.readPosition()
                saveMedia(HostStrings.videoScreenshotSaved, HostStrings.videoScreenshotFailed) {
                    saveVideoFrame(app, videoUrl, position)
                }
            },
            onLock = {
                screenLocked = true
                controlsVisible = false
                lockHintVisible = true
            },
            onDownload = {
                saveMedia(HostStrings.videoDownloadStarted, SettingsStrings.downloadFailed) {
                    enqueueVideoDownload(app, videoUrl)
                }
            },
            onShowSpeedMenu = { speedMenuExpanded = true },
            onDismissSpeedMenu = { speedMenuExpanded = false },
            onSpeedSelected = { sp ->
                session.setPlaybackSpeed(sp)
                speedMenuExpanded = false
            },
            progress = {
                val progressState = rememberSliderState()
                progressState.value = if (duration > 0) session.position.toFloat() / duration else 0f
                VideoPlayerProgress(
                    progressState = progressState,
                    currentPosition = session.position,
                    duration = duration,
                    timeText = "${formatTime(session.position)} / ${formatTime(duration)}",
                    onValueChange = { session.seekTo((it * duration).toLong()) },
                )
            },
        )

        AnimatedVisibility(visible = screenLocked && lockHintVisible, enter = EnterTransition.None, exit = ExitTransition.None, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) {
            Surface(onClick = {
                screenLocked = false
                controlsVisible = true
                lockHintVisible = false
            }, shape = CircleShape, color = Color.Black.copy(alpha = 0.45f), modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Lock, HostStrings.videoUnlock, tint = Color(0xFF4CAF50), modifier = Modifier.size(20.dp)) }
            }
        }

        if (dragSeekPreview != 0L && duration > 0) {
            Surface(Modifier.align(Alignment.Center).padding(bottom = 80.dp), shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.6f)) {
                val delta = "${if (dragSeekPreview > 0) "+" else ""}${dragSeekPreview / 1000}"
                Text(
                    HostStrings.videoSeekPreview(delta, formatTime((session.position + dragSeekPreview).coerceIn(0, duration))),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}
