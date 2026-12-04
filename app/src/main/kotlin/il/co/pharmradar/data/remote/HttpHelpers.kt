package il.co.pharmradar.data.remote

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object HttpClientFactory {
    val defaultClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(9, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .writeTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
}

internal data class HttpTextResponse(
    val code: Int,
    val isSuccessful: Boolean,
    val body: String,
)

internal suspend fun OkHttpClient.executeText(request: Request): HttpTextResponse =
    suspendCancellableCoroutine { cont ->
        val call = newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val text = try {
                        res.body?.string().orEmpty()
                    } catch (e: IOException) {
                        if (!cont.isCancelled) cont.resumeWithException(e)
                        return
                    }
                    if (!cont.isCancelled) {
                        cont.resume(HttpTextResponse(res.code, res.isSuccessful, text))
                    }
                }
            }
        })
    }

internal fun isHtmlBlockPayload(rawText: String): Boolean {
    val trimmed = rawText.trim()
    val lower = trimmed.lowercase()
    return lower.startsWith("<!doctype") || lower.startsWith("<html") || trimmed.startsWith("<")
}
