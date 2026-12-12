package com.example.studio.recording

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.studio.data.AudioInputMode
import com.example.studio.data.StudioSettings

class ScreenCaptureRequester(
    val launch: (StudioSettings) -> Unit
)

@Composable
fun rememberScreenCaptureRequester(
    onError: (String) -> Unit = {}
): ScreenCaptureRequester {
    val context = LocalContext.current
    val projectionManager = remember {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }
    var pendingSettings = remember { StudioSettings() }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(context, StudioRecordingService::class.java).apply {
                action = StudioRecordingService.ACTION_START
                putExtra(StudioRecordingService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(StudioRecordingService.EXTRA_RESULT_DATA, result.data)
                putExtra(StudioRecordingService.EXTRA_WIDTH, pendingSettings.resolution.width)
                putExtra(StudioRecordingService.EXTRA_HEIGHT, pendingSettings.resolution.height)
                putExtra(StudioRecordingService.EXTRA_FPS, pendingSettings.fps)
                putExtra(StudioRecordingService.EXTRA_BITRATE_MBPS, pendingSettings.bitrateMbps)
                putExtra(StudioRecordingService.EXTRA_AUDIO_MODE, pendingSettings.audioInputMode.name)
            }
            ContextCompat.startForegroundService(context, intent)
        } else {
            onError("Screen recording permission was cancelled.")
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val needsMic = pendingSettings.audioInputMode != AudioInputMode.MUTE
        val micOk = !needsMic || (grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        if (!micOk) {
            pendingSettings = pendingSettings.copy(audioInputMode = AudioInputMode.MUTE)
        }
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    return remember {
        ScreenCaptureRequester { settings ->
            pendingSettings = settings
            val needed = mutableListOf<String>()
            if (settings.audioInputMode != AudioInputMode.MUTE &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (needed.isNotEmpty()) {
                permissionsLauncher.launch(needed.toTypedArray())
            } else {
                mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
            }
        }
    }
}
