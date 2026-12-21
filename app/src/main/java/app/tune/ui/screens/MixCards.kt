package app.tune.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tune.recommend.Mix
import app.tune.ui.components.Artwork
import app.tune.ui.components.Icon
import app.tune.ui.components.SingleLine
import app.tune.ui.components.placeholderBrush
import app.tune.ui.components.pressable
import app.tune.ui.components.songCountLabel
import app.tune.ui.theme.TuneTheme
import coil3.compose.AsyncImage
import com.kyant.shapes.RoundedRectangle

val MixCardWidth: Dp = 150.dp

/** Height of a shelf card: cover plus two lines of text. */
val MixCardHeight: Dp = MixCardWidth + 50.dp

/**------------------------------------------------------------------------------------------------
 * Station
 *-----------------------------------------------------------------------------------------------*/

/** One tap and the music plays: the whole library, mixed by what the user likes. */
@Composable
fun StationCard(
    covers: List<String>,
    songCount: Int,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 176.dp
) {
    val shape = RoundedRectangle(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .pressable(onClick = onPlay, pressedScale = 0.98f)
            .clip(shape)
            .background(placeholderBrush("station"))
    ) {
        covers.firstOrNull()?.let { cover ->
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp)
            )
        }
        // Blur needs Android 12; below it a darker veil keeps the text readable.
        val veil = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.35f else 0.6f
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(veil + 0.15f), Color.Black.copy(veil))))
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // A narrow card (the tablet row) gets smaller covers so the text keeps its room.
            val coverSize = if (maxWidth < 420.dp) 76.dp else 96.dp
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(start = 22.dp, end = 22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StationText(songCount, Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                CoverFan(covers, coverSize)
            }
        }
    }
}

@Composable
private fun StationText(songCount: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.GraphicEq, null, tint = Color.White.copy(alpha = 0.8f), size = 18.dp)
            Spacer(Modifier.width(6.dp))
            SingleLine(songCountLabel(songCount), TuneTheme.type.footnote.copy(color = Color.White.copy(0.8f)))
        }
        Spacer(Modifier.height(4.dp))
        SingleLine("Моя волна", TuneTheme.type.title2.copy(color = Color.White))
        BasicText(
            "Ваша музыка в новом порядке",
            style = TuneTheme.type.subheadline.copy(color = Color.White.copy(alpha = 0.8f)),
            maxLines = 2
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.PlayArrow, "Включить волну", tint = Color.Black, size = 28.dp)
        }
    }
}

/** Three covers fanned out like records pulled from a shelf. */
@Composable
private fun CoverFan(covers: List<String>, coverSize: Dp, modifier: Modifier = Modifier) {
    val fan = covers.take(3).reversed()
    val step = coverSize * 0.23f
    Box(modifier.size(width = coverSize + step * 2, height = coverSize + 16.dp)) {
        fan.forEachIndexed { index, cover ->
            val shift = fan.lastIndex - index
            Artwork(
                path = cover,
                seed = cover,
                size = coverSize,
                corner = 14.dp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = -step * shift)
                    .rotate(-6f * shift)
                    .shadow(10.dp, RoundedRectangle(14.dp))
            )
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Mix rows
 *-----------------------------------------------------------------------------------------------*/

/** Horizontal shelf of mixes; [action] draws the corner button (play or save). */
@Composable
fun MixShelf(
    mixes: List<Mix>,
    onClick: (Mix) -> Unit,
    action: @Composable (Mix) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(mixes, key = { it.key }) { mix ->
            MixCard(
                mix,
                onClick = { onClick(mix) },
                action = { action(mix) },
                modifier = Modifier
                    .width(MixCardWidth)
                    .animateItem()
            )
        }
    }
}

/** Same cell for both layouts: fixed width on a shelf, a share of the row in a grid. */
@Composable
fun MixCard(mix: Mix, onClick: () -> Unit, action: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val colors = TuneTheme.colors
    Column(modifier.pressable(onClick = onClick)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            PlaylistCover(mix.covers, mix.title, maxWidth)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) { action() }
        }
        Spacer(Modifier.height(8.dp))
        SingleLine(mix.title, TuneTheme.type.subheadline.copy(color = colors.label))
        SingleLine(mix.subtitle, TuneTheme.type.footnote.copy(color = colors.secondaryLabel))
    }
}

/** Round button in the corner of a mix cover. */
@Composable
fun MixButton(play: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White)
            .pressable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (play) Icons.Rounded.PlayArrow else Icons.Rounded.Add,
            if (play) "Слушать" else "Сохранить плейлист",
            tint = Color.Black,
            size = 22.dp
        )
    }
}
