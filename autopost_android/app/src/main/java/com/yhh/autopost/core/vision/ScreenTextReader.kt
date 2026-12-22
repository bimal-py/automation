package com.yhh.autopost.core.vision

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** A line of words read from a screenshot, and where it is (screen pixels). */
data class ScreenWords(val text: String, val bounds: Rect)

/**
 * Reads the words drawn on a screenshot, on the phone: Google's ML Kit text
 * recognition through Play services. Free, no API key, nothing leaves the phone.
 *
 * Used for buttons that show a word but give no name to accessibility (so
 * AutoPost can't otherwise tell what they say).
 */
@Singleton
class ScreenTextReader @Inject constructor() {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /**
     * The lines of text on [bitmap]. Empty if reading failed, or if Play
     * services has not finished fetching its model yet (it does that once).
     */
    suspend fun read(bitmap: Bitmap): List<ScreenWords> = withTimeoutOrNull(READ_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    val lines = result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                        line.boundingBox?.let { ScreenWords(line.text.trim(), it) }
                    }
                    if (cont.isActive) cont.resume(lines.filter { it.text.isNotEmpty() })
                }
                .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
        }
    } ?: emptyList()

    private companion object {
        const val READ_TIMEOUT_MS = 5_000L
    }
}
