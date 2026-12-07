package com.amir.movieapp.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

open class BaseRepository {
    protected val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    protected val API_KEY = "4F5A9C3D9A86FA54EACEDDD635185"

    protected val helperServers = arrayOf(
        "https://hostinnegar.com",
        "https://windowsdiba.info"
    )

    protected suspend fun executeRequest(
        primaryUrl: String,
        requestBuilder: (String) -> Request
    ): String {
        return withContext(Dispatchers.IO) {
            try {
                val primaryRequest = requestBuilder(primaryUrl)
                client.newCall(primaryRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        return@withContext response.body?.string()
                            ?: throw Exception("Empty response body from primary server")
                    } else {
                        throw Exception("Primary server returned error: ${response.code}")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (primaryException: Exception) {
                for (helperServer in helperServers) {
                    try {
                        val helperUrl = primaryUrl.replace(Regex("^https?://[^/]+"), helperServer)
                        val helperRequest = requestBuilder(helperUrl)
                        client.newCall(helperRequest).execute().use { response ->
                            if (response.isSuccessful) {
                                return@withContext response.body?.string()
                                    ?: throw Exception("Empty response body from helper server")
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (helperException: Exception) {
                        continue
                    }
                }
                throw primaryException
            }
        }
    }
}
