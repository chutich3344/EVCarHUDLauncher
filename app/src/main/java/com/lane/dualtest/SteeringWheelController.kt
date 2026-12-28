package com.lane.dualtest

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

enum class SwcAction(val label: String) {
    MEDIA_NEXT("Qua bài (Next)"),
    MEDIA_PREV("Lùi bài (Prev)"),
    MEDIA_PLAY("Phát nhạc (Play)"),
    MEDIA_PAUSE("Tạm dừng (Pause)"),
    MEDIA_PLAY_PAUSE("Phát / Tạm dừng"),
    TOGGLE_BALL("Bật / Ẩn Phím nổi"),
    SWAP_DUAL("Đảo 2 App Trái ↔ Phải"),
    EXIT_SPLIT_FULL("Thoát đa nhiệm (Fullscreen)"),
    OPEN_HOME("Về Home"),
    NONE("Không làm gì")
}

class SteeringWheelController(
    private val context: Context,
    private val onExecuteLauncherAction: (SwcAction) -> Unit,
    private val onRawKeySniffed: ((keyCode: Int, gesture: String, actionLabel: String) -> Unit)? = null
) {
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var mediaSession: MediaSession? = null

    private var lastKeyCode: Int = -1
    private var tapCount: Int = 0
    private var pendingCommit: Runnable? = null
    private var isPassThrough: Boolean = false

    fun start() {
        if (!LauncherPrefs.isSwcEnabled(context)) { stop(); return }
        if (mediaSession != null) return
        val session = MediaSession(context, "EVL_SWC_BRIDGE").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    if (isPassThrough || !LauncherPrefs.isSwcEnabled(context)) return false
                    val event = extractKeyEvent(mediaButtonIntent) ?: return false
                    if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return true
                    return handleSteeringKey(event.keyCode)
                }
            })
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                            PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    )
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1f)
                    .build()
            )
            isActive = true
        }
        mediaSession = session
        claimMediaButtonPrioritySilently()
    }

    fun reclaimFocus() {
        if (!LauncherPrefs.isSwcEnabled(context)) return
        mediaSession?.isActive = true
        claimMediaButtonPrioritySilently()
    }

    fun stop() {
        resetTapState()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
    }

    fun handleSteeringKey(keyCode: Int): Boolean {
        if (!LauncherPrefs.isSwcEnabled(context)) return false
        if (keyCode != KeyEvent.KEYCODE_MEDIA_NEXT && keyCode != KeyEvent.KEYCODE_MEDIA_PREVIOUS) return false

        if (lastKeyCode != -1 && lastKeyCode != keyCode) {
            val pCode = lastKeyCode; val pCount = tapCount
            resetTapState(); commitGesture(pCode, pCount)
        }
        lastKeyCode = keyCode
        tapCount++
        pendingCommit?.let { handler.removeCallbacks(it) }

        if (tapCount >= 2) {
            val code = lastKeyCode; val count = tapCount
            resetTapState(); commitGesture(code, count)
            return true
        }
        val delayMs = LauncherPrefs.getSwcDelayMs(context)
        pendingCommit = Runnable {
            val code = lastKeyCode; val count = tapCount
            resetTapState()
            if (code != -1 && count > 0) commitGesture(code, count)
        }.also { handler.postDelayed(it, delayMs) }
        return true
    }

    private fun resetTapState() {
        pendingCommit?.let { handler.removeCallbacks(it) }
        pendingCommit = null; lastKeyCode = -1; tapCount = 0
    }

    private fun commitGesture(keyCode: Int, count: Int) {
        val gesture = when {
            keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && count == 1 -> ">"
            keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS && count == 1 -> "<"
            keyCode == KeyEvent.KEYCODE_MEDIA_NEXT && count >= 2 -> ">>"
            else -> "<<"
        }
        val action = when (gesture) {
            ">" -> LauncherPrefs.getSwcAction(context, LauncherPrefs.SWC_SLOT_NEXT1, SwcAction.MEDIA_NEXT)
            "<" -> LauncherPrefs.getSwcAction(context, LauncherPrefs.SWC_SLOT_PREV1, SwcAction.MEDIA_PREV)
            ">>" -> LauncherPrefs.getSwcAction(context, LauncherPrefs.SWC_SLOT_NEXT2, SwcAction.MEDIA_PLAY)
            else -> LauncherPrefs.getSwcAction(context, LauncherPrefs.SWC_SLOT_PREV2, SwcAction.MEDIA_PAUSE)
        }
        onRawKeySniffed?.invoke(keyCode, gesture, action.label)
        DiagLog.log("SWC", "Nhận [$gesture] (key=$keyCode) → ${action.label}")

        when (action) {
            SwcAction.MEDIA_NEXT -> dispatchMediaPassThrough(KeyEvent.KEYCODE_MEDIA_NEXT)
            SwcAction.MEDIA_PREV -> dispatchMediaPassThrough(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            SwcAction.MEDIA_PLAY -> dispatchMediaPassThrough(KeyEvent.KEYCODE_MEDIA_PLAY)
            SwcAction.MEDIA_PAUSE -> dispatchMediaPassThrough(KeyEvent.KEYCODE_MEDIA_PAUSE)
            SwcAction.MEDIA_PLAY_PAUSE -> dispatchMediaPassThrough(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            SwcAction.NONE -> Unit
            else -> onExecuteLauncherAction(action)
        }
    }

    private fun dispatchMediaPassThrough(mediaKeyCode: Int) {
        isPassThrough = true
        mediaSession?.isActive = false
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, mediaKeyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, mediaKeyCode))
        handler.postDelayed({
            isPassThrough = false
            if (LauncherPrefs.isSwcEnabled(context)) {
                mediaSession?.isActive = true
                claimMediaButtonPrioritySilently()
            }
        }, 260L)
    }

    private fun claimMediaButtonPrioritySilently() {
        runCatching {
            val minBuf = AudioTrack.getMinBufferSize(8000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(8000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(ByteArray(minBuf), 0, minBuf)
            track.setVolume(0f)
            track.play()
            handler.postDelayed({ runCatching { track.stop(); track.release() } }, 60L)
        }
    }

    private fun extractKeyEvent(intent: Intent): KeyEvent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
    }
}
