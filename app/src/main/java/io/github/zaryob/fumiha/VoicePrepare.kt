package io.github.zaryob.fumiha

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import io.github.zaryob.fumiha.reader.R as ReaderR
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How far the making ahead of one chapter is, and the [minutes] it still takes, 0 until that is known. */
internal data class VoicePreparing(
    val title: String, val percent: Int = 0, val minutes: Int = 0, val running: Boolean = true, val finished: Boolean = false, val failed: Boolean = false,
)

/**
 * Makes a chapter's speech before it is read, so that a device too slow to speak as it goes still
 * reads without a pause. It belongs to the app, not to the open book: the screen can go dark and
 * the book be closed. Stopped halfway, what was made is kept and the next start goes on from there.
 */
internal object VoicePrepare {
    val now = MutableStateFlow<VoicePreparing?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun start(context: Context, preferences: SharedPreferences, voice: String, locale: Locale, title: String, texts: List<String>) {
        if (texts.isEmpty()) return
        val app = context.applicationContext
        val before = job
        before?.cancel()
        now.value = VoicePreparing(title)
        job = scope.launch {
            before?.join()
            try {
                app.startForegroundService(Intent(app, VoicePrepareService::class.java))
            } catch (error: RuntimeException) {
                Log.w("Fumiha", "Speech is prepared only while the app is in front", error)
            }
            try {
                val prepared = preparedSpeech(app)
                val pace = VoicePace(preferences) { screenIsOff(app) }
                // What an earlier start made counts from the beginning, so a chapter is gone on with where it was left.
                val left = withContext(Dispatchers.IO) { prepared.lettersLeft(texts, voice, locale, draft = pace.behind) }
                val whole = texts.sumOf { it.length }.coerceAtLeast(1)
                fun tell(made: Float) = now.update {
                    val share = ((whole - left + made) * 100 / whole).toInt().coerceIn(0, 99)
                    it?.copy(percent = share, minutes = pace.minutes((left - made).coerceAtLeast(0f)) ?: 0)
                }
                tell(0f)
                NeuralSpeech(NeuralVoiceStore(app), pace, prepared, hot = { deviceIsHot(app, PowerManager.THERMAL_STATUS_SEVERE) }).use { engine ->
                    check(engine.prepare(locale, voice))
                    engine.prepareAll(texts, ::tell)
                }
                withContext(Dispatchers.IO) { prepared.trim() }
                now.update { it?.copy(percent = 100, minutes = 0, running = false, finished = true) }
            } catch (error: CancellationException) {
                now.update { it?.copy(running = false) }
                throw error
            } catch (error: Exception) {
                Log.w("Fumiha", "Could not prepare speech", error)
                now.update { it?.copy(running = false, failed = true) }
            }
        }
    }

    fun stop() {
        job?.cancel()
    }
}

/** Whether the screen is off, when some phones keep the app off their strong cores. */
internal fun screenIsOff(context: Context): Boolean = context.getSystemService(PowerManager::class.java)?.isInteractive == false

/** Whether the device says it has grown at least as hot as [status]; before Android 10 it does not say. */
internal fun deviceIsHot(context: Context, status: Int): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
    (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus >= status

/**
 * Where speech is kept once it is made. Not among the app's cache, which the system, or a phone's own
 * cleaner, may empty at any time: a chapter a slow phone took an hour to prepare is not to be made
 * again because space was swept. What earlier versions kept there is moved over once.
 */
internal fun preparedSpeech(context: Context): PreparedSpeech {
    val kept = java.io.File(context.noBackupFilesDir, "speech")
    synchronized(PreparedSpeech) {
        val earlier = java.io.File(context.cacheDir, "speech")
        if (earlier.isDirectory) {
            if (!kept.exists() && !earlier.renameTo(kept)) earlier.copyRecursively(kept, overwrite = false)
            earlier.deleteRecursively()
        }
    }
    return PreparedSpeech(kept)
}

/** Keeps the device at it behind a dark screen, and shows how far it is, with a way to stop. */
internal class VoicePrepareService : Service() {
    private val scope = MainScope()
    private val notifications by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val wakeLock by lazy {
        (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Fumiha:prepareSpeech")
            .apply { setReferenceCounted(false) }
    }
    private var following = false

    override fun onBind(intent: Intent?): IBinder? = null

    // Held for as long as the chapter takes, which no fixed time covers; its end or a stop lets go.
    @SuppressLint("WakelockTimeout")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) VoicePrepare.stop()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.prepare_channel), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        try {
            val notification = notification(VoicePrepare.now.value)
            // Making a chapter's speech is media made on the device, which Android 15 has a type for;
            // before that the nearest type is the one for work on the device's own data.
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                    startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                    startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                else -> startForeground(NOTIFICATION, notification)
            }
        } catch (error: RuntimeException) {
            Log.w("Fumiha", "Could not show that speech is prepared", error)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!wakeLock.isHeld) wakeLock.acquire()
        if (!following) {
            following = true
            scope.launch {
                var shown: Pair<Int, Int>? = null
                VoicePrepare.now.collect { now ->
                    if (now?.running != true) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else if ((now.percent to now.minutes) != shown) {
                        shown = now.percent to now.minutes
                        notifications.notify(NOTIFICATION, notification(now))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15 lets such work run six hours a day; what is made by then is kept. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        VoicePrepare.stop()
        stopSelf()
    }

    private fun notification(now: VoicePreparing?): Notification {
        val stop = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_read_aloud_stop), getString(ReaderR.string.tools_speech_finish),
            PendingIntent.getService(this, 1, Intent(this, VoicePrepareService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        ).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_read_aloud)
            .setContentTitle(
                if (now != null && now.minutes > 0) getString(R.string.prepare_running_time, now.percent, now.minutes)
                else getString(R.string.prepare_running, now?.percent ?: 0),
            )
            .setContentText(now?.title.orEmpty())
            .setProgress(100, now?.percent ?: 0, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .addAction(stop)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "prepare_speech"
        const val NOTIFICATION = 42
        const val ACTION_STOP = "io.github.zaryob.fumiha.prepareSpeech.STOP"
    }
}
