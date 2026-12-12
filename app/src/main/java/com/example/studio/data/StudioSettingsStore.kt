package com.example.studio.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.studio.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "rj_studio_prefs")

enum class ThemePreference { SYSTEM, LIGHT, DARK }
enum class VideoResolution(val label: String, val width: Int, val height: Int) {
    HD_720("720p HD", 1280, 720),
    FHD_1080("1080p Full HD", 1920, 1080)
}

enum class AudioInputMode(val label: String) {
    MIC_ONLY("Microphone Voice"),
    INTERNAL_AND_MIC("Internal Audio + Mic (Android 10+)"),
    MUTE("No Audio")
}

enum class CloudProviderType(val label: String) {
    GOOGLE_DRIVE("Google Drive"),
    CUSTOM_CLOUD("Custom Cloud Endpoint")
}

data class StudioSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val resolution: VideoResolution = VideoResolution.FHD_1080,
    val fps: Int = 30,
    val bitrateMbps: Int = 8,
    val audioInputMode: AudioInputMode = AudioInputMode.MIC_ONLY,
    val countdownSeconds: Int = 3,
    val watermarkText: String = "RJ Coaching Classes",
    val autoSaveEnabled: Boolean = true,
    val rtmpUrl: String = "rtmps://a.rtmp.youtube.com/live2",
    val encryptedStreamKey: String = "",
    val youtubeBroadcastId: String = "",
    val youtubeOAuthToken: String = "",
    // Cloud Backup & Sync
    val cloudProvider: CloudProviderType = CloudProviderType.GOOGLE_DRIVE,
    val cloudAutoBackupEnabled: Boolean = false,
    val cloudWifiOnly: Boolean = true,
    val cloudSyncVideos: Boolean = true,
    val cloudSyncNotes: Boolean = true,
    val cloudSyncPdfs: Boolean = true,
    val cloudSyncAudio: Boolean = false,
    val cloudSyncExports: Boolean = true,
    val googleDriveAccountEmail: String = "",
    val encryptedGoogleDriveToken: String = "",
    val customCloudEndpointUrl: String = "",
    val encryptedCustomCloudToken: String = "",
    val lastCloudSyncAt: Long = 0L
) {
    fun decryptedStreamKey(): String = StudioCrypto.decrypt(encryptedStreamKey)
    fun decryptedOAuthToken(): String = StudioCrypto.decrypt(youtubeOAuthToken)
    fun decryptedGoogleDriveToken(): String = StudioCrypto.decrypt(encryptedGoogleDriveToken)
    fun decryptedCustomCloudToken(): String = StudioCrypto.decrypt(encryptedCustomCloudToken)
}

object StudioCrypto {
    private const val KEY_ALIAS = "rj_studio_secret_key_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        keyStore.getKey(KEY_ALIAS, null)?.let { return it as SecretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decrypt(cipherText: String): String {
        if (cipherText.isBlank()) return ""
        return runCatching {
            val combined = Base64.decode(cipherText, Base64.NO_WRAP)
            val ivSize = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivSize)
            val encrypted = combined.copyOfRange(1 + ivSize, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrDefault("")
    }
}

