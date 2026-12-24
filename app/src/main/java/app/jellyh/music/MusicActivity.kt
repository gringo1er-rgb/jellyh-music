package app.jellyh.music

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.function.Consumer

@OptIn(UnstableApi::class)
class MusicActivity : ComponentActivity() {

    private class ScreenState(
        val kind: String,
        val item: Jellyfin.Item? = null,
    ) {
        var filter by mutableStateOf("MusicAlbum")
        var term by mutableStateOf("")
        var order by mutableStateOf<ListOrder?>(null)
        var shuffled: List<Jellyfin.Item>? = null
        val entries = mutableStateListOf<Jellyfin.Item>()
        var offset = 0
        var generation = 0
        var loading by mutableStateOf(false)
        var loaded by mutableStateOf(false)
        var more by mutableStateOf(false)
        var error by mutableStateOf<String?>(null)

        val lyricLines = mutableStateListOf<Jellyfin.Lyric>()
        var lyricsLoading by mutableStateOf(false)
        var lyricsTimed by mutableStateOf(false)
        var lyricsAttempted = false
        var lyricsError by mutableStateOf<String?>(null)
    }

    private sealed interface ActiveModal {
        data object SleepTimer : ActiveModal
        data object StartupTile : ActiveModal
        data class TrackActions(val item: Jellyfin.Item) : ActiveModal
        data class ConfirmDeleteServer(val item: Jellyfin.Item) : ActiveModal
        data class ConfirmRemoveDownload(val item: Jellyfin.Item) : ActiveModal
        data object ConfirmLogout : ActiveModal
    }

    private val main = Handler(Looper.getMainLooper())
    private val work: ExecutorService = Executors.newFixedThreadPool(3)
    private val saves: ExecutorService = Executors.newSingleThreadExecutor()
    private val artworkRepo = ArtworkRepository()

    private val downloadingIds = mutableStateMapOf<String, Boolean>()
    private val deletingIds = mutableStateMapOf<String, Boolean>()
    private val deletedIds = HashSet<String>()
    private val localDownloadIds = mutableStateMapOf<String, Boolean>()
    private val starredOverrides = mutableStateMapOf<String, Boolean>()
    private val downloadRights = HashMap<String, Boolean>()
    private val rightChecks = HashSet<String>()

    private val history = ArrayList<ScreenState>()
    private var currentScreen by mutableStateOf<ScreenState?>(null)
    private var activeModal by mutableStateOf<ActiveModal?>(null)

    private var api by mutableStateOf<Jellyfin?>(null)
    private var downloads by mutableStateOf<Downloads?>(null)
    private var rightsKnown by mutableStateOf(false)
    private var rightsPending = false
    private var startupTileIdx by mutableIntStateOf(DEFAULT_TILE)
    private var settingsRevision by mutableIntStateOf(0)

    private var loginConnecting by mutableStateOf(false)
    private var loginMessage by mutableStateOf("Sur Internet, utilisez l’adresse HTTPS de votre serveur.")
    private var loginError by mutableStateOf(false)

    private var playerFuture: ListenableFuture<MediaController>? = null
    private var player: MediaController? = null
    private var playerSnapshot by mutableStateOf(PlayerSnapshot())
    private var queueEntries by mutableStateOf<List<QueueEntryUi>>(emptyList())
    private var timerRemainingMs by mutableLongStateOf(0L)

    private var showPlayerOnStart = false
    private var searchTask: Runnable? = null
    private var pickerAccount: String? = null
    private var playbackRequest = 0L
    private var homePlayPending = false
    private var pendingPlay: Runnable? = null

    private val folderPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val account = pickerAccount
        pickerAccount = null
        val server = api
        val store = downloads
        val data = result.data
        if (result.resultCode != RESULT_OK || data == null || server == null || store == null || store.account != account) {
            return@registerForActivityResult
        }
        val tree = data.data
        val flags = data.flags
        async(
            work,
            {
                if (!server.currentDownloadRight()) {
                    throw IOException("Ce compte Jellyfin ne peut pas télécharger de musique.")
                }
                store.setFolder(tree, flags)
                store.folderName()
            },
            { name ->
                if (downloads === store) {
                    toast("Dossier de téléchargement : $name")
                    settingsRevision++
                }
            },
            { err ->
                if (downloads === store) {
                    toast(errorText(err))
                    refreshRights()
                }
            },
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) {
            val changed = events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                events.contains(Player.EVENT_TIMELINE_CHANGED)
            val orderChanged = events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) ||
                events.contains(Player.EVENT_REPEAT_MODE_CHANGED)

