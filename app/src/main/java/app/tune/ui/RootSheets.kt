package app.tune.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tune.BuildConfig
import app.tune.data.PlaylistSummary
import app.tune.data.Song
import app.tune.storage.BackupNudge
import app.tune.storage.BackupRecord
import app.tune.storage.RestorePlan
import app.tune.storage.StorageReport
import app.tune.storage.formatBytes
import app.tune.ui.components.Artwork
import app.tune.ui.components.EmptyState
import app.tune.ui.components.Icon
import app.tune.ui.components.PrimaryButton
import app.tune.ui.components.SelectableSongRow
import app.tune.ui.components.SheetAction
import app.tune.ui.components.SheetDivider
import app.tune.ui.components.SheetHeader
import app.tune.ui.components.SingleLine
import app.tune.ui.components.pressable
import app.tune.ui.components.songCountAccusative
import app.tune.ui.components.songCountLabel
import app.tune.ui.screens.PlaylistCover
import app.tune.ui.theme.TuneTheme
import app.tune.update.UpdateState
import app.tune.youtube.YouTubeTrack
import app.tune.youtube.isYouTubeVideoId
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything that can float above the screens. */
sealed interface Overlay {
    data class SongActions(val song: Song, val playlistId: Long?) : Overlay

    data class LibraryActions(val songCount: Int, val backup: BackupNudge?) : Overlay
    data object Storage : Overlay
    data class ConfirmFreeSpace(val songs: List<Song>, val bytes: Long) : Overlay
    data class ConfirmRestore(val plan: RestorePlan) : Overlay

    /** A YouTube song that is not saved: from search, "For you" or the player streaming it. */
    data class TrackActions(val track: YouTubeTrack, val canHide: Boolean) : Overlay
    data class PickPlaylist(val songIds: List<Long>) : Overlay
    data class NewPlaylist(val songIds: List<Long>) : Overlay
    data class RenamePlaylist(val id: Long, val name: String) : Overlay
    data class PlaylistActions(val id: Long, val name: String) : Overlay
    data class ConfirmDeletePlaylist(val id: Long, val name: String) : Overlay
    data class EditSong(val song: Song) : Overlay
    data class ConfirmDeleteSong(val song: Song) : Overlay
    data class AddSongs(val playlistId: Long, val existing: Set<Long>) : Overlay
    data object Sound : Overlay
    data object SleepTimer : Overlay
    data object BackupTarget : Overlay
}

/**------------------------------------------------------------------------------------------------
 * Song
 *-----------------------------------------------------------------------------------------------*/

/**------------------------------------------------------------------------------------------------
 * Library
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun LibraryActionsContent(
    overlay: Overlay.LibraryActions,
    onExportAll: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onStorage: () -> Unit
) {
    SheetHeader("Медиатека", songCountLabel(overlay.songCount))
    SheetDivider()
    if (overlay.songCount > 0) {
        SheetAction("Место на телефоне", Icons.Rounded.SdStorage, onStorage)
        SheetAction("Сохранить всё в «Музыку»", Icons.Rounded.SaveAlt, onExportAll)
        when (val nudge = overlay.backup) {
            is BackupNudge.Outdated -> SheetAction("Обновить резервную копию", Icons.Rounded.Backup, onBackup) {
                CountBadge("+${nudge.missing}")
            }
            is BackupNudge.FirstCopy -> SheetAction("Создать резервную копию", Icons.Rounded.Backup, onBackup) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(TuneTheme.colors.red))
            }
            null -> SheetAction("Создать резервную копию", Icons.Rounded.Backup, onBackup)
        }
    }
    SheetAction("Восстановить из копии", Icons.Rounded.Restore, onRestore)
}

/** How many songs wait for the backup, on the menu row that updates it. */
@Composable
private fun CountBadge(text: String) {
    val colors = TuneTheme.colors
    Box(
        Modifier
            .clip(Capsule())
            .background(colors.red)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        BasicText(text, style = TuneTheme.type.footnote.copy(color = Color.White, fontWeight = FontWeight.SemiBold))
    }
}

