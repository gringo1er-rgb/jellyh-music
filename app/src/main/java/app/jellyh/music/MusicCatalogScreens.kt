package app.jellyh.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun LoginScreen(
    initialServer: String,
    isConnecting: Boolean,
    statusMessage: String,
    isError: Boolean,
    onLogin: (server: String, username: String, password: String) -> Unit,
) {
    var server by remember(initialServer) { mutableStateOf(initialServer) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E2240), JellyColors.Obsidian),
                    radius = 950f,
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(10.dp))

            BrandLogoBadge(sizeDp = 82)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "JELLYH  /  ANDROID",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                    color = JellyColors.Cyan,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = JellyColors.SurfaceRaised,
                    border = BorderStroke(1.dp, JellyColors.BorderSubtle),
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = JellyColors.TextSecondary,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .semantics { contentDescription = "version ${BuildConfig.VERSION_NAME}" },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "JellyH Music",
                    style = MaterialTheme.typography.displaySmall,
                    color = JellyColors.TextPrimary,
                )
                Text(
                    text = "Votre bibliothèque Jellyfin, rien que la musique.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = JellyColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(4.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = JellyColors.Surface,
                border = BorderStroke(1.dp, JellyColors.BorderSubtle),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "CONNEXION AU SERVEUR",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                        color = JellyColors.Cyan,
                    )

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JellyColors.Cyan,
                        unfocusedBorderColor = JellyColors.Border,
                        focusedContainerColor = JellyColors.Obsidian.copy(alpha = 0.65f),
                        unfocusedContainerColor = JellyColors.Obsidian.copy(alpha = 0.65f),
                        focusedTextColor = JellyColors.TextPrimary,
                        unfocusedTextColor = JellyColors.TextPrimary,
                        cursorColor = JellyColors.Cyan,
                    )

                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Adresse du serveur" },
                        placeholder = { Text("Adresse du serveur", color = JellyColors.TextMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Dns, contentDescription = null, tint = JellyColors.TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Nom d’utilisateur" },
                        placeholder = { Text("Nom d’utilisateur", color = JellyColors.TextMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = JellyColors.TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Mot de passe" },
                        placeholder = { Text("Mot de passe", color = JellyColors.TextMuted) },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = JellyColors.TextSecondary) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Masquer" else "Afficher",
                                    tint = JellyColors.TextSecondary,
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboard?.hide()
                                if (!isConnecting) onLogin(server, username, password)
                            },
                        ),
                    )

                    Spacer(Modifier.height(4.dp))

                    GradientPillButton(
                        text = if (isConnecting) "Connexion…" else "Se connecter",
                        enabled = !isConnecting,
                        onClick = {
                            keyboard?.hide()
                            onLogin(server, username, password)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 15.dp),
                    )

                    if (statusMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isError) JellyColors.DangerContainer else JellyColors.SurfaceRaised,
                        ) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) Color(0xFFFECACA) else JellyColors.TextSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal data class CatalogCallbacks(
    val onOpenItem: (Jellyfin.Item) -> Unit,
    val onFavorite: (Jellyfin.Item) -> Unit,
    val onDownload: (Jellyfin.Item) -> Unit,
    val onMore: (Jellyfin.Item) -> Unit,
    val onChooseOrder: (ListOrder.Key) -> Unit,
    val onLoadMore: () -> Unit,
    val onRetry: () -> Unit,
)

