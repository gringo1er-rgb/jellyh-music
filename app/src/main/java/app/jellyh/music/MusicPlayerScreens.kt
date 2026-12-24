package app.jellyh.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player

internal data class PlayerSnapshot(
    val hasMedia: Boolean = false,
    val currentItem: Jellyfin.Item? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val heartReady: Boolean = false,
    val heartStarred: Boolean = false,
    val heartBusy: Boolean = false,
    val downloadVisible: Boolean = false,
    val downloadLocal: Boolean = false,
    val downloadBusy: Boolean = false,
)

internal data class QueueEntryUi(
    val mediaIndex: Int,
    val displayNumber: Int,
    val title: String,
    val artist: String,
    val isActive: Boolean,
    val isBeforeCurrentInRandom: Boolean,
)

@Composable
internal fun PlayerScreen(
    snapshot: PlayerSnapshot,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleHeart: () -> Unit,
    onToggleDownload: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    var ambientColor by remember(snapshot.currentItem?.id) { mutableStateOf(JellyColors.Violet) }
    val animatedAmbient by animateColorAsState(
        targetValue = ambientColor,
        animationSpec = tween(550),
        label = "playerAmbient",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        animatedAmbient.copy(alpha = 0.42f),
                        JellyColors.Obsidian.copy(alpha = 0.96f),
                        JellyColors.Obsidian,
                    ),
                )
            ),
    ) {
        if (!snapshot.hasMedia) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Lecture en cours", style = MaterialTheme.typography.headlineMedium, color = JellyColors.TextPrimary)
                InfoBannerCard(text = "Choisissez un titre dans la bibliothèque.")
            }
            return@Box
        }

        val config = LocalConfiguration.current
        val artSize = (minOf(config.screenWidthDp - 56, 300, maxOf(170, config.screenHeightDp - 440))).dp
        val artScale by animateFloatAsState(
            targetValue = if (snapshot.isPlaying) 1f else 0.94f,
            animationSpec = tween(260),
            label = "artScale",
        )

        var dragging by remember { mutableStateOf(false) }
        var dragFraction by remember { mutableFloatStateOf(0f) }
        val liveFraction = if (snapshot.durationMs > 0L) {
            (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val shownFraction = if (dragging) dragFraction else liveFraction
        val shownPosMs = if (dragging && snapshot.durationMs > 0L) {
            (snapshot.durationMs * dragFraction).toLong()
        } else snapshot.positionMs

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Lecture en cours",
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.8.sp),
                color = JellyColors.TextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
            )

            // Pochette héro avec halo ambiant + léger zoom en lecture
            Box(
                modifier = Modifier
                    .scale(artScale)
                    .shadow(
                        elevation = 28.dp,
                        shape = RoundedCornerShape(26.dp),
                        ambientColor = animatedAmbient,
                        spotColor = animatedAmbient,
                    ),
            ) {
                ArtworkThumbnail(
                    item = snapshot.currentItem,
                    api = api,
                    downloads = downloads,
                    repo = repo,
                    sizeDp = artSize,
                    cornerRadius = 26.dp,
                    onAmbientColor = { ambientColor = it },
                )
            }

            Spacer(Modifier.height(22.dp))

            // Titre + Cœur + Téléchargement
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = snapshot.title.ifBlank { "Titre" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = JellyColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (snapshot.artist.isNotBlank()) {
                        Text(
                            text = snapshot.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = JellyColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (snapshot.album.isNotBlank()) {
                        Text(
                            text = snapshot.album,
                            style = MaterialTheme.typography.bodySmall,
                            color = JellyColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                val heartDesc = if (snapshot.heartStarred) PlaybackFavorites.REMOVE_LABEL else PlaybackFavorites.ADD_LABEL
                val heartColor by animateColorAsState(
                    if (snapshot.heartStarred) JellyColors.HeartPink else JellyColors.TextPrimary,
                    label = "playerHeartColor",
                )
                IconButton(
                    onClick = onToggleHeart,
                    enabled = snapshot.heartReady && !snapshot.heartBusy,
                    modifier = Modifier
                        .size(46.dp)
                        .semantics { contentDescription = heartDesc },
                ) {
                    Icon(
                        imageVector = if (snapshot.heartStarred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = heartColor,
                        modifier = Modifier.size(26.dp),
                    )
                }

                if (snapshot.downloadVisible && snapshot.currentItem != null) {
                    val dlDesc = (when {
                        snapshot.downloadLocal -> "Supprimer le téléchargement : "
                        snapshot.downloadBusy -> "Téléchargement : "
                        else -> "Télécharger : "
                    }) + snapshot.currentItem.title
                    IconButton(
                        onClick = onToggleDownload,
                        enabled = !snapshot.downloadBusy,
                        modifier = Modifier
                            .size(46.dp)
                            .semantics { contentDescription = dlDesc },
                    ) {
                        when {
                            snapshot.downloadBusy -> CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.2.dp,
                                color = JellyColors.Cyan,
                            )
                            snapshot.downloadLocal -> Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = JellyColors.Cyan,
                                modifier = Modifier.size(25.dp),
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = null,
                                tint = JellyColors.TextPrimary,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Barre de progression + durées tabulaires
            Slider(
                value = shownFraction,
                enabled = snapshot.durationMs > 0L,
                onValueChange = { f ->
                    dragging = true
                    dragFraction = f
                },
                onValueChangeFinished = {
                    if (snapshot.durationMs > 0L) {
                        onSeekTo((snapshot.durationMs * dragFraction).toLong())
                    }
                    dragging = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Position de lecture" },
                colors = SliderDefaults.colors(
                    thumbColor = JellyColors.Cyan,
                    activeTrackColor = JellyColors.Cyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(shownPosMs),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = JellyColors.TextSecondary,
                )
                Text(
                    text = if (snapshot.durationMs > 0L) formatDuration(snapshot.durationMs) else "—",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = JellyColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(14.dp))

            // Commandes principales de transport
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Surface(
                    onClick = onPrevious,
                    shape = CircleShape,
                    color = JellyColors.SurfaceRaised.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, JellyColors.BorderSubtle),
                    modifier = Modifier
                        .size(56.dp)
                        .semantics { contentDescription = "Piste précédente" },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            tint = JellyColors.TextPrimary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .shadow(16.dp, CircleShape, ambientColor = JellyColors.Cyan, spotColor = JellyColors.Violet)
                        .clip(CircleShape)
                        .background(JellyColors.BrandGradient)
                        .clickable(onClick = onTogglePlay)
                        .semantics {
                            contentDescription = if (snapshot.isPlaying) "Pause" else "Lecture"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (snapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = JellyColors.InkOnAccent,
                        modifier = Modifier.size(38.dp),
                    )
                }

                Surface(
                    onClick = onNext,
                    shape = CircleShape,
                    color = JellyColors.SurfaceRaised.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, JellyColors.BorderSubtle),
                    modifier = Modifier
                        .size(56.dp)
                        .semantics { contentDescription = "Piste suivante" },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = JellyColors.TextPrimary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Pilules Random & Répéter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassPillButton(
                    text = "Random",
                    contentDesc = if (snapshot.shuffleEnabled) "Désactiver Random" else "Activer Random",
                    icon = Icons.Rounded.Shuffle,
                    active = snapshot.shuffleEnabled,
                    onClick = onToggleShuffle,
                    modifier = Modifier.weight(1f),
                )
                val repeatLabel = when (snapshot.repeatMode) {
                    Player.REPEAT_MODE_ONE -> "Répéter 1"
                    Player.REPEAT_MODE_ALL -> "Répéter tout"
                    else -> "Répéter"
                }
                GlassPillButton(
                    text = repeatLabel,
                    icon = if (snapshot.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    active = snapshot.repeatMode != Player.REPEAT_MODE_OFF,
                    onClick = onCycleRepeat,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(10.dp))

            // Pilules Paroles & File d'attente
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassPillButton(
                    text = "Paroles",
                    contentDesc = "Paroles",
                    icon = Icons.Rounded.Lyrics,
                    onClick = onOpenLyrics,
                    modifier = Modifier.weight(1f),
                )
                GlassPillButton(
                    text = "File d’attente",
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
internal fun LyricsScreen(
    item: Jellyfin.Item?,
    lines: List<Jellyfin.Lyric>,
    loading: Boolean,
    timed: Boolean,
    error: String?,
    positionMs: Long,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    onSeekToLine: (Long) -> Unit,
    onRetry: () -> Unit,
) {
    var ambientColor by remember(item?.id) { mutableStateOf(JellyColors.Violet) }
    val animatedAmbient by animateColorAsState(ambientColor, label = "lyricsAmbient")

    // Charge discrètement la teinte ambiante de la pochette
    LaunchedEffect(item?.id) {
        if (item != null) {
            val bmp = repo.peek(api, item, 360) ?: repo.load(api, downloads, item, 360, false)
            ambientColor = repo.extractAmbientColor(repo.cacheKey(api, item, 360), bmp)
        }
    }

    val activeIndex = remember(lines, timed, positionMs) {
        if (!timed || lines.isEmpty()) -1
        else {
            var active = 0
            for (i in lines.indices) {
                if (lines[i].start <= positionMs) active = i else break
            }
            active
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (timed && activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        animatedAmbient.copy(alpha = 0.34f),
                        JellyColors.Obsidian,
                    ),
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = "Paroles",
                style = MaterialTheme.typography.headlineMedium,
                color = JellyColors.TextPrimary,
            )
            if (item != null) {
                Text(
                    text = item.title + if (item.artist.isNotBlank()) " · ${item.artist}" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = JellyColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))

            when {
                item == null -> {
                    InfoBannerCard(text = "Aucun titre en cours de lecture.")
                }
                loading -> {
                    Row(
                        modifier = Modifier.padding(vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = JellyColors.Cyan)
                        Text("Chargement des paroles…", color = JellyColors.TextSecondary)
                    }
                }
                lines.isEmpty() -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoBannerCard(text = error ?: "Aucune parole disponible pour ce titre.")
                        if (error != null) {
                            GlassPillButton(
                                text = "Réessayer",
                                icon = Icons.Rounded.Refresh,
                                onClick = onRetry,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = if (timed) {
                            "Surlignage automatique · touchez une ligne pour y aller"
                        } else {
                            "Paroles non horodatées"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = JellyColors.Cyan.copy(alpha = 0.85f),
                    )
                    Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(lines, key = { idx, line -> "${idx}_${line.start}" }) { index, line ->
                            val isActive = timed && index == activeIndex
                            val bg = if (isActive) Color(0xFF152D46) else Color.Transparent
                            val border = if (isActive) JellyColors.Cyan.copy(alpha = 0.5f) else Color.Transparent

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .let { mod ->
                                        if (timed) mod.clickable { onSeekToLine(line.start) } else mod
                                    }
                                    .semantics { contentDescription = "Parole ${index + 1} : ${line.text}" },
                                shape = RoundedCornerShape(14.dp),
                                color = bg,
                                border = if (isActive) BorderStroke(1.dp, border) else null,
                            ) {
                                Text(
                                    text = if (isActive) "▶  ${line.text}" else line.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = if (isActive) 19.sp else if (timed) 16.5.sp else 16.sp,
                                        lineHeight = if (isActive) 26.sp else 23.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = when {
                                        !timed -> JellyColors.TextPrimary
                                        isActive -> JellyColors.TextPrimary
                                        else -> JellyColors.TextSecondary.copy(alpha = 0.72f)
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun QueueScreen(
    shuffleEnabled: Boolean,
    repeatMode: Int,
    entries: List<QueueEntryUi>,
    onSelectIndex: (Int) -> Unit,
) {
    val hint = buildString {
        append(if (shuffleEnabled) "Random · Ordre réel de lecture" else "Touchez un titre pour y passer.")
        if (repeatMode == Player.REPEAT_MODE_ONE) append("\nLe titre en cours est répété.")
    }

    val upcoming = entries.filter { !it.isBeforeCurrentInRandom }
    val previousInRandom = entries.filter { it.isBeforeCurrentInRandom }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "queue_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "À SUIVRE",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                    color = JellyColors.Cyan,
                )
                Text(
                    text = "File d’attente",
                    style = MaterialTheme.typography.headlineMedium,
                    color = JellyColors.TextPrimary,
                )
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = JellyColors.TextSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        if (entries.isEmpty()) {
            item { InfoBannerCard(text = "La file est vide.") }
        } else {
            itemsIndexed(upcoming, key = { idx, e -> "up_${idx}_${e.mediaIndex}" }) { _, entry ->
                QueueEntryRow(entry = entry, onClick = { onSelectIndex(entry.mediaIndex) })
            }

            if (previousInRandom.isNotEmpty()) {
                item(key = "before_header") {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "AVANT LE TITRE EN COURS",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                        color = JellyColors.Cyan,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                itemsIndexed(previousInRandom, key = { idx, e -> "prev_${idx}_${e.mediaIndex}" }) { _, entry ->
                    QueueEntryRow(entry = entry, onClick = { onSelectIndex(entry.mediaIndex) })
                }
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun QueueEntryRow(
    entry: QueueEntryUi,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (entry.isActive) Color(0xFF142E47) else JellyColors.Surface,
        border = BorderStroke(
            1.dp,
            if (entry.isActive) JellyColors.Cyan.copy(alpha = 0.7f) else JellyColors.BorderSubtle,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (entry.isActive) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = JellyColors.Cyan,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    text = "${entry.displayNumber}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = JellyColors.TextMuted,
                    modifier = Modifier.width(24.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = (if (entry.isActive) "▶   " else "${entry.displayNumber}   ") + entry.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (entry.isActive) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (entry.isActive) JellyColors.Cyan else JellyColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.artist.isNotBlank()) {
                    Text(
                        text = entry.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = JellyColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
