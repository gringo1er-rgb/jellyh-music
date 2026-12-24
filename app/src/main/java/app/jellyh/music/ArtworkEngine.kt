package app.jellyh.music

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal class ArtworkRepository {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val accentCache = LruCache<String, Color>(128)

    fun clear() {
        cache.evictAll()
        accentCache.evictAll()
    }

    fun cacheKey(api: Jellyfin?, item: Jellyfin.Item?, pixels: Int): String? {
        if (api == null || item == null) return null
        return "${api.serverId}/${api.user}/${item.id}/${item.artId}/${item.artTag}/$pixels"
    }

    fun peek(api: Jellyfin?, item: Jellyfin.Item?, pixels: Int): Bitmap? {
        val k = cacheKey(api, item, pixels) ?: return null
        return cache.get(k)
    }

    suspend fun load(
        api: Jellyfin?,
        downloads: Downloads?,
        item: Jellyfin.Item?,
        pixels: Int,
        offlineOnly: Boolean,
    ): Bitmap? {
        if (api == null || item == null) return null
        val key = cacheKey(api, item, pixels) ?: return null
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val localFile = downloads?.art(item.id)
                val hasLocal = localFile != null && localFile.isFile
                if (!hasLocal && (item.artId.isEmpty() || offlineOnly)) return@withContext null
                val bitmap = if (hasLocal) {
                    BitmapFactory.decodeFile(localFile.absolutePath)
                } else {
                    Jellyfin.bitmap(api.cover(item.artId, item.artTag, pixels))
                }
                if (bitmap != null) {
                    cache.put(key, bitmap)
                }
                bitmap
            } catch (_: Exception) {
                null
            }
        }
    }

    fun extractAmbientColor(key: String?, bitmap: Bitmap?): Color {
        if (bitmap == null) return JellyColors.Violet
        if (key != null) {
            accentCache.get(key)?.let { return it }
        }
        val color = sampleDominantColor(bitmap)
        if (key != null) {
            accentCache.put(key, color)
        }
        return color
    }

    private fun sampleDominantColor(bitmap: Bitmap): Color {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return JellyColors.Violet

        var bestR = 0f
        var bestG = 0f
        var bestB = 0f
        var bestWeight = 0f
        val hsv = FloatArray(3)
        val stepX = (w / 10).coerceAtLeast(1)
        val stepY = (h / 10).coerceAtLeast(1)

        var y = stepY / 2
        while (y < h) {
            var x = stepX / 2
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                val r = android.graphics.Color.red(px)
                val g = android.graphics.Color.green(px)
                val b = android.graphics.Color.blue(px)
                android.graphics.Color.RGBToHSV(r, g, b, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                // Privilégie les teintes saturées et lumineuses sans tomber dans le blanc ou le noir pur
                val weight = (0.15f + sat * 1.4f) * if (value in 0.18f..0.92f) 1.0f else 0.2f
                bestR += r * weight
                bestG += g * weight
                bestB += b * weight
                bestWeight += weight
                x += stepX
            }
            y += stepY
        }

        if (bestWeight <= 0f) return JellyColors.Violet
        val avgR = (bestR / bestWeight).toInt().coerceIn(0, 255)
        val avgG = (bestG / bestWeight).toInt().coerceIn(0, 255)
        val avgB = (bestB / bestWeight).toInt().coerceIn(0, 255)
        android.graphics.Color.RGBToHSV(avgR, avgG, avgB, hsv)
        if (hsv[1] < 0.22f) {
            return JellyColors.Indigo
        }
        hsv[1] = hsv[1].coerceIn(0.45f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.42f, 0.72f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
}

@Composable
internal fun ArtworkThumbnail(
    item: Jellyfin.Item?,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 52.dp,
    cornerRadius: Dp = 12.dp,
    circular: Boolean = false,
    offlineOnly: Boolean = false,
    onAmbientColor: ((Color) -> Unit)? = null,
) {
    val pixels = when {
        sizeDp <= 64.dp -> 128
        sizeDp <= 180.dp -> 360
        else -> 640
    }
    val key = repo.cacheKey(api, item, pixels)
    var bitmap by remember(key) { mutableStateOf(repo.peek(api, item, pixels)) }

    LaunchedEffect(key, offlineOnly) {
        if (bitmap == null) {
            bitmap = repo.load(api, downloads, item, pixels, offlineOnly)
        }
        if (onAmbientColor != null) {
            onAmbientColor(repo.extractAmbientColor(key, bitmap))
        }
    }

    val shape: Shape = if (circular) CircleShape else RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(shape)
            .background(JellyColors.PlaceholderGradient)
            .border(1.dp, JellyColors.BorderSubtle, shape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = bitmap, label = "artworkFade") { bmp ->
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                ArtworkPlaceholderContent(item = item, sizeDp = sizeDp)
            }
        }
    }
}

@Composable
private fun ArtworkPlaceholderContent(item: Jellyfin.Item?, sizeDp: Dp) {
    val iconSize = (sizeDp * 0.42f).coerceIn(20.dp, 68.dp)
    if (item != null && !item.audio() && item.title.isNotBlank() && item.type == "MusicArtist") {
        val initial = item.title.substring(0, item.title.offsetByCodePoints(0, 1)).uppercase(Locale.ROOT)
        Text(
            text = initial,
            color = JellyColors.Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = (sizeDp.value * 0.34f).coerceIn(16f, 44f).sp,
        )
    } else {
        val icon = when (item?.type) {
            "MusicAlbum" -> Icons.Rounded.Album
            "MusicArtist" -> Icons.Rounded.Person
            "Playlist" -> Icons.AutoMirrored.Rounded.QueueMusic
            else -> Icons.Rounded.MusicNote
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = JellyColors.SoftViolet.copy(alpha = 0.85f),
            modifier = Modifier.size(iconSize),
        )
    }
}
