package app.tune.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tune.analytics.Analytics
import app.tune.data.PlaylistSummary
import app.tune.data.Song
import app.tune.player.PlayerState
import app.tune.recommend.Mixes
import app.tune.share.backupFileName
import app.tune.share.shareAudioFile
import app.tune.share.shareYouTubeLink
import app.tune.storage.BackupNudge
import app.tune.storage.ExportState
import app.tune.storage.StorageReport
import app.tune.storage.formatBytes
import app.tune.ui.components.BottomSheet
import app.tune.ui.components.DockPadding
import app.tune.ui.components.FloatingDock
import app.tune.ui.components.InputDialog
import app.tune.ui.components.LocalWindowLayout
import app.tune.ui.components.NavItem
import app.tune.ui.components.SidePlayerSpace
import app.tune.ui.components.SidePlayerWidth
import app.tune.ui.components.SideRail
import app.tune.ui.components.SideRailSpace
import app.tune.ui.components.TabStrip
import app.tune.ui.components.TrackStatus
import app.tune.ui.components.WindowLayout
import app.tune.ui.components.songCountAccusative
import app.tune.ui.components.songCountLabel
import app.tune.ui.components.trackPlayback
import app.tune.ui.components.trackStatus
import app.tune.ui.player.MiniPlayer
import app.tune.ui.player.NowPlayingPanel
import app.tune.ui.player.NowPlayingScreen
import app.tune.ui.player.SleepTimerContent
import app.tune.ui.player.SoundContent
import app.tune.ui.player.sleepLabel
import app.tune.ui.screens.FAVORITES_ID
import app.tune.ui.screens.ForYouScreen
import app.tune.ui.screens.LibraryScreen
import app.tune.ui.screens.PlaylistDetailScreen
import app.tune.ui.screens.PlaylistsScreen
import app.tune.ui.screens.SearchScreen
import app.tune.ui.theme.TuneTheme
import app.tune.update.UpdateState
import app.tune.youtube.YouTubeTrack
import app.tune.youtube.openInYouTube
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAB_LIBRARY = 0
private const val TAB_FOR_YOU = 1
private const val TAB_PLAYLISTS = 2
private const val TAB_SEARCH = 3
private val TAB_NAMES = listOf("library", "for_you", "playlists", "search")

private val Tabs = listOf(
    NavItem("Медиатека", Icons.Rounded.LibraryMusic),
    NavItem("Для тебя", Icons.Rounded.AutoAwesome),
    NavItem("Плейлисты", Icons.AutoMirrored.Rounded.QueueMusic),
    NavItem("Поиск", Icons.Rounded.Search)
)

@Composable
fun TuneRoot(vm: MainViewModel) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = remember(maxWidth, maxHeight) { WindowLayout.of(maxWidth, maxHeight) }
        CompositionLocalProvider(LocalWindowLayout provides layout) { TuneContent(vm) }
    }
}