@Composable
internal fun LibraryScreen(
    filter: String,
    order: ListOrder,
    entries: List<Jellyfin.Item>,
    loading: Boolean,
    loaded: Boolean,
    hasMore: Boolean,
    error: String?,
    hasActiveQueue: Boolean,
    currentTrackId: String?,
    starredOverrides: Map<String, Boolean>,
    localIds: Set<String>,
    downloadingIds: Set<String>,
    deletingIds: Set<String>,
    downloadsAllowed: Boolean,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    onSelectFilter: (String) -> Unit,
    onPlayFromHome: () -> Unit,
    callbacks: CatalogCallbacks,
) {
    val isGrid = filter == "MusicAlbum" || filter == "recent"
    val tiles = listOf(
        Triple("Albums", "MusicAlbum", Icons.Rounded.Album),
        Triple("Artistes", "MusicArtist", Icons.Rounded.Person),
        Triple("Titres", "Audio", Icons.Rounded.MusicNote),
        Triple("Playlists", "Playlist", Icons.AutoMirrored.Rounded.QueueMusic),
        Triple("Favoris", "favorites", Icons.Rounded.Favorite),
        Triple("Récents", "recent", Icons.Rounded.History),
    )

    CatalogLazyBody(
        isGrid = isGrid,
        isOfflineView = false,
        entries = entries,
        loading = loading,
        loaded = loaded,
        hasMore = hasMore,
        error = error,
        emptyMessage = "Aucun résultat dans cette vue.",
        currentTrackId = currentTrackId,
        starredOverrides = starredOverrides,
        localIds = localIds,
        downloadingIds = downloadingIds,
        deletingIds = deletingIds,
        downloadsAllowed = downloadsAllowed,
        api = api,
        downloads = downloads,
        repo = repo,
        callbacks = callbacks,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VOTRE COLLECTION",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                        color = JellyColors.Cyan,
                    )
                    Text(
                        text = "Bibliothèque",
                        style = MaterialTheme.typography.headlineMedium,
                        color = JellyColors.TextPrimary,
                    )
                }

                Spacer(Modifier.width(10.dp))

                GradientPillButton(
                    text = if (hasActiveQueue) "Reprendre" else "Lire les titres",
                    contentDesc = if (hasActiveQueue) "Reprendre la lecture" else "Lire les titres",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onPlayFromHome,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                )
            }

            // Grille compacte 2×3 de pilules (toutes les 6 catégories visibles immédiatement)
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                tiles.chunked(3).forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        rowTiles.forEach { (label, key, icon) ->
                            val selectedTile = filter == key
                            Surface(
                                onClick = { onSelectFilter(key) },
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { selected = selectedTile },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selectedTile) Color(0xFF142F49) else JellyColors.Surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedTile) JellyColors.Cyan.copy(alpha = 0.75f) else JellyColors.BorderSubtle,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selectedTile) JellyColors.Cyan else JellyColors.TextSecondary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selectedTile) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selectedTile) JellyColors.TextPrimary else JellyColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CompactSortBar(order = order, onChoose = callbacks.onChooseOrder)
        }
    }
}

@Composable
internal fun SearchScreen(
    term: String,
    order: ListOrder,
    entries: List<Jellyfin.Item>,
    loading: Boolean,
    loaded: Boolean,
    hasMore: Boolean,
    error: String?,
    currentTrackId: String?,
    starredOverrides: Map<String, Boolean>,
    localIds: Set<String>,
    downloadingIds: Set<String>,
    deletingIds: Set<String>,
    downloadsAllowed: Boolean,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    onTermChange: (String) -> Unit,
    callbacks: CatalogCallbacks,
) {
    val keyboard = LocalSoftwareKeyboardController.current

    CatalogLazyBody(
        isGrid = false,
        isOfflineView = false,
        entries = entries,
        loading = loading,
        loaded = loaded || term.isBlank(),
        hasMore = hasMore,
        error = error,
        emptyMessage = if (term.isBlank()) "Saisissez quelques lettres pour commencer." else "Aucun résultat dans cette vue.",
        currentTrackId = currentTrackId,
        starredOverrides = starredOverrides,
        localIds = localIds,
        downloadingIds = downloadingIds,
        deletingIds = deletingIds,
        downloadsAllowed = downloadsAllowed,
        api = api,
        downloads = downloads,
        repo = repo,
        callbacks = callbacks,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "TROUVER UN MORCEAU",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                color = JellyColors.Cyan,
            )
            Text(
                text = "Recherche",
                style = MaterialTheme.typography.headlineMedium,
                color = JellyColors.TextPrimary,
            )
            Text(
                text = "Rechercher un titre, un album ou un artiste.",
                style = MaterialTheme.typography.bodyMedium,
                color = JellyColors.TextSecondary,
            )

            OutlinedTextField(
                value = term,
                onValueChange = onTermChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Rechercher dans la musique" },
                placeholder = { Text("Rechercher dans la musique", color = JellyColors.TextMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = JellyColors.Cyan) },
                trailingIcon = {
                    if (term.isNotEmpty()) {
                        IconButton(onClick = { onTermChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Effacer", tint = JellyColors.TextSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JellyColors.Cyan,
                    unfocusedBorderColor = JellyColors.Border,
                    focusedContainerColor = JellyColors.Surface,
                    unfocusedContainerColor = JellyColors.Surface,
                    focusedTextColor = JellyColors.TextPrimary,
                    unfocusedTextColor = JellyColors.TextPrimary,
                    cursorColor = JellyColors.Cyan,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            )

            CompactSortBar(order = order, onChoose = callbacks.onChooseOrder)
        }
    }
}

@Composable
internal fun OfflineScreen(
    order: ListOrder,
    entries: List<Jellyfin.Item>,
    loading: Boolean,
    loaded: Boolean,
    currentTrackId: String?,
    localIds: Set<String>,
    downloadingIds: Set<String>,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    callbacks: CatalogCallbacks,
) {
    CatalogLazyBody(
        isGrid = false,
        isOfflineView = true,
        entries = entries,
        loading = loading,
        loaded = loaded,
        hasMore = false,
        error = null,
        emptyMessage = "Aucun morceau téléchargé. Utilisez ↓ à côté d’un titre ou téléchargez un album.",
        currentTrackId = currentTrackId,
        starredOverrides = emptyMap(),
        localIds = localIds,
        downloadingIds = downloadingIds,
        deletingIds = emptySet(),
        downloadsAllowed = false,
        api = api,
        downloads = downloads,
        repo = repo,
        callbacks = callbacks,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "SUR CET APPAREIL",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                color = JellyColors.Cyan,
            )
            Text(
                text = "Téléchargements",
                style = MaterialTheme.typography.headlineMedium,
                color = JellyColors.TextPrimary,
            )
            Text(
                text = "À écouter sans connexion au serveur.",
                style = MaterialTheme.typography.bodyMedium,
                color = JellyColors.TextSecondary,
            )
            CompactSortBar(order = order, onChoose = callbacks.onChooseOrder)
        }
    }
}

