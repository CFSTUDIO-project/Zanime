package app.zanime.core

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

data class HttpResult(val code: Int, val body: String, val retryAfter: String?) {
    val ok: Boolean get() = code in 200..299
}

object Http {
    const val USER_AGENT = "Zanime/0.1 (https://github.com/CFSTUDIO-project/Zanime)"

    fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .build()
}

/** Runs the request without blocking the caller and cancels it with the coroutine. */
suspend fun OkHttpClient.fetch(request: Request): HttpResult = suspendCancellableCoroutine { continuation ->
    val call = newCall(request)
    continuation.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(AppException(e.toAppError(), e))
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                val result = response.use { HttpResult(it.code, it.body.string(), it.header("Retry-After")) }
                continuation.resume(result)
            } catch (e: IOException) {
                continuation.resumeWithException(AppException(e.toAppError(), e))
            }
        }
    })
}
