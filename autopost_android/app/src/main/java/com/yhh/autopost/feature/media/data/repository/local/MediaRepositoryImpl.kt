package com.yhh.autopost.feature.media.data.repository.local

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.yhh.autopost.core.error.CacheException
import com.yhh.autopost.core.error.VideoException
import com.yhh.autopost.feature.media.data.model.VideoInfoModel
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.domain.entity.MediaAccess
import com.yhh.autopost.feature.media.domain.entity.MediaProgressEntity
import com.yhh.autopost.feature.media.domain.entity.PreparedMediaEntity
import com.yhh.autopost.feature.media.domain.repository.MediaRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phone version of the Mac tool's `media.prepare` + `push_video`, for photos and videos:
 *   1. read the picked file (type, size; for a video also codec and HDR)
 *   2. a phone file (from AutoPost's grid) that needs no converting is posted
 *      as it is: it is already in the gallery, so nothing is copied
 *   3. reuse Movies/AutoPost or Pictures/AutoPost/autopost_<name>_<size>.<ext> if an earlier run made it
 *   4. otherwise convert it if needed and save it there (a file from Android's
 *      picker is also copied there, because the apps can't always open picker files)
 *
 * Converting: a video that is HDR / 10-bit / 4K / not H.264 becomes 1080p H.264;
 * a HEIC photo becomes a JPEG (not every app takes HEIC).
 */
@UnstableApi
@Singleton
class MediaRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transcoder: VideoTranscoder,
) : MediaRepository {

    private val resolver get() = context.contentResolver

    override suspend fun describe(uri: String): DeviceMediaEntity = withContext(Dispatchers.IO) {
        val source = Uri.parse(uri)
        var name = "file"
        var size = 0L
        runCatching {
            resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0) ?: name
                    size = c.getLong(1)
                }
            }
        }
        val mime = runCatching { resolver.getType(source) }.getOrNull().orEmpty()
        DeviceMediaEntity(uri = uri, name = name, isVideo = !mime.startsWith("image/"), mime = mime, sizeBytes = size)
    }

    override fun access(): MediaAccess {
        fun granted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val videos = granted(Manifest.permission.READ_MEDIA_VIDEO)
                val photos = granted(Manifest.permission.READ_MEDIA_IMAGES)
                val selected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                when {
                    videos && photos -> MediaAccess.FULL
                    videos || photos || selected -> MediaAccess.PARTIAL
                    else -> MediaAccess.NONE
                }
            }
            granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> MediaAccess.FULL
            else -> MediaAccess.NONE
        }
    }

    override suspend fun deviceMedia(): List<DeviceMediaEntity> = withContext(Dispatchers.IO) {
        if (access() == MediaAccess.NONE) return@withContext emptyList()
        // The "Files" table holds photos and videos together, so one query gives one date order.
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.RELATIVE_PATH,
        )
        // Photos and videos only, and not our own converted copies (they would show up twice).
        val path = MediaStore.MediaColumns.RELATIVE_PATH
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?) AND " +
            "${MediaStore.Files.FileColumns.SIZE} > 0 AND " +
            "($path IS NULL OR ($path NOT LIKE ? AND $path NOT LIKE ?))"
        val args = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
            "$VIDEO_FOLDER%",
            "$PHOTO_FOLDER%",
        )
        val out = ArrayList<DeviceMediaEntity>()
        runCatching {
            resolver.query(collection, projection, selection, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")
                ?.use { c ->
                    while (c.moveToNext() && out.size < MAX_ITEMS) {
                        val isVideo = c.getInt(2) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                        val id = c.getLong(0)
                        out += DeviceMediaEntity(
                            uri = ContentUris.withAppendedId(if (isVideo) videos else images, id).toString(),
                            name = c.getString(1) ?: if (isVideo) "video" else "photo",
                            isVideo = isVideo,
                            mime = c.getString(3).orEmpty(),
                            durationMs = if (isVideo) c.getLong(4) else 0,
                            sizeBytes = c.getLong(5),
                            width = c.getInt(6),
                            height = c.getInt(7),
                            folder = c.getString(8).orEmpty(),
                        )
                    }
                }
        }.onFailure { throw CacheException("Could not read the phone's photos and videos: ${it.message}", it) }
        out
    }

    override suspend fun prepare(
        sourceUri: String,
        onProgress: (MediaProgressEntity) -> Unit,
    ): PreparedMediaEntity {
        val source = Uri.parse(sourceUri)
        val mime = withContext(Dispatchers.IO) { runCatching { resolver.getType(source) }.getOrNull().orEmpty() }
        return if (mime.startsWith("image/")) preparePhoto(source, mime, onProgress) else prepareVideo(source, onProgress)
    }

    // ── Photos ──────────────────────────────────────────────────────────────

    private suspend fun preparePhoto(
        source: Uri,
        mime: String,
        onProgress: (MediaProgressEntity) -> Unit,
    ): PreparedMediaEntity {
        onProgress(MediaProgressEntity("Reading the photo"))
        val (displayName, size) = withContext(Dispatchers.IO) { nameAndSize(source, "photo") }
        val (width, height) = withContext(Dispatchers.IO) { photoSize(source) }
        val needsConvert = mime.lowercase() in CONVERT_PHOTO_TYPES
        val info = "photo ${width}x$height ${mime.substringAfter('/')}"

        if (isLibraryItem(source, "images") && !needsConvert) {
            onProgress(MediaProgressEntity("Photo is fine as it is ($info). Using the original", 1f))
            return PreparedMediaEntity(source.toString(), mime, displayName, size, false, false, info, original = true)
        }

        val stem = stemOf(displayName)
        val ext = if (needsConvert) "jpg" else displayName.substringAfterLast('.', "jpg").lowercase()
        val outMime = if (needsConvert) JPEG else mime
        val name = "autopost_${stem}_$size.$ext"
        val photos = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        withContext(Dispatchers.IO) { findSaved(photos, PHOTO_FOLDER, name) }?.let { (uri, savedSize, savedMime) ->
            onProgress(MediaProgressEntity("Using the copy from an earlier run", 1f))
            return PreparedMediaEntity(uri.toString(), savedMime ?: outMime, name, savedSize, needsConvert, true, info)
        }

        onProgress(
            MediaProgressEntity(
                if (needsConvert) "Converting $info to JPEG" else "Photo is fine as it is ($info). Copying to Pictures/AutoPost",
            ),
        )
        val uri = withContext(Dispatchers.IO) {
            if (needsConvert) {
                val bitmap = decodePhoto(source)
                val bytes = ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    bitmap.recycle()
                    out.toByteArray()
                }
                save(photos, PHOTO_FOLDER, name, outMime, bytes.inputStream())
            } else {
                val input = resolver.openInputStream(source) ?: throw VideoException("Could not open the picked photo")
                input.use { save(photos, PHOTO_FOLDER, name, outMime, it) }
            }
        }
        onProgress(MediaProgressEntity("Photo ready", 1f))
        return PreparedMediaEntity(uri.toString(), outMime, name, size, needsConvert, false, info)
    }

    private fun photoSize(source: Uri): Pair<Int, Int> = runCatching {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
        options.outWidth.coerceAtLeast(0) to options.outHeight.coerceAtLeast(0)
    }.getOrDefault(0 to 0)

    /** Decodes a photo (HEIC too), scaled down if it is bigger than the apps keep anyway. */
    private fun decodePhoto(source: Uri): Bitmap = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val long = maxOf(info.size.width, info.size.height)
            if (long > MAX_PHOTO_SIDE) {
                val scale = MAX_PHOTO_SIDE.toFloat() / long
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
        }
    } catch (e: Exception) {
        throw VideoException("Could not read the photo: ${e.message}", e)
    }

    // ── Videos ──────────────────────────────────────────────────────────────

    private suspend fun prepareVideo(
        source: Uri,
        onProgress: (MediaProgressEntity) -> Unit,
    ): PreparedMediaEntity {
        onProgress(MediaProgressEntity("Reading the video"))
        val info = withContext(Dispatchers.IO) { probe(source) }

        // Already in the phone's gallery and fine as it is: send the original, copy nothing.
        if (isLibraryItem(source, "video") && !info.needsConvert) {
            onProgress(MediaProgressEntity("Video is fine as it is (${info.describe()}). Using the original", 1f))
            return PreparedMediaEntity(
                uri = source.toString(),
                mime = info.containerMime,
                displayName = info.displayName,
                sizeBytes = info.sizeBytes,
                converted = false,
                reused = false,
                sourceInfo = info.describe(),
                original = true,
            )
        }

        val stem = stemOf(info.displayName)
        val ext = if (info.needsConvert) "mp4" else info.displayName.substringAfterLast('.', "mp4").lowercase()
        val name = "autopost_${stem}_${info.sizeBytes}.$ext"
        val mime = if (info.needsConvert) MP4 else info.containerMime
        val movies = MediaStore.Video.Media.EXTERNAL_CONTENT_URI

        withContext(Dispatchers.IO) { findSaved(movies, VIDEO_FOLDER, name) }?.let { (uri, size, storedMime) ->
            onProgress(MediaProgressEntity("Using the copy from an earlier run", 1f))
            return PreparedMediaEntity(uri.toString(), storedMime ?: mime, name, size, info.needsConvert, true, info.describe())
        }

        val prepared: PreparedMediaEntity
        if (info.needsConvert) {
            val tmp = File(context.cacheDir, "converted/$name")
            try {
                onProgress(MediaProgressEntity("Converting to 1080p SDR H.264 (${info.describe()})", 0f))
                transcoder.toSdr1080(source, tmp) { f ->
                    onProgress(MediaProgressEntity("Converting video… ${(f * 100).toInt()}%", f))
                }
                onProgress(MediaProgressEntity("Saving to Movies/AutoPost"))
                val uri = withContext(Dispatchers.IO) { tmp.inputStream().use { save(movies, VIDEO_FOLDER, name, mime, it) } }
                prepared = PreparedMediaEntity(uri.toString(), mime, name, tmp.length(), true, false, info.describe())
            } finally {
                tmp.delete()
            }
        } else {
            onProgress(MediaProgressEntity("Video is fine as it is (${info.describe()}). Copying to Movies/AutoPost"))
            val uri = withContext(Dispatchers.IO) {
                val input = resolver.openInputStream(source) ?: throw VideoException("Could not open the picked video")
                input.use { save(movies, VIDEO_FOLDER, name, mime, it) }
            }
            prepared = PreparedMediaEntity(uri.toString(), mime, name, info.sizeBytes, false, false, info.describe())
        }
        onProgress(MediaProgressEntity("Video ready", 1f))
        return prepared
    }

    private fun probe(source: Uri): VideoInfoModel {
        val (displayName, size) = nameAndSize(source, "video")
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

    // ── Shared ──────────────────────────────────────────────────────────────

    private fun nameAndSize(source: Uri, fallback: String): Pair<String, Long> {
        var displayName = fallback
        var size = 0L
        resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                displayName = c.getString(0) ?: displayName
                size = c.getLong(1)
            }
        }
        return displayName to size
    }

    private fun stemOf(displayName: String) =
        displayName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(40)

    /**
     * A file in Android's media library (content://media/external/video/media/123,
     * or .../images/media/123), not one handed over by Android's photo picker
     * (content://media/picker/...).
     */
    private fun isLibraryItem(uri: Uri, kind: String): Boolean =
        uri.authority == MediaStore.AUTHORITY &&
            kind in uri.pathSegments &&
            uri.pathSegments.none { it.startsWith("picker") }

    /** Our own earlier copy, if it is still there. */
    private fun findSaved(collection: Uri, folder: String, name: String): Triple<Uri, Long, String?>? {
        resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.MIME_TYPE),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf(name, "$folder%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val size = c.getLong(1)
                if (size > 0) return Triple(ContentUris.withAppendedId(collection, c.getLong(0)), size, c.getString(2))
            }
        }
        return null
    }

    private fun save(collection: Uri, folder: String, name: String, mime: String, input: InputStream): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw CacheException("Android refused to create $folder$name")
        try {
            resolver.openOutputStream(uri)?.use { out -> input.copyTo(out) }
                ?: throw CacheException("Could not write $folder$name")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw if (e is CacheException) e else CacheException("Saving $name failed: ${e.message}", e)
        }
    }

    private companion object {
        const val VIDEO_FOLDER = "Movies/AutoPost/"
        const val PHOTO_FOLDER = "Pictures/AutoPost/"

        /** The grid shows the newest this many. */
        const val MAX_ITEMS = 600

        /** The container type. (MediaFormat.MIMETYPE_VIDEO_MPEG4 is a codec, not this.) */
        const val MP4 = "video/mp4"
        const val JPEG = "image/jpeg"
        const val JPEG_QUALITY = 92

        /** Photo types turned into JPEG first: not every app opens them. */
        val CONVERT_PHOTO_TYPES = setOf("image/heic", "image/heif", "image/heic-sequence", "image/heif-sequence")

        /** The apps keep at most about this many pixels on the long side anyway. */
        const val MAX_PHOTO_SIDE = 4096
    }
}
