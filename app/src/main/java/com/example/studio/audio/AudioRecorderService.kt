package com.example.studio.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.TeachingStudioApplication
import com.example.studio.data.StudioFolder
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

enum class AudioRecordingPhase {
    IDLE,
    RECORDING,
    PAUSED
}

data class AudioRecordingState(
    val phase: AudioRecordingPhase = AudioRecordingPhase.IDLE,
    val elapsedSeconds: Long = 0L,
    val amplitudeNormalized: Float = 0f,
    val noiseReductionActive: Boolean = true,
    val formatLabel: String = "M4A",
    val lastSavedFile: File? = null,
    val errorMessage: String? = null
)

object AudioRecordingController {
    private val _state = MutableStateFlow(AudioRecordingState())
    val state: StateFlow<AudioRecordingState> = _state.asStateFlow()

    internal fun updateState(transform: (AudioRecordingState) -> AudioRecordingState) {
        _state.value = transform(_state.value)
    }

    fun startRecording(context: Context, noiseReduction: Boolean, formatExt: String = "m4a") {
        val intent = Intent(context, AudioRecorderService::class.java).apply {
            action = AudioRecorderService.ACTION_START
            putExtra(AudioRecorderService.EXTRA_NOISE_REDUCTION, noiseReduction)
            putExtra(AudioRecorderService.EXTRA_FORMAT, formatExt)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun sendAction(context: Context, action: String) {
        val intent = Intent(context, AudioRecorderService::class.java).apply {
            this.action = action
        }
        context.startService(intent)
    }
}

class AudioRecorderService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var meterJob: Job? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isPaused = false
    private var elapsedMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val noiseReduction = intent.getBooleanExtra(EXTRA_NOISE_REDUCTION, true)
                val ext = intent.getStringExtra(EXTRA_FORMAT) ?: "m4a"
                startForegroundCompat()
                startAudioCapture(noiseReduction, ext)
            }
            ACTION_PAUSE -> pauseAudio()
            ACTION_RESUME -> resumeAudio()
            ACTION_STOP -> stopAudioAndSave()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        ensureNotificationChannel()
        val notification = buildNotification(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startAudioCapture(noiseReduction: Boolean, ext: String) {
        runCatching {
            val fileManager = TeachingStudioApplication.from(applicationContext).fileManager
            val cleanExt = if (ext.equals("aac", true)) "aac" else "m4a"
            val file = fileManager.createTimestampedFile(
                StudioFolder.AUDIO_RECORDINGS,
                "RJ_Voice",
                cleanExt
            )
            outputFile = file

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            // VOICE_COMMUNICATION applies hardware Acoustic Echo Cancellation & Noise Suppression where supported
            val source = if (noiseReduction) {
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
            } else {
                MediaRecorder.AudioSource.MIC
            }
            recorder.setAudioSource(source)
            recorder.setOutputFormat(
                if (cleanExt == "aac") MediaRecorder.OutputFormat.AAC_ADTS else MediaRecorder.OutputFormat.MPEG_4
            )
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(44100)
            recorder.setAudioEncodingBitRate(160_000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()

            mediaRecorder = recorder
            isPaused = false
            elapsedMs = 0L

            AudioRecordingController.updateState {
                AudioRecordingState(
                    phase = AudioRecordingPhase.RECORDING,
                    elapsedSeconds = 0L,
                    amplitudeNormalized = 0f,
                    noiseReductionActive = noiseReduction,
                    formatLabel = cleanExt.uppercase(),
                    lastSavedFile = it.lastSavedFile,
                    errorMessage = null
                )
            }
            startMeterLoop()
        }.onFailure { err ->
            AudioRecordingController.updateState {
                it.copy(phase = AudioRecordingPhase.IDLE, errorMessage = err.localizedMessage ?: "Audio capture error")
            }
            cleanup()
            stopSelf()
        }
    }

    private fun pauseAudio() {
        if (isPaused || mediaRecorder == null) return
        runCatching {
            mediaRecorder?.pause()
            isPaused = true
            AudioRecordingController.updateState {
                it.copy(phase = AudioRecordingPhase.PAUSED, amplitudeNormalized = 0f)
            }
            updateNotification(true)
        }
    }

    private fun resumeAudio() {
        if (!isPaused || mediaRecorder == null) return
        runCatching {
            mediaRecorder?.resume()
            isPaused = false
            AudioRecordingController.updateState { it.copy(phase = AudioRecordingPhase.RECORDING) }
            updateNotification(false)
        }
    }

    private fun stopAudioAndSave() {
        meterJob?.cancel()
        meterJob = null
        val saved = outputFile
        outputFile = null
        runCatching { mediaRecorder?.stop() }
        cleanup()

        if (saved != null && saved.exists() && saved.length() > 0L) {
            val fileManager = TeachingStudioApplication.from(applicationContext).fileManager
            serviceScope.launch(Dispatchers.IO) {
                fileManager.publishAudioToMediaStore(saved, "audio/mp4")
            }
            AudioRecordingController.updateState {
                it.copy(
                    phase = AudioRecordingPhase.IDLE,
                    elapsedSeconds = 0L,
                    amplitudeNormalized = 0f,
                    lastSavedFile = saved,
                    errorMessage = null
                )
            }
        } else {
            AudioRecordingController.updateState {
                it.copy(phase = AudioRecordingPhase.IDLE, elapsedSeconds = 0L, amplitudeNormalized = 0f)
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startMeterLoop() {
        meterJob?.cancel()
        meterJob = serviceScope.launch {
            var lastNotifSec = -1L
            while (true) {
                delay(100L)
                if (!isPaused) {
                    elapsedMs += 100L
                    val amp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val norm = (amp / 22000f).coerceIn(0f, 1f)
                    val sec = elapsedMs / 1000L
                    AudioRecordingController.updateState {
                        it.copy(elapsedSeconds = sec, amplitudeNormalized = norm)
                    }
                    if (sec != lastNotifSec) {
                        lastNotifSec = sec
                        updateNotification(false)
                    }
                }
            }
        }
    }

    private fun cleanup() {
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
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
            3,
            Intent(this, AudioRecorderService::class.java).apply {
                action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            4,
            Intent(this, AudioRecorderService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val sec = elapsedMs / 1000L
        val timeText = String.format("%02d:%02d", sec / 60, sec % 60)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.audio_notification_title))
            .setContentText(if (isPaused) "Paused • $timeText" else "Recording • $timeText")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, if (isPaused) "Resume" else "Pause", pauseResumeIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        cleanup()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "rj_audio_recording_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.studio.audio.START"
        const val ACTION_PAUSE = "com.example.studio.audio.PAUSE"
        const val ACTION_RESUME = "com.example.studio.audio.RESUME"
        const val ACTION_STOP = "com.example.studio.audio.STOP"
        const val EXTRA_NOISE_REDUCTION = "noise_reduction"
        const val EXTRA_FORMAT = "format"
    }
}
