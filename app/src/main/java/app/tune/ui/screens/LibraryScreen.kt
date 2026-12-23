package app.tune.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.tune.data.Song
import app.tune.player.PlayerState
import app.tune.recommend.Mix
import app.tune.storage.BackupNudge
import app.tune.ui.components.BadgeDot
import app.tune.ui.components.CircleButton
import app.tune.ui.components.EmptyState
import app.tune.ui.components.Icon
import app.tune.ui.components.LocalWindowLayout
import app.tune.ui.components.PrimaryButton
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SearchField
import app.tune.ui.components.SectionTitle
import app.tune.ui.components.SongRow
import app.tune.ui.components.pressable
import app.tune.ui.theme.TuneTheme

@Composable
fun LibraryScreen(
    songs: List<Song>,
    totalCount: Int,
    query: String,
    player: PlayerState,
    stationCovers: List<String>,
    mixes: List<Mix>,
    backupNudge: BackupNudge?,
    backupBehind: Boolean,
    onQueryChange: (String) -> Unit,
    onPlay: (queue: List<Song>, index: Int, shuffle: Boolean) -> Unit,
    onPlayStation: () -> Unit,
    onSongMore: (Song) -> Unit,
    onAddClick: () -> Unit,
    onMoreClick: () -> Unit,
    onBackup: (BackupNudge) -> Unit,
    onSnoozeBackup: (BackupNudge) -> Unit
) {
    val colors = TuneTheme.colors
    val isWide = LocalWindowLayout.current.isWide
    ScrollScaffold(
        title = "Медиатека",
        actions = {
            Box {
                CircleButton(
                    onClick = onMoreClick,
                    contentDescription = if (backupBehind) {
                        "Медиатека: резервную копию пора обновить"
                    } else {
                        "Медиатека: экспорт и резервная копия"
                    }
                ) {
                    Icon(Icons.Rounded.MoreHoriz, null, tint = colors.label)
                }
                BadgeDot(backupBehind)
            }
            Spacer(Modifier.width(8.dp))
            CircleButton(onClick = onAddClick, contentDescription = "Добавить музыку") {
                Icon(Icons.Rounded.Add, null, tint = colors.label)
            }
        }
    ) {

        if (totalCount == 0) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Здесь будет ваша музыка",
                    message = "Найдите песню во вкладке «Поиск» или нажмите «Поделиться» в YouTube и выберите Tune"
                ) {
                    PrimaryButton("Найти песню", onClick = onAddClick, modifier = Modifier.fillMaxWidth())
                }
            }
            return@ScrollScaffold
        }

        item(key = "search") {
            SearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Поиск в медиатеке",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp)
            )
        }

        if (query.isBlank() && backupNudge != null) {
            item(key = "backup") {
                BackupCard(
                    nudge = backupNudge,
                    onBackup = { onBackup(backupNudge) },
                    onSnooze = { onSnoozeBackup(backupNudge) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .animateItem()
                )
            }
        }

        if (query.isBlank()) {
            if (isWide && mixes.isNotEmpty()) {
                // Wide screens: the station and the mixes share one row instead of leaving gaps.
                item(key = "mixes-title") { SectionTitle("Слушать сейчас") }
                item(key = "station-row") {
                    Row(Modifier.fillMaxWidth()) {
                        StationCard(
                            covers = stationCovers,
                            songCount = totalCount,
                            onPlay = onPlayStation,
                            height = MixCardHeight,
                            modifier = Modifier
                                .padding(start = 16.dp)
                                .weight(0.42f)
                        )
                        Box(Modifier.weight(0.58f)) { Mixes(mixes, onPlay) }
                    }
                }
            } else {
                item(key = "station") {
                    StationCard(
                        covers = stationCovers,
                        songCount = totalCount,
                        onPlay = onPlayStation,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                if (mixes.isNotEmpty()) {
                    item(key = "mixes-title") { SectionTitle("Миксы") }
                    item(key = "mixes") { Mixes(mixes, onPlay) }
                }
            }
        }

        item(key = "songs-header") {
            SongsHeader(
                title = if (query.isBlank()) "Все песни" else "Найдено",
                count = songs.size,
                onPlay = { onPlay(songs, 0, false) },
                onShuffle = { onPlay(songs, 0, true) }
            )
        }

        if (songs.isEmpty()) {
            item(key = "nothing") {
                EmptyState(Icons.Rounded.Search, "Ничего не найдено", "Попробуйте другое название или артиста")
            }
        }

        itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
            SongRow(
                song = song,
                isCurrent = player.nowPlaying?.songId == song.id,
                isPlaying = player.isPlaying,
                onClick = { onPlay(songs, index, false) },
                onMore = { onSongMore(song) },
                showDivider = index != songs.lastIndex,
                modifier = Modifier.animateItem()
            )
        }

        item(key = "bottom") { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun Mixes(mixes: List<Mix>, onPlay: (List<Song>, Int, Boolean) -> Unit) {
    MixShelf(
        mixes = mixes,
        onClick = { onPlay(it.songs, 0, false) },
        action = { mix -> MixButton(play = true) { onPlay(mix.songs, 0, false) } }
    )
}

/** Section title with the song count and compact play and shuffle buttons on the right. */
@Composable
private fun SongsHeader(title: String, count: Int, onPlay: () -> Unit, onShuffle: () -> Unit) {
    val colors = TuneTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(title, style = TuneTheme.type.title3.copy(color = colors.label))
        Spacer(Modifier.width(8.dp))
        BasicText("$count", style = TuneTheme.type.title3.copy(color = colors.tertiaryLabel))
        Spacer(Modifier.weight(1f))
        if (count > 0) {
            HeaderButton(Icons.Rounded.Shuffle, "Перемешать", onShuffle)
            Spacer(Modifier.width(10.dp))
            HeaderButton(Icons.Rounded.PlayArrow, "Слушать по порядку", onPlay)
        }
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val colors = TuneTheme.colors
    Box(
        Modifier
            .size(38.dp)
            .pressable(onClick = onClick)
            .clip(CircleShape)
            .background(colors.fill),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = colors.accent, size = 22.dp)
    }
}
