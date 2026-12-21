package com.yhh.autopost.feature.media.data.repository.local

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.yhh.autopost.core.error.VideoException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The phone version of the Mac tool's ffmpeg command, using Google's Media3
 * Transformer (the phone's own hardware encoder):
 *   - HDR / 10-bit  → normal 8-bit SDR (tone-mapped, so colours still look right)
 *   - shorter side  → 1080 px (4K → 1080x1920)
 *   - video         → H.264, audio → AAC, in an .mp4
 */
@UnstableApi
class VideoTranscoder @Inject constructor(@ApplicationContext private val context: Context) {

    suspend fun toSdr1080(source: Uri, output: File, onProgress: (Float) -> Unit) =
        // Transformer must be created and used on a thread with a Looper: the main one.
        withContext(Dispatchers.Main) {
            output.parentFile?.mkdirs()
            output.delete()
            suspendCancellableCoroutine<Unit> { cont ->
                val main = Handler(Looper.getMainLooper())
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            if (cont.isActive) {
                                cont.resumeWithException(
                                    VideoException(
                                        "Converting the video failed: ${exportException.errorCodeName}",
                                        exportException,
                                    ),
                                )
                            }
                        }
                    })
                    .build()

                val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
                    .setEffects(Effects(emptyList(), listOf(Presentation.createForShortSide(1080))))
                    .build()
                val composition = Composition.Builder(EditedMediaItemSequence.Builder(item).build())
                    .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                    .build()

                transformer.start(composition, output.absolutePath)

                // Transformer has no progress callback; ask it every 300 ms.
                val holder = ProgressHolder()
                val poll = object : Runnable {
                    override fun run() {
                        if (!cont.isActive) return
                        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(holder.progress / 100f)
                        }
                        main.postDelayed(this, 300)
                    }
                }
                main.post(poll)
                cont.invokeOnCancellation {
                    main.post {
                        transformer.cancel()
                        output.delete()
                    }
                }
            }
        }
}
