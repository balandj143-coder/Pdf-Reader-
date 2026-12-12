package com.example.studio.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CloudAuthCheckResult(
    val ok: Boolean,
    val accountLabel: String,
    val message: String
)

data class CloudUploadResult(
    val ok: Boolean,
    val remoteFileId: String = "",
    val errorMessage: String = ""
)

data class RemoteCloudFile(
    val id: String,
    val name: String,
    val folderName: String,
    val sizeBytes: Long
)

object CloudEndpointValidator {
    fun validateHttpsUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Endpoint URL is required"))
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid URL format"))
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only secure HTTPS endpoints are allowed"))
        }
        val host = uri.host?.lowercase()
            ?: return Result.failure(IllegalArgumentException("Missing host name"))
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
            return Result.failure(IllegalArgumentException("Localhost/private hosts are not permitted"))
        }
        val isPrivateIp = runCatching {
            val addr = InetAddress.getByName(host)
            addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
        }.getOrDefault(false)
        if (isPrivateIp) {
            return Result.failure(IllegalArgumentException("Private network IP addresses are not permitted"))
        }
        return Result.success(trimmed)
    }
}

class CloudSyncClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val folderIdCache = mutableMapOf<String, String>()

    suspend fun verifyGoogleDriveToken(accessToken: String): CloudAuthCheckResult = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) {
            return@withContext CloudAuthCheckResult(false, "", "Google Drive OAuth access token is empty")
        }
        runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress,displayName)")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext CloudAuthCheckResult(
                        false,
                        "",
                        "Google Drive auth failed (HTTP ${resp.code})"
                    )
                }
                val user = JSONObject(body).optJSONObject("user")
                val email = user?.optString("emailAddress").orEmpty()
                val name = user?.optString("displayName").orEmpty()
                CloudAuthCheckResult(
                    ok = true,
                    accountLabel = email.ifBlank { name.ifBlank { "Google Drive Connected" } },
                    message = "Connected to Google Drive"
                )
            }
        }.getOrElse { err ->
            CloudAuthCheckResult(false, "", err.localizedMessage ?: "Connection failed")
        }
    }

    suspend fun verifyCustomEndpoint(baseUrl: String, bearerToken: String): CloudAuthCheckResult =
        withContext(Dispatchers.IO) {
            val validUrl = CloudEndpointValidator.validateHttpsUrl(baseUrl).getOrElse {
                return@withContext CloudAuthCheckResult(false, "", it.message ?: "Invalid URL")
            }
            runCatching {
                val reqBuilder = Request.Builder()
                    .url("$validUrl/health")
                    .get()
                if (bearerToken.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $bearerToken")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        CloudAuthCheckResult(true, validUrl, "Custom Cloud Endpoint reachable")
                    } else {
                        CloudAuthCheckResult(false, validUrl, "Endpoint responded HTTP ${resp.code}")
                    }
                }
            }.getOrElse { err ->
                CloudAuthCheckResult(false, validUrl, err.localizedMessage ?: "Endpoint unreachable")
            }
        }

    suspend fun uploadToGoogleDrive(
        file: File,
        categoryFolderName: String,
        mimeType: String,
        accessToken: String
    ): CloudUploadResult = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) {
            return@withContext CloudUploadResult(false, errorMessage = "Google Drive not authenticated")
        }
        runCatching {
            val rootFolderId = ensureDriveFolder("RJ Smart Teaching Studio", null, accessToken)
                ?: return@withContext CloudUploadResult(false, errorMessage = "Failed to resolve Drive root folder")
            val subFolderId = ensureDriveFolder(categoryFolderName, rootFolderId, accessToken)
                ?: return@withContext CloudUploadResult(false, errorMessage = "Failed to resolve folder $categoryFolderName")

            val metadataJson = JSONObject().apply {
                put("name", file.name)
                put("parents", org.json.JSONArray().put(subFolderId))
            }.toString()

            val multipart = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(
                    metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .addPart(
                    file.asRequestBody(mimeType.toMediaType())
                )
                .build()

            val req = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(multipart)
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext CloudUploadResult(
                        ok = false,
                        errorMessage = "Drive upload HTTP ${resp.code}"
                    )
                }
                val fileId = JSONObject(body).optString("id", "")
                CloudUploadResult(ok = true, remoteFileId = fileId)
            }
        }.getOrElse { err ->
            CloudUploadResult(ok = false, errorMessage = err.localizedMessage ?: "Upload failed")
        }
    }

    suspend fun uploadToCustomEndpoint(
        file: File,
        categoryFolderName: String,
        mimeType: String,
        baseUrl: String,
        bearerToken: String
    ): CloudUploadResult = withContext(Dispatchers.IO) {
        val validUrl = CloudEndpointValidator.validateHttpsUrl(baseUrl).getOrElse {
            return@withContext CloudUploadResult(false, errorMessage = it.message ?: "Invalid endpoint URL")
        }
        runCatching {
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("folder", categoryFolderName)
                .addFormDataPart("filename", file.name)
                .addFormDataPart("modifiedAt", file.lastModified().toString())
                .addFormDataPart("file", file.name, file.asRequestBody(mimeType.toMediaType()))
                .build()

            val reqBuilder = Request.Builder()
                .url("$validUrl/upload")
                .post(multipart)
            if (bearerToken.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $bearerToken")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext CloudUploadResult(false, errorMessage = "Endpoint HTTP ${resp.code}")
                }
                val remoteId = runCatching { JSONObject(body).optString("id", file.name) }.getOrDefault(file.name)
                CloudUploadResult(ok = true, remoteFileId = remoteId)
            }
        }.getOrElse { err ->
            CloudUploadResult(false, errorMessage = err.localizedMessage ?: "Custom cloud upload failed")
        }
    }

    suspend fun listGoogleDriveBackups(accessToken: String): List<RemoteCloudFile> = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) return@withContext emptyList()
        runCatching {
            val rootId = findDriveFolderId("RJ Smart Teaching Studio", null, accessToken) ?: return@withContext emptyList()
            val foldersQuery = URLEncoder.encode(
                "'$rootId' in parents and mimeType = 'application/vnd.google-apps.folder' and trashed = false",
                "UTF-8"
            )
            val foldersReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$foldersQuery&fields=files(id,name)")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val subFolders = mutableListOf<Pair<String, String>>()
            client.newCall(foldersReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files") ?: return@use
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    subFolders.add(obj.getString("id") to obj.getString("name"))
                }
            }

            val results = mutableListOf<RemoteCloudFile>()
            subFolders.forEach { (folderId, folderName) ->
                val q = URLEncoder.encode("'$folderId' in parents and trashed = false", "UTF-8")
                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name,size)")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files") ?: return@use
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            results.add(
                                RemoteCloudFile(
                                    id = obj.getString("id"),
                                    name = obj.getString("name"),
                                    folderName = folderName,
                                    sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L
                                )
                            )
                        }
                    }
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    private fun ensureDriveFolder(name: String, parentId: String?, accessToken: String): String? {
        val cacheKey = "${parentId.orEmpty()}::$name"
        folderIdCache[cacheKey]?.let { return it }

        findDriveFolderId(name, parentId, accessToken)?.let {
            folderIdCache[cacheKey] = it
            return it
        }

        val payload = JSONObject().apply {
            put("name", name)
            put("mimeType", "application/vnd.google-apps.folder")
            if (parentId != null) {
                put("parents", org.json.JSONArray().put(parentId))
            }
        }.toString()

        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val id = JSONObject(resp.body?.string().orEmpty()).optString("id", "")
            if (id.isNotBlank()) {
                folderIdCache[cacheKey] = id
                id
            } else null
        }
    }

    private fun findDriveFolderId(name: String, parentId: String?, accessToken: String): String? {
        val escaped = name.replace("'", "\\'")
        val parentFilter = if (parentId != null) " and '$parentId' in parents" else ""
        val q = URLEncoder.encode(
            "name = '$escaped' and mimeType = 'application/vnd.google-apps.folder' and trashed = false$parentFilter",
            "UTF-8"
        )
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id)")
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files") ?: return null
            if (arr.length() > 0) arr.getJSONObject(0).optString("id", null) else null
        }
    }
}
