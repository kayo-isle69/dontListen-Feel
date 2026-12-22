package com.dontlistenufeel.app.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dontlistenufeel.app.DontListenApp
import com.dontlistenufeel.app.MainActivity
import com.dontlistenufeel.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

object HeadphoneButtonPolicy {
    private val HEADSET_KEYCODES = setOf(
        KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_MEDIA_REWIND,
    )

    fun isHeadsetMediaKey(keyCode: Int): Boolean = keyCode in HEADSET_KEYCODES

    /** Returns true when a hardware headset/AirPods button event should be suppressed. */
    fun shouldBlockMediaKeyEvent(headphoneControlsEnabled: Boolean, keyCode: Int): Boolean =
        !headphoneControlsEnabled && isHeadsetMediaKey(keyCode)
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val headphoneControlsEnabled = AtomicBoolean(true)

    override fun onCreate() {
        super.onCreate()
        val container = (application as DontListenApp).container
        val controller = container.playbackController

        serviceScope.launch {
            container.preferencesRepository.preferences.collect { prefs ->
                headphoneControlsEnabled.set(prefs.headphoneControlsEnabled)
            }
        }

        // Pin rich media notification with album art & transport controls at top of shade + lock screen
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(PLAYBACK_CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build()
        setMediaNotificationProvider(notificationProvider)

        val forwardingPlayer = createForwardingPlayer(controller)

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            1001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val callback = object : MediaSession.Callback {
            override fun onMediaButtonEvent(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                intent: Intent,
            ): Boolean {
                val keyEvent = extractKeyEvent(intent)
                if (keyEvent != null && HeadphoneButtonPolicy.shouldBlockMediaKeyEvent(
                        headphoneControlsEnabled = headphoneControlsEnabled.get(),
                        keyCode = keyEvent.keyCode,
                    )
                ) {
                    // Consume and ignore AirPods/headset button when user disabled headphone controls
                    return true
                }
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }
        }

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivity)
            .setCallback(callback)
            .build()
    }

    private fun createForwardingPlayer(controller: PlaybackController): ForwardingPlayer {
        val base = controller.exoPlayer
        return object : ForwardingPlayer(base) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands()
                    .buildUpon()
                    .addAll(
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_SEEK_TO_NEXT,
                        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_PREVIOUS,
                        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_GET_METADATA,
                    )
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean = true

            override fun hasPreviousMediaItem(): Boolean = true

            override fun play() {
                controller.resume()
            }

            override fun pause() {
                controller.pause()
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (playWhenReady) controller.resume() else controller.pause()
            }

            override fun seekToNext() {
                controller.skipToNext(userInitiated = true)
            }

            override fun seekToNextMediaItem() {
                controller.skipToNext(userInitiated = true)
            }

            override fun seekToPrevious() {
                controller.skipToPrevious()
            }

            override fun seekToPreviousMediaItem() {
                controller.skipToPrevious()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val container = (application as DontListenApp).container
        val player = container.playbackController.exoPlayer
        val keepPlaying = player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED

        if (!keepPlaying) {
            serviceScope.launch {
                val prefs = container.preferencesRepository.preferences.first()
                if (prefs.clearTempOnExit && !player.isPlaying) {
                    container.tempCacheManager.clearAllTemp()
                }
            }
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun extractKeyEvent(intent: Intent): KeyEvent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "lets_vibe_playback"
        const val EXTRA_OPEN_NOW_PLAYING = "com.dontlistenufeel.app.OPEN_NOW_PLAYING"
    }
}
