package app.tune.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tune.data.PlaylistSummary
import app.tune.data.Song
import app.tune.player.PlayerState
import app.tune.recommend.Mixes
import app.tune.ui.components.GlassInputDialog
import app.tune.ui.components.GlassSheet
import app.tune.ui.components.Icon
import app.tune.ui.components.LocalWindowLayout
import app.tune.ui.components.SidePlayerSpace
import app.tune.ui.components.SidePlayerWidth
import app.tune.ui.components.SideRailSpace
import app.tune.ui.components.WindowLayout
import app.tune.ui.components.songCountLabel
import app.tune.ui.components.trackPlayback
import app.tune.ui.components.trackStatus
import app.tune.ui.glass.LiquidBottomTab
import app.tune.ui.glass.LiquidBottomTabs
import app.tune.ui.glass.LiquidSideRail
import app.tune.ui.glass.RailItem
import app.tune.ui.glass.LocalBackdropPreBlurred
import app.tune.ui.glass.glass
import app.tune.ui.player.MiniPlayer
import app.tune.ui.player.NowPlayingPanel
import app.tune.ui.player.NowPlayingScreen
import app.tune.ui.player.SoundContent
import app.tune.ui.screens.FAVORITES_ID
import app.tune.ui.screens.ForYouScreen
import app.tune.ui.screens.LibraryScreen
import app.tune.ui.screens.PlaylistDetailScreen
import app.tune.ui.screens.PlaylistsScreen
import app.tune.ui.screens.SearchScreen
import app.tune.ui.theme.TuneTheme
import app.tune.update.UpdateState
import app.tune.youtube.YouTubeTrack
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay

private const val TAB_LIBRARY = 0
private const val TAB_FOR_YOU = 1
private const val TAB_PLAYLISTS = 2
private const val TAB_SEARCH = 3

