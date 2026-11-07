package com.glintbox.app.ui.home

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.R
import com.glintbox.app.data.model.MediaFilter
import com.glintbox.app.data.model.MediaType
import com.glintbox.app.data.model.SaveTarget
import com.glintbox.app.data.model.StatusMedia
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.common.FolderAccess
import com.glintbox.app.ui.components.BarIcon
import com.glintbox.app.ui.components.FilterPill
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.ui.components.StatusTile
import com.glintbox.app.ui.components.TopBar
import com.glintbox.app.util.Intents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun dayOf(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()

private fun dayLabel(context: Context, day: LocalDate): String {
    val today = LocalDate.now()
    return when (day) {
        today -> context.getString(R.string.day_today)
        today.minusDays(1) -> context.getString(R.string.day_yesterday)
        else -> DateUtils.formatDateTime(
            context,
            day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL,
        )
    }
}

@Composable
fun SavedTab(
    vm: MainViewModel,
    folderAccess: FolderAccess,
    onOpenViewer: (Int, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val saved by vm.saved.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var mediaFilter by rememberSaveable { mutableStateOf(MediaFilter.ALL) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var pendingDelete by remember { mutableStateOf<List<StatusMedia>>(emptyList()) }
    var sortMenu by remember { mutableStateOf(false) }

    val people = remember(saved.items) {
        saved.items.mapNotNull { it.person }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }
    }
    if (person != null && people.none { it.first == person }) person = null

    val visible = remember(saved.items, mediaFilter, favoritesOnly, person, s.favorites, s.savedOldestFirst) {
        saved.items.filteredBy(mediaFilter)
            .filter { !favoritesOnly || it.name in s.favorites }
            .filter { person == null || it.person == person }
            .let { if (s.savedOldestFirst) it.sortedBy(StatusMedia::modified) else it }
    }
    val imageCount = remember(saved.items) { saved.items.count { it.type == MediaType.IMAGE } }
    val favoriteCount = remember(saved.items, s.favorites) { saved.items.count { it.name in s.favorites } }
    val selectionMode = selection.isNotEmpty()
    // Grouped by day, keeping each item's index in [visible] for the viewer.
    val byDay = remember(visible) { visible.withIndex().groupBy { dayOf(it.value.modified) } }
    val showFolderTip = saved.target == SaveTarget.MediaStoreFallback && !s.folderTipDismissed

    fun toggle(item: StatusMedia) {
        selection = if (item.id in selection) selection - item.id else selection + item.id
    }

    BackHandler(enabled = selectionMode) { selection = emptySet() }

    if (pendingDelete.isNotEmpty()) {
        val items = pendingDelete
        AlertDialog(
            onDismissRequest = { pendingDelete = emptyList() },
            title = { Text(pluralStringResource(R.plurals.delete_title, items.size, items.size)) },
            text = { Text(pluralStringResource(R.plurals.delete_message, items.size)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(items)
                    pendingDelete = emptyList()
                    selection = emptySet()
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = emptyList() }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LazyVerticalGrid(
        columns = statusGridCells(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topInset, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            if (selectionMode) {
                SelectionBar(count = selection.size, onClose = { selection = emptySet() }) {
                    BarIcon(Icons.Rounded.SelectAll, stringResource(R.string.action_select_all), {
                        selection = visible.mapTo(HashSet()) { it.id }
                    })
                    BarIcon(Icons.Rounded.Share, stringResource(R.string.action_share), {
                        if (!Intents.share(context, visible.filter { it.id in selection })) vm.message(R.string.msg_share_failed)
                    })
                    BarIcon(Icons.Rounded.Delete, stringResource(R.string.action_delete), {
                        pendingDelete = visible.filter { it.id in selection }
                    })
                }
            } else {
                TopBar(title = stringResource(R.string.saved_title)) {
                    Box {
                        BarIcon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.action_sort), { sortMenu = true })
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf(false to R.string.sort_newest, true to R.string.sort_oldest).forEach { (oldest, label) ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(label)) },
                                    trailingIcon = { if (s.savedOldestFirst == oldest) Icon(Icons.Rounded.Check, null) },
                                    onClick = {
                                        vm.setSavedOldestFirst(oldest)
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    BarIcon(Icons.Rounded.RestoreFromTrash, stringResource(R.string.trash_title), onOpenTrash)
                }
            }
        }

        item(key = "location", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.action_change), onClick = onOpenSettings)
                    .padding(start = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.saved_in, saved.pathLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.action_change)) }
            }
        }

        if (showFolderTip) {
            item(key = "folder-tip", span = { GridItemSpan(maxLineSpan) }) {
                FolderTip(onSetUp = folderAccess.requestDefaultSaveFolder, onDismiss = { vm.dismissFolderTip() })
            }
        }

        if (saved.items.isEmpty() && !saved.loading) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                MessageCard(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = stringResource(R.string.empty_saved_title),
                    message = stringResource(R.string.empty_saved_message),
                )
            }
        } else if (saved.items.isNotEmpty()) {
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    ChipRow {
                        FilterPill(stringResource(R.string.filter_all), mediaFilter == MediaFilter.ALL && !favoritesOnly, {
                            mediaFilter = MediaFilter.ALL
                            favoritesOnly = false
                        }, count = saved.items.size)
                        FilterPill(stringResource(R.string.filter_images), mediaFilter == MediaFilter.IMAGES, { mediaFilter = MediaFilter.IMAGES }, count = imageCount)
                        FilterPill(stringResource(R.string.filter_videos), mediaFilter == MediaFilter.VIDEOS, { mediaFilter = MediaFilter.VIDEOS }, count = saved.items.size - imageCount)
                        if (favoriteCount > 0 || favoritesOnly) {
                            FilterPill(stringResource(R.string.filter_favorites), favoritesOnly, { favoritesOnly = !favoritesOnly }, count = favoriteCount)
                        }
                    }
                    if (people.isNotEmpty()) {
                        ChipRow {
                            FilterPill(stringResource(R.string.filter_everyone), person == null, { person = null })
                            people.forEach { (name, count) ->
                                FilterPill(name, person == name, { person = if (person == name) null else name }, count = count)
                            }
                        }
                    }
                }
            }

            if (visible.isEmpty()) {
                item(key = "filter-empty", span = { GridItemSpan(maxLineSpan) }) {
                    MessageCard(
                        icon = if (favoritesOnly) Icons.Rounded.Star else Icons.Rounded.PhotoLibrary,
                        title = stringResource(R.string.empty_filter_title),
                        message = if (favoritesOnly) stringResource(R.string.empty_favorites_message) else null,
                    )
                }
            }

            byDay.forEach { (day, entries) ->
                item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        dayLabel(context, day),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
                    )
                }
                items(entries, key = { it.value.id }) { (index, item) ->
                    StatusTile(
                        item = item,
                        isSaved = true,
                        isSaving = false,
                        selected = item.id in selection,
                        selectionMode = selectionMode,
                        showQuickSave = false,
                        showTime = false,
                        favorite = item.name in s.favorites,
                        onClick = {
                            if (selectionMode) {
                                toggle(item)
                            } else {
                                vm.openViewer(visible)
                                onOpenViewer(index, true)
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            toggle(item)
                        },
                        onQuickSave = {},
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

/** One-time tip: on Android 11+ saves start in Download/…, which a reinstall can't list again. */
@Composable
private fun FolderTip(onSetUp: () -> Unit, onDismiss: () -> Unit) {
    Panel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.folder_tip_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.folder_tip_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, stringResource(R.string.action_not_now), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.size(8.dp))
        PrimaryButton(text = stringResource(R.string.action_set_up), onClick = onSetUp)
    }
}
