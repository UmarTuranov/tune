package app.tune.widget

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.tune.MainActivity
import app.tune.R

private val Ground = Color(0xFF151517)
private val Tile = Color(0xFF2C2C2E)
private val Ink = Color.White
private val InkSoft = Color(0x99FFFFFF)

private val Small = DpSize(110.dp, 110.dp)
private val Wide = DpSize(250.dp, 110.dp)

/**------------------------------------------------------------------------------------------------
 * Widget
 *-----------------------------------------------------------------------------------------------*/

/**
 * The song that plays, with its cover and controls; with nothing queued, My wave in one tap.
 * Small: cover, play and the title. Wide: cover beside the title and all three controls.
 */
class TuneWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(Small, Wide))
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content(WidgetState.read(currentState<Preferences>())) }
    }
}

class TuneWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TuneWidget()
}

/**------------------------------------------------------------------------------------------------
 * Layout
 *-----------------------------------------------------------------------------------------------*/

@Composable
private fun Content(shown: WidgetState.Shown?) {
    val context = LocalContext.current
    val title = shown?.title ?: context.getString(R.string.wave_title)
    val subtitle = shown?.artist ?: context.getString(R.string.wave_subtitle)
    val isPlaying = shown?.isPlaying == true
    val wide = LocalSize.current.width >= Wide.width

    Box(
        GlanceModifier
            .fillMaxSize()
            .background(Ground)
            .cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp)
    ) {
        if (wide) {
            Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Artwork(shown?.artPath, size = (LocalSize.current.height - 28.dp).coerceIn(56.dp, 120.dp))
                Spacer(GlanceModifier.width(14.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Titles(title, subtitle)
                    Spacer(GlanceModifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (shown != null) {
                            ControlIcon(R.drawable.ic_widget_previous, "Предыдущая", actionRunCallback<PreviousAction>())
                            Spacer(GlanceModifier.width(6.dp))
                        }
                        PlayButton(isPlaying)
                        if (shown != null) {
                            Spacer(GlanceModifier.width(6.dp))
                            ControlIcon(R.drawable.ic_widget_next, "Следующая", actionRunCallback<NextAction>())
                        }
                    }
                }
            }
        } else {
            Column(GlanceModifier.fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Artwork(shown?.artPath, size = 52.dp)
                    Spacer(GlanceModifier.defaultWeight())
                    PlayButton(isPlaying)
                }
                Spacer(GlanceModifier.defaultWeight())
                Titles(title, subtitle)
            }
        }
    }
}

@Composable
private fun Titles(title: String, subtitle: String) {
    Text(title, maxLines = 1, style = TextStyle(color = ColorProvider(Ink), fontSize = 16.sp, fontWeight = FontWeight.Bold))
    Text(subtitle, maxLines = 1, style = TextStyle(color = ColorProvider(InkSoft), fontSize = 13.sp))
}

@Composable
private fun Artwork(path: String?, size: Dp) {
    val bitmap = remember(path) { path?.let { BitmapFactory.decodeFile(it) } }
    if (bitmap != null) {
        Image(
            ImageProvider(bitmap),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = GlanceModifier.size(size).cornerRadius(14.dp)
        )
    } else {
        Box(
            GlanceModifier.size(size).background(Tile).cornerRadius(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                ImageProvider(R.drawable.ic_notification),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(InkSoft)),
                modifier = GlanceModifier.size(size / 2)
            )
        }
    }
}

@Composable
private fun PlayButton(isPlaying: Boolean) {
    Box(
        GlanceModifier
            .size(44.dp)
            .background(Ink)
            .cornerRadius(22.dp)
            .clickable(actionRunCallback<PlayPauseAction>()),
        contentAlignment = Alignment.Center
    ) {
        Image(
            ImageProvider(if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play),
            contentDescription = if (isPlaying) "Пауза" else "Играть",
            colorFilter = ColorFilter.tint(ColorProvider(Color.Black)),
            modifier = GlanceModifier.size(24.dp)
        )
    }
}

@Composable
private fun ControlIcon(icon: Int, description: String, onClick: Action) {
    Box(
        GlanceModifier.size(40.dp).cornerRadius(20.dp).clickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            ImageProvider(icon),
            contentDescription = description,
            colorFilter = ColorFilter.tint(ColorProvider(Ink)),
            modifier = GlanceModifier.size(26.dp)
        )
    }
}
