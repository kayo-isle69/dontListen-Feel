package com.dontlistenufeel.app.data.cloud

import com.dontlistenufeel.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Communicates strictly with our secure Vercel backend using Firebase ID tokens.
 * No Neon database credentials ever exist inside the Android application.
 */
class CloudApiClient(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = BuildConfig.API_BASE_URL,
    private val json: Json = defaultJson,
) {
    suspend fun fetchMe(idToken: String): Result<MeResponse> = runApi {
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/me")
            .header("Authorization", "Bearer $idToken")
            .get()
            .build()
        executeJson(req)
    }

    suspend fun checkUsername(idToken: String, candidate: String): Result<UsernameCheckResponse> = runApi {
        val httpUrl = "${baseUrl.trimEnd('/')}/api/username"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("check", candidate)
            ?.build()
            ?: throw IOException("Invalid API URL")

        val req = Request.Builder()
            .url(httpUrl)
            .header("Authorization", "Bearer $idToken")
            .get()
            .build()
        executeJson(req)
    }

    suspend fun claimUsername(idToken: String, username: String): Result<UsernameClaimResponse> = runApi {
        val body = """{"username":${json.encodeToString(username)}}""".toRequestBody(JSON_MEDIA_TYPE)
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/username")
            .header("Authorization", "Bearer $idToken")
            .post(body)
            .build()
        executeJson(req)
    }

    suspend fun submitOnboarding(
        idToken: String,
        genres: List<String>,
        artists: List<String>,
    ): Result<SyncResponse> = runApi {
        val payload = json.encodeToString(OnboardingRequest(genres = genres, artists = artists))
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/profile/onboarding")
            .header("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeJson(req)
    }

    suspend fun syncTasteEvents(
        idToken: String,
        events: List<TasteEventPayload>,
    ): Result<SyncResponse> = runApi {
        val payload = json.encodeToString(SyncRequest(events = events))
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/taste/sync")
            .header("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeJson(req)
    }

    suspend fun setFollowArtist(
        idToken: String,
        artistName: String,
        artworkUrl: String?,
        follow: Boolean,
    ): Result<Unit> = runApi {
        val payload = json.encodeToString(
            FollowArtistRequest(artistName = artistName, artworkUrl = artworkUrl, follow = follow)
        )
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/api/artists/follow")
            .header("Authorization", "Bearer $idToken")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Cloud follow sync failed (${resp.code})")
            }
        }
    }

    private inline fun <reified T> executeJson(request: Request): T {
        okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = raw.ifBlank { "HTTP ${response.code}" }
                throw IOException(msg)
            }
            return json.decodeFromString(raw)
        }
    }

    private suspend inline fun <T> runApi(crossinline block: () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            runCatching { block() }
        }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val defaultJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }
}