private val Tabs = listOf(
    RailItem("Медиатека", Icons.Rounded.LibraryMusic),
    RailItem("Для тебя", Icons.Rounded.AutoAwesome),
    RailItem("Плейлисты", Icons.AutoMirrored.Rounded.QueueMusic),
    RailItem("Поиск", Icons.Rounded.Search)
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
    val pendingShare by vm.pendingShare.collectAsStateWithLifecycle()
    val update by vm.updater.state.collectAsStateWithLifecycle()
    val recommendations by vm.recommender.state.collectAsStateWithLifecycle()
    val search by vm.search.state.collectAsStateWithLifecycle()
    val previewLoadingId by vm.preview.loadingId.collectAsStateWithLifecycle()
    // Keyed on the few values rows need, so the 4 Hz position updates do not redraw them.
    val previewId = player.nowPlaying?.previewVideoId
    val isPlaying = player.isPlaying
    val playbackOf = remember(previewLoadingId, previewId, isPlaying) {
        { videoId: String -> trackPlayback(videoId, previewLoadingId, previewId, isPlaying) }
    }
    val librarySourceIds = remember(songs) { songs.mapTo(HashSet()) { it.sourceId } }

    var tab by rememberSaveable { mutableIntStateOf(TAB_LIBRARY) }
    var openPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var playerExpanded by rememberSaveable { mutableStateOf(false) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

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
    LaunchedEffect(player.nowPlaying == null) {
        if (player.nowPlaying == null) playerExpanded = false
    }
    BackHandler(enabled = openPlaylistId != null && !playerExpanded) { openPlaylistId = null }

    // The tab bar watches this lambda with snapshotFlow, so it must read the state, not a copy.
    val selectedTab = remember { { tab } }
    val play: (List<Song>, Int, Boolean) -> Unit = { queue, index, shuffle ->
        if (queue.isNotEmpty()) vm.player.play(queue, index, shuffle)
    }
    val playSaved: (String) -> Unit = { videoId ->
        val index = songs.indexOfFirst { it.sourceId == videoId }
        if (index >= 0) play(songs, index, false)
    }
    val mixes = remember(songs) { Mixes.build(songs, System.currentTimeMillis()) }
    val stationCovers = remember(songs) {
        songs.sortedByDescending { it.playCount + if (it.isFavorite) 5 else 0 }.mapNotNull { it.artworkPath }.take(3)
    }
    val playlistIdeas = remember(songs, playlists) {
        Mixes.playlistIdeas(songs, playlists.map { it.playlist.name }, System.currentTimeMillis())
    }
    val showSongActions: (Song, Long?) -> Unit = { song, playlistId -> overlay = Overlay.SongActions(song, playlistId) }

    // contentBackdrop: what the tab bar and mini player refract.
    // sceneBackdrop: everything incl. the player, for sheets and toasts on top.
    // playerBackdrop: only the player's blurred cover; over the player, sheets sample it
    // instead of the whole scene, so its glass buttons are not re-rendered every frame.
    val contentBackdrop = rememberLayerBackdrop()
    val sceneBackdrop = rememberLayerBackdrop()
    val playerBackdrop = rememberLayerBackdrop()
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
    val overPlayer = playerExpanded && player.nowPlaying != null
    val overlayBackdrop = if (overPlayer) playerBackdrop else sceneBackdrop

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(sceneBackdrop)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(contentBackdrop)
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
                                onPlay = play,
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
                            onQueryChange = vm::setQuery,
                            onPlay = play,
                            onPlayStation = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                play(Mixes.station(songs, System.currentTimeMillis()), 0, false)
                            },
                            onSongMore = { showSongActions(it, null) },
                            onAddClick = { tab = TAB_SEARCH }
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
                            onAdd = { vm.convert(it.url) },
                            onHide = { vm.recommender.hide(it.videoId) },
                            onPlaySaved = playSaved,
                            onGoToSearch = { tab = TAB_SEARCH }
                        )
                        currentTab == TAB_PLAYLISTS -> PlaylistsScreen(
                            playlists = playlists,
                            favoritesCount = songs.count { it.isFavorite },
                            ideas = playlistIdeas,
                            onOpen = { openPlaylistId = it },
                            onCreate = { overlay = Overlay.NewPlaylist(emptyList()) },
                            onPlayIdea = { play(it.songs, 0, false) },
                            onSaveIdea = { idea ->
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                vm.createPlaylist(idea.title, idea.songs.map { it.id })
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
                            onConvert = { url ->
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                vm.convert(url)
                            },
                            onCancel = vm.converter::cancel,
                            onDismiss = vm.converter::dismiss,
                            onClearFinished = vm.converter::clearFinished,
                            onPlaySong = { songId ->
                                val index = songs.indexOfFirst { it.id == songId }
                                if (index >= 0) play(songs, index, false)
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
                    backdrop = contentBackdrop,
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
                        onMore = { currentSong?.let { showSongActions(it, null) } },
                        onSound = { overlay = Overlay.Sound },
                        previewStatus = previewId?.let { trackStatus(it, tasks, librarySourceIds) },
                        onAddPreview = { previewId?.let { vm.convert(YouTubeTrack.urlOf(it)) } },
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
                    selectedTab = selectedTab,
                    player = player,
                    backdrop = contentBackdrop,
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
                    onMore = { currentSong?.let { showSongActions(it, null) } },
                    onSound = { overlay = Overlay.Sound },
                    previewStatus = previewId?.let { trackStatus(it, tasks, librarySourceIds) },
                    onAddPreview = { previewId?.let { vm.convert(YouTubeTrack.urlOf(it)) } },
                    artBackdrop = playerBackdrop
                )
            }
        }

        CompositionLocalProvider(LocalBackdropPreBlurred provides overPlayer) {
            Overlays(
                overlay = overlay,
                songs = songs,
                playlists = playlists,
                vm = vm,
                backdrop = overlayBackdrop,
                onChange = { overlay = it },
                onToast = { toast = it },
                onPlaylistDeleted = { openPlaylistId = null }
            )

            GlassSheet(visible = update !is UpdateState.Idle, backdrop = overlayBackdrop, onDismiss = vm.updater::later) {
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
                enter = slideInVertically(spring(0.6f, Spring.StiffnessMedium)) { -it * 2 } + fadeIn(),
                exit = slideOutVertically { -it * 2 } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 8.dp)
            ) {
                Box(Modifier.glass(overlayBackdrop, tint = colors.card.copy(alpha = 0.7f))) {
                    ToastContent(toast.orEmpty())
                }
            }
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Bottom chrome: mini player + liquid tab bar
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun BottomChrome(
    selectedTab: () -> Int,
    player: PlayerState,
    backdrop: Backdrop,
    onTabSelected: (Int) -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TuneTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
    ) {
        AnimatedVisibility(
            visible = player.nowPlaying != null,
            enter = slideInVertically(spring(0.7f, Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            Column {
                MiniPlayer(
                    state = player,
                    modifier = Modifier.glass(backdrop),
                    onExpand = onExpandPlayer,
                    onTogglePlay = onTogglePlay,
                    onNext = onNext
                )
                Spacer(Modifier.height(10.dp))
            }
        }
        LiquidBottomTabs(
            selectedTabIndex = selectedTab,
            onTabSelected = onTabSelected,
            backdrop = backdrop,
            tabsCount = Tabs.size,
            modifier = Modifier.fillMaxWidth()
        ) {
            Tabs.forEachIndexed { index, item ->
                LiquidBottomTab(onClick = { onTabSelected(index) }) {
                    // Unselected tabs are grey; the glass layer repaints the selected one in the accent.
                    Icon(item.icon, item.title, tint = colors.secondaryLabel, size = 26.dp)
                    BasicText(
                        item.title,
                        style = TuneTheme.type.caption.copy(color = colors.secondaryLabel, fontSize = 10.sp)
                    )
                }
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
    backdrop: Backdrop,
    onTabSelected: (Int) -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            // Not the keyboard: the rail stays put while typing a search.
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        LiquidSideRail(
            items = Tabs,
            selectedIndex = selectedTab,
            backdrop = backdrop,
            onSelect = onTabSelected,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
        )
        AnimatedVisibility(
            visible = showMiniPlayer && player.nowPlaying != null,
            enter = slideInVertically(spring(0.7f, Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = SideRailSpace, end = 16.dp, bottom = 12.dp)
        ) {
            MiniPlayer(
                state = player,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .glass(backdrop),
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
    backdrop: Backdrop,
    onChange: (Overlay?) -> Unit,
    onToast: (String) -> Unit,
    onPlaylistDeleted: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val dismiss = { onChange(null) }
    // Keep the last sheet's content while it animates out.
    var lastSheet by remember { mutableStateOf<Overlay?>(null) }
    val isSheet = overlay != null && overlay !is Overlay.NewPlaylist &&
        overlay !is Overlay.RenamePlaylist && overlay !is Overlay.EditSong
    if (isSheet) lastSheet = overlay

    GlassSheet(visible = isSheet, backdrop = backdrop, onDismiss = dismiss) {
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
                    onRemoveFromPlaylist = {
                        sheet.playlistId?.let { vm.removeFromPlaylist(it, song.id) }
                        dismiss()
                    },
                    onDelete = { onChange(Overlay.ConfirmDeleteSong(song)) }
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
            Overlay.Sound -> SoundContent(vm.sound, backdrop)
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

    InputDialogs(overlay, vm, backdrop, onChange, onToast)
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
    backdrop: Backdrop,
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
        GlassInputDialog(
            visible = isDialog,
            backdrop = backdrop,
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
