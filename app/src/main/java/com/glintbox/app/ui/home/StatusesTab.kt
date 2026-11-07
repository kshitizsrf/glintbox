package com.glintbox.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.R
import com.glintbox.app.data.model.AccessState
import com.glintbox.app.data.model.MediaFilter
import com.glintbox.app.data.model.MediaType
import com.glintbox.app.data.model.StatusMedia
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.common.FolderAccess
import com.glintbox.app.ui.common.PersonDialog
import com.glintbox.app.ui.components.BarIcon
import com.glintbox.app.ui.components.FilterPill
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.PlaceholderTile
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.ui.components.SecondaryButton
import com.glintbox.app.ui.components.StatusTile
import com.glintbox.app.ui.components.TopBar
import com.glintbox.app.ui.components.successColors
import com.glintbox.app.util.Intents

/** About three columns on phones, more on tablets and unfolded foldables. */
fun statusGridCells(): GridCells = GridCells.Adaptive(minSize = 108.dp)

fun List<StatusMedia>.filteredBy(mediaFilter: MediaFilter): List<StatusMedia> = when (mediaFilter) {
    MediaFilter.ALL -> this
    MediaFilter.IMAGES -> filter { it.type == MediaType.IMAGE }
    MediaFilter.VIDEOS -> filter { it.type == MediaType.VIDEO }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusesTab(
    vm: MainViewModel,
    folderAccess: FolderAccess,
    onOpenViewer: (Int, Boolean) -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val state by vm.statuses.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val saving by vm.saving.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var mediaFilter by rememberSaveable { mutableStateOf(MediaFilter.ALL) }
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var pulling by remember { mutableStateOf(false) }
    var showDirectChat by rememberSaveable { mutableStateOf(false) }
    var askPerson by remember { mutableStateOf(false) }

    val visible = remember(state.items, mediaFilter) { state.items.filteredBy(mediaFilter) }
    val unsaved = remember(state.items, saved.names) { state.items.filter { it.name !in saved.names } }
    val imageCount = remember(state.items) { state.items.count { it.type == MediaType.IMAGE } }
    val videoCount = state.items.size - imageCount
    val selectionMode = selection.isNotEmpty()

    fun buzz() = haptic.performHapticFeedback(HapticFeedbackType.LongPress)

    fun toggle(item: StatusMedia) {
        selection = if (item.id in selection) selection - item.id else selection + item.id
    }

    LaunchedEffect(state.loading) { if (!state.loading) pulling = false }
    LaunchedEffect(state.source) { selection = emptySet() }
    BackHandler(enabled = selectionMode) { selection = emptySet() }

    if (showDirectChat) DirectChatDialog(onDismiss = { showDirectChat = false })
    if (askPerson) {
        PersonDialog(
            recent = s.recentPeople,
            onSave = { who ->
                buzz()
                vm.saveAll(visible.filter { it.id in selection }, person = who)
                selection = emptySet()
                askPerson = false
            },
            onDismiss = { askPerson = false },
        )
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val pulse = rememberInfiniteTransition(label = "loading").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse",
    )

    PullToRefreshBox(
        isRefreshing = pulling && state.loading,
        onRefresh = {
            pulling = true
            vm.refresh()
        },
        modifier = Modifier.fillMaxSize(),
    ) {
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
                            val chosen = visible.filter { it.id in selection }
                            if (!Intents.share(context, chosen)) vm.message(R.string.msg_share_failed)
                        })
                        BarIcon(Icons.Rounded.PersonAdd, stringResource(R.string.person_title), { askPerson = true })
                        BarIcon(Icons.Rounded.Download, stringResource(R.string.action_save), {
                            buzz()
                            vm.saveAll(visible.filter { it.id in selection })
                            selection = emptySet()
                        })
                    }
                } else {
                    TopBar(title = stringResource(R.string.app_name)) {
                        BarIcon(Icons.AutoMirrored.Rounded.Chat, stringResource(R.string.direct_chat_title), { showDirectChat = true })
                        BarIcon(Icons.Rounded.Refresh, stringResource(R.string.action_refresh), { vm.refresh() })
                    }
                }
            }

            val switchable = s.enabledSources
                .filter { it == state.source || vm.isInstalled(it) }
                .sortedBy { it.ordinal }
            if (switchable.size > 1) {
                item(key = "sources", span = { GridItemSpan(maxLineSpan) }) {
                    ChipRow {
                        switchable.forEach { source ->
                            FilterPill(
                                text = stringResource(source.labelRes),
                                selected = source == state.source,
                                onClick = { vm.setActiveSource(source) },
                            )
                        }
                    }
                }
            }

            when {
                state.access == AccessState.NEEDS_ACCESS -> item(key = "access", span = { GridItemSpan(maxLineSpan) }) {
                    val label = stringResource(state.source.labelRes)
                    MessageCard(
                        icon = Icons.Rounded.LockOpen,
                        title = stringResource(R.string.access_title, label),
                        message = stringResource(if (vm.usesSaf) R.string.access_message_saf else R.string.access_message_legacy),
                    ) {
                        PrimaryButton(
                            text = stringResource(R.string.action_allow),
                            onClick = { folderAccess.requestStatusAccess(state.source) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!state.installed) {
                            Text(
                                stringResource(R.string.app_not_installed, label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                state.access == AccessState.FOLDER_MISSING || (state.items.isEmpty() && !state.loading) ->
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        val label = stringResource(state.source.labelRes)
                        MessageCard(
                            icon = if (state.access == AccessState.FOLDER_MISSING) Icons.Rounded.SearchOff else Icons.Rounded.HourglassEmpty,
                            title = stringResource(R.string.empty_statuses_title),
                            message = stringResource(R.string.empty_statuses_message, label),
                        ) {
                            if (state.installed) {
                                PrimaryButton(
                                    text = stringResource(R.string.action_open_app, label),
                                    onClick = { Intents.launchApp(context, state.source.packageName) },
                                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (state.access == AccessState.FOLDER_MISSING) {
                                SecondaryButton(
                                    text = stringResource(R.string.action_choose_again),
                                    onClick = { folderAccess.requestStatusAccess(state.source) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                state.loading && state.items.isEmpty() -> items(12, key = { "placeholder-$it" }) {
                    PlaceholderTile(alpha = { pulse.value })
                }

                else -> {
                    item(key = "save-all", span = { GridItemSpan(maxLineSpan) }) {
                        SaveAllBar(
                            newCount = unsaved.size,
                            onSaveAll = {
                                buzz()
                                vm.saveAll(unsaved)
                            },
                        )
                    }

                    item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                        ChipRow {
                            FilterPill(stringResource(R.string.filter_all), mediaFilter == MediaFilter.ALL, { mediaFilter = MediaFilter.ALL }, count = state.items.size)
                            FilterPill(stringResource(R.string.filter_images), mediaFilter == MediaFilter.IMAGES, { mediaFilter = MediaFilter.IMAGES }, count = imageCount)
                            FilterPill(stringResource(R.string.filter_videos), mediaFilter == MediaFilter.VIDEOS, { mediaFilter = MediaFilter.VIDEOS }, count = videoCount)
                        }
                    }

                    if (visible.isEmpty()) {
                        item(key = "filter-empty", span = { GridItemSpan(maxLineSpan) }) {
                            MessageCard(icon = Icons.Rounded.SearchOff, title = stringResource(R.string.empty_filter_title), message = null)
                        }
                    }

                    itemsIndexed(visible, key = { _, item -> item.id }) { index, item ->
                        StatusTile(
                            item = item,
                            isSaved = item.name in saved.names,
                            isSaving = item.id in saving,
                            selected = item.id in selection,
                            selectionMode = selectionMode,
                            showQuickSave = true,
                            onClick = {
                                if (selectionMode) {
                                    toggle(item)
                                } else {
                                    vm.openViewer(visible)
                                    onOpenViewer(index, false)
                                }
                            },
                            onLongClick = {
                                buzz()
                                toggle(item)
                            },
                            onQuickSave = {
                                buzz()
                                vm.save(item)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }

                    item(key = "respect", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            stringResource(R.string.respect_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp, start = 16.dp, end = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun SaveAllBar(newCount: Int, onSaveAll: () -> Unit) {
    Panel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (newCount > 0) {
                Text(
                    pluralStringResource(R.plurals.new_statuses, newCount, newCount),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.action_save_all),
                    onClick = onSaveAll,
                    icon = Icons.Rounded.Download,
                )
            } else {
                val (success, _) = successColors()
                Icon(Icons.Rounded.CheckCircle, null, tint = success, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.all_caught_up),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 13.dp),
                )
            }
        }
    }
}
