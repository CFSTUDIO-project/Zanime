package app.zanime.core

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** What actually went wrong, so the interface never blames the wrong thing. */
sealed class AppError(val code: String) {
    data object Offline : AppError("NETWORK_ERROR")
    data object Timeout : AppError("TIMEOUT")
    data class Unavailable(val status: Int = 503) : AppError("SERVER_UNAVAILABLE")
    data object Unauthorized : AppError("HTTP 401")
    data object Forbidden : AppError("HTTP 403")
    data object NotFound : AppError("HTTP 404")
    data object RateLimited : AppError("HTTP 429")
    data class Unexpected(val detail: String?) : AppError("UNEXPECTED")
}

class AppException(val error: AppError, cause: Throwable? = null) : IOException(error.code, cause)

fun httpError(status: Int): AppError = when (status) {
    401 -> AppError.Unauthorized
    403 -> AppError.Forbidden
    404 -> AppError.NotFound
    408 -> AppError.Timeout
    429 -> AppError.RateLimited
    in 500..599 -> AppError.Unavailable(status)
    else -> AppError.Unexpected("HTTP $status")
}

fun Throwable.toAppError(): AppError = when (this) {
    is AppException -> error
    is SocketTimeoutException -> AppError.Timeout
    is InterruptedIOException -> AppError.Timeout
    is UnknownHostException, is ConnectException, is NoRouteToHostException, is SSLException -> AppError.Offline
    is IOException -> AppError.Offline
    else -> AppError.Unexpected(message)
}
