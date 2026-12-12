package com.example.studio.youtube

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class YouTubeBroadcastListResponse(
    val items: List<YouTubeBroadcastItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class YouTubeBroadcastItem(
    val id: String = "",
    val snippet: YouTubeBroadcastSnippet? = null,
    val status: YouTubeBroadcastStatus? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeBroadcastSnippet(
    val title: String = "",
    val liveChatId: String? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeBroadcastStatus(
    val lifeCycleStatus: String = "unknown"
)

@JsonClass(generateAdapter = true)
data class YouTubeChatMessagesResponse(
    val nextPageToken: String? = null,
    val items: List<YouTubeChatMessageItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class YouTubeChatMessageItem(
    val id: String = "",
    val snippet: YouTubeChatMessageSnippet? = null,
    val authorDetails: YouTubeChatAuthorDetails? = null
)

@JsonClass(generateAdapter = true)
data class YouTubeChatMessageSnippet(
    val displayMessage: String = "",
    val publishedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class YouTubeChatAuthorDetails(
    val displayName: String = ""
)

interface YouTubeDataApi {
    @GET("youtube/v3/liveBroadcasts")
    suspend fun getBroadcastDetails(
        @Header("Authorization") bearerAuth: String,
        @Query("part") part: String = "snippet,status",
        @Query("id") broadcastId: String
    ): YouTubeBroadcastListResponse

    @GET("youtube/v3/liveChat/messages")
    suspend fun getLiveChatMessages(
        @Header("Authorization") bearerAuth: String,
        @Query("liveChatId") liveChatId: String,
        @Query("part") part: String = "snippet,authorDetails",
        @Query("pageToken") pageToken: String? = null
    ): YouTubeChatMessagesResponse
}

object YouTubeApiClient {
    val api: YouTubeDataApi by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(YouTubeDataApi::class.java)
    }
}

data class NetworkStreamHealth(
    val isConnected: Boolean,
    val transportLabel: String,
    val upstreamKbps: Int,
    val downstreamKbps: Int
)

fun observeNetworkHealth(context: Context): Flow<NetworkStreamHealth> = callbackFlow {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun readSnapshot(): NetworkStreamHealth {
        val active = cm.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkStreamHealth(false, "Offline", 0, 0)
        }
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
        return NetworkStreamHealth(
            isConnected = true,
            transportLabel = transport,
            upstreamKbps = caps.linkUpstreamBandwidthKbps,
            downstreamKbps = caps.linkDownstreamBandwidthKbps
        )
    }

    trySend(readSnapshot())
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { trySend(readSnapshot()) }
        override fun onLost(network: Network) { trySend(readSnapshot()) }
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            trySend(readSnapshot())
        }
    }
    cm.registerDefaultNetworkCallback(callback)
    awaitClose { cm.unregisterNetworkCallback(callback) }
}
