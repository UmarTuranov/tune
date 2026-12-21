package app.tune.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tune.data.PlaylistSummary
import app.tune.recommend.Mix
import app.tune.ui.components.Artwork
import app.tune.ui.components.Icon
import app.tune.ui.components.LargeTitle
import app.tune.ui.components.LocalWindowLayout
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SectionTitle
import app.tune.ui.components.SingleLine
import app.tune.ui.components.placeholderBrush
import app.tune.ui.components.pressable
import app.tune.ui.components.songCountLabel
import app.tune.ui.glass.LiquidIconButton
import app.tune.ui.theme.Graphite
import app.tune.ui.theme.GraphiteDeep
import app.tune.ui.theme.GraphiteLight
import app.tune.ui.theme.TuneTheme
import com.kyant.shapes.RoundedRectangle

/** Smart playlist built from songs marked with a heart. */
const val FAVORITES_ID = -1L

private sealed interface Tile {
    data object Create : Tile
    data class Favorites(val count: Int) : Tile
    data class Item(val summary: PlaylistSummary) : Tile
}

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistSummary>,
    favoritesCount: Int,
    ideas: List<Mix>,
    onOpen: (Long) -> Unit,
    onCreate: () -> Unit,
    onPlayIdea: (Mix) -> Unit,
    onSaveIdea: (Mix) -> Unit
) {
    val colors = TuneTheme.colors
    val tiles = buildList {
        add(Tile.Create)
        add(Tile.Favorites(favoritesCount))
        playlists.forEach { add(Tile.Item(it)) }
    }

    val columns = LocalWindowLayout.current.playlistColumns

    ScrollScaffold(
        title = "Плейлисты",
        actions = { listBackdrop ->
            LiquidIconButton(onClick = onCreate, backdrop = listBackdrop, contentDescription = "Новый плейлист") {
                Icon(Icons.Rounded.Add, null, tint = colors.accent)
            }
        }
    ) {
        item(key = "title") { LargeTitle("Плейлисты") }

        items(tiles.chunked(columns), key = { row -> row.joinToString { it.key() } }) { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                row.forEach { tile ->
                    Box(Modifier.weight(1f)) {
                        when (tile) {
                            Tile.Create -> CreateTile(onCreate)
                            is Tile.Favorites -> PlaylistTile(
                                name = "Избранное",
                                subtitle = songCountLabel(tile.count),
                                onClick = { onOpen(FAVORITES_ID) }
                            ) { FavoritesCover() }
                            is Tile.Item -> PlaylistTile(
                                name = tile.summary.playlist.name,
                                subtitle = songCountLabel(tile.summary.songCount),
                                onClick = { onOpen(tile.summary.playlist.id) }
                            ) { size -> PlaylistCover(tile.summary.covers, tile.summary.playlist.name, size) }
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        if (ideas.isNotEmpty()) {
            item(key = "ideas-title") { SectionTitle("Можно создать") }
            if (columns > 2) {
                // Wide screens: the same grid as the playlists, so the row is not half empty.
                items(ideas.chunked(columns), key = { row -> row.joinToString { it.key } }) { row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        row.forEach { idea ->
                            MixCard(
                                idea,
                                onClick = { onPlayIdea(idea) },
                                action = { MixButton(play = false) { onSaveIdea(idea) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                item(key = "ideas") {
                    MixShelf(
                        mixes = ideas,
                        onClick = onPlayIdea,
                        action = { idea -> MixButton(play = false) { onSaveIdea(idea) } }
                    )
                }
            }
        }
    }
}

private fun Tile.key(): String = when (this) {
    Tile.Create -> "create"
    is Tile.Favorites -> "favorites"
    is Tile.Item -> "p${summary.playlist.id}"
}

/**------------------------------------------------------------------------------------------------
 * Tiles
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun PlaylistTile(
    name: String,
    subtitle: String,
    onClick: () -> Unit,
    cover: @Composable (Dp) -> Unit
) {
    val colors = TuneTheme.colors
    Column(Modifier.pressable(onClick = onClick)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) { cover(maxWidth) }
        Spacer(Modifier.height(8.dp))
        SingleLine(name, TuneTheme.type.subheadline.copy(color = colors.label))
        SingleLine(subtitle, TuneTheme.type.footnote.copy(color = colors.secondaryLabel))
    }
}

@Composable
private fun CreateTile(onClick: () -> Unit) {
    val colors = TuneTheme.colors
    Column(Modifier.pressable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedRectangle(14.dp))
                .background(colors.fill)
                .border(1.dp, colors.separator, RoundedRectangle(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Add, null, tint = colors.accent, size = 44.dp)
        }
        Spacer(Modifier.height(8.dp))
        SingleLine("Новый плейлист", TuneTheme.type.subheadline.copy(color = colors.accent))
        SingleLine(" ", TuneTheme.type.footnote)
    }
}

@Composable
fun FavoritesCover(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedRectangle(14.dp))
            .background(Brush.linearGradient(listOf(GraphiteLight, Graphite, GraphiteDeep))),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Favorite, null, tint = Color.White, size = 56.dp)
    }
}

/** Mosaic of the first four covers, or one cover, or a gradient for an empty playlist. */
@Composable
fun PlaylistCover(covers: List<String>, seed: String, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedRectangle(14.dp)
    when {
        covers.size >= 4 -> Column(
            modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
        ) {
            covers.take(4).chunked(2).forEach { pair ->
                Row(Modifier.weight(1f)) {
                    pair.forEach { path ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxSize()
                        ) { Artwork(path, seed, size / 2, corner = 0.dp) }
                    }
                }
            }
        }
        covers.isNotEmpty() -> Artwork(covers.first(), seed, size, modifier, corner = 14.dp)
        else -> Box(
            modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(placeholderBrush(seed)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = Color.White, size = 52.dp)
        }
    }
}
