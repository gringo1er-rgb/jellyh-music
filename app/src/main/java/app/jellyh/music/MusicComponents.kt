package app.jellyh.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    return "${totalSec / 60}:${String.format(Locale.ROOT, "%02d", totalSec % 60)}"
}

@Composable
internal fun BrandLogoBadge(
    sizeDp: Int = 40,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.28f).dp))
            .background(Color.Black)
            .border(1.dp, JellyColors.Cyan.copy(alpha = 0.28f), RoundedCornerShape((sizeDp * 0.28f).dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.jellyh_brand),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(sizeDp.dp),
        )
    }
}

@Composable
internal fun GradientPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDesc: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
) {
    val shape = RoundedCornerShape(50)
    val bgBrush = if (enabled) {
        JellyColors.BrandHorizontalGradient
    } else {
        Brush.horizontalGradient(listOf(JellyColors.SurfaceRaised, JellyColors.SurfaceRaised))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                if (contentDesc != null) contentDescription = contentDesc
            }
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) JellyColors.InkOnAccent else JellyColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) JellyColors.InkOnAccent else JellyColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun GlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDesc: String? = null,
    icon: ImageVector? = null,
    active: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val bg = when {
        danger -> JellyColors.DangerContainer
        active -> Color(0xFF142E47)
        else -> JellyColors.SurfaceRaised
    }
    val border = when {
        danger -> JellyColors.DangerRed.copy(alpha = 0.4f)
        active -> JellyColors.Cyan.copy(alpha = 0.7f)
        else -> JellyColors.Border
    }
    val fg = when {
        danger -> JellyColors.DangerRed
        active -> JellyColors.Cyan
        else -> JellyColors.TextPrimary
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics {
            if (contentDesc != null) contentDescription = contentDesc
            selected = active
        },
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun JellyHTopBar(
    showBack: Boolean,
    showSettings: Boolean,
    timerRemainingMs: Long,
    onBack: () -> Unit,
    onTimerClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = JellyColors.SurfaceRaised.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, JellyColors.BorderSubtle),
                modifier = Modifier
                    .size(42.dp)
                    .semantics { contentDescription = "Retour" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = JellyColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        } else {
            BrandLogoBadge(sizeDp = 40)
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "JELLYH MUSIC",
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = JellyColors.TextPrimary,
                maxLines = 1,
            )
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = JellyColors.TextMuted,
                modifier = Modifier.semantics {
                    contentDescription = "version ${BuildConfig.VERSION_NAME}"
                },
            )
        }

        val timerActive = timerRemainingMs > 0L
        val timerDesc = if (timerActive) "Minuterie active" else "Minuterie"
        Surface(
            onClick = onTimerClick,
            shape = RoundedCornerShape(50),
            color = if (timerActive) Color(0xFF103144) else JellyColors.SurfaceRaised.copy(alpha = 0.85f),
            border = BorderStroke(
                1.dp,
                if (timerActive) JellyColors.Cyan.copy(alpha = 0.65f) else JellyColors.BorderSubtle,
            ),
            modifier = Modifier.semantics { contentDescription = timerDesc },
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (timerActive) 12.dp else 11.dp,
                    vertical = 9.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = if (timerActive) JellyColors.Cyan else JellyColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
                if (timerActive) {
                    Text(
                        text = formatDuration(timerRemainingMs + 999L),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = JellyColors.Cyan,
                    )
                }
            }
        }

        if (showSettings) {
            Spacer(Modifier.width(8.dp))
            Surface(
                onClick = onSettingsClick,
                shape = CircleShape,
                color = JellyColors.SurfaceRaised.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, JellyColors.BorderSubtle),
                modifier = Modifier
                    .size(42.dp)
                    .semantics { contentDescription = "Réglages" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = JellyColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CompactSortBar(
    order: ListOrder,
    onChoose: (ListOrder.Key) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keys = listOf(ListOrder.Key.NAME, ListOrder.Key.DATE, ListOrder.Key.ARTIST, ListOrder.Key.RANDOM)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        keys.forEach { key ->
            val active = order.key == key
            val label = order.buttonLabel(key)
            Surface(
                onClick = { onChoose(key) },
                modifier = Modifier
                    .weight(1f)
                    .semantics { selected = active },
                shape = RoundedCornerShape(12.dp),
                color = if (active) Color(0xFF132C44) else JellyColors.Surface,
                border = BorderStroke(
                    1.dp,
                    if (active) JellyColors.Cyan.copy(alpha = 0.65f) else JellyColors.BorderSubtle,
                ),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (active) JellyColors.Cyan else JellyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AlbumGridCard(
    item: Jellyfin.Item,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = JellyColors.Surface,
        border = BorderStroke(1.dp, JellyColors.BorderSubtle),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                ArtworkThumbnail(
                    item = item,
                    api = api,
                    downloads = downloads,
                    repo = repo,
                    sizeDp = 180.dp,
                    cornerRadius = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = JellyColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.artist.ifBlank { "Album" },
                    style = MaterialTheme.typography.bodySmall,
                    color = JellyColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun CatalogItemRow(
    item: Jellyfin.Item,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    isOfflineView: Boolean,
    isPlayingNow: Boolean,
    isStarred: Boolean,
    isLocal: Boolean,
    isDownloading: Boolean,
    canDownload: Boolean,
    canDelete: Boolean,
    isDeleting: Boolean,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isPlayingNow) JellyColors.Cyan.copy(alpha = 0.55f) else JellyColors.BorderSubtle
    val bgColor = if (isPlayingNow) Color(0xFF132238) else JellyColors.Surface

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, top = 7.dp, bottom = 7.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onClick)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ArtworkThumbnail(
                        item = item,
                        api = api,
                        downloads = downloads,
                        repo = repo,
                        sizeDp = 50.dp,
                        cornerRadius = 12.dp,
                        circular = item.type == "MusicArtist",
                        offlineOnly = isOfflineView,
                    )
                    if (isPlayingNow) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x99070911)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = JellyColors.Cyan,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isPlayingNow) JellyColors.Cyan else JellyColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildString {
                        val base = when {
                            item.artist.isNotBlank() -> item.artist
                            item.type == "MusicArtist" -> "Artiste"
                            item.type == "Playlist" -> "Playlist"
                            else -> ""
                        }
                        append(base)
                        if (item.audio() && item.duration > 0L) {
                            if (isNotEmpty()) append("  ·  ")
                            append(formatDuration(item.duration))
                        }
                    }
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = JellyColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (!isOfflineView) {
                val favDesc = (if (isStarred) "Retirer des favoris : " else "Favori : ") + item.title
                val heartTint by animateColorAsState(
                    if (isStarred) JellyColors.HeartPink else JellyColors.TextMuted,
                    label = "heartTint",
                )
                IconButton(
                    onClick = onFavoriteClick,
                    modifier = Modifier
                        .size(40.dp)
                        .semantics { contentDescription = favDesc },
                ) {
                    Icon(
                        imageVector = if (isStarred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = heartTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (item.audio() && (isLocal || isDownloading || (!isOfflineView && canDownload))) {
                val dlDesc = (when {
                    isLocal -> "Supprimer le téléchargement : "
                    isDownloading -> "Téléchargement : "
                    else -> "Télécharger : "
                }) + item.title
                IconButton(
                    onClick = onDownloadClick,
                    enabled = !isDownloading,
                    modifier = Modifier
                        .size(40.dp)
                        .semantics { contentDescription = dlDesc },
                ) {
                    when {
                        isDownloading -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = JellyColors.Cyan,
                        )
                        isLocal -> Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = null,
                            tint = JellyColors.Cyan,
                            modifier = Modifier.size(20.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.DownloadForOffline,
                            contentDescription = null,
                            tint = JellyColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (!isOfflineView && item.audio() && canDelete) {
                IconButton(
                    onClick = onMoreClick,
                    enabled = !isDeleting,
                    modifier = Modifier
                        .size(38.dp)
                        .semantics { contentDescription = "Actions pour ${item.title}" },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = null,
                        tint = JellyColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun FloatingMiniPlayer(
    title: String,
    artist: String,
    item: Jellyfin.Item?,
    isPlaying: Boolean,
    progress: Float,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        color = JellyColors.SurfaceRaised,
        border = BorderStroke(1.dp, JellyColors.Cyan.copy(alpha = 0.25f)),
        shadowElevation = 10.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, top = 7.dp, bottom = 7.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenPlayer)
                        .semantics { contentDescription = "Ouvrir le lecteur" }
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtworkThumbnail(
                        item = item,
                        api = api,
                        downloads = downloads,
                        repo = repo,
                        sizeDp = 46.dp,
                        cornerRadius = 11.dp,
                    )
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title.ifBlank { "Lecture" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = JellyColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (artist.isNotBlank()) {
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = JellyColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(JellyColors.BrandGradient)
                        .clickable(onClick = onTogglePlay)
                        .semantics {
                            contentDescription = if (isPlaying) "Pause" else "Lecture"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = JellyColors.InkOnAccent,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // Barre de progression en dégradé cyan → violet au bord inférieur
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .background(JellyColors.BrandHorizontalGradient),
                )
            }
        }
    }
}

@Composable
internal fun JellyHBottomBar(
    currentKind: String,
    onSelect: (String) -> Unit,
) {
    Surface(
        color = JellyColors.Surface,
        border = BorderStroke(1.dp, JellyColors.BorderSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BottomNavPill(
                label = "Bibliothèque",
                icon = Icons.Rounded.LibraryMusic,
                selected = currentKind == "library" || currentKind == "detail",
                onClick = { onSelect("library") },
                modifier = Modifier.weight(1f),
            )
            BottomNavPill(
                label = "Recherche",
                icon = Icons.Rounded.Search,
                selected = currentKind == "search",
                onClick = { onSelect("search") },
                modifier = Modifier.weight(1f),
            )
            BottomNavPill(
                label = "Hors ligne",
                icon = Icons.Rounded.OfflinePin,
                selected = currentKind == "offline",
                onClick = { onSelect("offline") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomNavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics {
            contentDescription = label
            this.selected = selected
        },
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Color(0xFF14273E) else Color.Transparent,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) JellyColors.Cyan else JellyColors.TextMuted,
                modifier = Modifier.size(21.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 11.5.sp,
                ),
                color = if (selected) JellyColors.Cyan else JellyColors.TextMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun InfoBannerCard(
    text: String,
    modifier: Modifier = Modifier,
    isWarning: Boolean = false,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isWarning) Color(0xFF2A2110) else JellyColors.Surface,
        border = BorderStroke(
            1.dp,
            if (isWarning) JellyColors.WarningAmber.copy(alpha = 0.45f) else JellyColors.BorderSubtle,
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isWarning) JellyColors.WarningAmber else JellyColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SleepTimerSheet(
    remainingMs: Long,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = listOf(
        1 to "1 minute",
        5 to "5 minutes",
        15 to "15 minutes",
        30 to "30 minutes",
        45 to "45 minutes",
        60 to "60 minutes",
        90 to "90 minutes",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = JellyColors.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (remainingMs > 0L) {
                    "Minuterie · ${formatDuration(remainingMs + 999L)} restantes"
                } else {
                    "Arrêter la musique après…"
                },
                style = MaterialTheme.typography.titleLarge,
                color = JellyColors.TextPrimary,
            )

            options.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { (minutes, label) ->
                        GlassPillButton(
                            text = label,
                            onClick = {
                                onSelectMinutes(minutes)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (remainingMs > 0L) {
                HorizontalDivider(color = JellyColors.BorderSubtle)
                GlassPillButton(
                    text = "Annuler la minuterie",
                    onClick = {
                        onSelectMinutes(0)
                        onDismiss()
                    },
                    danger = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(if (remainingMs > 0L) "Fermer" else "Annuler", color = JellyColors.TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StartupTileSheet(
    tiles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = JellyColors.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Tuile au démarrage",
                style = MaterialTheme.typography.titleLarge,
                color = JellyColors.TextPrimary,
            )
            Spacer(Modifier.height(4.dp))
            tiles.forEachIndexed { idx, name ->
                val active = idx == selectedIndex
                Surface(
                    onClick = {
                        onSelect(idx)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) Color(0xFF132C44) else JellyColors.SurfaceRaised,
                    border = BorderStroke(
                        1.dp,
                        if (active) JellyColors.Cyan.copy(alpha = 0.7f) else JellyColors.BorderSubtle,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (active) JellyColors.Cyan else JellyColors.TextPrimary,
                        )
                        if (active) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = JellyColors.Cyan)
                        }
                    }
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Annuler", color = JellyColors.TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackActionsSheet(
    item: Jellyfin.Item,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = JellyColors.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                color = JellyColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.artist.isNotBlank()) {
                Text(
                    text = item.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = JellyColors.TextSecondary,
                )
            }
            GlassPillButton(
                text = "Supprimer du serveur…",
                icon = Icons.Rounded.DeleteForever,
                danger = true,
                onClick = {
                    onDismiss()
                    onRequestDelete()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Annuler", color = JellyColors.TextSecondary)
            }
        }
    }
}

@Composable
internal fun JellyConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = JellyColors.Surface,
        titleContentColor = JellyColors.TextPrimary,
        textContentColor = JellyColors.TextSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = JellyColors.TextSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmLabel,
                    color = if (danger) JellyColors.DangerRed else JellyColors.Cyan,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}
