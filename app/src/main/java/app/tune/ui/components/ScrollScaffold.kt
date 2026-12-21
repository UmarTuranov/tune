package app.tune.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.tune.ui.theme.TuneTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * List screen with an iOS large title that hands over to a small centered title
 * once it scrolls under the status bar, with a soft fade at the top edge.
 */
@Composable
fun ScrollScaffold(
    title: String,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    leading: (@Composable (Backdrop) -> Unit)? = null,
    actions: @Composable RowScope.(Backdrop) -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val colors = TuneTheme.colors
    val collapsed by remember {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 60 }
    }
    val titleAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(180), label = "title")
    // Like iOS, the edge effect only shows once content actually slides under the top bar.
    val scrolled by remember {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 4 }
    }
    val edgeAlpha by animateFloatAsState(if (scrolled) 1f else 0f, tween(260), label = "edge")
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomChrome = LocalWindowLayout.current.bottomChrome
    // Toolbar glass samples only the list, never itself.
    val listBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(modifier.fillMaxSize()) {
        // On wide screens the list keeps a readable width in the middle, yet scrolls from anywhere.
        val side = ((maxWidth - ContentMaxWidth) / 2).coerceAtLeast(0.dp)
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(
                start = side,
                end = side,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 52.dp,
                bottom = bottomChrome + navBottom
            ),
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(listBackdrop)
                .background(colors.background),
            content = content
        )

        ScrollEdgeEffect(
            backdrop = listBackdrop,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = edgeAlpha }
        )

        Box(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(56.dp)
        ) {
            SingleLine(
                title,
                TuneTheme.type.headline.copy(color = colors.label),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .graphicsLayer {
                        alpha = titleAlpha
                        translationY = (1f - titleAlpha) * 8.dp.toPx()
                    }
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = side)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leading?.invoke(listBackdrop)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { actions(listBackdrop) }
        }
    }
}
