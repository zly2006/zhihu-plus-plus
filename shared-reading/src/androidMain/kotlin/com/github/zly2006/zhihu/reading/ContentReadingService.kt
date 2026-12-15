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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.reading

import android.app.Notification
import android.app.Notification.MediaStyle
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.widget.Toast
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.ServiceCompat
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.androidZhihuAccountStore
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.ReadingStrings
import com.github.zly2006.zhihu.runtime.environment.AndroidPageEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Android 系统宿主保留前台服务、焦点、唤醒锁及媒体通知，播放状态只由公共控制器维护。 */
class ContentReadingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val accountStore by lazy { androidZhihuAccountStore(applicationContext) }
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:content-reading").apply { setReferenceCounted(false) }
    }
    private lateinit var mediaSession: MediaSession
    private var session: AccountReadingSession? = null
    private var lastStartId = 0
    private var destroyed = false

    private inner class AccountReadingSession(
        val owner: ZhihuAccountClient,
    ) {
        private val scope = CoroutineScope(SupervisorJob(serviceScope.coroutineContext[Job]) + Dispatchers.Main.immediate)
        private val environment = AndroidPageEnvironment(applicationContext, allowGuestAccess = true, accountClient = owner)
        private val audioFocusRequest = createAudioFocusRequest()
        private val engine = AndroidReadingSpeechEngine(
            this@ContentReadingService,
            scope,
            acquireFocus = { audioManager.requestAudioFocus(audioFocusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED },
            abandonFocus = {
                try {
                    audioManager.abandonAudioFocusRequest(audioFocusRequest)
                } catch (_: Throwable) {
                }
            },
            wake = { enabled -> if (enabled) acquireWakeLock() else releaseWakeLock() },
        )
        val player = ContinuousReadingPlayer(
            scope,
            ReadingContentResolver(environment, environment::blockedUserIds),
            engine,
            showMessage = { Toast.makeText(this@ContentReadingService, it, Toast.LENGTH_SHORT).show() },
            onState = { if (session === this) publishState(it) },
            onStopped = {
                if (session === this && !destroyed) {
                    mediaSession.isActive = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelfResult(lastStartId)
                }
            },
        )

        private fun createAudioFocusRequest(): AudioFocusRequest = AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            ).setOnAudioFocusChangeListener { change ->
                scope.launch {
                    if (session !== this@AccountReadingSession || !owner.isCurrent) return@launch
                    when (change) {
                        AudioManager.AUDIOFOCUS_GAIN -> player.onInterruptionEnded()
                        AudioManager.AUDIOFOCUS_LOSS -> player.onInterrupted(false)
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> player.onInterrupted(true)
                    }
                }
            }.build()

        fun close() {
            try {
                player.close()
            } finally {
                scope.cancel()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        createMediaSession()
        serviceScope.launch {
            snapshotFlow { AppLocale.current }.drop(1).collect {
                createNotificationChannel()
                session?.player?.takeIf { it.state.value.hasSession }?.publish()
            }
        }
        serviceScope.launch {
            snapshotFlow { accountStore.client }.collect { owner ->
                if (session?.owner?.let { it !== owner } == true) {
                    closeSession()
                    stopSelfResult(lastStartId)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val owner = accountStore.client
        // 启动命令可能先于账号订阅到达；旧播放器不能接收新 owner 的请求。
        if (session?.owner?.let { it !== owner } == true) closeSession()
        when (intent?.action) {
            ACTION_START -> {
                val pending = AndroidReadingPlayerBridge.consumeStartRequest()
                if (pending != null && pending.owner === owner && owner.isCurrent) {
                    val active = session ?: AccountReadingSession(owner).also { session = it }
                    active.player.start(pending.request)
                }
            }

            ACTION_TOGGLE -> {
                session?.player?.togglePlayPause()
            }

            ACTION_PLAY -> {
                session?.player?.play()
            }

            ACTION_PAUSE -> {
                session?.player?.pause()
            }

            ACTION_PREVIOUS -> {
                session?.player?.playPrevious()
            }

            ACTION_NEXT -> {
                session?.player?.playNext()
            }

            ACTION_PLAY_AT -> {
                session?.player?.playAt(intent.getIntExtra(EXTRA_INDEX, -1))
            }

            ACTION_SET_PLAYBACK_SPEED -> {
                session?.player?.setPlaybackSpeed(intent.getFloatExtra(EXTRA_PLAYBACK_SPEED, DEFAULT_READING_PLAYBACK_SPEED))
            }

            ACTION_STOP -> {
                session?.player?.stop()
            }
        }
        if (session
                ?.player
                ?.state
                ?.value
                ?.hasSession != true
        ) {
            stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    private fun closeSession() {
        val previous = session ?: return
        session = null
        try {
            previous.close()
        } finally {
            publishState(ReadingPlayerState())
            if (!destroyed) stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    override fun onDestroy() {
        destroyed = true
        closeSession()
        releaseWakeLock()
        mediaSession.release()
        serviceScope.cancel()
        AndroidReadingPlayerBridge.publish(null, ReadingPlayerState())
        super.onDestroy()
    }

    private fun createMediaSession() {
        mediaSession = MediaSession(this, TAG).apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    session?.player?.play()
                }

                override fun onPause() {
                    session?.player?.pause()
                }

                override fun onSkipToPrevious() {
                    session?.player?.playPrevious()
                }

                override fun onSkipToNext() {
                    session?.player?.playNext()
                }

                override fun onStop() {
                    session?.player?.stop()
                }
            })
        }
    }

    private fun acquireWakeLock() {
        if (!wakeLock.isHeld) wakeLock.acquire()
    }

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun publishState(state: ReadingPlayerState) {
        if (!destroyed) {
            mediaSession.isActive = state.hasSession
            updateMediaSession(state)
            if (state.hasSession && !promoteToForeground(state)) {
                closeSession()
                stopSelfResult(lastStartId)
                return
            }
        }
        AndroidReadingPlayerBridge.publish(session?.owner, state)
    }

    private fun promoteToForeground(state: ReadingPlayerState): Boolean {
        val notification = buildNotification(state)
        return tryReadingServiceCall {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            true
        }
    }

    private fun updateMediaSession(state: ReadingPlayerState) {
        state.currentItem?.let { item ->
            mediaSession.setMetadata(
                MediaMetadata
                    .Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, item.displayTitle)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, item.author)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, item.contentType.displayName)
                    .putString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION, "${item.contentType.displayName} · ${state.currentIndex + 1} / ${state.queue.size}")
                    .build(),
            )
            mediaSession.setSessionActivity(contentPendingIntent(item))
        }
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
            (if (state.canPlayPrevious) PlaybackState.ACTION_SKIP_TO_PREVIOUS else 0L) or
            (if (state.canPlayNext) PlaybackState.ACTION_SKIP_TO_NEXT else 0L)
        val status = when (state.status) {
            ReadingPlaybackStatus.Playing -> PlaybackState.STATE_PLAYING
            ReadingPlaybackStatus.Loading, ReadingPlaybackStatus.Initializing -> PlaybackState.STATE_BUFFERING
            ReadingPlaybackStatus.Paused -> PlaybackState.STATE_PAUSED
            ReadingPlaybackStatus.Error -> PlaybackState.STATE_ERROR
            ReadingPlaybackStatus.Idle -> PlaybackState.STATE_STOPPED
        }
        mediaSession.setPlaybackState(
            PlaybackState
                .Builder()
                .setActions(actions)
                .setState(status, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (state.status == ReadingPlaybackStatus.Playing) state.playbackSpeed else 0f)
                .apply { state.errorMessage?.let { setErrorMessage(it) } }
                .build(),
        )
    }

    private fun buildNotification(state: ReadingPlayerState): Notification {
        val item = state.currentItem
        val playPause = if (state.isActivelyPlaying) {
            notificationAction(android.R.drawable.ic_media_pause, ReadingStrings.pause, ACTION_PAUSE)
        } else {
            notificationAction(android.R.drawable.ic_media_play, ReadingStrings.resume, ACTION_PLAY)
        }
        val actions = buildList {
            if (state.canPlayPrevious) add(notificationAction(android.R.drawable.ic_media_previous, ReadingStrings.previous, ACTION_PREVIOUS))
            add(playPause)
            if (state.canPlayNext) add(notificationAction(android.R.drawable.ic_media_next, ReadingStrings.next, ACTION_NEXT))
            add(notificationAction(android.R.drawable.ic_menu_close_clear_cancel, ReadingStrings.stop, ACTION_STOP))
        }
        val compactIndices = actions.indices.take(minOf(3, actions.lastIndex)).toIntArray()
        return Notification
            .Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(item?.displayTitle ?: ReadingStrings.continuousReading)
            .setContentText(
                buildString {
                    item?.author?.takeIf(String::isNotBlank)?.let {
                        append(it)
                        append(" · ")
                    }
                    item?.contentType?.displayName?.let(::append)
                    if (state.hasSession) append(" · ${state.currentIndex + 1} / ${state.queue.size}")
                },
            ).setContentIntent(item?.let(::contentPendingIntent))
            .setDeleteIntent(commandPendingIntent(ACTION_STOP, 40))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .also { builder -> actions.forEach(builder::addAction) }
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(*compactIndices),
            ).build()
    }

    private fun notificationAction(icon: Int, title: String, action: String): Notification.Action = Notification.Action
        .Builder(Icon.createWithResource(this, icon), title, commandPendingIntent(action, action.hashCode()))
        .build()

    private fun commandPendingIntent(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        commandIntent(this, action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun contentPendingIntent(item: ReadingQueueItem): PendingIntent {
        val url = when (item.contentType) {
            ReadingContentType.Answer -> item.questionId?.let { "https://www.zhihu.com/question/$it/answer/${item.id}" } ?: "https://www.zhihu.com/answer/${item.id}"
            ReadingContentType.Article -> "https://zhuanlan.zhihu.com/p/${item.id}"
            ReadingContentType.Pin -> "https://www.zhihu.com/pin/${item.id}"
            ReadingContentType.Question -> "https://www.zhihu.com/question/${item.id}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setClassName(packageName, MAIN_ACTIVITY_CLASS_NAME)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(READING_NOTIFICATION_INTENT_EXTRA, true)
        }
        return PendingIntent.getActivity(this, item.key.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun createNotificationChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(NOTIFICATION_CHANNEL_ID, ReadingStrings.channelReading, NotificationManager.IMPORTANCE_LOW).apply {
                description = ReadingStrings.channelDescription
                setShowBadge(false)
            },
        )
    }

    companion object {
        const val ACTION_START = "com.github.zly2006.zhihu.reading.START"
        const val ACTION_TOGGLE = "com.github.zly2006.zhihu.reading.TOGGLE"
        const val ACTION_PLAY = "com.github.zly2006.zhihu.reading.PLAY"
        const val ACTION_PAUSE = "com.github.zly2006.zhihu.reading.PAUSE"
        const val ACTION_PREVIOUS = "com.github.zly2006.zhihu.reading.PREVIOUS"
        const val ACTION_NEXT = "com.github.zly2006.zhihu.reading.NEXT"
        const val ACTION_PLAY_AT = "com.github.zly2006.zhihu.reading.PLAY_AT"
        const val ACTION_SET_PLAYBACK_SPEED = "com.github.zly2006.zhihu.reading.SET_PLAYBACK_SPEED"
        const val ACTION_STOP = "com.github.zly2006.zhihu.reading.STOP"
        const val EXTRA_INDEX = "index"
        const val EXTRA_PLAYBACK_SPEED = "playback_speed"
        private const val TAG = "ContentReadingService"
        private const val MAIN_ACTIVITY_CLASS_NAME = "com.github.zly2006.zhihu.MainActivity"
        const val READING_NOTIFICATION_INTENT_EXTRA = "com.github.zly2006.zhihu.reading.NOTIFICATION_CONTENT"
        private const val NOTIFICATION_CHANNEL_ID = "content_reading"
        private const val NOTIFICATION_ID = 2206

        fun commandIntent(context: Context, action: String): Intent = Intent(context, ContentReadingService::class.java).setAction(action)
    }
}