/** Where the backup goes: a file Tune can rewrite, or an app it is sent to. */
@Composable
fun BackupTargetContent(record: BackupRecord, onFile: () -> Unit, onSend: () -> Unit) {
    val colors = TuneTheme.colors
    SheetHeader(
        "Резервная копия",
        record.place?.let { "Сейчас: $it, ${backupDate(record.savedAt)}" }
            ?: "Плейлисты, названия и избранное в маленьком файле"
    )
    SheetDivider()
    SheetAction("Google Диск или телефон", Icons.Rounded.CloudUpload, onFile)
    SheetAction("Отправить в Telegram или почту", Icons.Rounded.Send, onSend)
    BasicText(
        "Файл на Диске или телефоне Tune обновит сам. В Telegram копия уйдёт новым сообщением, " +
            "например в «Избранное».",
        style = TuneTheme.type.footnote.copy(color = colors.secondaryLabel),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)
    )
}

private fun backupDate(at: Long): String =
    DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru"))
        .format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

@Composable
fun StorageContent(report: StorageReport?, onFree: (List<Song>, Long) -> Unit) {
    val colors = TuneTheme.colors
    val selected = remember { mutableStateListOf<Long>() }
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.5f

    SheetHeader(
        "Место на телефоне",
        report?.let { "Музыка: ${formatBytes(it.usedBytes)} · свободно ${formatBytes(it.freeBytes)}" } ?: "Считаю…"
    )
    if (report == null) return
    UsageBar(report, Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp))
    SheetDivider()
    if (report.stale.isEmpty()) {
        EmptyState(Icons.Rounded.CheckCircle, "Удалять нечего", "Все песни слушали в последний месяц или они в избранном")
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            SingleLine("Давно не слушали", TuneTheme.type.headline.copy(color = colors.label))
            SingleLine("Больше месяца, без избранного", TuneTheme.type.footnote.copy(color = colors.secondaryLabel))
        }
        val all = selected.size == report.stale.size
        BasicText(
            if (all) "Снять все" else "Выбрать все",
            style = TuneTheme.type.subheadline.copy(color = colors.accent, fontWeight = FontWeight.SemiBold),
            modifier = Modifier
                .pressable(onClick = {
                    selected.clear()
                    if (!all) selected.addAll(report.stale.map { it.song.id })
                })
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
    LazyColumn(Modifier.heightIn(max = maxHeight)) {
        items(report.stale, key = { it.song.id }) { (song, bytes) ->
            SelectableSongRow(song, selected = song.id in selected, detail = formatBytes(bytes)) {
                if (song.id in selected) selected.remove(song.id) else selected.add(song.id)
            }
        }
    }
    val chosen = report.stale.filter { it.song.id in selected }
    val chosenBytes = chosen.sumOf { it.bytes }
    AnimatedVisibility(
        visible = chosen.isNotEmpty(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        PrimaryButton(
            "Удалить ${songCountAccusative(chosen.size)} · ${formatBytes(chosenBytes)}",
            onClick = { onFree(chosen.map { it.song }, chosenBytes) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp)
        )
    }
}

/** The disk as a bar: music in the accent, the rest of what is used in grey. */
@Composable
private fun UsageBar(report: StorageReport, modifier: Modifier = Modifier) {
    val colors = TuneTheme.colors
    val total = report.totalBytes.coerceAtLeast(1).toFloat()
    val used = ((report.totalBytes - report.freeBytes) / total).coerceIn(0f, 1f)
    val music = (report.usedBytes / total).coerceIn(0.01f, used.coerceAtLeast(0.01f))
    // Grows in from empty when the sheet opens.
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessLow)) }
    Box(
        modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(Capsule())
            .background(colors.fill)
            .drawBehind {
                drawRect(colors.tertiaryLabel, size = size.copy(width = size.width * used * grow.value))
                drawRect(colors.accent, size = size.copy(width = size.width * music * grow.value))
            }
    )
}

@Composable
fun ConfirmRestoreContent(plan: RestorePlan, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val lines = buildList {
        add(
            if (plan.toDownload > 0) "Скачается ${songCountLabel(plan.toDownload)}, нужен интернет"
            else "Всё уже скачано"
        )
        if (plan.present > 0) add("Уже в медиатеке: ${songCountLabel(plan.present)}")
        if (plan.backup.playlists.isNotEmpty()) add("Плейлистов: ${plan.backup.playlists.size}")
        if (plan.unavailable > 0) add("Не с YouTube, не восстановить: ${songCountLabel(plan.unavailable)}")
    }
    SheetHeader("Восстановить медиатеку?")
    // Several facts, so not the header's one-line subtitle.
    BasicText(
        lines.joinToString("\n"),
        style = TuneTheme.type.subheadline.copy(color = TuneTheme.colors.secondaryLabel),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
    )
    SheetDivider()
    SheetAction("Восстановить", Icons.Rounded.Restore, onConfirm)
    SheetAction("Отменить", Icons.Rounded.RemoveCircleOutline, onCancel)
}

