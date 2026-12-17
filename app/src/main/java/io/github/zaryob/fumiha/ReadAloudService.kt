package io.github.zaryob.fumiha

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.zaryob.fumiha.prototype.reader.R as ReaderR
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What is being read aloud, as the notification and a headset need to know it. */
internal data class ReadAloudNow(
    val title: String,
    val author: String,
    val paused: Boolean,
    val cover: Bitmap? = null,
)

/**
 * The line between the reader, which narrates, and [ReadAloudService], which keeps the narration
 * alive behind a dark screen and hands it the notification's and the headset's buttons.
 */
internal object ReadAloud {
    val now = MutableStateFlow<ReadAloudNow?>(null)

    /** The reader's answer to a button: true pauses, false resumes, null stops. Main thread only. */
    var control: ((Boolean?) -> Unit)? = null
        private set

    /** Moves the reading by so many sentences. Main thread only. */
    var skip: ((Int) -> Unit)? = null
        private set

    fun start(context: Context, now: ReadAloudNow, skip: (Int) -> Unit, control: (Boolean?) -> Unit) {
        this.control = control
        this.skip = skip
        this.now.value = now
        try {
            context.startForegroundService(Intent(context, ReadAloudService::class.java))
        } catch (error: RuntimeException) {
            // Refused when the reader is not in front. The book is still read while the app lives.
            Log.w("Fumiha", "Could not keep reading aloud in the background", error)
        }
    }

    fun paused(paused: Boolean) {
        now.value = now.value?.copy(paused = paused)
    }

    fun cover(cover: Bitmap?) {
        now.value = now.value?.copy(cover = cover)
    }

    fun stop() {
        control = null
        skip = null
        now.value = null
    }
}

/**
 * Runs while a book is read aloud. Android stops an app's work soon after its screen goes dark
 * unless a service like this one shows what it is doing; the notification is that sign, and its
 * buttons, a headset's and a car's all reach the reader through the media session.
 */
internal class ReadAloudService : Service() {
    private val scope = MainScope()
    private var session: MediaSession? = null
    private var foreground = false
    private var resumeOnFocus = false
    private var focusRequested = false
    private var playing = false
    private var noisyRegistered = false