@Composable
internal fun DetailScreen(
    item: Jellyfin.Item,
    order: ListOrder,
    entries: List<Jellyfin.Item>,
    loading: Boolean,
    loaded: Boolean,
    hasMore: Boolean,
    error: String?,
    currentTrackId: String?,
    starredOverrides: Map<String, Boolean>,
    localIds: Set<String>,
    downloadingIds: Set<String>,
    deletingIds: Set<String>,
    downloadsAllowed: Boolean,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    onPlayAll: (random: Boolean) -> Unit,
    onDownloadAll: () -> Unit,
    callbacks: CatalogCallbacks,
) {
    var ambientColor by remember(item.id) { mutableStateOf(JellyColors.Indigo) }
    val animatedAmbient by animateColorAsState(ambientColor, label = "detailAmbient")
    val isArtist = item.type == "MusicArtist"
    val isPlaylist = item.type == "Playlist"

    CatalogLazyBody(
        isGrid = isArtist,
        isOfflineView = false,
        entries = entries,
        loading = loading,
        loaded = loaded,
        hasMore = hasMore,
        error = error,
        emptyMessage = "Aucun résultat dans cette vue.",
        currentTrackId = currentTrackId,
        starredOverrides = starredOverrides,
        localIds = localIds,
        downloadingIds = downloadingIds,
        deletingIds = deletingIds,
        downloadsAllowed = downloadsAllowed,
        api = api,
        downloads = downloads,
        repo = repo,
        callbacks = callbacks,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                animatedAmbient.copy(alpha = 0.34f),
                                JellyColors.Surface,
                            ),
                        )
                    )
                    .padding(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ArtworkThumbnail(
                        item = item,
                        api = api,
                        downloads = downloads,
                        repo = repo,
                        sizeDp = 112.dp,
                        cornerRadius = 18.dp,
                        circular = isArtist,
                        onAmbientColor = { ambientColor = it },
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = when {
                                isPlaylist -> "PLAYLIST"
                                isArtist -> "ARTISTE"
                                else -> "ALBUM"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                            color = JellyColors.Cyan,
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = JellyColors.TextPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.artist.isNotBlank()) {
                            Text(
                                text = item.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = JellyColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (item.year > 0) {
                            Text(
                                text = item.year.toString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = JellyColors.TextMuted,
                            )
                        }
                    }
                }
            }

            if (!isArtist) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GradientPillButton(
                        text = if (isPlaylist) "Lire la playlist" else "Lire l’album",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = { onPlayAll(false) },
                        modifier = Modifier.weight(1.3f),
                    )
                    GlassPillButton(
                        text = "Aléatoire",
                        icon = Icons.Rounded.Shuffle,
                        onClick = { onPlayAll(true) },
                        modifier = Modifier.weight(0.95f),
                    )
                }

                if (downloadsAllowed) {
                    GlassPillButton(
                        text = if (isPlaylist) "Télécharger la playlist" else "Télécharger l’album",
                        icon = Icons.Rounded.Download,
                        onClick = onDownloadAll,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            CompactSortBar(order = order, onChoose = callbacks.onChooseOrder)
        }
    }
}

