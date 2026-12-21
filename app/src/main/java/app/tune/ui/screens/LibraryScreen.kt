package app.tune.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tune.data.Song
import app.tune.player.PlayerState
import app.tune.ui.components.EmptyState
import app.tune.ui.components.Icon
import app.tune.ui.components.LargeTitle
import app.tune.ui.components.PrimaryButton
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SearchField
import app.tune.ui.components.SingleLine
import app.tune.ui.components.SoftButton
import app.tune.ui.components.SongRow
import app.tune.ui.components.songCountLabel
import app.tune.ui.glass.LiquidIconButton
import app.tune.ui.theme.TuneTheme

@Composable
fun LibraryScreen(
    songs: List<Song>,
    totalCount: Int,
    query: String,
    player: PlayerState,
    onQueryChange: (String) -> Unit,
    onPlay: (queue: List<Song>, index: Int, shuffle: Boolean) -> Unit,
    onSongMore: (Song) -> Unit,
    onAddClick: () -> Unit
) {
    val colors = TuneTheme.colors
    ScrollScaffold(
        title = "Медиатека",
        actions = { listBackdrop ->
            LiquidIconButton(onClick = onAddClick, backdrop = listBackdrop, contentDescription = "Добавить музыку") {
                Icon(Icons.Rounded.Add, null, tint = colors.accent)
            }
        }
    ) {
        item(key = "title") { LargeTitle("Медиатека") }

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
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        item(key = "actions") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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

        item(key = "count") {
            SingleLine(
                if (query.isBlank()) songCountLabel(totalCount) else "Найдено: ${songs.size}",
                TuneTheme.type.footnote.copy(color = colors.secondaryLabel),
                modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 2.dp)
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