            syncPlaybackSnapshot()
            if (changed || orderChanged) {
                refreshQueueEntries()
            }
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) && currentScreen?.kind == "lyrics") {
                val cur = currentTrack()
                val next = ScreenState("lyrics", cur)
                currentScreen = next
                if (cur != null) {
                    next.lyricsAttempted = true
                    loadLyrics(next)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            toast("Lecture impossible. Vérifiez le réseau ou le format du morceau.")
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            syncPlaybackSnapshot()
            val delay = if (currentScreen?.kind == "lyrics") 280L else 600L
            main.postDelayed(this, delay)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        pickerAccount = savedInstanceState?.getString("pickerAccount")
        showPlayerOnStart = "app.jellyh.music.PLAYER" == intent.action
        startupTileIdx = readStartupTile()

        val restored = Jellyfin.restore(this)
        if (restored != null) {
            api = restored
            downloads = Downloads(this, restored)
            val home = libraryHome()
            currentScreen = home
            ensureLoaded(home)
        }

        val token = SessionToken(this, ComponentName(this, MusicService::class.java))
        playerFuture = MediaController.Builder(this, token)
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                    syncPlaybackSnapshot()
                }
            })
            .buildAsync()

        playerFuture?.addListener({
            if (isDestroyed) return@addListener
            try {
                val controller = playerFuture!!.get()
                player = controller
                controller.addListener(playerListener)
                syncPlaybackSnapshot()
                refreshQueueEntries()
                if (currentScreen != null && showPlayerOnStart && controller.mediaItemCount > 0) {
                    openScreen(ScreenState("player"))
                }
            } catch (_: Exception) {
                toast("Le service audio est indisponible.")
            }
        }, main::post)

        setContent {
            JellyHTheme {
                JellyHAppRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if ("app.jellyh.music.PLAYER" == intent.action && currentScreen != null && currentScreen?.kind != "player") {
            openScreen(ScreenState("player"))
        }
    }

    override fun onStart() {
        super.onStart()
        main.post(ticker)
    }

    override fun onResume() {
        super.onResume()
        refreshRights()
        syncPlaybackSnapshot()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pickerAccount", pickerAccount)
    }

    override fun onStop() {
        main.removeCallbacks(ticker)
        super.onStop()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        playerFuture?.let { MediaController.releaseFuture(it) }
        work.shutdownNow()
        saves.shutdown()
        super.onDestroy()
    }

    // -------------------------------------------------------------------------
    // Root Compose UI
    // -------------------------------------------------------------------------

    @Composable
    private fun JellyHAppRoot() {
        val screen = currentScreen
        val session = api
        val store = downloads

        BackHandler(enabled = true) {
            handleBack()
        }

        if (screen == null || session == null || store == null) {
            LoginScreen(
                initialServer = Jellyfin.prefs(this).getString("base", "") ?: "",
                isConnecting = loginConnecting,
                statusMessage = loginMessage,
                isError = loginError,
                onLogin = { server, username, password -> performLogin(server, username, password) },
            )
            return
        }

        val showBottomNav = screen.kind != "player" && screen.kind != "queue" && screen.kind != "lyrics"
        val showMiniPlayer = showBottomNav && playerSnapshot.hasMedia

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(JellyColors.Obsidian),
        ) {
            JellyHTopBar(
                showBack = history.isNotEmpty(),
                showSettings = screen.kind != "settings",
                timerRemainingMs = timerRemainingMs,
                onBack = { handleBack() },
                onTimerClick = {
                    if (player == null) {
                        toast("Le lecteur démarre. Réessayez dans un instant.")
                    } else {
                        activeModal = ActiveModal.SleepTimer
                    }
                },
                onSettingsClick = {
                    openScreen(ScreenState("settings"))
                    refreshRights()
                },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screenFade",
                ) { active ->
                    val callbacks = CatalogCallbacks(
                        onOpenItem = { item -> onCatalogItemClicked(active, item) },
                        onFavorite = { item -> toggleCatalogFavorite(active, item) },
                        onDownload = { item -> onCatalogDownloadClicked(active, item) },
                        onMore = { item ->
                            if (item.canDelete && !deletingIds.containsKey(item.id) && !deletedIds.contains(item.id)) {
                                activeModal = ActiveModal.TrackActions(item)
                            }
                        },
                        onChooseOrder = { key -> chooseSortOrder(active, key) },
                        onLoadMore = { loadCatalog(active) },
                        onRetry = { loadCatalog(active) },
                    )

                    when (active.kind) {
                        "library" -> LibraryScreen(
                            filter = active.filter,
                            order = resolveOrder(active),
                            entries = active.entries,
                            loading = active.loading,
                            loaded = active.loaded,
                            hasMore = active.more,
                            error = active.error,
                            hasActiveQueue = playerSnapshot.hasMedia,
                            currentTrackId = playerSnapshot.currentItem?.id,
                            starredOverrides = starredOverrides,
                            localIds = localDownloadIds.keys,
                            downloadingIds = downloadingIds.keys,
                            deletingIds = deletingIds.keys,
                            downloadsAllowed = session.downloadsAllowed,
                            api = session,
                            downloads = store,
                            repo = artworkRepo,
                            onSelectFilter = { newFilter ->
                                if (active.filter != newFilter) {
                                    active.filter = newFilter
                                    active.order = null
                                    resetScreen(active)
                                    loadCatalog(active)
                                }
                            },
                            onPlayFromHome = { playFromHome() },
                            callbacks = callbacks,
                        )

                        "search" -> SearchScreen(
                            term = active.term,
                            order = resolveOrder(active),
                            entries = active.entries,
                            loading = active.loading,
                            loaded = active.loaded,
                            hasMore = active.more,
                            error = active.error,
                            currentTrackId = playerSnapshot.currentItem?.id,
                            starredOverrides = starredOverrides,
                            localIds = localDownloadIds.keys,
                            downloadingIds = downloadingIds.keys,
                            deletingIds = deletingIds.keys,
                            downloadsAllowed = session.downloadsAllowed,
                            api = session,
                            downloads = store,
                            repo = artworkRepo,
                            onTermChange = { nextTerm -> onSearchTermChanged(active, nextTerm) },
                            callbacks = callbacks,
                        )

                        "offline" -> OfflineScreen(
                            order = resolveOrder(active),
                            entries = active.entries,
                            loading = active.loading,
                            loaded = active.loaded,
                            currentTrackId = playerSnapshot.currentItem?.id,
                            localIds = localDownloadIds.keys,
                            downloadingIds = downloadingIds.keys,
                            api = session,
                            downloads = store,
                            repo = artworkRepo,
                            callbacks = callbacks,
                        )

                        "detail" -> DetailScreen(
                            item = active.item!!,
                            order = resolveOrder(active),
                            entries = active.entries,
                            loading = active.loading,
                            loaded = active.loaded,
                            hasMore = active.more,
                            error = active.error,
                            currentTrackId = playerSnapshot.currentItem?.id,
                            starredOverrides = starredOverrides,
                            localIds = localDownloadIds.keys,
                            downloadingIds = downloadingIds.keys,
                            deletingIds = deletingIds.keys,
                            downloadsAllowed = session.downloadsAllowed,
                            api = session,
                            downloads = store,
                            repo = artworkRepo,
                            onPlayAll = { random -> allTracks(active) { play(it, 0, random, false) } },
                            onDownloadAll = { allTracks(active) { saveTracks(it, active) } },
                            callbacks = callbacks,
                        )

                        "player" -> PlayerScreen(
                            snapshot = playerSnapshot,
                            api = session,
                            downloads = store,
                            repo = artworkRepo,
                            onTogglePlay = { togglePlayPause() },
                            onPrevious = { player?.seekToPrevious() },
                            onNext = { player?.seekToNextMediaItem() },
                            onSeekTo = { ms ->
                                player?.seekTo(ms)
                                syncPlaybackSnapshot()
                            },
                            onToggleShuffle = {
                                player?.let { p ->
                                    p.shuffleModeEnabled = !p.shuffleModeEnabled
                                    syncPlaybackSnapshot()
                                    refreshQueueEntries()
                                }
                            },
                            onCycleRepeat = {
                                player?.let { p ->
                                    p.repeatMode = when (p.repeatMode) {
                                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                        else -> Player.REPEAT_MODE_OFF
                                    }
                                    syncPlaybackSnapshot()
                                    refreshQueueEntries()
                                }
                            },
                            onToggleHeart = { togglePlayerHeart() },
                            onToggleDownload = { togglePlayerDownload() },
                            onOpenLyrics = {
                                val next = ScreenState("lyrics", currentTrack())
                                openScreen(next)
                                if (next.item != null) {
                                    next.lyricsAttempted = true
                                    loadLyrics(next)
                                }
                            },
                            onOpenQueue = {
                                refreshQueueEntries()
                                openScreen(ScreenState("queue"))
                            },
                        )

                        "lyrics" -> LyricsScreen(
                            item = currentTrack() ?: active.item,
                            lines = active.lyricLines,
                            loading = active.lyricsLoading,
                            timed = active.lyricsTimed,
                            error = active.lyricsError,
                            positionMs = playerSnapshot.positionMs,
                            api = session,
                            downloads = store,
                            repo = artworkRepo,
                            onSeekToLine = { ms ->
                                player?.let { p ->
                                    p.seekTo(ms)
                                    resumePlayer()
                                    syncPlaybackSnapshot()
                                }
                            },
                            onRetry = { loadLyrics(active) },
                        )

                        "queue" -> QueueScreen(
                            shuffleEnabled = playerSnapshot.shuffleEnabled,
                            repeatMode = playerSnapshot.repeatMode,
                            entries = queueEntries,
                            onSelectIndex = { idx ->
                                player?.let { p ->
                                    p.seekToDefaultPosition(idx)
                                    resumePlayer()
                                    syncPlaybackSnapshot()
                                    refreshQueueEntries()
                                }
                            },
                        )

                        "settings" -> {
                            // Force recomposition when folder or rights update
                            @Suppress("UNUSED_VARIABLE")
                            val rev = settingsRevision
                            SettingsScreen(
                                api = session,
                                downloads = store,
                                rightsKnown = rightsKnown,
                                startupTileName = TILES[startupTileIdx],
                                onOpenStartupTile = { activeModal = ActiveModal.StartupTile },
                                onPickFolder = { pickFolder() },
                                onUsePrivateStorage = {
                                    store.usePrivateStorage()
                                    settingsRevision++
                                },
                                onRequestLogout = { activeModal = ActiveModal.ConfirmLogout },
                            )
                        }
                    }
                }
            }

            if (showMiniPlayer) {
                val progress = if (playerSnapshot.durationMs > 0L) {
                    (playerSnapshot.positionMs.toFloat() / playerSnapshot.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                FloatingMiniPlayer(
                    title = playerSnapshot.title,
                    artist = playerSnapshot.artist,
                    item = playerSnapshot.currentItem,
                    isPlaying = playerSnapshot.isPlaying,
                    progress = progress,
                    api = session,
                    downloads = store,
                    repo = artworkRepo,
                    onOpenPlayer = { openScreen(ScreenState("player")) },
                    onTogglePlay = { togglePlayPause() },
                )
            }

            if (showBottomNav) {
                JellyHBottomBar(
                    currentKind = screen.kind,
                    onSelect = { tabId ->
                        val next = if (tabId == "library") libraryHome() else ScreenState(tabId)
                        navigateRoot(next)
                    },
                )
            }
        }

        // Modales & feuilles Material 3
        when (val modal = activeModal) {
            is ActiveModal.SleepTimer -> SleepTimerSheet(
                remainingMs = timerRemainingMs,
                onSelectMinutes = { min -> setTimer(min) },
                onDismiss = { activeModal = null },
            )

            is ActiveModal.StartupTile -> StartupTileSheet(
                tiles = TILES.toList(),
                selectedIndex = startupTileIdx,
                onSelect = { idx ->
                    startupTileIdx = idx
                    Jellyfin.prefs(this).edit().putInt("startup-tile", idx).apply()
                    settingsRevision++
                },
                onDismiss = { activeModal = null },
            )

            is ActiveModal.TrackActions -> TrackActionsSheet(
                item = modal.item,
                onRequestDelete = { activeModal = ActiveModal.ConfirmDeleteServer(modal.item) },
                onDismiss = { activeModal = null },
            )

            is ActiveModal.ConfirmDeleteServer -> {
                val item = modal.item
                val msg = "« ${item.title} » sera supprimé de la bibliothèque Jellyfin et du disque du serveur pour tous les utilisateurs. Cette action est irréversible." +
                    if (store.has(item.id)) " La copie hors ligne sur cet appareil est conservée." else ""
                JellyConfirmDialog(
                    title = "Supprimer définitivement du serveur ?",
                    message = msg,
                    confirmLabel = "Supprimer définitivement",
                    danger = true,
                    onConfirm = {
                        activeModal = null
                        deleteFromServer(item)
                    },
                    onDismiss = { activeModal = null },
                )
            }

            is ActiveModal.ConfirmRemoveDownload -> {
                val item = modal.item
                JellyConfirmDialog(
                    title = "Supprimer le téléchargement ?",
                    message = "${item.title} restera disponible sur votre serveur.",
                    confirmLabel = "Supprimer",
                    danger = true,
                    onConfirm = {
                        activeModal = null
                        removeDownload(item)
                    },
                    onDismiss = { activeModal = null },
                )
            }

            is ActiveModal.ConfirmLogout -> JellyConfirmDialog(
                title = "Se déconnecter de Jellyfin ?",
                message = "La lecture s’arrête. Vos téléchargements seront de nouveau accessibles après reconnexion au même compte.",
                confirmLabel = "Se déconnecter",
                danger = true,
                onConfirm = {
                    activeModal = null
                    performLogout()
                },
                onDismiss = { activeModal = null },
            )

            null -> Unit
        }
    }

    // -------------------------------------------------------------------------
    // Navigation & Login
    // -------------------------------------------------------------------------

    private fun handleBack() {
        if (activeModal != null) {
            activeModal = null
            return
        }
        if (currentScreen == null || history.isEmpty()) {
            moveTaskToBack(true)
            return
        }
        val prev = history.removeAt(history.size - 1)
        currentScreen = prev
        if (prev.kind == "offline") loadOffline(prev)
        else if (isCatalog(prev) && !prev.loaded && !prev.loading && !(prev.kind == "search" && prev.term.isEmpty())) {
            loadCatalog(prev)
        }
    }

    private fun navigateRoot(next: ScreenState) {
        history.clear()
        currentScreen = next
        ensureLoaded(next)
    }

    private fun openScreen(next: ScreenState) {
        currentScreen?.let { history.add(it) }
        currentScreen = next
        if (next.kind == "player") {
            player?.sendCustomCommand(PlaybackFavorites.REFRESH, Bundle.EMPTY)
            syncPlaybackSnapshot()
        } else {
            ensureLoaded(next)
        }
    }

    private fun ensureLoaded(s: ScreenState) {
        when (s.kind) {
            "offline" -> loadOffline(s)
            "library", "detail" -> if (!s.loaded && !s.loading) loadCatalog(s)
            "search" -> if (!s.loaded && !s.loading && s.term.isNotEmpty()) loadCatalog(s)
        }
    }

    private fun readStartupTile(): Int {
        val tile = Jellyfin.prefs(this).getInt("startup-tile", DEFAULT_TILE)
        return if (tile in TILES.indices) tile else DEFAULT_TILE
    }

    private fun libraryHome(): ScreenState = ScreenState("library").apply {
        filter = TILE_FILTERS[readStartupTile()]
    }

    private fun performLogin(address: String, username: String, password: String) {
        loginConnecting = true
        loginError = false
        loginMessage = "Connexion à Jellyfin…"
        async(
            work,
            { Jellyfin.login(this, address, username, password) },
            { session ->
                loginConnecting = false
                api = session
                downloads = Downloads(this, session)
                rightsKnown = false
                rightsPending = false
                val home = libraryHome()
                navigateRoot(home)
                refreshRights()
            },
            { err ->
                loginConnecting = false
                loginError = true
                loginMessage = errorText(err)
            },
        )
    }

    private fun performLogout() {
        val session = api ?: return
        player?.let { p ->
            setTimer(0)
            p.stop()
            p.clearMediaItems()
        }
        Jellyfin.clear(this)
        homePlayPending = false
        artworkRepo.clear()
        downloadingIds.clear()
        deletingIds.clear()
        deletedIds.clear()
        localDownloadIds.clear()
        starredOverrides.clear()
        history.clear()
        api = null
        downloads = null
        currentScreen = null
        rightsKnown = false
        rightsPending = false
        loginMessage = "Sur Internet, utilisez l’adresse HTTPS de votre serveur."
        loginError = false
        work.execute { session.logout() }
    }

    // -------------------------------------------------------------------------
    // Catalog, Sorting, Search & Offline
    // -------------------------------------------------------------------------

    private fun savedLibraryOrder(filter: String): ListOrder {
        val prefs = Jellyfin.prefs(this)
        val fallback = if (filter == "recent") ListOrder.RECENT else ListOrder.NAME
        return try {
            ListOrder(
                ListOrder.Key.valueOf(prefs.getString("sort-key:$filter", fallback.key.name) ?: fallback.key.name),
                prefs.getBoolean("sort-descending:$filter", fallback.descending),
                prefs.getLong("sort-seed:$filter", 0L),
            )
        } catch (_: IllegalArgumentException) {
            fallback
        }
    }

    private fun resolveOrder(s: ScreenState): ListOrder {
        s.order?.let { return it }
        val resolved = when {
            s.kind == "library" -> savedLibraryOrder(s.filter)
            s.kind == "detail" && s.item?.type != "MusicArtist" -> ListOrder.ORIGINAL
            else -> ListOrder.NAME
        }
        s.order = resolved
        return resolved
    }

    private fun chooseSortOrder(s: ScreenState, key: ListOrder.Key) {
        val next = resolveOrder(s).choose(key)
        s.order = next
        if (s.kind == "library") {
            Jellyfin.prefs(this).edit()
                .putString("sort-key:${s.filter}", next.key.name)
                .putBoolean("sort-descending:${s.filter}", next.descending)
                .putLong("sort-seed:${s.filter}", next.seed)
                .apply()
        }
        resetScreen(s)
        if (s.kind == "offline") loadOffline(s)
        else if (!(s.kind == "search" && s.term.isEmpty())) loadCatalog(s)
    }

    private fun onSearchTermChanged(s: ScreenState, raw: String) {
        s.term = raw
        searchTask?.let { main.removeCallbacks(it) }
        val trimmed = raw.trim()
        resetScreen(s)
        if (trimmed.isEmpty()) return
        val task = Runnable {
            if (currentScreen === s && s.term.trim().isNotEmpty()) {
                loadCatalog(s)
            }
        }
        searchTask = task
        main.postDelayed(task, 320)
    }

    private fun resetScreen(s: ScreenState) {
        s.generation++
        s.loading = false
        s.loaded = false
        s.more = false
        s.error = null
        s.entries.clear()
        s.shuffled = null
        s.offset = 0
    }

    private fun fetchPage(
        server: Jellyfin,
        s: ScreenState,
        start: Int,
        limit: Int,
        term: String,
        filter: String,
        order: ListOrder,
    ): Jellyfin.Page {
        return when (s.kind) {
            "detail" -> {
                val target = s.item!!
                when (target.type) {
                    "Playlist" -> if (order.key == ListOrder.Key.ORIGINAL) {
                        server.playlist(target.id, start, limit)
                    } else {
                        server.sortedPlaylist(target.id, order)
                    }
                    "MusicArtist" -> server.items("MusicAlbum", "", "", target.id, false, order, start, limit)
                    else -> server.items("Audio", "", target.id, "", false, order, start, limit)
                }
            }
            "search" -> server.items("MusicAlbum,MusicArtist,Audio", term, "", "", false, order, start, limit)
            else -> {
                val type = when (filter) {
                    "favorites" -> "MusicAlbum,MusicArtist,Audio"
                    "recent" -> "MusicAlbum"
                    else -> filter
                }
                server.items(type, "", "", "", filter == "favorites", order, start, limit)
            }
        }
    }

    private fun loadCatalog(s: ScreenState) {
        val server = api ?: return
        if (s.loading) return
        if (s.shuffled != null) {
            appendShuffledPage(s)
            return
        }
        val generation = s.generation
        val start = s.offset
        val filter = s.filter
        val term = s.term.trim()
        val order = resolveOrder(s)
        s.loading = true
        s.error = null

        async(
            work,
            { fetchPage(server, s, start, PAGE, term, filter, order) },
            { page ->
                if (generation != s.generation) return@async
                s.loading = false
                s.loaded = true
                if (order.key == ListOrder.Key.RANDOM) {
                    s.shuffled = page.items
                    appendShuffledPage(s)
                } else {
                    s.more = page.more
                    s.offset = page.next
                    for (item in page.items) {
                        if (!deletedIds.contains(item.id)) {
                            s.entries.add(item)
                            refreshLocalBadge(item)
                        }
                    }
                }
            },
            { err ->
                if (generation != s.generation) return@async
                s.loading = false
                s.loaded = true
                s.error = errorText(err)
            },
        )
    }

    private fun appendShuffledPage(s: ScreenState) {
        val all = s.shuffled ?: return
        val end = minOf(all.size, s.offset + PAGE)
        for (i in s.offset until end) {
            val item = all[i]
            if (!deletedIds.contains(item.id)) {
                s.entries.add(item)
                refreshLocalBadge(item)
            }
        }
        s.offset = end
        s.more = end < all.size
    }

    private fun loadOffline(s: ScreenState) {
        val store = downloads ?: return
        val generation = ++s.generation
        val order = resolveOrder(s)
        s.loading = true
        async(
            work,
            {
                val entries = store.all()
                order.sort(entries)
                entries
            },
            { entries ->
                if (downloads !== store || generation != s.generation) return@async
                s.entries.clear()
                s.entries.addAll(entries)
                entries.forEach { localDownloadIds[it.id] = true }
                s.loading = false
                s.loaded = true
            },
            { err ->
                if (generation == s.generation) {
                    s.loading = false
                    toast(errorText(err))
                }
            },
        )
    }

    private fun refreshLocalBadge(item: Jellyfin.Item) {
        val store = downloads ?: return
        if (item.audio()) {
            if (store.has(item.id)) localDownloadIds[item.id] = true
            else localDownloadIds.remove(item.id)
        }
    }

    // -------------------------------------------------------------------------
    // Item Actions: Play, Favorite, Download, Delete
    // -------------------------------------------------------------------------

    private fun onCatalogItemClicked(s: ScreenState, item: Jellyfin.Item) {
        if (!item.audio()) {
            openScreen(ScreenState("detail", item))
            return
        }
        val source = s.shuffled ?: s.entries
        val tracks = source.filter { it.audio() && !deletedIds.contains(it.id) }
        val pos = tracks.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        play(tracks, pos, random = false, offline = s.kind == "offline")
    }

    private fun toggleCatalogFavorite(s: ScreenState, item: Jellyfin.Item) {
        val server = api ?: return
        val currentlyStarred = starredOverrides[item.id] ?: item.starred
        val nextState = !currentlyStarred
        starredOverrides[item.id] = nextState
        async(
            work,
            {
                server.favorite(item, nextState)
                nextState
            },
            { result ->
                item.starred = result
                starredOverrides[item.id] = result
                if (player?.currentMediaItem?.mediaId == item.id) {
                    player?.sendCustomCommand(PlaybackFavorites.REFRESH, Bundle.EMPTY)
                }
                if (currentScreen === s && s.filter == "favorites" && !result) {
                    s.entries.removeAll { it.id == item.id }
                }
            },
            { err ->
                starredOverrides[item.id] = currentlyStarred
                toast(errorText(err))
            },
        )
    }

    private fun onCatalogDownloadClicked(s: ScreenState, item: Jellyfin.Item) {
        val store = downloads ?: return
        if (store.has(item.id)) {
            activeModal = ActiveModal.ConfirmRemoveDownload(item)
        } else if (!downloadingIds.containsKey(item.id)) {
            saveTracks(listOf(item), s)
        }
    }

    private fun allTracks(s: ScreenState, then: (List<Jellyfin.Item>) -> Unit) {
        val shuffled = s.shuffled
        if (shuffled != null) {
            then(shuffled.filter { !deletedIds.contains(it.id) })
            return
        }
        if (s.loaded && s.error == null && !s.more && !s.loading) {
            then(s.entries.toList())
            return
        }
        val server = api ?: return
        val order = resolveOrder(s)
        val generation = s.generation
        val term = s.term.trim()
        val filter = s.filter
        toast("Récupération des titres…")
        async(
            work,
            {
                val tracks = ArrayList<Jellyfin.Item>()
                var start = 0
                while (true) {
                    val page = fetchPage(server, s, start, 100, term, filter, order)
                    tracks.addAll(page.items)
                    if (!page.more || page.next <= start) break
                    start = page.next
                }
                tracks
            },
            { items ->
                if (api === server && currentScreen === s && s.generation == generation) {
                    then(items.filter { !deletedIds.contains(it.id) })
                }
            },
            { err -> toast(errorText(err)) },
        )
    }

    private fun saveTracks(tracks: List<Jellyfin.Item>, from: ScreenState?) {
        val server = api ?: return
        val store = downloads ?: return
        if (!server.downloadsAllowed) {
            toast("Ce compte Jellyfin ne peut pas télécharger de musique.")
            return
        }
        val destination = store.target()
        val pending = ArrayList<Jellyfin.Item>()
        var forbidden = 0
        for (i in tracks) {
            if (i.audio()) {
                if (!canDownloadTrack(i)) {
                    forbidden++
                    continue
                }
                if (!store.has(i.id) && !downloadingIds.containsKey(i.id)) {
                    downloadingIds[i.id] = true
                    pending.add(i)
                }
            }
        }
        if (pending.isEmpty()) {
            toast(
                if (forbidden > 0) "Aucun nouveau morceau autorisé au téléchargement."
                else "Aucun nouveau morceau à télécharger."
            )
            return
        }
        toast(if (pending.size == 1) "Téléchargement du morceau…" else "Téléchargement de ${pending.size} morceaux…")
        val skipped = forbidden
        saves.submit {
            var saved = 0
            var failure = ""
            var permitted = false
            try {
                permitted = server.currentDownloadRight()
                if (!permitted) failure = "Ce compte Jellyfin ne peut pas télécharger de musique."
            } catch (e: Exception) {
                failure = errorText(e)
            }
            for (i in pending) {
                try {
                    if (permitted) {
                        store.save(server, i, destination)
                        saved++
                    }
                } catch (e: Exception) {
                    failure = errorText(e)
                }
                main.post {
                    if (isDestroyed) return@post
                    if (api === server) {
                        downloadingIds.remove(i.id)
                        if (store.has(i.id)) localDownloadIds[i.id] = true
                        syncPlaybackSnapshot()
                        if (currentScreen?.kind == "offline") {
                            loadOffline(currentScreen!!)
                        }
                    }
                }
                if (permitted) store.saveArt(server, i)
                if (permitted) store.saveLyrics(server, i)
            }
            val resultMsg = if (failure.isEmpty()) {
                if (saved == 1) "Morceau disponible hors ligne." else "$saved morceaux disponibles hors ligne."
            } else {
                "$saved/${pending.size} enregistré(s). $failure"
            }
            main.post {
                if (!isDestroyed && api === server) {
                    toast(resultMsg + if (skipped > 0) " $skipped non autorisé(s)." else "")
                    refreshRights()
                    syncPlaybackSnapshot()
                }
            }
        }
    }

    private fun removeDownload(item: Jellyfin.Item) {
        val store = downloads ?: return
        async(
            saves,
            {
                store.remove(item.id)
                true
            },
            {
                if (downloads !== store) return@async
                localDownloadIds.remove(item.id)
                syncPlaybackSnapshot()
                if (currentScreen?.kind == "offline") {
                    loadOffline(currentScreen!!)
                }
            },
            { err -> toast(errorText(err)) },
        )
    }

    private fun deleteFromServer(item: Jellyfin.Item) {
        val server = api ?: return
        if (deletedIds.contains(item.id) || deletingIds.containsKey(item.id)) return
        deletingIds[item.id] = true
        async(
            work,
            {
                server.deleteAudio(item)
                true
            },
            {
                if (api !== server) return@async
                deletingIds.remove(item.id)
                deletedIds.add(item.id)
                player?.let { p ->
                    for (i in p.mediaItemCount - 1 downTo 0) {
                        if (item.id == p.getMediaItemAt(i).mediaId) {
                            p.removeMediaItem(i)
                        }
                    }
                }
                for (past in history) if (isCatalog(past)) resetScreen(past)
                currentScreen?.let { active ->
                    if (isCatalog(active)) {
                        resetScreen(active)
                        if (!(active.kind == "search" && active.term.isEmpty())) {
                            loadCatalog(active)
                        }
                    }
                }
                toast("Titre supprimé du serveur.")
            },
            { err ->
                if (api !== server) return@async
                deletingIds.remove(item.id)
                toast(errorText(err))
            },
        )
    }

    private fun isCatalog(s: ScreenState?): Boolean =
        s != null && (s.kind == "library" || s.kind == "detail" || s.kind == "search")

    // -------------------------------------------------------------------------
    // Playback & Queue
    // -------------------------------------------------------------------------

    private fun playFromHome() {
        val p = player
        if (p == null || MusicService.restoringQueue()) {
            homePlayPending = true
            return
        }
        if (p.mediaItemCount > 0) {
            resumePlayer()
            return
        }
        val server = api ?: return
        loadHomeQueue(server, ++playbackRequest, savedLibraryOrder("Audio"), 0, true)
    }

    private fun loadHomeQueue(server: Jellyfin, request: Long, order: ListOrder, start: Int, first: Boolean) {
        async(
            work,
            { server.items("Audio", "", "", "", false, order, start, if (first) PAGE else 150) },
            { page ->
                if (api !== server || playbackRequest != request) return@async
                val tracks = page.items.filter { !deletedIds.contains(it.id) }
                if (first && tracks.isEmpty()) {
                    if (page.more && page.next > start) loadHomeQueue(server, request, order, page.next, true)
                    else toast("Aucun morceau à lire.")
                    return@async
                }
                if (first && order.key == ListOrder.Key.RANDOM && tracks.size > PAGE) {
                    play(tracks.subList(0, PAGE), 0, random = false, offline = false)
                    appendHomeTracks(server, playbackRequest, tracks, PAGE)
                    return@async
                }
                if (first) play(tracks, 0, random = false, offline = false)
                else if (tracks.isNotEmpty()) player?.addMediaItems(toMedia(tracks, false))
                if (page.more && page.next > start) loadHomeQueue(server, request, order, page.next, false)
            },
            { err ->
                if (api === server && playbackRequest == request) {
                    toast(if (first) errorText(err) else "Impossible de charger la suite de la liste de lecture.")
                }
            },
        )
    }

    private fun appendHomeTracks(server: Jellyfin, request: Long, tracks: List<Jellyfin.Item>, offset: Int) {
        main.post {
            if (api !== server || playbackRequest != request || isDestroyed) return@post
            val end = minOf(offset + 150, tracks.size)
            val next = tracks.subList(offset, end).filter { !deletedIds.contains(it.id) }
            if (next.isNotEmpty()) player?.addMediaItems(toMedia(next, false))
            if (end < tracks.size) appendHomeTracks(server, request, tracks, end)
        }
    }

    private fun play(tracks: List<Jellyfin.Item>, position: Int, random: Boolean, offline: Boolean) {
        if (tracks.isEmpty()) {
            toast("Aucun morceau à lire.")
            return
        }
        val p = player
        if (p == null) {
            toast("Le lecteur démarre. Réessayez dans un instant.")
            return
        }
        if (MusicService.restoringQueue()) {
            val copy = ArrayList(tracks)
            pendingPlay = Runnable { play(copy, position, random, offline) }
            return
        }
        pendingPlay = null
        homePlayPending = false
        playbackRequest++
        val ordered = ArrayList(tracks)
        if (random) ordered.shuffle()
        val media = toMedia(ordered, offline)
        if (media.isEmpty()) return
        p.shuffleModeEnabled = false
        p.repeatMode = Player.REPEAT_MODE_OFF
        p.setMediaItems(media, minOf(position, media.size - 1), C.TIME_UNSET)
        p.prepare()
        p.play()
        syncPlaybackSnapshot()
        refreshQueueEntries()
    }

    private fun toMedia(tracks: List<Jellyfin.Item>, offline: Boolean): ArrayList<MediaItem> {
        val server = api ?: return ArrayList()
        val store = downloads ?: return ArrayList()
        val media = ArrayList<MediaItem>()
        for (item in tracks) {
            val entry = PlaybackTrack(item, offline).media(server, store, false)
            if (entry != null) media.add(entry)
        }
        return media
    }

    private fun togglePlayPause() {
        val p = player ?: return
        if (p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playerError == null) {
            p.pause()
        } else {
            resumePlayer()
        }
        syncPlaybackSnapshot()
    }

    private fun resumePlayer() {
        val p = player ?: return
        if (p.playbackState == Player.STATE_ENDED) {
            val first = p.currentTimeline.getFirstWindowIndex(p.shuffleModeEnabled)
            if (first != C.INDEX_UNSET) p.seekToDefaultPosition(first)
        }
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        p.play()
    }

    private fun currentTrack(): Jellyfin.Item? {
        val track = player?.let { PlaybackTrack.from(it.currentMediaItem) }
        return track?.item
    }

    private fun syncPlaybackSnapshot() {
        timerRemainingMs = MusicService.timerRemaining()

        val p = player ?: return
        if (homePlayPending && api != null && !MusicService.restoringQueue()) {
            homePlayPending = false
            if (currentScreen?.kind == "library") playFromHome()
        }
        if (pendingPlay != null && !MusicService.restoringQueue()) {
            val req = pendingPlay!!
            pendingPlay = null
            req.run()
        }

        val hasMedia = p.mediaItemCount > 0
        val currentMedia = if (hasMedia) p.currentMediaItem else null
        val item = currentTrack()
        val meta = p.mediaMetadata
        val playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playerError == null
        val pos = p.currentPosition.coerceAtLeast(0L)
        val dur = p.duration.coerceAtLeast(0L)

        val extras = p.sessionExtras
        val heartMatches = currentMedia != null && currentMedia.mediaId == extras.getString(PlaybackFavorites.TRACK)
        val heartStarred = heartMatches && extras.getBoolean(PlaybackFavorites.STARRED)
        val heartBusy = extras.getBoolean(PlaybackFavorites.BUSY)

        val store = downloads
        val server = api
        var dlVisible = false
        var dlLocal = false
        var dlBusy = false
        if (item != null && store != null && server != null) {
            dlLocal = store.has(item.id)
            dlBusy = downloadingIds.containsKey(item.id)
            if (dlLocal) localDownloadIds[item.id] = true
            if (dlLocal || dlBusy || (server.downloadsAllowed && canDownloadTrack(item))) {
                dlVisible = true
            } else {
                resolveDownloadRight(item)
            }
        }

        playerSnapshot = PlayerSnapshot(
            hasMedia = hasMedia,
            currentItem = item,
            title = meta.title?.toString() ?: item?.title.orEmpty(),
            artist = meta.artist?.toString() ?: item?.artist.orEmpty(),
            album = meta.albumTitle?.toString() ?: item?.album.orEmpty(),
            isPlaying = playing,
            positionMs = pos,
            durationMs = dur,
            shuffleEnabled = p.shuffleModeEnabled,
            repeatMode = p.repeatMode,
            heartReady = heartMatches,
            heartStarred = heartStarred,
            heartBusy = heartBusy,
            downloadVisible = dlVisible,
            downloadLocal = dlLocal,
            downloadBusy = dlBusy,
        )
    }

    private fun refreshQueueEntries() {
        val p = player
        if (p == null || p.mediaItemCount == 0) {
            queueEntries = emptyList()
            return
        }
        val timeline = p.currentTimeline
        val count = timeline.windowCount
        val active = p.currentMediaItemIndex
        val random = p.shuffleModeEnabled
        val repeat = p.repeatMode
        val walkRepeat = if (random && repeat == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF

        val list = ArrayList<QueueEntryUi>(count)
        var index = if (random) active else timeline.getFirstWindowIndex(false)
        var shown = 0
        while (index != C.INDEX_UNSET && shown < count) {
            val md = p.getMediaItemAt(index).mediaMetadata
            list.add(
                QueueEntryUi(
                    mediaIndex = index,
                    displayNumber = ++shown,
                    title = md.title?.toString() ?: "Titre",
                    artist = md.artist?.toString().orEmpty(),
                    isActive = index == active,
                    isBeforeCurrentInRandom = false,
                )
            )
            index = timeline.getNextWindowIndex(index, walkRepeat, random)
        }
        if (random && shown < count) {
            index = timeline.getFirstWindowIndex(true)
            while (index != C.INDEX_UNSET && index != active && shown < count) {
                val md = p.getMediaItemAt(index).mediaMetadata
                list.add(
                    QueueEntryUi(
                        mediaIndex = index,
                        displayNumber = ++shown,
                        title = md.title?.toString() ?: "Titre",
                        artist = md.artist?.toString().orEmpty(),
                        isActive = false,
                        isBeforeCurrentInRandom = true,
                    )
                )
                index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
            }
        }
        queueEntries = list
    }

    private fun togglePlayerHeart() {
        val p = player ?: return
        val current = p.currentMediaItem ?: return
        val extras = p.sessionExtras
        if (current.mediaId != extras.getString(PlaybackFavorites.TRACK) || extras.getBoolean(PlaybackFavorites.BUSY)) return
        val args = Bundle().apply { putString(PlaybackFavorites.TRACK, current.mediaId) }
        val cmd = if (extras.getBoolean(PlaybackFavorites.STARRED)) PlaybackFavorites.REMOVE else PlaybackFavorites.ADD
        p.sendCustomCommand(cmd, args)
    }

    private fun togglePlayerDownload() {
        val item = playerSnapshot.currentItem ?: return
        val store = downloads ?: return
        if (store.has(item.id)) {
            activeModal = ActiveModal.ConfirmRemoveDownload(item)
        } else if (!downloadingIds.containsKey(item.id)) {
            saveTracks(listOf(item), currentScreen)
        }
    }

    private fun canDownloadTrack(item: Jellyfin.Item): Boolean =
        item.canDownload || downloadRights[item.id] == true

    private fun resolveDownloadRight(item: Jellyfin.Item) {
        val server = api ?: return
        if (canDownloadTrack(item) || !server.downloadsAllowed ||
            !item.id.matches(Regex("(?i)([a-f0-9]{32}|[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12})")) ||
            !rightChecks.add(item.id)
        ) return
        async(
            work,
            { server.downloadRight(item.id) },
            { allowed ->
                rightChecks.remove(item.id)
                if (api !== server) return@async
                downloadRights[item.id] = allowed
                if (allowed) syncPlaybackSnapshot()
            },
            { rightChecks.remove(item.id) },
        )
    }

    // -------------------------------------------------------------------------
    // Lyrics
    // -------------------------------------------------------------------------

    private fun loadLyrics(s: ScreenState) {
        val server = api ?: return
        val store = downloads ?: return
        val item = currentTrack() ?: s.item ?: return
        val id = item.id
        s.lyricsLoading = true
        s.lyricsError = null
        async(
            work,
            {
                var lines: List<Jellyfin.Lyric>? = null
                try {
                    lines = server.lyrics(id)
                } catch (_: Exception) {
                }
                if (lines.isNullOrEmpty()) {
                    store.readLyrics(id)
                } else {
                    if (store.has(id)) store.saveLyrics(server, item)
                    lines
                }
            },
            { lines ->
                if (api !== server || currentScreen !== s) return@async
                s.lyricsLoading = false
                s.lyricLines.clear()
                s.lyricLines.addAll(lines)
                s.lyricsTimed = lines.isNotEmpty() && lines[0].timed()
            },
            { err ->
                if (api !== server || currentScreen !== s) return@async
                s.lyricsLoading = false
                s.lyricsError = errorText(err)
            },
        )
    }

    // -------------------------------------------------------------------------
    // Sleep Timer, Rights, Storage Folder
    // -------------------------------------------------------------------------

    private fun setTimer(minutes: Int) {
        val p = player ?: return
        val args = Bundle().apply { putInt("minutes", minutes) }
        val result = p.sendCustomCommand(MusicService.SLEEP_TIMER, args)
        result.addListener({
            if (isDestroyed) return@addListener
            try {
                if (result.get().resultCode != SessionResult.RESULT_SUCCESS) throw IllegalStateException()
                syncPlaybackSnapshot()
            } catch (_: Exception) {
                toast("La minuterie est indisponible.")
            }
        }, main::post)
    }

    private fun refreshRights() {
        val server = api ?: return
        if (rightsPending) return
        rightsPending = true
        async(
            work,
            { server.currentDownloadRight() },
            { allowed ->
                if (api !== server) return@async
                server.downloadsAllowed = allowed
                rightsKnown = true
                rightsPending = false
                settingsRevision++
                syncPlaybackSnapshot()
            },
            {
                if (api !== server) return@async
                rightsPending = false
                if (!rightsKnown) {
                    rightsKnown = true
                    settingsRevision++
                }
            },
        )
    }

    private fun pickFolder() {
        val server = api ?: return
        val store = downloads ?: return
        if (!server.downloadsAllowed) return
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            .addFlags(
                Downloads.ACCESS or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
        store.target()?.let { pick.putExtra(DocumentsContract.EXTRA_INITIAL_URI, it) }
        pickerAccount = store.account
        try {
            folderPicker.launch(pick)
        } catch (_: ActivityNotFoundException) {
            pickerAccount = null
            toast("Aucun sélecteur de dossier Android disponible.")
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    private fun <T> async(
        pool: ExecutorService,
        task: Callable<T>,
        success: Consumer<T>,
        fail: Consumer<Exception>,
    ) {
        pool.submit {
            try {
                val res = task.call()
                main.post { if (!isDestroyed) success.accept(res) }
            } catch (e: Exception) {
                main.post { if (!isDestroyed) fail.accept(e) }
            }
        }
    }

    companion object {
        private const val PAGE = 42
        private const val DEFAULT_TILE = 2
        private val TILES = arrayOf("Albums", "Artistes", "Titres", "Playlists", "Favoris", "Récents")
        private val TILE_FILTERS = arrayOf("MusicAlbum", "MusicArtist", "Audio", "Playlist", "favorites", "recent")

        private fun errorText(e: Exception): String = when {
            e is java.net.UnknownHostException -> "Serveur introuvable. Vérifiez son adresse ou votre réseau."
            e is java.net.SocketTimeoutException || e is java.net.ConnectException ->
                "Serveur inaccessible. Vérifiez votre connexion."
            e is javax.net.ssl.SSLException -> "Certificat HTTPS non valide ou connexion sécurisée impossible."
            e is IOException && e.message != null && !e.message!!.contains("://") && !e.message!!.contains("/data/") ->
                e.message!!
            else -> "La requête n’a pas abouti. Vérifiez le serveur Jellyfin et réessayez."
        }
    }
}