@Composable
fun TrackActionsContent(
    overlay: Overlay.TrackActions,
    canSave: Boolean,
    onSave: () -> Unit,
    onOpenInYouTube: () -> Unit,
    onShareLink: () -> Unit,
    onHide: () -> Unit
) {
    val track = overlay.track
    SheetHeader(track.title, track.artist) { Artwork(track.thumbnailUrl, track.title, size = 48.dp) }
    SheetDivider()
    if (canSave) SheetAction("Сохранить в медиатеку", Icons.Rounded.DownloadForOffline, onSave)
    SheetAction("Открыть в YouTube", Icons.AutoMirrored.Rounded.OpenInNew, onOpenInYouTube)
    SheetAction("Поделиться ссылкой", Icons.Rounded.Link, onShareLink)
    if (overlay.canHide) {
        SheetDivider()
        SheetAction("Не интересно", Icons.Rounded.VisibilityOff, onHide)
    }
}

@Composable
fun SongActionsContent(
    overlay: Overlay.SongActions,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onOpenInYouTube: () -> Unit,
    onShareLink: () -> Unit,
    onShareFile: () -> Unit,
    onExport: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onDelete: () -> Unit
) {
    val song = overlay.song
    SheetHeader(song.title, song.artist) { Artwork(song.artworkPath, song.title, size = 48.dp) }
    SheetDivider()
    SheetAction("Играть следующей", Icons.AutoMirrored.Rounded.PlaylistPlay, onPlayNext)
    SheetAction("Добавить в плейлист", Icons.AutoMirrored.Rounded.PlaylistAdd, onAddToPlaylist)
    SheetAction(
        if (song.isFavorite) "Убрать из избранного" else "В избранное",
        if (song.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        onToggleFavorite
    )
    SheetAction("Изменить название", Icons.Rounded.Edit, onEdit)
    SheetDivider()
    if (isYouTubeVideoId(song.sourceId)) {
        SheetAction("Открыть в YouTube", Icons.AutoMirrored.Rounded.OpenInNew, onOpenInYouTube)
        SheetAction("Поделиться ссылкой", Icons.Rounded.Link, onShareLink)
    }
    SheetAction("Поделиться файлом песни", Icons.Rounded.AudioFile, onShareFile)
    SheetAction("Сохранить в «Музыку»", Icons.Rounded.SaveAlt, onExport)
    SheetDivider()
    if (overlay.playlistId != null) {
        SheetAction("Убрать из плейлиста", Icons.Rounded.RemoveCircleOutline, onRemoveFromPlaylist, destructive = true)
    }
    SheetAction("Удалить из медиатеки", Icons.Rounded.DeleteOutline, onDelete, destructive = true)
}

@Composable
fun ConfirmDeleteContent(title: String, message: String, actionText: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    SheetHeader(title, message)
    SheetDivider()
    SheetAction(actionText, Icons.Rounded.Delete, onConfirm, destructive = true)
    SheetAction("Отменить", Icons.Rounded.RemoveCircleOutline, onCancel)
}

/**------------------------------------------------------------------------------------------------
 * Playlists
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun PickPlaylistContent(
    playlists: List<PlaylistSummary>,
    onNew: () -> Unit,
    onPick: (PlaylistSummary) -> Unit
) {
    val colors = TuneTheme.colors
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.6f
    SheetHeader("Добавить в плейлист")
    SheetAction("Новый плейлист…", Icons.Rounded.Add, onNew)
    if (playlists.isNotEmpty()) SheetDivider()
    LazyColumn(Modifier.heightIn(max = maxHeight)) {
        items(playlists, key = { it.playlist.id }) { summary ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable(onClick = { onPick(summary) }, pressedScale = 0.98f)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(48.dp)) { PlaylistCover(summary.covers, summary.playlist.name, 48.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    SingleLine(summary.playlist.name, TuneTheme.type.callout.copy(color = colors.label))
                    SingleLine(songCountLabel(summary.songCount), TuneTheme.type.footnote.copy(color = colors.secondaryLabel))
                }
            }
        }
    }
}

@Composable
fun PlaylistActionsContent(name: String, onRename: () -> Unit, onDelete: () -> Unit) {
    SheetHeader(name)
    SheetDivider()
    SheetAction("Переименовать", Icons.Rounded.Edit, onRename)
    SheetAction("Удалить плейлист", Icons.Rounded.DeleteOutline, onDelete, destructive = true)
}

/** Multi-select list of library songs that are not in the playlist yet. */
@Composable
fun AddSongsContent(songs: List<Song>, existing: Set<Long>, onDone: (List<Long>) -> Unit) {
    val colors = TuneTheme.colors
    val selected = remember { mutableStateListOf<Long>() }
    val candidates = songs.filterNot { it.id in existing }
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.65f

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            SingleLine("Добавить песни", TuneTheme.type.headline.copy(color = colors.label))
            SingleLine(
                if (selected.isEmpty()) "Выберите из медиатеки" else "Выбрано: ${selected.size}",
                TuneTheme.type.footnote.copy(color = colors.secondaryLabel)
            )
        }
        Box(
            Modifier
                .pressable(onClick = { onDone(selected.toList()) })
                .clip(RoundedRectangle(18.dp))
                .background(colors.accent)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            BasicText("Готово", style = TuneTheme.type.subheadline.copy(color = colors.onAccent, fontWeight = FontWeight.SemiBold))
        }
    }
    SheetDivider()
    if (candidates.isEmpty()) {
        EmptyState(Icons.AutoMirrored.Rounded.PlaylistAdd, "Всё уже здесь", "Все песни из медиатеки уже в этом плейлисте")
    } else {
        LazyColumn(Modifier.heightIn(max = maxHeight)) {
            items(candidates, key = { it.id }) { song ->
                SelectableSongRow(song, selected = song.id in selected) {
                    if (song.id in selected) selected.remove(song.id) else selected.add(song.id)
                }
            }
        }
    }
}

