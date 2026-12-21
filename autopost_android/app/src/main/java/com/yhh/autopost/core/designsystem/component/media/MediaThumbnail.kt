package com.yhh.autopost.core.designsystem.component.media

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.yhh.autopost.core.designsystem.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Recent thumbnails, so scrolling the grid back up doesn't load them again (about 24 MB). */
private object ThumbnailCache : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/**
 * A photo's or video's preview, made by Android itself (the same one the Gallery
 * shows), loaded off the main thread. A picture icon shows until it is ready.
 */
@Composable
fun MediaThumbnail(
    uri: String,
    modifier: Modifier = Modifier,
    sizePx: Int = 384,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val key = "$uri@$sizePx"
    val bitmap by produceState(ThumbnailCache.get(key), key) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.loadThumbnail(Uri.parse(uri), Size(sizePx, sizePx), null)
                }.getOrNull()?.also { ThumbnailCache.put(key, it) }
            }
        }
    }
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    Box(modifier.background(AppTheme.colors.surfaceVariant), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = contentScale, modifier = Modifier.matchParentSize())
        } else {
            Icon(Icons.Outlined.Image, contentDescription = null, tint = AppTheme.colors.onSurfaceVariant)
        }
    }
}
