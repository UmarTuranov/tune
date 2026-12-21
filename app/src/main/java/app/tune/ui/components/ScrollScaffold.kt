package app.tune.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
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

/**
 * List screen under a pinned header: the title on the left, actions on the right.
 * Once the list slides under the header, a hairline appears below it.
 * With [titleOnScroll] the title stays hidden until the screen's own header scrolls away.
 */
@Composable
fun ScrollScaffold(
    title: String,
    modifier: Modifier = Modifier,
    titleOnScroll: Boolean = false,
    state: LazyListState = rememberLazyListState(),
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    val colors = TuneTheme.colors
    val scrolled by remember {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 4 }
    }
    val pastHeader by remember {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 160 }
    }
    val lineAlpha by animateFloatAsState(if (scrolled) 1f else 0f, tween(200), label = "line")
    val titleAlpha by animateFloatAsState(
        if (!titleOnScroll || pastHeader) 1f else 0f,
        tween(200),
        label = "title"
    )
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomChrome = LocalWindowLayout.current.bottomChrome

    BoxWithConstraints(modifier.fillMaxSize()) {
        // On wide screens the list keeps a readable width in the middle, yet scrolls from anywhere.
        val side = ((maxWidth - ContentMaxWidth) / 2).coerceAtLeast(0.dp)
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(
                start = side,
                end = side,
                top = statusTop + HeaderHeight,
                bottom = bottomChrome + navBottom
            ),
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
            content = content
        )

        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(top = statusTop)
                    .height(HeaderHeight)
                    .padding(horizontal = side)
                    .padding(start = if (leading != null) 12.dp else 20.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(12.dp))
                }
                SingleLine(
                    title,
                    (if (leading != null) TuneTheme.type.headline else TuneTheme.type.title1)
                        .copy(color = colors.label),
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            alpha = titleAlpha
                            translationY = (1f - titleAlpha) * 6.dp.toPx()
                        }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
            }
            Hairline(Modifier.graphicsLayer { alpha = lineAlpha })
        }
    }
}

private val HeaderHeight = 64.dp
