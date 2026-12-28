package `in`.karthik.sitepulse.work

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import `in`.karthik.sitepulse.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException

sealed interface RecordingState {
    data object Off : RecordingState
    data object Starting : RecordingState
    data class Running(val since: Long) : RecordingState
    data class Ready(val file: File, val seconds: Int) : RecordingState
    data class Failed(val reason: String) : RecordingState
}

/**
 * Records the customer demo. It starts only after the user agreed in the app and in Android's own dialog, shows a
 * notification with a Stop button all the time, has no sound, and ends when the user leaves the demo.
 */
object DemoRecording {
    const val LIMIT_SECONDS = 180
    private val flow = MutableStateFlow<RecordingState>(RecordingState.Off)
    val state: StateFlow<RecordingState> get() = flow

    internal var stopper: (() -> Unit)? = null
    internal fun set(value: RecordingState) { flow.value = value }

    fun start(context: Context, resultCode: Int, consent: Intent?) {
        if (resultCode != Activity.RESULT_OK || consent == null) { set(RecordingState.Off); return }
        set(RecordingState.Starting)
        try {
            ContextCompat.startForegroundService(context, Intent(context, DemoRecordingService::class.java).putExtra(DemoRecordingService.CONSENT, consent))
        } catch (e: RuntimeException) { // Android can refuse a service while the app is not on screen
            set(RecordingState.Failed("Android did not allow the recording. Try again."))
        }
    }

    fun stop() { stopper?.invoke() }

    /** Called when the app leaves the screen. Nothing outside the demo may be recorded. */
    fun appLeft() { if (state.value is RecordingState.Running) stop() }

    fun delete() {
        (state.value as? RecordingState.Ready)?.file?.delete()
        set(RecordingState.Off)
    }

    /** Longest side at most 1920, both sides even, because video encoders need that. */
    fun size(width: Int, height: Int): Pair<Int, Int> {
        val scale = minOf(1.0, 1920.0 / maxOf(width, height))
        fun even(v: Int) = ((v * scale).toInt() / 2 * 2).coerceAtLeast(2)
        return even(width) to even(height)
    }
}

class DemoRecordingService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var done = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            if (recorder == null) stopSelf() else finish()
            return START_NOT_STICKY
        }
        @Suppress("DEPRECATION")
        val consent = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(CONSENT, Intent::class.java) else intent?.getParcelableExtra(CONSENT)
        if (consent == null || recorder != null) return START_NOT_STICKY
        try {
            ServiceCompat.startForeground(this, ID, notification(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0)
            DemoRecording.stopper = { finish() }
            record(consent)
            DemoRecording.set(RecordingState.Running(System.currentTimeMillis()))
        } catch (e: IOException) {
            fail()
        } catch (e: RuntimeException) { // also SecurityException and errors of the video encoder
            fail()
        }
        return START_NOT_STICKY
    }

    private fun record(consent: Intent) {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics)
        val (width, height) = DemoRecording.size(metrics.widthPixels, metrics.heightPixels)
        val folder = File(cacheDir, "share").apply { mkdirs() }
        folder.listFiles()?.filter { it.name.startsWith(PREFIX) }?.forEach { it.delete() }
        val target = File(folder, "$PREFIX${System.currentTimeMillis()}.mp4").also { file = it }
        @Suppress("DEPRECATION")
        val r = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()).also { recorder = it }
        r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setOutputFile(target)
        r.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        r.setVideoSize(width, height)
        r.setVideoFrameRate(30)
        r.setVideoEncodingBitRate(6_000_000)
        r.setMaxDuration(DemoRecording.LIMIT_SECONDS * 1000)
        r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) finish() }
        r.setOnErrorListener { _, _, _ -> finish() }
        r.prepare()
        val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, consent) ?: throw IllegalStateException("No permission")
        projection = p
        // Android calls this when the user ends the recording from the status bar.
        p.registerCallback(object : MediaProjection.Callback() { override fun onStop() = finish() }, Handler(Looper.getMainLooper()))
        display = p.createVirtualDisplay("site-pulse-demo", width, height, metrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null)
        r.start()
    }

    private fun finish() {
        if (done) return
        done = true
        // Stopping fails when nothing was recorded. The file is read again below, so a broken one is never offered.
        runCatching { recorder?.stop() }
        release()
        val seconds = file?.let(::seconds) ?: 0
        if (seconds > 0) DemoRecording.set(RecordingState.Ready(file!!, seconds)) else {
            file?.delete()
            DemoRecording.set(RecordingState.Failed("The recording was too short or could not be saved."))
        }
        end()
    }

    private fun fail() {
        done = true
        release()
        file?.delete()
        DemoRecording.set(RecordingState.Failed("This phone could not start the recording."))
        end()
    }

    private fun release() {
        runCatching { display?.release() }
        runCatching { recorder?.release() }
        runCatching { projection?.stop() }
    }

    private fun end() {
        DemoRecording.stopper = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (recorder != null) finish()
        super.onDestroy()
    }

    private fun seconds(file: File): Int {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            val ms = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            if (ms < 500) 0 else Math.round(ms / 1000.0).toInt().coerceAtLeast(1)
        } catch (e: RuntimeException) {
            0
        } finally {
            reader.release()
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Demo recording", NotificationManager.IMPORTANCE_LOW).apply { description = "Shown while the screen is recorded" }
        )
        val stop = PendingIntent.getService(this, ID, Intent(this, DemoRecordingService::class.java).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Site Pulse records the demo")
            .setContentText("The screen is recorded without sound.")
            .setOngoing(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        const val CONSENT = "consent"
        const val PREFIX = "site-pulse-demo-"
        private const val STOP = "in.karthik.sitepulse.STOP_RECORDING"
        private const val ID = 5
        private const val CHANNEL = "recording"
    }
}