class StudioSettingsStore(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val RESOLUTION = stringPreferencesKey("resolution")
        val FPS = intPreferencesKey("fps")
        val BITRATE_MBPS = intPreferencesKey("bitrate_mbps")
        val AUDIO_MODE = stringPreferencesKey("audio_mode")
        val COUNTDOWN = intPreferencesKey("countdown")
        val WATERMARK = stringPreferencesKey("watermark")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val RTMP_URL = stringPreferencesKey("rtmp_url")
        val STREAM_KEY_ENC = stringPreferencesKey("stream_key_enc")
        val YOUTUBE_BROADCAST_ID = stringPreferencesKey("youtube_broadcast_id")
        val YOUTUBE_OAUTH_ENC = stringPreferencesKey("youtube_oauth_enc")

        val CLOUD_PROVIDER = stringPreferencesKey("cloud_provider")
        val CLOUD_AUTO_BACKUP = booleanPreferencesKey("cloud_auto_backup")
        val CLOUD_WIFI_ONLY = booleanPreferencesKey("cloud_wifi_only")
        val CLOUD_SYNC_VIDEOS = booleanPreferencesKey("cloud_sync_videos")
        val CLOUD_SYNC_NOTES = booleanPreferencesKey("cloud_sync_notes")
        val CLOUD_SYNC_PDFS = booleanPreferencesKey("cloud_sync_pdfs")
        val CLOUD_SYNC_AUDIO = booleanPreferencesKey("cloud_sync_audio")
        val CLOUD_SYNC_EXPORTS = booleanPreferencesKey("cloud_sync_exports")
        val GDRIVE_EMAIL = stringPreferencesKey("gdrive_email")
        val GDRIVE_TOKEN_ENC = stringPreferencesKey("gdrive_token_enc")
        val CUSTOM_CLOUD_URL = stringPreferencesKey("custom_cloud_url")
        val CUSTOM_CLOUD_TOKEN_ENC = stringPreferencesKey("custom_cloud_token_enc")
        val LAST_CLOUD_SYNC_AT = longPreferencesKey("last_cloud_sync_at")
    }

    val settingsFlow: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        StudioSettings(
            language = prefs[Keys.LANGUAGE]?.let { code ->
                AppLanguage.entries.firstOrNull { it.code == code }
            } ?: AppLanguage.ENGLISH,
            themePreference = prefs[Keys.THEME]?.let { name ->
                runCatching { ThemePreference.valueOf(name) }.getOrNull()
            } ?: ThemePreference.SYSTEM,
            resolution = prefs[Keys.RESOLUTION]?.let { name ->
                runCatching { VideoResolution.valueOf(name) }.getOrNull()
            } ?: VideoResolution.FHD_1080,
            fps = prefs[Keys.FPS] ?: 30,
            bitrateMbps = prefs[Keys.BITRATE_MBPS] ?: 8,
            audioInputMode = prefs[Keys.AUDIO_MODE]?.let { name ->
                runCatching { AudioInputMode.valueOf(name) }.getOrNull()
            } ?: AudioInputMode.MIC_ONLY,
            countdownSeconds = prefs[Keys.COUNTDOWN] ?: 3,
            watermarkText = prefs[Keys.WATERMARK] ?: "RJ Coaching Classes",
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
            rtmpUrl = prefs[Keys.RTMP_URL] ?: "rtmps://a.rtmp.youtube.com/live2",
            encryptedStreamKey = prefs[Keys.STREAM_KEY_ENC] ?: "",
            youtubeBroadcastId = prefs[Keys.YOUTUBE_BROADCAST_ID] ?: "",
            youtubeOAuthToken = prefs[Keys.YOUTUBE_OAUTH_ENC] ?: "",
            cloudProvider = prefs[Keys.CLOUD_PROVIDER]?.let { name ->
                runCatching { CloudProviderType.valueOf(name) }.getOrNull()
            } ?: CloudProviderType.GOOGLE_DRIVE,
            cloudAutoBackupEnabled = prefs[Keys.CLOUD_AUTO_BACKUP] ?: false,
            cloudWifiOnly = prefs[Keys.CLOUD_WIFI_ONLY] ?: true,
            cloudSyncVideos = prefs[Keys.CLOUD_SYNC_VIDEOS] ?: true,
            cloudSyncNotes = prefs[Keys.CLOUD_SYNC_NOTES] ?: true,
            cloudSyncPdfs = prefs[Keys.CLOUD_SYNC_PDFS] ?: true,
            cloudSyncAudio = prefs[Keys.CLOUD_SYNC_AUDIO] ?: false,
            cloudSyncExports = prefs[Keys.CLOUD_SYNC_EXPORTS] ?: true,
            googleDriveAccountEmail = prefs[Keys.GDRIVE_EMAIL] ?: "",
            encryptedGoogleDriveToken = prefs[Keys.GDRIVE_TOKEN_ENC] ?: "",
            customCloudEndpointUrl = prefs[Keys.CUSTOM_CLOUD_URL] ?: "",
            encryptedCustomCloudToken = prefs[Keys.CUSTOM_CLOUD_TOKEN_ENC] ?: "",
            lastCloudSyncAt = prefs[Keys.LAST_CLOUD_SYNC_AT] ?: 0L
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.studioDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.studioDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setResolution(resolution: VideoResolution) {
        context.studioDataStore.edit { it[Keys.RESOLUTION] = resolution.name }
    }

    suspend fun setFps(fps: Int) {
        context.studioDataStore.edit { it[Keys.FPS] = fps }
    }

    suspend fun setBitrateMbps(mbps: Int) {
        context.studioDataStore.edit { it[Keys.BITRATE_MBPS] = mbps }
    }

    suspend fun setAudioMode(mode: AudioInputMode) {
        context.studioDataStore.edit { it[Keys.AUDIO_MODE] = mode.name }
    }

    suspend fun setCountdownSeconds(seconds: Int) {
        context.studioDataStore.edit { it[Keys.COUNTDOWN] = seconds }
    }

    suspend fun setWatermarkText(text: String) {
        context.studioDataStore.edit { it[Keys.WATERMARK] = text }
    }

    suspend fun setAutoSaveEnabled(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun saveYouTubeConfig(
        rtmpUrl: String,
        plainStreamKey: String,
        broadcastId: String,
        plainOAuthToken: String
    ) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.RTMP_URL] = rtmpUrl.trim()
            prefs[Keys.STREAM_KEY_ENC] = StudioCrypto.encrypt(plainStreamKey.trim())
            prefs[Keys.YOUTUBE_BROADCAST_ID] = broadcastId.trim()
            prefs[Keys.YOUTUBE_OAUTH_ENC] = StudioCrypto.encrypt(plainOAuthToken.trim())
        }
    }

    suspend fun setCloudProvider(provider: CloudProviderType) {
        context.studioDataStore.edit { it[Keys.CLOUD_PROVIDER] = provider.name }
    }

    suspend fun saveGoogleDriveAuth(email: String, plainAccessToken: String) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GDRIVE_EMAIL] = email.trim()
            prefs[Keys.GDRIVE_TOKEN_ENC] = StudioCrypto.encrypt(plainAccessToken.trim())
        }
    }

    suspend fun clearGoogleDriveAuth() {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GDRIVE_EMAIL] = ""
            prefs[Keys.GDRIVE_TOKEN_ENC] = ""
        }
    }

    suspend fun saveCustomCloudConfig(endpointUrl: String, plainApiToken: String) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_CLOUD_URL] = endpointUrl.trim().trimEnd('/')
            prefs[Keys.CUSTOM_CLOUD_TOKEN_ENC] = StudioCrypto.encrypt(plainApiToken.trim())
        }
    }

    suspend fun setCloudSyncPreferences(
        autoBackup: Boolean,
        wifiOnly: Boolean,
        syncVideos: Boolean,
        syncNotes: Boolean,
        syncPdfs: Boolean,
        syncAudio: Boolean,
        syncExports: Boolean
    ) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.CLOUD_AUTO_BACKUP] = autoBackup
            prefs[Keys.CLOUD_WIFI_ONLY] = wifiOnly
            prefs[Keys.CLOUD_SYNC_VIDEOS] = syncVideos
            prefs[Keys.CLOUD_SYNC_NOTES] = syncNotes
            prefs[Keys.CLOUD_SYNC_PDFS] = syncPdfs
            prefs[Keys.CLOUD_SYNC_AUDIO] = syncAudio
            prefs[Keys.CLOUD_SYNC_EXPORTS] = syncExports
        }
    }

    suspend fun updateLastCloudSyncAt(timestamp: Long) {
        context.studioDataStore.edit { it[Keys.LAST_CLOUD_SYNC_AT] = timestamp }
    }
}
