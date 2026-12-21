package app.tune.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import app.tune.convert.ConversionTask
import app.tune.recommend.RecommendationsState
import app.tune.ui.components.TrackRow
import app.tune.ui.components.TrackSkeletonRow
import app.tune.ui.components.TrackStatus
import app.tune.ui.components.trackStatus
import app.tune.youtube.YouTubeTrack
import app.tune.ui.components.EmptyState
import app.tune.ui.components.LargeTitle
import app.tune.ui.components.PrimaryButton
import app.tune.ui.components.ScrollScaffold
import app.tune.ui.components.SingleLine
import app.tune.ui.components.SoftButton
import app.tune.ui.theme.TuneTheme

private const val SKELETON_ROWS = 7

/**------------------------------------------------------------------------------------------------
 * Screen
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun ForYouScreen(
    state: RecommendationsState,
    tasks: List<ConversionTask>,
    librarySourceIds: Set<String>,
    hasLibrary: Boolean,
    onAppear: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: (YouTubeTrack) -> Unit,
    onHide: (YouTubeTrack) -> Unit,
    onPlaySaved: (videoId: String) -> Unit,
    onGoToConverter: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) { onAppear() }
    val statuses = remember(state.items, tasks, librarySourceIds) {
        state.items.associate { it.videoId to trackStatus(it, tasks, librarySourceIds) }
    }
    val addable = state.items.filter { statuses[it.videoId] == TrackStatus.New }

    ScrollScaffold(title = "Для тебя") {
        item(key = "title") { LargeTitle("Для тебя") }

        when {
            !hasLibrary -> item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Подборка появится скоро",
                    message = "Добавьте пару песен, и Tune найдёт на YouTube похожие"
                ) {
                    PrimaryButton("Добавить по ссылке", onClick = onGoToConverter, modifier = Modifier.fillMaxWidth())
                }
            }
            state.items.isEmpty() && state.isLoading -> items(SKELETON_ROWS, key = { "skeleton-$it" }) { TrackSkeletonRow() }
            state.items.isEmpty() && state.error != null -> item(key = "error") {
                EmptyState(Icons.Rounded.WifiOff, "Не удалось загрузить", state.error) {
                    PrimaryButton("Повторить", onClick = onRefresh, modifier = Modifier.fillMaxWidth())
                }
            }
            else -> {
                item(key = "header") {
                    Header(
                        state = state,
                        canAddAll = addable.isNotEmpty(),
                        onAddAll = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            addable.forEach(onAdd)
                        },
                        onRefresh = onRefresh
                    )
                }
                itemsIndexed(state.items, key = { _, item -> item.videoId }) { index, item ->
                    val status = statuses[item.videoId] ?: TrackStatus.New
                    TrackRow(
                        item = item,
                        status = status,
                        showDivider = index != state.items.lastIndex,
                        onClick = {
                            when (status) {
                                TrackStatus.New, TrackStatus.Failed -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    onAdd(item)
                                }
                                TrackStatus.Saved -> onPlaySaved(item.videoId)
                                is TrackStatus.Converting -> Unit
                            }
                        },
                        modifier = Modifier.animateItem(),
                        onLongClick = { onHide(item) }
                    )
                }
                item(key = "hint") { HideHint() }
            }
        }
    }
}

@Composable
private fun Header(state: RecommendationsState, canAddAll: Boolean, onAddAll: () -> Unit, onRefresh: () -> Unit) {
    val colors = TuneTheme.colors
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (state.seeds.isNotEmpty()) {
            BasicText(
                "Похоже на: ${state.seeds.joinToString(", ")}",
                style = TuneTheme.type.subheadline.copy(color = colors.secondaryLabel),
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SoftButton(
                "Добавить всё",
                Icons.Rounded.DownloadForOffline,
                onClick = onAddAll,
                enabled = canAddAll,
                modifier = Modifier.weight(1f)
            )
            SoftButton(
                if (state.isLoading) "Подбираю…" else "Обновить",
                Icons.Rounded.Refresh,
                onClick = onRefresh,
                enabled = !state.isLoading,
                modifier = Modifier.weight(1f)
            )
        }
        if (state.error != null) {
            SingleLine(state.error, TuneTheme.type.footnote.copy(color = colors.red), Modifier.padding(start = 4.dp, bottom = 6.dp))
        }
    }
}

@Composable
private fun HideHint() {
    SingleLine(
        "Удерживайте песню, чтобы скрыть её из подборки",
        TuneTheme.type.footnote.copy(color = TuneTheme.colors.tertiaryLabel),
        Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
    )
}