@Composable
private fun TuneContent(vm: MainViewModel) {
    val colors = TuneTheme.colors
    val haptic = LocalHapticFeedback.current

    val songs by vm.songs.collectAsStateWithLifecycle()
    val visibleSongs by vm.visibleSongs.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val tasks by vm.converter.tasks.collectAsStateWithLifecycle()
    val format by vm.format.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    val sleepMode by vm.sleepTimer.mode.collectAsStateWithLifecycle()
    val pendingShare by vm.pendingShare.collectAsStateWithLifecycle()
    val update by vm.updater.state.collectAsStateWithLifecycle()
    val recommendations by vm.recommender.state.collectAsStateWithLifecycle()
    val search by vm.search.state.collectAsStateWithLifecycle()
    val previewLoadingId by vm.preview.loadingId.collectAsStateWithLifecycle()
    // Keyed on the few values rows need, so the 4 Hz position updates do not redraw them.
    val previewId = player.nowPlaying?.previewVideoId
    val isPlaying = player.isPlaying
    val isBuffering = player.isBuffering
    val playbackOf = remember(previewLoadingId, previewId, isPlaying, isBuffering) {
        { videoId: String -> trackPlayback(videoId, previewLoadingId, previewId, isPlaying, isBuffering) }
    }
    val librarySourceIds = remember(songs) { songs.mapTo(HashSet()) { it.sourceId } }

    var tab by rememberSaveable { mutableIntStateOf(TAB_LIBRARY) }
    var openPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var playerExpanded by rememberSaveable { mutableStateOf(false) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    val showToast = { message: String -> toast = message }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME)) { uri ->
        uri?.let { vm.writeBackup(it, showToast) }
    }
    val backupNudge by vm.backupNudge.collectAsStateWithLifecycle()
    val backupBehind by vm.backupBehind.collectAsStateWithLifecycle()
    var dockCollapsed by remember { mutableStateOf(false) }
    val dockScroll = rememberDockScroll { dockCollapsed = it }
    // A new screen starts with the full dock.
    LaunchedEffect(tab, openPlaylistId) { dockCollapsed = false }

    LaunchedEffect(pendingShare) {
        if (pendingShare) {
            openPlaylistId = null
            playerExpanded = false
            tab = TAB_SEARCH
            vm.onShareShown()
        }
    }
    LaunchedEffect(Unit) { vm.preview.errors.collect { toast = it } }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(1800)
            toast = null
        }
    }
    val focusManager = LocalFocusManager.current
    // A search field keeps its keyboard up otherwise, right over the player.
    LaunchedEffect(playerExpanded) {
        if (playerExpanded) focusManager.clearFocus()
    }
    // A sheet would open under the keyboard.
    LaunchedEffect(overlay) {
        if (overlay != null) focusManager.clearFocus()
    }
    LaunchedEffect(player.nowPlaying == null) {
        if (player.nowPlaying == null) playerExpanded = false
    }
    BackHandler(enabled = openPlaylistId != null && !playerExpanded) { openPlaylistId = null }

    val screenName = when {
        playerExpanded -> "player"
        openPlaylistId == FAVORITES_ID -> "favorites"
        openPlaylistId != null -> "playlist"
        else -> TAB_NAMES[tab]
    }
    // Firebase drops a screen view sent before the activity resumes, so wait for it, and
    // count the screen again whenever the user comes back to the app.
    LifecycleResumeEffect(screenName) {
        Analytics.screen(screenName)
        onPauseOrDispose { }
    }
    LaunchedEffect(songs.size) { Analytics.librarySize(songs.size) }

    /** Plays a saved queue; [source] tells analytics which screen started it. */
    fun playFrom(source: String): (List<Song>, Int, Boolean) -> Unit = { queue, index, shuffle ->
        if (queue.isNotEmpty()) {
            Analytics.playSaved(source, queue.size, shuffle)
            vm.player.play(queue, index, shuffle)
        }
    }
    val playSaved: (String) -> Unit = { videoId ->
        val index = songs.indexOfFirst { it.sourceId == videoId }
        if (index >= 0) playFrom("saved_result")(songs, index, false)
    }
    val mixes = remember(songs) { Mixes.build(songs, System.currentTimeMillis()) }
    val stationCovers = remember(songs) {
        songs.sortedByDescending { it.playCount + if (it.isFavorite) 5 else 0 }.mapNotNull { it.artworkPath }.take(3)
    }
    val playlistIdeas = remember(songs, playlists) {
        Mixes.playlistIdeas(songs, playlists.map { it.playlist.name }, System.currentTimeMillis())
    }
    val showSongActions: (Song, Long?) -> Unit = { song, playlistId -> overlay = Overlay.SongActions(song, playlistId) }
    val showTrackActions: (YouTubeTrack, Boolean) -> Unit = { track, canHide ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        overlay = Overlay.TrackActions(track, canHide)
    }

    val layout = LocalWindowLayout.current
    val isWide = layout.isWide
    // Content clears the side rail, the side player, and the camera cutout of a phone lying sideways.
    val cutout = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val direction = LocalLayoutDirection.current
    val railInset = PaddingValues(
        start = cutout.calculateStartPadding(direction) + SideRailSpace,
        end = cutout.calculateEndPadding(direction) + if (layout.hasSidePlayer) SidePlayerSpace else 0.dp
    )
    val currentSong = songs.firstOrNull { it.id == player.nowPlaying?.songId }
    // "More" in the player: the saved song's actions, or the streamed song's while it plays unsaved.
    val showPlayerActions = {
        val playing = player.nowPlaying
        val previewId = playing?.previewVideoId
        when {
            currentSong != null -> showSongActions(currentSong, null)
            playing != null && previewId != null -> overlay = Overlay.TrackActions(
                YouTubeTrack(previewId, playing.title, playing.artist, durationMs = 0),
                canHide = false
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(dockScroll)
                    .background(colors.background)
                    .then(if (isWide) Modifier.padding(railInset) else Modifier)
            ) {
                AnimatedContent(
                    targetState = openPlaylistId to tab,
                    transitionSpec = {
                        val pushed = targetState.first != null && initialState.first == null
                        val popped = targetState.first == null && initialState.first != null
                        when {
                            pushed -> slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { it } togetherWith
                                slideOutHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { -it / 4 } + fadeOut()
                            popped -> slideInHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { -it / 4 } + fadeIn() togetherWith
                                slideOutHorizontally(spring(0.9f, Spring.StiffnessMediumLow)) { it }
                            else -> fadeIn(tween(220)) + scaleIn(initialScale = 0.98f) togetherWith fadeOut(tween(120))
                        }
                    },
                    label = "screens"
                ) { (playlistId, currentTab) ->
                    when {
                        playlistId != null -> {
                            val isFavorites = playlistId == FAVORITES_ID
                            val summary = playlists.firstOrNull { it.playlist.id == playlistId }
                            val playlistSongs by remember(playlistId) {
                                vm.playlistSongs(playlistId)
                            }.collectAsState(initial = emptyList())
                            val shown = if (isFavorites) songs.filter { it.isFavorite } else playlistSongs
                            PlaylistDetailScreen(
                                name = if (isFavorites) "Избранное" else summary?.playlist?.name.orEmpty(),
                                covers = summary?.covers.orEmpty(),
                                songs = shown,
                                isFavorites = isFavorites,
                                player = player,
                                onBack = { openPlaylistId = null },
                                onMore = { summary?.let { overlay = Overlay.PlaylistActions(playlistId, it.playlist.name) } },
                                onAddSongs = { overlay = Overlay.AddSongs(playlistId, shown.map { it.id }.toSet()) },
                                onPlay = playFrom(if (isFavorites) "favorites" else "playlist"),
                                onSongMore = { song -> showSongActions(song, playlistId.takeIf { !isFavorites }) }
                            )
                        }
                        currentTab == TAB_LIBRARY -> LibraryScreen(
                            songs = visibleSongs,
                            totalCount = songs.size,
                            query = query,
                            player = player,
                            stationCovers = stationCovers,
                            mixes = mixes,
                            backupNudge = backupNudge,
                            backupBehind = backupBehind != null,
                            onQueryChange = vm::setQuery,
                            onPlay = playFrom("library"),
                            onPlayStation = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                playFrom("wave")(Mixes.station(songs, System.currentTimeMillis()), 0, false)
                            },
                            onSongMore = { showSongActions(it, null) },
                            onAddClick = { tab = TAB_SEARCH },
                            onMoreClick = { overlay = Overlay.LibraryActions(songs.size, backupBehind) },
                            onBackup = { nudge ->
                                when (nudge) {
                                    is BackupNudge.FirstCopy -> overlay = Overlay.BackupTarget
                                    is BackupNudge.Outdated -> vm.updateBackup(
                                        onDone = showToast,
                                        onChoose = { overlay = Overlay.BackupTarget }
                                    )
                                }
                            },
                            onSnoozeBackup = vm::snoozeBackup
                        )
                        currentTab == TAB_FOR_YOU -> ForYouScreen(
                            state = recommendations,
                            tasks = tasks,
                            librarySourceIds = librarySourceIds,
                            hasLibrary = songs.isNotEmpty(),
                            onAppear = vm.recommender::refreshIfStale,
                            onRefresh = vm.recommender::refresh,
                            playbackOf = playbackOf,
                            onPreview = vm.preview::play,
                            onAdd = { vm.convert(it.url, via = "for_you") },
                            onTrackMore = { showTrackActions(it, true) },
                            onPlaySaved = playSaved,
                            onGoToSearch = { tab = TAB_SEARCH }
                        )
                        currentTab == TAB_PLAYLISTS -> PlaylistsScreen(
                            playlists = playlists,
                            favoritesCount = songs.count { it.isFavorite },
                            ideas = playlistIdeas,
                            onOpen = { openPlaylistId = it },
                            onCreate = { overlay = Overlay.NewPlaylist(emptyList()) },
                            onPlayIdea = { playFrom("playlist_idea")(it.songs, 0, false) },
                            onSaveIdea = { idea ->
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                vm.createPlaylist(idea.title, idea.songs.map { it.id }, fromIdea = true)
                                toast = "Плейлист «${idea.title}» создан"
                            }
                        )
                        else -> SearchScreen(
                            search = search,
                            tasks = tasks,
                            librarySourceIds = librarySourceIds,
                            playbackOf = playbackOf,
                            format = format,
                            onFormatChange = vm::setFormat,
                            onSearch = vm.search::search,
                            onClearSearch = vm.search::clear,
                            onPreview = vm.preview::play,
                            onTrackMore = { showTrackActions(it, false) },
                            onConvert = { url ->
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                vm.convert(url, via = if (search.results.any { it.url == url }) "search" else "link")
                            },
                            onCancel = vm.converter::cancel,
                            onDismiss = vm.converter::dismiss,
                            onClearFinished = vm.converter::clearFinished,
                            onPlaySong = { songId ->
                                val index = songs.indexOfFirst { it.id == songId }
                                if (index >= 0) playFrom("download")(songs, index, false)
                            },
                            onPlaySaved = playSaved,
                            onCheckUpdates = { vm.updater.check(force = true) { toast = it } }
                        )
                    }
                }
            }

            val onTabSelected = { index: Int ->
                if (index != tab) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                if (index != tab || openPlaylistId != null) openPlaylistId = null
                tab = index
            }
            if (isWide) {
                WideChrome(
                    selectedTab = tab,
                    player = player,
                    showMiniPlayer = !layout.hasSidePlayer,
                    onTabSelected = onTabSelected,
                    onExpandPlayer = { playerExpanded = true },
                    onTogglePlay = vm.player::togglePlay,
                    onNext = vm.player::next
                )
                if (layout.hasSidePlayer) {
                    NowPlayingPanel(
                        state = player,
                        isFavorite = currentSong?.isFavorite == true,
                        onExpand = { playerExpanded = true },
                        onTogglePlay = vm.player::togglePlay,
                        onNext = vm.player::next,
                        onPrevious = vm.player::previous,
                        onSeek = vm.player::seekTo,
                        onToggleShuffle = vm.player::toggleShuffle,
                        onCycleRepeat = vm.player::cycleRepeat,
                        onToggleFavorite = { currentSong?.let(vm::toggleFavorite) },
                        onMore = showPlayerActions,
                        onSound = { overlay = Overlay.Sound },
                        previewStatus = previewId?.let { trackStatus(it, tasks, librarySourceIds) },
                        onAddPreview = { previewId?.let { vm.convert(YouTubeTrack.urlOf(it), via = "player") } },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                            .padding(top = 12.dp, end = 12.dp, bottom = 12.dp)
                            .width(SidePlayerWidth)
                            .fillMaxHeight()
                    )
                }
            } else {
                BottomChrome(
                    selectedTab = tab,
                    player = player,
                    collapsed = dockCollapsed,
                    onTabSelected = onTabSelected,
                    onExpandPlayer = { playerExpanded = true },
                    onTogglePlay = vm.player::togglePlay,
                    onNext = vm.player::next,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            AnimatedVisibility(
                visible = playerExpanded && player.nowPlaying != null,
                enter = slideInVertically(spring(0.85f, Spring.StiffnessMediumLow)) { it },
                exit = slideOutVertically(spring(1f, Spring.StiffnessMedium)) { it }
            ) {
                NowPlayingScreen(
                    state = player,
                    isFavorite = currentSong?.isFavorite == true,
                    onDismiss = { playerExpanded = false },
                    onTogglePlay = vm.player::togglePlay,
                    onNext = vm.player::next,
                    onPrevious = vm.player::previous,
                    onSeek = vm.player::seekTo,
                    onToggleShuffle = vm.player::toggleShuffle,
                    onCycleRepeat = vm.player::cycleRepeat,
                    onToggleFavorite = { currentSong?.let(vm::toggleFavorite) },
                    onMore = showPlayerActions,
                    onSound = { overlay = Overlay.Sound },
                    sleepLabel = sleepLabel(sleepMode),
                    onSleepTimer = { overlay = Overlay.SleepTimer },
                    loadLyrics = { song, durationMs ->
                        vm.lyricsFor(song, durationMs.takeIf { it > 0 } ?: currentSong?.durationMs ?: 0)
                    },
                    previewStatus = previewId?.let { trackStatus(it, tasks, librarySourceIds) },
                    onAddPreview = { previewId?.let { vm.convert(YouTubeTrack.urlOf(it), via = "player") } }
                )
            }
        }

        Overlays(
            overlay = overlay,
            songs = songs,
            playlists = playlists,
            vm = vm,
            onChange = { overlay = it },
            onToast = showToast,
            onCreateBackup = { createBackup.launch(backupFileName()) },
            onPlaylistDeleted = { openPlaylistId = null }
        )

        BottomSheet(visible = update !is UpdateState.Idle, onDismiss = vm.updater::later) {
            UpdateContent(
                state = update,
                onUpdate = vm.updater::download,
                onInstall = vm.updater::install,
                onLater = vm.updater::later,
                onSkip = vm.updater::skip
            )
        }

        AnimatedVisibility(
            visible = toast != null,
            enter = slideInVertically(spring(0.7f, Spring.StiffnessMedium)) { -it * 2 } + fadeIn(),
            exit = slideOutVertically { -it * 2 } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 8.dp)
        ) {
            ToastContent(toast.orEmpty())
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Bottom chrome: mini player + tab bar
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun BottomChrome(
    selectedTab: Int,
    player: PlayerState,
    collapsed: Boolean,
    onTabSelected: (Int) -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val background = TuneTheme.colors.background
    // The list fades out well above the dock, so the dock stands on calm ground.
    Box(modifier.fillMaxWidth()) {
        Spacer(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .drawBehind {
                    drawRect(Brush.verticalGradient(0f to background.copy(alpha = 0f), 0.5f to background))
                }
                .navigationBarsPadding()
                .height(if (player.nowPlaying != null) 120.dp else 80.dp)
        )
        FloatingDock(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            AnimatedVisibility(
                visible = player.nowPlaying != null,
                enter = expandVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                MiniPlayer(
                    state = player,
                    modifier = Modifier.padding(bottom = DockPadding),
                    onExpand = onExpandPlayer,
                    onTogglePlay = onTogglePlay,
                    onNext = onNext,
                    docked = true
                )
            }
            TabStrip(items = Tabs, selectedIndex = selectedTab, onSelect = onTabSelected, collapsed = collapsed)
        }
    }
}

/**
 * Folds the dock while the list scrolls towards its end and unfolds it on the way back.
 * Only a deliberate run of scrolling flips it, so small corrections do not make it jitter.
 */
@Composable
private fun rememberDockScroll(onCollapsedChange: (Boolean) -> Unit): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { 24.dp.toPx() }
    val currentOnChange by rememberUpdatedState(onCollapsedChange)
    return remember(threshold) {
        object : NestedScrollConnection {
            private var run = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y == 0f) return Offset.Zero
                if (run != 0f && (run < 0f) != (consumed.y < 0f)) run = 0f
                run += consumed.y
                if (run < -threshold) currentOnChange(true)
                if (run > threshold) currentOnChange(false)
                return Offset.Zero
            }
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Wide chrome: side rail + floating mini player (when there is no side player)
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun WideChrome(
    selectedTab: Int,
    player: PlayerState,
    showMiniPlayer: Boolean,
    onTabSelected: (Int) -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        SideRail(
            items = Tabs,
            selectedIndex = selectedTab,
            onSelect = onTabSelected,
            modifier = Modifier
                .align(Alignment.CenterStart)
                // Not the keyboard: the rail stays put while typing a search.
                .windowInsetsPadding(
                    WindowInsets.systemBars.union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)
                )
                .padding(start = 16.dp)
        )
        AnimatedVisibility(
            visible = showMiniPlayer && player.nowPlaying != null,
            enter = slideInVertically(spring(0.8f, Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(start = SideRailSpace + 16.dp, end = 16.dp, bottom = 12.dp)
        ) {
            MiniPlayer(
                state = player,
                modifier = Modifier.widthIn(max = 560.dp),
                onExpand = onExpandPlayer,
                onTogglePlay = onTogglePlay,
                onNext = onNext
            )
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Sheets & dialogs
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun Overlays(
    overlay: Overlay?,
    songs: List<Song>,
    playlists: List<PlaylistSummary>,
    vm: MainViewModel,
    onChange: (Overlay?) -> Unit,
    onToast: (String) -> Unit,
    onCreateBackup: () -> Unit,
    onPlaylistDeleted: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val dismiss = { onChange(null) }
    val tasks by vm.converter.tasks.collectAsState()
    val librarySourceIds = remember(songs) { songs.mapTo(HashSet()) { it.sourceId } }
    val scope = rememberCoroutineScope()
    val exportState by vm.exporter.state.collectAsState()
    val sleepMode by vm.sleepTimer.mode.collectAsState()
    val backupRecord by vm.backupRecord.collectAsState()
    var exportQueue by remember { mutableStateOf<List<Song>>(emptyList()) }
    // Android 8 and 9 ask for storage access once; the songs wait for the answer.
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.exporter.export(exportQueue) else onToast("Без доступа к памяти не сохранить")
        exportQueue = emptyList()
    }
    val exportSongs = { list: List<Song> ->
        if (vm.exporter.needsPermission) {
            exportQueue = list
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            vm.exporter.export(list)
        }
    }
    LaunchedEffect(exportState) {
        when (val state = exportState) {
            is ExportState.Running ->
                if (state.done == 0) onToast("Сохраняю в «Музыку»: ${songCountLabel(state.total)}")
            is ExportState.Finished -> {
                onToast(exportMessage(state))
                vm.exporter.acknowledge()
            }
            ExportState.Idle -> Unit
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            vm.readBackup(it) { plan ->
                if (plan != null) onChange(Overlay.ConfirmRestore(plan)) else onToast("Это не резервная копия Tune")
            }
        }
    }
    val shareLink = { title: String, artist: String, videoId: String ->
        dismiss()
        Analytics.shareLink()
        shareYouTubeLink(context, title, artist, videoId)
    }
    val openTrackInYouTube = { videoId: String ->
        dismiss()
        Analytics.openInYouTube()
        if (!openInYouTube(context, videoId)) onToast("Не удалось открыть YouTube")
    }
    // Keep the last sheet's content while it animates out.
    var lastSheet by remember { mutableStateOf<Overlay?>(null) }
    val isSheet = overlay != null && overlay !is Overlay.NewPlaylist &&
        overlay !is Overlay.RenamePlaylist && overlay !is Overlay.EditSong
    if (isSheet) lastSheet = overlay

    BottomSheet(visible = isSheet, onDismiss = dismiss) {
        when (val sheet = lastSheet) {
            is Overlay.SongActions -> {
                val song = songs.firstOrNull { it.id == sheet.song.id } ?: sheet.song
                SongActionsContent(
                    overlay = sheet.copy(song = song),
                    onPlayNext = {
                        vm.player.playNext(song)
                        onToast("Сыграет следующей")
                        dismiss()
                    },
                    onAddToPlaylist = { onChange(Overlay.PickPlaylist(listOf(song.id))) },
                    onToggleFavorite = {
                        haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                        vm.toggleFavorite(song)
                        dismiss()
                    },
                    onEdit = { onChange(Overlay.EditSong(song)) },
                    onOpenInYouTube = { openTrackInYouTube(song.sourceId) },
                    onShareLink = { shareLink(song.title, song.artist, song.sourceId) },
                    onShareFile = {
                        dismiss()
                        Analytics.shareFile()
                        scope.launch {
                            if (!shareAudioFile(context, song)) onToast("Файл песни не найден")
                        }
                    },
                    onExport = {
                        dismiss()
                        exportSongs(listOf(song))
                    },
                    onRemoveFromPlaylist = {
                        sheet.playlistId?.let { vm.removeFromPlaylist(it, song.id) }
                        dismiss()
                    },
                    onDelete = { onChange(Overlay.ConfirmDeleteSong(song)) }
                )
            }
            is Overlay.LibraryActions -> LibraryActionsContent(
                overlay = sheet,
                onExportAll = {
                    dismiss()
                    exportSongs(songs)
                },
                onBackup = {
                    if (sheet.backup is BackupNudge.Outdated) {
                        dismiss()
                        vm.updateBackup(onDone = onToast, onChoose = { onChange(Overlay.BackupTarget) })
                    } else {
                        onChange(Overlay.BackupTarget)
                    }
                },
                onRestore = {
                    dismiss()
                    openBackup.launch(arrayOf(BACKUP_MIME, "text/plain", "application/octet-stream"))
                },
                onStorage = { onChange(Overlay.Storage) }
            )
            Overlay.BackupTarget -> BackupTargetContent(
                record = backupRecord,
                onFile = {
                    dismiss()
                    onCreateBackup()
                },
                onSend = {
                    dismiss()
                    vm.sendBackup()
                }
            )
            Overlay.SleepTimer -> SleepTimerContent(
                mode = sleepMode,
                onMinutes = { minutes ->
                    vm.sleepTimer.start(minutes)
                    dismiss()
                },
                onEndOfSong = {
                    vm.sleepTimer.stopAtEndOfSong()
                    dismiss()
                },
                onOff = {
                    vm.sleepTimer.cancel()
                    dismiss()
                }
            )
            Overlay.Storage -> {
                // Recounted on every opening: sizes change as songs come and go.
                val report by produceState<StorageReport?>(null) { value = vm.storageReport() }
                StorageContent(report) { chosen, bytes -> onChange(Overlay.ConfirmFreeSpace(chosen, bytes)) }
            }
            is Overlay.ConfirmFreeSpace -> ConfirmDeleteContent(
                title = "Удалить ${songCountAccusative(sheet.songs.size)}?",
                message = "Освободится ${formatBytes(sheet.bytes)}",
                actionText = "Удалить",
                onConfirm = {
                    haptic.performHapticFeedback(HapticFeedbackType.Reject)
                    vm.deleteAll(sheet.songs)
                    onToast("Освобождено ${formatBytes(sheet.bytes)}")
                    dismiss()
                },
                onCancel = { onChange(Overlay.Storage) }
            )
            is Overlay.ConfirmRestore -> ConfirmRestoreContent(
                plan = sheet.plan,
                onConfirm = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    vm.restore(sheet.plan)
                    onToast(if (sheet.plan.toDownload > 0) "Песни скачиваются во вкладке «Поиск»" else "Медиатека восстановлена")
                    dismiss()
                },
                onCancel = dismiss
            )
            is Overlay.TrackActions -> {
                val track = sheet.track
                TrackActionsContent(
                    overlay = sheet,
                    canSave = trackStatus(track.videoId, tasks, librarySourceIds) == TrackStatus.New,
                    onSave = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        vm.convert(track.url, via = "menu")
                        onToast("Сохраняется в медиатеку")
                        dismiss()
                    },
                    onOpenInYouTube = { openTrackInYouTube(track.videoId) },
                    onShareLink = { shareLink(track.title, track.artist, track.videoId) },
                    onHide = {
                        vm.recommender.hide(track.videoId)
                        dismiss()
                    }
                )
            }
            is Overlay.ConfirmDeleteSong -> ConfirmDeleteContent(
                title = "Удалить «${sheet.song.title}»?",
                message = "Файл удалится с телефона и из всех плейлистов",
                actionText = "Удалить песню",
                onConfirm = {
                    haptic.performHapticFeedback(HapticFeedbackType.Reject)
                    vm.delete(sheet.song)
                    dismiss()
                },
                onCancel = dismiss
            )
            is Overlay.PickPlaylist -> PickPlaylistContent(
                playlists = playlists,
                onNew = { onChange(Overlay.NewPlaylist(sheet.songIds)) },
                onPick = { summary ->
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    vm.addToPlaylist(summary.playlist.id, sheet.songIds)
                    onToast("Добавлено в «${summary.playlist.name}»")
                    dismiss()
                }
            )
            is Overlay.PlaylistActions -> PlaylistActionsContent(
                name = sheet.name,
                onRename = { onChange(Overlay.RenamePlaylist(sheet.id, sheet.name)) },
                onDelete = { onChange(Overlay.ConfirmDeletePlaylist(sheet.id, sheet.name)) }
            )
            is Overlay.ConfirmDeletePlaylist -> ConfirmDeleteContent(
                title = "Удалить плейлист «${sheet.name}»?",
                message = "Песни останутся в медиатеке",
                actionText = "Удалить плейлист",
                onConfirm = {
                    vm.deletePlaylist(sheet.id)
                    onPlaylistDeleted()
                    dismiss()
                },
                onCancel = dismiss
            )
            Overlay.Sound -> SoundContent(vm.sound)
            is Overlay.AddSongs -> AddSongsContent(songs, sheet.existing) { ids ->
                if (ids.isNotEmpty()) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    vm.addToPlaylist(sheet.playlistId, ids)
                }
                dismiss()
            }
            else -> Unit
        }
    }

    InputDialogs(overlay, vm, onChange, onToast)
}

private const val BACKUP_MIME = "application/json"

private fun exportMessage(state: ExportState.Finished): String = when {
    state.failed > 0 && state.saved == 0 && state.skipped == 0 -> "Не удалось сохранить в «Музыку»"
    state.failed > 0 -> "Сохранено: ${songCountLabel(state.saved)}, с ошибкой: ${state.failed}"
    state.saved == 0 -> "Уже есть в Music/Tune"
    else -> "Сохранено в Music/Tune: ${songCountLabel(state.saved)}"
}

private data class DialogSpec(
    val title: String,
    val message: String?,
    val initialValue: String,
    val confirmText: String,
    val secondField: Pair<String, String>? = null,
    val suggestions: List<String> = emptyList(),
    val onConfirm: (String, String?) -> Unit
)

@Composable
private fun InputDialogs(
    overlay: Overlay?,
    vm: MainViewModel,
    onChange: (Overlay?) -> Unit,
    onToast: (String) -> Unit
) {
    val dismiss = { onChange(null) }
    // Keep the last dialog alive while it animates out.
    var lastDialog by remember { mutableStateOf<Overlay?>(null) }
    val isDialog = overlay is Overlay.NewPlaylist || overlay is Overlay.RenamePlaylist || overlay is Overlay.EditSong
    if (isDialog) lastDialog = overlay

    val spec = when (val dialog = lastDialog) {
        is Overlay.NewPlaylist -> {
            val existing = vm.playlists.value.map { it.playlist.name }
            val now = System.currentTimeMillis()
            val ideas = Mixes.playlistIdeas(vm.songs.value, existing, now)
            DialogSpec(
                title = "Новый плейлист",
                message = "Придумайте название или выберите готовое",
                initialValue = "",
                confirmText = "Создать",
                suggestions = Mixes.nameIdeas(vm.songs.value, existing, now)
            ) { name, _ ->
                // A picked mix name brings its songs along, unless songs were already chosen.
                val songIds = dialog.songIds.ifEmpty {
                    ideas.firstOrNull { it.title == name.trim() }?.songs?.map { it.id }.orEmpty()
                }
                vm.createPlaylist(name, songIds)
                onToast(
                    when {
                        dialog.songIds.isNotEmpty() -> "Добавлено в «${name.trim()}»"
                        songIds.isNotEmpty() -> "Плейлист создан: ${songCountLabel(songIds.size)}"
                        else -> "Плейлист создан"
                    }
                )
            }
        }
        is Overlay.RenamePlaylist -> DialogSpec("Переименовать", null, dialog.name, "Готово") { name, _ ->
            vm.renamePlaylist(dialog.id, name)
        }
        is Overlay.EditSong -> DialogSpec(
            title = "Песня",
            message = "Название и артист",
            initialValue = dialog.song.title,
            confirmText = "Сохранить",
            secondField = "Артист" to dialog.song.artist
        ) { title, artist ->
            vm.rename(dialog.song, title, artist ?: dialog.song.artist)
            onToast("Сохранено")
        }
        else -> null
    } ?: return

    key(lastDialog) {
        InputDialog(
            visible = isDialog,
            title = spec.title,
            message = spec.message,
            initialValue = spec.initialValue,
            placeholder = "Название",
            confirmText = spec.confirmText,
            secondField = spec.secondField,
            suggestions = spec.suggestions,
            onConfirm = { first, second ->
                spec.onConfirm(first, second)
                dismiss()
            },
            onDismiss = dismiss
        )
    }
}
