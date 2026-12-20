package com.yhh.autopost.feature.video.data.repository.local

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.media3.common.util.UnstableApi
import com.yhh.autopost.core.error.CacheException
import com.yhh.autopost.core.error.VideoException
import com.yhh.autopost.feature.video.data.model.VideoInfoModel
import com.yhh.autopost.feature.video.domain.entity.PreparedVideoEntity
import com.yhh.autopost.feature.video.domain.entity.VideoProgressEntity
import com.yhh.autopost.feature.video.domain.repository.VideoRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phone version of the Mac tool's `media.prepare` + `push_video`:
 *   1. read the picked video (size, codec, HDR?)
 *   2. reuse Movies/AutoPost/autopost_<name>_<size>.mp4 if an earlier run made it
 *   3. otherwise convert it if needed and save it there
 */
@UnstableApi
@Singleton
class VideoRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transcoder: VideoTranscoder,
) : VideoRepository {

    private val resolver get() = context.contentResolver

    override suspend fun displayName(uri: String): String = withContext(Dispatchers.IO) {
        runCatching {
            resolver.query(Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "video"
    }

    override suspend fun prepare(
        sourceUri: String,
        onProgress: (VideoProgressEntity) -> Unit,
    ): PreparedVideoEntity {
        val source = Uri.parse(sourceUri)
        onProgress(VideoProgressEntity("Reading the video"))
        val info = withContext(Dispatchers.IO) { probe(source) }

        val stem = info.displayName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(40)
        val ext = if (info.needsConvert) "mp4" else info.displayName.substringAfterLast('.', "mp4").lowercase()
        val name = "autopost_${stem}_${info.sizeBytes}.$ext"
        val mime = if (info.needsConvert) MP4 else info.containerMime

        findInMovies(name)?.let { (uri, size, storedMime) ->
            onProgress(VideoProgressEntity("Using the copy from an earlier run", 1f))
            return PreparedVideoEntity(uri.toString(), storedMime ?: mime, name, size, info.needsConvert, true, info.describe())
        }

        val prepared: PreparedVideoEntity
        if (info.needsConvert) {
            val tmp = File(context.cacheDir, "converted/$name")
            try {
                onProgress(VideoProgressEntity("Converting to 1080p SDR H.264 (${info.describe()})", 0f))
                transcoder.toSdr1080(source, tmp) { f ->
                    onProgress(VideoProgressEntity("Converting video… ${(f * 100).toInt()}%", f))
                }
                onProgress(VideoProgressEntity("Saving to Movies/AutoPost"))
                val uri = withContext(Dispatchers.IO) { tmp.inputStream().use { saveToMovies(name, mime, it) } }
                prepared = PreparedVideoEntity(uri.toString(), mime, name, tmp.length(), true, false, info.describe())
            } finally {
                tmp.delete()
            }
        } else {
            onProgress(VideoProgressEntity("Video is fine as it is (${info.describe()}). Copying to Movies/AutoPost"))
            val uri = withContext(Dispatchers.IO) {
                val input = resolver.openInputStream(source) ?: throw VideoException("Could not open the picked video")
                input.use { saveToMovies(name, mime, it) }
            }
            prepared = PreparedVideoEntity(uri.toString(), mime, name, info.sizeBytes, false, false, info.describe())
        }
        onProgress(VideoProgressEntity("Video ready", 1f))
        return prepared
    }

    private fun probe(source: Uri): VideoInfoModel {
        var displayName = "video"
        var size = 0L
        resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                displayName = c.getString(0) ?: displayName
                size = c.getLong(1)
            }
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, source, null)
            val format = (0 until extractor.trackCount)
                .map(extractor::getTrackFormat)
                .firstOrNull { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
                ?: throw VideoException("The picked file has no video track")
            fun int(key: String) = if (format.containsKey(key)) format.getInteger(key) else null
            return VideoInfoModel(
                displayName = displayName,
                sizeBytes = size,
                containerMime = resolver.getType(source) ?: MP4,
                videoMime = format.getString(MediaFormat.KEY_MIME).orEmpty(),
                width = int(MediaFormat.KEY_WIDTH) ?: 0,
                height = int(MediaFormat.KEY_HEIGHT) ?: 0,
                colorTransfer = int(MediaFormat.KEY_COLOR_TRANSFER),
                profile = int(MediaFormat.KEY_PROFILE),
            )
        } catch (e: VideoException) {
            throw e
        } catch (e: Exception) {
            throw VideoException("Could not read the video: ${e.message}", e)
        } finally {
            extractor.release()
        }
    }

    /** Our own earlier copy, if it is still there. */
    private fun findInMovies(name: String): Triple<Uri, Long, String?>? {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        resolver.query(
            collection,
            arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.SIZE, MediaStore.Video.Media.MIME_TYPE),
            "${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?",
            arrayOf(name, "$FOLDER%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val size = c.getLong(1)
                if (size > 0) return Triple(Uri.withAppendedPath(collection, c.getLong(0).toString()), size, c.getString(2))
            }
        }
        return null
    }

    private fun saveToMovies(name: String, mime: String, input: InputStream): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, mime)
            put(MediaStore.Video.Media.RELATIVE_PATH, FOLDER)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw CacheException("Android refused to create $FOLDER/$name")
        try {
            resolver.openOutputStream(uri)?.use { out -> input.copyTo(out) }
                ?: throw CacheException("Could not write $FOLDER/$name")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw if (e is CacheException) e else CacheException("Saving the video failed: ${e.message}", e)
        }
    }

    private companion object {
        const val FOLDER = "Movies/AutoPost/"

        /** The container type. (MediaFormat.MIMETYPE_VIDEO_MPEG4 is a codec, not this.) */
        const val MP4 = "video/mp4"
    }
}
