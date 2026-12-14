package app.tune.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tune.data.Song
import app.tune.player.PlayerState
import app.tune.ui.components.EmptyState
import app.tune.ui.components.Icon
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SingleLine
import app.tune.ui.components.SoftButton
import app.tune.ui.components.SongRow
import app.tune.ui.components.pressable
import app.tune.ui.components.songCountLabel
import app.tune.ui.components.totalTimeLabel
import app.tune.ui.glass.LiquidIconButton
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.RoundedRectangle

@Composable
fun PlaylistDetailScreen(
    name: String,
    covers: List<String>,
    songs: List<Song>,
    isFavorites: Boolean,
    player: PlayerState,
    onBack: () -> Unit,
    onMore: () -> Unit,
    onAddSongs: () -> Unit,
    onPlay: (queue: List<Song>, index: Int, shuffle: Boolean) -> Unit,
    onSongMore: (Song) -> Unit
) {
    val colors = TuneTheme.colors
    ScrollScaffold(
        title = name,
        leading = { listBackdrop ->
            LiquidIconButton(onClick = onBack, backdrop = listBackdrop, contentDescription = "Назад") {
                Icon(Icons.Rounded.ArrowBackIosNew, null, tint = colors.label, size = 20.dp)
            }
        },
        actions = { listBackdrop ->
            if (!isFavorites) {
                LiquidIconButton(onClick = onAddSongs, backdrop = listBackdrop, contentDescription = "Добавить песни") {
                    Icon(Icons.Rounded.Add, null, tint = colors.label)
                }
                LiquidIconButton(onClick = onMore, backdrop = listBackdrop, contentDescription = "Ещё") {
                    Icon(Icons.Rounded.MoreHoriz, null, tint = colors.label)
                }
            }
        }
    ) {
        item(key = "header") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(230.dp)) {
                    if (isFavorites) FavoritesCover() else PlaylistCover(covers, name, 230.dp)
                }
                Spacer(Modifier.height(18.dp))
                SingleLine(
                    name,
                    TuneTheme.type.title2.copy(color = colors.label, textAlign = TextAlign.Center)
                )
                Spacer(Modifier.height(4.dp))
                SingleLine(
                    if (songs.isEmpty()) "Пусто" else "${songCountLabel(songs.size)} · ${totalTimeLabel(songs.sumOf { it.durationMs })}",
                    TuneTheme.type.subheadline.copy(color = colors.secondaryLabel)
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoftButton(
                        "Слушать",
                        Icons.Rounded.PlayArrow,
                        onClick = { onPlay(songs, 0, false) },
                        enabled = songs.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    )
                    SoftButton(
                        "Перемешать",
                        Icons.Rounded.Shuffle,
                        onClick = { onPlay(songs, 0, true) },
                        enabled = songs.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (songs.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.MusicNote,
                    title = if (isFavorites) "Нет избранных песен" else "Плейлист пуст",
                    message = if (isFavorites) "Нажмите на сердечко в плеере, чтобы песня появилась здесь"
                    else "Добавьте песни из медиатеки"
                )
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

        if (!isFavorites) {
            item(key = "add") { AddSongsRow(onAddSongs) }
        }
    }
}

@Composable
private fun AddSongsRow(onClick: () -> Unit) {
    val colors = TuneTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, pressedScale = 0.98f)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(50.dp)
                .clip(RoundedRectangle(8.dp))
                .background(colors.fill),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Add, null, tint = colors.accent, size = 26.dp)
        }
        Spacer(Modifier.width(14.dp))
        SingleLine("Добавить песни", TuneTheme.type.callout.copy(color = colors.accent))
    }
}
