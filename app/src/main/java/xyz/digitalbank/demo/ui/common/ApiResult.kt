package xyz.digitalbank.demo.ui.common

import kotlinx.coroutines.CancellationException
import retrofit2.Response
import xyz.digitalbank.demo.Services.ApiErrors

/** Outcome of a bank API call with a user-facing error message (built on [ApiErrors]). */
sealed class ApiResult<out T> {

    data class Success<out T>(val data: T) : ApiResult<T>()

    /**
     * [message] is ready to show (backend `message`, or a friendly fallback). When [isSessionExpired] is true the
     * networking layer has already cleared the session and is sending the user to login: don't show anything.
     */
    data class Error(val message: String, val httpCode: Int? = null) : ApiResult<Nothing>() {
        val isSessionExpired: Boolean get() = httpCode != null && ApiErrors.isSessionError(httpCode)
    }

    fun getOrNull(): T? = (this as? Success)?.data

    inline fun onSuccess(action: (T) -> Unit): ApiResult<T> {
        if (this is Success) action(data)
        return this
    }

    inline fun onError(action: (Error) -> Unit): ApiResult<T> {
        if (this is Error) action(this)
        return this
    }

    inline fun <R> map(transform: (T) -> R): ApiResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> this
    }
}

/**
 * Runs a Retrofit call returning a body. Non-2xx → backend message (or [fallback]); transport failure →
 * "Server is not available…"; empty body → [fallback].
 */
suspend fun <T : Any> apiCall(fallback: String, block: suspend () -> Response<T>): ApiResult<T> =
    runCatchingApi(fallback) {
        val response = block()
        val body = response.body()
        when {
            !response.isSuccessful -> ApiResult.Error(ApiErrors.message(response, fallback), response.code())
            body == null -> ApiResult.Error(fallback, response.code())
            else -> ApiResult.Success(body)
        }
    }

/** Like [apiCall] for endpoints without a response body (204). */
suspend fun apiCallNoContent(fallback: String, block: suspend () -> Response<*>): ApiResult<Unit> =
    runCatchingApi(fallback) {
        val response = block()
        if (response.isSuccessful) {
            ApiResult.Success(Unit)
        } else {
            ApiResult.Error(ApiErrors.message(response, fallback), response.code())
        }
    }

private inline fun <T> runCatchingApi(fallback: String, block: () -> ApiResult<T>): ApiResult<T> =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Error(ApiErrors.message(e, fallback))
    }
