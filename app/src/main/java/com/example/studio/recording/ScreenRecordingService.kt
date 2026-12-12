package com.example.studio.recording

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
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.TeachingStudioApplication
import com.example.studio.data.AudioInputMode
import com.example.studio.data.StudioFolder
import com.example.studio.data.VideoResolution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class ScreenRecordingPhase {
    IDLE,
    RECORDING,
    PAUSED
}

data class ScreenRecordingState(
    val phase: ScreenRecordingPhase = ScreenRecordingPhase.IDLE,
    val elapsedSeconds: Long = 0L,
    val lastSavedFile: File? = null,
    val errorMessage: String? = null
)

object ScreenRecordingController {
    private val _state = MutableStateFlow(ScreenRecordingState())
    val state: StateFlow<ScreenRecordingState> = _state.asStateFlow()

    internal fun updateState(transform: (ScreenRecordingState) -> ScreenRecordingState) {
        _state.value = transform(_state.value)
    }

    fun sendAction(context: Context, action: String) {
        val intent = Intent(context, StudioRecordingService::class.java).apply {
            this.action = action
        }
        context.startService(intent)
    }
}

class StudioRecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var timerJob: Job? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isPaused = false
    private var elapsedSeconds = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val resWidth = intent.getIntExtra(EXTRA_WIDTH, VideoResolution.FHD_1080.width)
                val resHeight = intent.getIntExtra(EXTRA_HEIGHT, VideoResolution.FHD_1080.height)
                val fps = intent.getIntExtra(EXTRA_FPS, 30)
                val bitrateMbps = intent.getIntExtra(EXTRA_BITRATE_MBPS, 8)
                val audioModeName = intent.getStringExtra(EXTRA_AUDIO_MODE) ?: AudioInputMode.MIC_ONLY.name
                val audioMode = runCatching { AudioInputMode.valueOf(audioModeName) }.getOrDefault(AudioInputMode.MIC_ONLY)

                if (resultCode == Activity.RESULT_OK && resultData != null) {
                    startForegroundCompat(audioMode != AudioInputMode.MUTE)
                    startCapture(resultCode, resultData, resWidth, resHeight, fps, bitrateMbps, audioMode)
                } else {
                    ScreenRecordingController.updateState {
                        it.copy(phase = ScreenRecordingPhase.IDLE, errorMessage = "Screen capture permission denied")
                    }
                    stopSelf()
                }
            }
            ACTION_PAUSE -> pauseCapture()
            ACTION_RESUME -> resumeCapture()
            ACTION_STOP -> stopCaptureAndSave()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(withMic: Boolean) {
        ensureNotificationChannel()
        val notification = buildNotification(isPaused = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && withMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startCapture(
        resultCode: Int,
        resultData: Intent,
        targetWidth: Int,
        targetHeight: Int,
        fps: Int,
        bitrateMbps: Int,
        audioMode: AudioInputMode
    ) {
        runCatching {
            val fileManager = TeachingStudioApplication.from(applicationContext).fileManager
            val outFile = fileManager.createTimestampedFile(
                StudioFolder.SCREEN_RECORDINGS,
                "RJ_Screen",
                "mp4"
            )
            outputFile = outFile

            val (recW, recH, densityDpi) = resolveRecordingDimensions(targetWidth, targetHeight)

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            val recordAudio = audioMode != AudioInputMode.MUTE
            if (recordAudio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(recW, recH)
            recorder.setVideoFrameRate(fps)
            recorder.setVideoEncodingBitRate(bitrateMbps * 1_000_000)
            if (recordAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(44100)
                recorder.setAudioEncodingBitRate(128_000)
            }
            recorder.prepare()
            mediaRecorder = recorder

            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("MediaProjection session unavailable")
            mediaProjection = projection

            projection.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        stopCaptureAndSave()
                    }
                },
                null
            )

            virtualDisplay = projection.createVirtualDisplay(
                "RJStudioScreenCapture",
                recW,
                recH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null
            )

            recorder.start()
            isPaused = false
            elapsedSeconds = 0L
            ScreenRecordingController.updateState {
                ScreenRecordingState(
                    phase = ScreenRecordingPhase.RECORDING,
                    elapsedSeconds = 0L,
                    lastSavedFile = it.lastSavedFile,
                    errorMessage = null
                )
            }
            startTimer()
        }.onFailure { err ->
            ScreenRecordingController.updateState {
                it.copy(phase = ScreenRecordingPhase.IDLE, errorMessage = err.localizedMessage ?: "Recording failed")
            }
            cleanupResources()
            stopSelf()
        }
    }

    private fun resolveRecordingDimensions(targetW: Int, targetH: Int): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val densityDpi = resources.displayMetrics.densityDpi
        val screenW: Int
        val screenH: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            screenW = bounds.width()
            screenH = bounds.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            screenW = dm.widthPixels
            screenH = dm.heightPixels
        }

        val isPortrait = screenH >= screenW
        val baseLong = maxOf(targetW, targetH)
        val baseShort = minOf(targetW, targetH)
        val outW = if (isPortrait) baseShort else baseLong
        val outH = if (isPortrait) baseLong else baseShort
        // Keep dimensions divisible by 16 for H.264 hardware encoders
        val alignedW = (outW / 16) * 16
        val alignedH = (outH / 16) * 16
        return Triple(alignedW.coerceAtLeast(480), alignedH.coerceAtLeast(480), densityDpi)
    }

    private fun pauseCapture() {
        if (isPaused || mediaRecorder == null) return
        runCatching {
            mediaRecorder?.pause()
            isPaused = true
            ScreenRecordingController.updateState { it.copy(phase = ScreenRecordingPhase.PAUSED) }
            updateNotification(isPaused = true)
        }
    }

    private fun resumeCapture() {
        if (!isPaused || mediaRecorder == null) return
        runCatching {
            mediaRecorder?.resume()
            isPaused = false
            ScreenRecordingController.updateState { it.copy(phase = ScreenRecordingPhase.RECORDING) }
            updateNotification(isPaused = false)
        }
    }

    private fun stopCaptureAndSave() {
        timerJob?.cancel()
        timerJob = null
        val saved = outputFile
        outputFile = null

        runCatching { mediaRecorder?.stop() }
        cleanupResources()

        if (saved != null && saved.exists() && saved.length() > 0L) {
            val fileManager = TeachingStudioApplication.from(applicationContext).fileManager
            serviceScope.launch(Dispatchers.IO) {
                fileManager.publishVideoToMediaStore(saved)
            }
            ScreenRecordingController.updateState {
                ScreenRecordingState(
                    phase = ScreenRecordingPhase.IDLE,
                    elapsedSeconds = 0L,
                    lastSavedFile = saved,
                    errorMessage = null
                )
            }
        } else {
            ScreenRecordingController.updateState {
                it.copy(phase = ScreenRecordingPhase.IDLE, elapsedSeconds = 0L)
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupResources() {
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (true) {
                delay(1000L)
                if (!isPaused) {
                    elapsedSeconds++
                    ScreenRecordingController.updateState { it.copy(elapsedSeconds = elapsedSeconds) }
                    updateNotification(isPaused = false)
                }
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recording_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            mgr.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(isPaused: Boolean) {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIFICATION_ID, buildNotification(isPaused))
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val pauseResumeIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, StudioRecordingService::class.java).apply {
                action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, StudioRecordingService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        val timeText = String.format("%02d:%02d", mins, secs)
        val statusText = if (isPaused) "Paused • $timeText" else "Recording • $timeText"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.recording_notification_title))
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(
                0,
                if (isPaused) "Resume" else "Pause",
                pauseResumeIntent
            )
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        cleanupResources()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "rj_screen_recording_channel"
        private const val NOTIFICATION_ID = 4101
        const val ACTION_START = "com.example.studio.recording.START"
        const val ACTION_PAUSE = "com.example.studio.recording.PAUSE"
        const val ACTION_RESUME = "com.example.studio.recording.RESUME"
        const val ACTION_STOP = "com.example.studio.recording.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_WIDTH = "width"
        const val EXTRA_HEIGHT = "height"
        const val EXTRA_FPS = "fps"
        const val EXTRA_BITRATE_MBPS = "bitrate_mbps"
        const val EXTRA_AUDIO_MODE = "audio_mode"
    }
}
