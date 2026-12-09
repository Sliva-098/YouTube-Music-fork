package com.ytmusic.fork.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.ytmusic.fork.MainActivity
import com.ytmusic.fork.R
import com.ytmusic.fork.YtmApplication

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var retriedVideoId: String? = null
    private var consecutiveErrorSkips = 0
    private var activeAudioEffectSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    override fun onCreate() {
        super.onCreate()
        val app = application as YtmApplication

        // Create a dedicated PUBLIC lock-screen notification channel (silent, no vibration,
        // IMPORTANCE_DEFAULT + VISIBILITY_PUBLIC so Samsung One UI & Android 14-16 always show
        // full media controls & skip buttons on the lock screen!)
        ensureLockScreenMediaChannel()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(PLAYBACK_CHANNEL_ID)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_notification_music)
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(app.audioCacheProvider.mediaDataSourceFactory)

        // Start playback fast (500ms) and buffer aggressively ahead (up to 3 min)
        // so 4G / VPN fluctuations never cause stutters.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 60_000,
                /* maxBufferMs = */ 180_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500
            )
            .setBackBuffer(/* backBufferDurationMs = */ 30_000, /* retainBackBufferFromKeyframe = */ true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        // Attach TeeAudioProcessor to tap live decoded PCM audio into LiveAudioAnalyzer
        // for true rhythm-reactive visuals with zero microphone permissions,
        // while preserving full float output & hardware audio track params.
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(app.liveAudioAnalyzer)))
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        // Register our ExoPlayer audio session with the OS (Dolby Atmos / Samsung SoundAlive /
        // Adapt Sound / system EQ) identically to the official YouTube Music app.
        openAudioEffectSession(player.audioSessionId)

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                openAudioEffectSession(audioSessionId)
            }

            override fun onPlayerError(error: PlaybackException) {
                val mediaId = player.currentMediaItem?.mediaId
                val causeMsg = error.cause?.message.orEmpty()
                Log.w(TAG, "ExoPlayer error for $mediaId: ${error.errorCodeName} / $causeMsg")

                val isPermanentlyUnplayable = causeMsg.contains("UNPLAYABLE", ignoreCase = true) ||
                    causeMsg.contains("not available", ignoreCase = true)

                if (!isPermanentlyUnplayable && !mediaId.isNullOrBlank() && mediaId != retriedVideoId) {
                    retriedVideoId = mediaId
                    app.streamResolver.invalidate(mediaId)
                    player.prepare()
                    player.play()
                } else if (player.hasNextMediaItem() && consecutiveErrorSkips < 3) {
                    // Auto-skip region-blocked / unavailable tracks seamlessly so Wave never stalls
                    consecutiveErrorSkips += 1
                    retriedVideoId = null
                    Log.i(TAG, "Auto-skipping unplayable track $mediaId (attempt $consecutiveErrorSkips)")
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    retriedVideoId = null
                    consecutiveErrorSkips = 0
                }
            }
        })

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        closeAudioEffectSession()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun openAudioEffectSession(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        if (activeAudioEffectSessionId == audioSessionId) return
        closeAudioEffectSession()
        activeAudioEffectSessionId = audioSessionId
        try {
            sendBroadcast(
                Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
            )
            Log.i(TAG, "Opened system AudioEffect control session #$audioSessionId")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open AudioEffect session: ${e.message}")
        }
    }

    private fun closeAudioEffectSession() {
        val sessionId = activeAudioEffectSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        activeAudioEffectSessionId = C.AUDIO_SESSION_ID_UNSET
        try {
            sendBroadcast(
                Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                }
            )
        } catch (_: Exception) {
        }
    }

    private fun ensureLockScreenMediaChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            PLAYBACK_CHANNEL_ID,
            "Воспроизведение музыки",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Плеер на экране блокировки и в шторке уведомлений"
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "MusicPlaybackService"
        private const val PLAYBACK_CHANNEL_ID = "ytm_lockscreen_playback"
    }
}