@Composable
internal fun SettingsScreen(
    api: Jellyfin,
    downloads: Downloads,
    rightsKnown: Boolean,
    startupTileName: String,
    onOpenStartupTile: () -> Unit,
    onPickFolder: () -> Unit,
    onUsePrivateStorage: () -> Unit,
    onRequestLogout: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "COMPTE ET SERVEUR",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                color = JellyColors.Cyan,
            )
            Text(
                text = "Réglages",
                style = MaterialTheme.typography.headlineMedium,
                color = JellyColors.TextPrimary,
            )
            Text(
                text = "JellyH Music ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = JellyColors.TextSecondary,
            )
        }

        // Carte compte
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = JellyColors.Surface,
            border = BorderStroke(1.dp, JellyColors.BorderSubtle),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(JellyColors.BrandGradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = api.name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = JellyColors.InkOnAccent,
                    )
                }
                Text(
                    text = "${api.name}\n${api.base}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = JellyColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        GlassPillButton(
            text = "Tuile au démarrage : $startupTileName",
            onClick = onOpenStartupTile,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = "TÉLÉCHARGEMENTS HORS LIGNE",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
            color = JellyColors.Cyan,
        )

        if (api.downloadsAllowed) {
            InfoBannerCard(text = downloads.folderName())
            GlassPillButton(
                text = "Choisir le dossier de téléchargement",
                icon = Icons.Rounded.FolderOpen,
                onClick = onPickFolder,
                modifier = Modifier.fillMaxWidth(),
            )
            if (downloads.target() != null) {
                GlassPillButton(
                    text = "Utiliser le stockage privé",
                    icon = Icons.Rounded.Storage,
                    onClick = onUsePrivateStorage,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                text = "Le choix s’applique aux prochains téléchargements. Les titres déjà enregistrés restent à leur emplacement.",
                style = MaterialTheme.typography.bodySmall,
                color = JellyColors.TextSecondary,
            )
        } else {
            InfoBannerCard(
                text = if (rightsKnown) {
                    "Dossier indisponible : ce compte n’a pas l’autorisation de télécharger ou le serveur est inaccessible."
                } else {
                    "Vérification des droits Jellyfin…"
                },
            )
        }

        if (api.base.startsWith("http://")) {
            InfoBannerCard(
                text = "Connexion HTTP non chiffrée. Réservez-la à un réseau de confiance.",
                isWarning = true,
            )
        }

        Spacer(Modifier.height(4.dp))

        GlassPillButton(
            text = "Se déconnecter",
            icon = Icons.AutoMirrored.Rounded.Logout,
            danger = true,
            onClick = onRequestLogout,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CatalogLazyBody(
    isGrid: Boolean,
    isOfflineView: Boolean,
    entries: List<Jellyfin.Item>,
    loading: Boolean,
    loaded: Boolean,
    hasMore: Boolean,
    error: String?,
    emptyMessage: String,
    currentTrackId: String?,
    starredOverrides: Map<String, Boolean>,
    localIds: Set<String>,
    downloadingIds: Set<String>,
    deletingIds: Set<String>,
    downloadsAllowed: Boolean,
    api: Jellyfin?,
    downloads: Downloads?,
    repo: ArtworkRepository,
    callbacks: CatalogCallbacks,
    header: @Composable () -> Unit,
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val columns = ((screenWidthDp - 32) / 160).coerceIn(2, 5)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header") {
            header()
            Spacer(Modifier.height(4.dp))
        }

        if (isGrid) {
            val rows = entries.chunked(columns)
            items(rows, key = { row -> row.joinToString("_") { it.id } }) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { album ->
                        AlbumGridCard(
                            item = album,
                            api = api,
                            downloads = downloads,
                            repo = repo,
                            onClick = { callbacks.onOpenItem(album) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(entries, key = { it.id }) { item ->
                val isStarred = starredOverrides[item.id] ?: item.starred
                val isLocal = item.audio() && localIds.contains(item.id)
                val isDownloading = downloadingIds.contains(item.id)
                CatalogItemRow(
                    item = item,
                    api = api,
                    downloads = downloads,
                    repo = repo,
                    isOfflineView = isOfflineView,
                    isPlayingNow = item.audio() && item.id == currentTrackId,
                    isStarred = isStarred,
                    isLocal = isLocal,
                    isDownloading = isDownloading,
                    canDownload = downloadsAllowed && item.canDownload,
                    canDelete = item.canDelete,
                    isDeleting = deletingIds.contains(item.id),
                    onClick = { callbacks.onOpenItem(item) },
                    onFavoriteClick = { callbacks.onFavorite(item) },
                    onDownloadClick = { callbacks.onDownload(item) },
                    onMoreClick = { callbacks.onMore(item) },
                )
            }
        }

        item(key = "footer") {
            when {
                loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.2.dp,
                            color = JellyColors.Cyan,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Chargement…", color = JellyColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                error != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoBannerCard(text = error)
                        GlassPillButton(
                            text = "Réessayer",
                            icon = Icons.Rounded.Refresh,
                            onClick = callbacks.onRetry,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                hasMore -> {
                    GlassPillButton(
                        text = "Voir la suite",
                        onClick = callbacks.onLoadMore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )
                }
                entries.isEmpty() && loaded -> {
                    InfoBannerCard(text = emptyMessage)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