/** Small dark pill that confirms an action, like an Android snackbar. */
@Composable
fun ToastContent(text: String) {
    val colors = TuneTheme.colors
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .clip(Capsule())
            .background(colors.accent)
            .padding(start = 12.dp, end = 18.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = colors.green, size = 20.dp)
        Spacer(Modifier.width(8.dp))
        BasicText(text, style = TuneTheme.type.subheadline.copy(color = colors.onAccent, fontWeight = FontWeight.Medium))
    }
}

/**------------------------------------------------------------------------------------------------
 * Update
 *-----------------------------------------------------------------------------------------------*/

@Composable
fun UpdateContent(
    state: UpdateState,
    onUpdate: () -> Unit,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit
) {
    val colors = TuneTheme.colors
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.ReadyToInstall -> state.release
        is UpdateState.Failed -> state.release
        UpdateState.Idle -> return
    }
    SheetHeader(
        title = "Доступна версия ${release.version}",
        subtitle = "Сейчас установлена ${BuildConfig.VERSION_NAME} · ${release.apkSize / 1_048_576} МБ"
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedRectangle(12.dp))
                .background(colors.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = colors.onAccent, size = 26.dp)
        }
    }
    if (release.notes.isNotBlank()) {
        BasicText(
            release.notes,
            style = TuneTheme.type.subheadline.copy(color = colors.secondaryLabel),
            maxLines = 8,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
    }
    Spacer(Modifier.height(12.dp))
    Box(Modifier.padding(horizontal = 16.dp)) {
        when (state) {
            is UpdateState.Downloading -> DownloadBar(state.progress)
            is UpdateState.ReadyToInstall -> PrimaryButton("Установить", onInstall, Modifier.fillMaxWidth())
            is UpdateState.Failed -> PrimaryButton("Повторить", onUpdate, Modifier.fillMaxWidth())
            else -> PrimaryButton("Обновить", onUpdate, Modifier.fillMaxWidth())
        }
    }
    if (state is UpdateState.Failed) {
        SingleLine(
            state.message,
            TuneTheme.type.footnote.copy(color = colors.red),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
    }
    Spacer(Modifier.height(4.dp))
    SheetAction("Позже", Icons.Rounded.Schedule, onLater)
    if (state is UpdateState.Available) {
        SheetAction("Пропустить эту версию", Icons.Rounded.RemoveCircleOutline, onSkip)
    }
}

@Composable
private fun DownloadBar(progress: Float) {
    val colors = TuneTheme.colors
    val animated by animateFloatAsState(progress, label = "update-progress")
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(Capsule())
            .background(colors.fill),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(animated.coerceAtLeast(0.04f))
                .fillMaxHeight()
                .clip(Capsule())
                .background(colors.accent.copy(alpha = 0.85f))
        )
        BasicText(
            "Загрузка ${(progress * 100).toInt()}%",
            style = TuneTheme.type.headline.copy(color = colors.label)
        )
    }
}
