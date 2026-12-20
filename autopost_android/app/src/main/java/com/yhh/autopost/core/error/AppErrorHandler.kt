package com.yhh.autopost.core.error

import kotlinx.coroutines.CancellationException

/** hamropoints' `AppErrorHandler.getErrorMessage`: any error → text for the user. */
object AppErrorHandler {
    fun getErrorMessage(error: Throwable): String = when (error) {
        is CancellationException -> "Stopped."
        is AppException -> error.message
        is SecurityException -> "Android blocked this: ${error.message ?: "permission missing"}"
        else -> error.message ?: error::class.java.simpleName
    }
}
