package com.yhh.autopost.core.error

/**
 * Mirrors hamropoints' `AppException(message, code)` family. Repositories throw
 * these; ViewModels turn them into text with [AppErrorHandler].
 */
sealed class AppException(
    override val message: String,
    val code: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

/** A local file / MediaStore read or write failed. */
class CacheException(message: String, cause: Throwable? = null) :
    AppException(message, "cache", cause)

/** Something the user has to switch on first (accessibility, notifications...). */
class PermissionException(message: String) : AppException(message, "permission")

/** The video could not be read or converted. */
class VideoException(message: String, cause: Throwable? = null) :
    AppException(message, "video", cause)

/** The automation got stuck on another app's screen. */
class AutomationException(message: String, val screenshotPath: String? = null) :
    AppException(message, "automation")
