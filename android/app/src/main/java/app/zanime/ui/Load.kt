package app.zanime.ui

import app.zanime.core.AppError
import app.zanime.core.toAppError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val error: AppError) : Load<Nothing>
}

/**
 * Loads into the flow. Content already on screen stays there if a refresh fails, and the
 * error is returned so the screen can still say so.
 */
suspend fun <T> MutableStateFlow<Load<T>>.fill(block: suspend () -> T): AppError? {
    if (value !is Load.Ready) value = Load.Loading
    return try {
        value = Load.Ready(block())
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val error = e.toAppError()
        if (value !is Load.Ready) value = Load.Failed(error)
        error
    }
}