    private val audio by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private val notifications by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val openReader by lazy {
        PendingIntent.getActivity(
            this, 0, Intent(this, ReadingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
    private val wakeLock by lazy {
        (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Fumiha:readAloud")
            .apply { setReferenceCounted(false) }
    }
    private val mediaAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            // Another player took over for good: wait to be asked again.
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocus = false
                ReadAloud.control?.invoke(true)
            }
            // A call or a navigation prompt: stop mid-book and pick it up again afterwards.
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                if (ReadAloud.now.value?.paused == false) {
                    resumeOnFocus = true
                    ReadAloud.control?.invoke(true)
                }
            AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnFocus) {
                resumeOnFocus = false
                ReadAloud.control?.invoke(false)
            }
        }
    }
    private val focusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(mediaAttributes)
            // A book spoken quietly under another sound is a book missed.
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
    }

    /** Headphones pulled out or a speaker switched off: the book must not go on from the device. */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            resumeOnFocus = false
            ReadAloud.control?.invoke(true)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.read_aloud_channel), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        session = MediaSession(this, "FumihaReadAloud").apply {
            setSessionActivity(openReader)
            setPlaybackToLocal(mediaAttributes)
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { ReadAloud.control?.invoke(false) }
                override fun onPause() { ReadAloud.control?.invoke(true) }
                override fun onStop() { ReadAloud.control?.invoke(null) }
                override fun onSkipToNext() { ReadAloud.skip?.invoke(1) }
                override fun onSkipToPrevious() { ReadAloud.skip?.invoke(-1) }
                override fun onCustomAction(action: String, extras: Bundle?) {
                    if (action == ACTION_STOP) onStop()
                }
            })
        }
        ContextCompat.registerReceiver(
            this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyRegistered = true
        scope.launch { ReadAloud.now.collect { show(it) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android ends the app if a service started for the foreground never takes its place there,
        // even one that has nothing left to read by the time it starts.
        val now = ReadAloud.now.value
        try {
            if (now != null) updateSession(now)
            val notification = notification(now ?: ReadAloudNow(getString(R.string.read_aloud_channel), "", true))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION, notification)
            }
            foreground = true
        } catch (error: RuntimeException) {
            Log.w("Fumiha", "Could not show the read-aloud notification", error)
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_TOGGLE -> now?.let { ReadAloud.control?.invoke(!it.paused) }
            ACTION_STOP -> ReadAloud.control?.invoke(null)
            ACTION_PREVIOUS -> ReadAloud.skip?.invoke(-1)
            ACTION_NEXT -> ReadAloud.skip?.invoke(1)
        }
        show(ReadAloud.now.value, published = now)
        return START_NOT_STICKY
    }

    private fun updateSession(now: ReadAloudNow) {
        val cover = now.cover?.takeUnless { it.isRecycled }
        session?.apply {
            setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, now.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, now.author)
                    .apply { if (cover != null) putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover) }
                    .build(),
            )
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                    .addCustomAction(ACTION_STOP, getString(ReaderR.string.tools_speech_finish), R.drawable.ic_read_aloud_stop)
                    .setState(
                        if (now.paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (now.paused) 0f else 1f,
                    )
                    .build(),
            )
            isActive = true
        }
    }

    private fun show(now: ReadAloudNow?, published: ReadAloudNow? = null) {
        if (!foreground) return
        if (now == null) {
            foreground = false
            release()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        if (published != now) {
            updateSession(now)
            notifications.notify(NOTIFICATION, notification(now))
        }
        if (now.paused) {
            playing = false
            if (wakeLock.isHeld) wakeLock.release()
            // Paused by hand, the sound belongs to whoever wants it; paused for a call, it is asked back.
            if (!resumeOnFocus) abandonFocus()
        } else if (!playing) {
            playing = true
            resumeOnFocus = false
            holdAwake()
            claimMediaButtons()
            focusRequested = true
            // Refused in a call, for one: nothing may sound now, so the book waits.
            if (audio.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) ReadAloud.control?.invoke(true)
        }
    }

    // Held for as long as the book is spoken, which no fixed time covers; a pause or the end lets go.
    @SuppressLint("WakelockTimeout")
    private fun holdAwake() {
        if (!wakeLock.isHeld) wakeLock.acquire()
    }

    private fun abandonFocus() {
        if (focusRequested) audio.abandonAudioFocusRequest(focusRequest)
        focusRequested = false
    }

    /**
     * Android sends a headset's buttons to the app that last made a sound. The voice comes out of
     * the speech engine, another app, so a moment of silence played from here makes that claim.
     */
    private fun claimMediaButtons() {
        val rate = 8_000
        val samples = rate / 4
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(mediaAttributes)
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                )
                .setBufferSizeInBytes(samples * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (error: RuntimeException) {
            Log.w("Fumiha", "Could not claim the media buttons", error)
            return
        }
        scope.launch {
            try {
                track.write(ShortArray(samples), 0, samples)
                track.play()
                delay(600)
            } catch (error: IllegalStateException) {
                Log.w("Fumiha", "Could not claim the media buttons", error)
            } finally {
                track.release()
            }
        }
    }

    private fun notification(now: ReadAloudNow): Notification {
        val previous = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_previous),
            getString(ReaderR.string.tools_speech_previous), command(ACTION_PREVIOUS, 4),
        ).build()
        val next = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            getString(ReaderR.string.tools_speech_next), command(ACTION_NEXT, 5),
        ).build()
        val toggle = Notification.Action.Builder(
            Icon.createWithResource(this, if (now.paused) R.drawable.ic_read_aloud_play else R.drawable.ic_read_aloud_pause),
            getString(if (now.paused) ReaderR.string.tools_speech_resume else ReaderR.string.tools_speech_pause),
            command(ACTION_TOGGLE, 1),
        ).build()
        val stop = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_read_aloud_stop),
            getString(ReaderR.string.tools_speech_finish),
            command(ACTION_STOP, 2),
        ).build()
        val cover = now.cover?.takeUnless { it.isRecycled }
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_read_aloud)
            .apply { if (cover != null) setLargeIcon(cover) }
            .setContentTitle(now.title)
            .setContentText(now.author.ifEmpty { getString(R.string.read_aloud_channel) })
            .setContentIntent(openReader)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                }
            }
            // Swiped away while paused, the reading is over.
            .setDeleteIntent(command(ACTION_STOP, 3))
            .setOngoing(!now.paused)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(previous)
            .addAction(toggle)
            .addAction(next)
            .addAction(stop)
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun command(action: String, request: Int): PendingIntent = PendingIntent.getService(
        this, request, Intent(this, ReadAloudService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun release() {
        playing = false
        resumeOnFocus = false
        abandonFocus()
        if (wakeLock.isHeld) wakeLock.release()
        session?.isActive = false
    }

    /** The app was swiped out of the recent apps: nobody is left to read to. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        ReadAloud.control?.invoke(null)
        ReadAloud.stop()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        scope.cancel()
        release()
        if (noisyRegistered) unregisterReceiver(noisy)
        session?.release()
        session = null
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "read_aloud"
        const val NOTIFICATION = 41
        const val ACTION_TOGGLE = "io.github.zaryob.fumiha.readAloud.TOGGLE"
        const val ACTION_STOP = "io.github.zaryob.fumiha.readAloud.STOP"
        const val ACTION_PREVIOUS = "io.github.zaryob.fumiha.readAloud.PREVIOUS"
        const val ACTION_NEXT = "io.github.zaryob.fumiha.readAloud.NEXT"
    }
}
