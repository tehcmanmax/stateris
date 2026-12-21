package io.github.tehcmanmax.stateris.data.remote

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HttpHelper(context: Context) {

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http_cache"), 24L * 1024L * 1024L))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun getString(
        url: String,
        headers: Map<String, String> = emptyMap(),
        retries: Int = 1
    ): String {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        return executeWithRetry(builder.build(), retries)
    }

    suspend fun getJson(
        url: String,
        headers: Map<String, String> = emptyMap(),
        retries: Int = 1
    ): JsonElement = json.parseToJsonElement(getString(url, headers, retries))

    suspend fun postJson(
        url: String,
        bodyJson: String,
        headers: Map<String, String> = emptyMap(),
        retries: Int = 1
    ): JsonElement {
        val body = bodyJson.toRequestBody(JSON_MEDIA)
        val builder = Request.Builder()
            .url(url)
            .post(body)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        return json.parseToJsonElement(executeWithRetry(builder.build(), retries))
    }

    private suspend fun executeWithRetry(request: Request, retries: Int): String {
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt <= retries) {
            try {
                return awaitCall(client.newCall(request))
            } catch (e: HttpStatusException) {
                lastError = e
                if (e.code !in setOf(429, 502, 503, 504) || attempt == retries) throw e
                delay(400L * (attempt + 1))
            } catch (e: IOException) {
                lastError = e
                if (attempt == retries) throw e
                delay(300L * (attempt + 1))
            }
            attempt++
        }
        throw lastError ?: IOException("Request failed")
    }

    private suspend fun awaitCall(call: Call): String =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { res ->
                            val text = res.body.string()
                            if (!res.isSuccessful) {
                                if (cont.isActive) {
                                    cont.resumeWithException(HttpStatusException(res.code, text.take(200)))
                                }
                                return
                            }
                            if (cont.isActive) cont.resume(text)
                        }
                    } catch (e: Throwable) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                }
            })
        }

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15) Stateris/1.0"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

class HttpStatusException(val code: Int, val preview: String) :
    IOException("HTTP $code: $preview")

// Concise JsonElement accessors
fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
fun JsonElement?.asPrim(): JsonPrimitive? = this as? JsonPrimitive
fun JsonObject?.str(key: String): String? = this?.get(key).asPrim()?.contentOrNull?.takeIf { it != "null" }
fun JsonObject?.dbl(key: String): Double? = this?.get(key).asPrim()?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
fun JsonObject?.lng(key: String): Long? = this?.get(key).asPrim()?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
fun JsonObject?.intVal(key: String): Int? = this?.get(key).asPrim()?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
fun JsonObject?.obj(key: String): JsonObject? = this?.get(key).asObj()
fun JsonObject?.arr(key: String): JsonArray? = this?.get(key).asArr()
