package com.glintbox.app.ui.trash

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.R
import com.glintbox.app.data.TrashRepository
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.AppBackground
import com.glintbox.app.ui.components.BarIcon
import com.glintbox.app.ui.components.SecondaryButton
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.ui.components.StatusBarScrim
import com.glintbox.app.ui.components.StatusTile
import com.glintbox.app.ui.components.TopBar
import com.glintbox.app.ui.home.MessageCard
import com.glintbox.app.ui.home.SelectionBar
import com.glintbox.app.ui.home.statusGridCells

/** "Recently deleted": tap to select, then restore or delete for good. */
@Composable
fun TrashScreen(vm: MainViewModel, onBack: () -> Unit) {
    val items by vm.trash.collectAsStateWithLifecycle()
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var confirmForever by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadTrash() }
    BackHandler(enabled = selection.isNotEmpty()) { selection = emptySet() }

    val chosen = items.filter { it.id in selection }

    if (confirmForever) {
        AlertDialog(
            onDismissRequest = { confirmForever = false },
            title = { Text(pluralStringResource(R.plurals.delete_forever_title, chosen.size, chosen.size)) },
            text = { Text(stringResource(R.string.delete_forever_message)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteForever(chosen)
                    selection = emptySet()
                    confirmForever = false
                }) { Text(stringResource(R.string.action_delete_forever), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmForever = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    AppBackground {
        LazyVerticalGrid(
            columns = statusGridCells(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                if (selection.isNotEmpty()) {
                    SelectionBar(count = selection.size, onClose = { selection = emptySet() }) {
                        BarIcon(Icons.Rounded.SelectAll, stringResource(R.string.action_select_all), {
                            selection = items.mapTo(HashSet()) { it.id }
                        })
                    }
                } else {
                    TopBar(
                        title = stringResource(R.string.trash_title),
                        navigation = { BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack) },
                    )
                }
            }
            item(key = "desc", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.trash_desc, TrashRepository.KEEP_DAYS.toInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
            }
            if (items.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    MessageCard(icon = Icons.Rounded.RestoreFromTrash, title = stringResource(R.string.trash_empty), message = null)
                }
            }
            items(items, key = { it.id }) { item ->
                StatusTile(
                    item = item,
                    isSaved = true,
                    isSaving = false,
                    selected = item.id in selection,
                    selectionMode = true,
                    showQuickSave = false,
                    onClick = { selection = if (item.id in selection) selection - item.id else selection + item.id },
                    onLongClick = { selection = if (item.id in selection) selection - item.id else selection + item.id },
                    onQuickSave = {},
                    modifier = Modifier.animateItem(),
                )
            }
        }

        if (selection.isNotEmpty()) {
            Row(
                Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.action_delete_forever),
                    onClick = { confirmForever = true },
                    icon = Icons.Rounded.DeleteForever,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.action_restore),
                    onClick = {
                        vm.restoreFromTrash(chosen)
                        selection = emptySet()
                    },
                    icon = Icons.Rounded.Restore,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        StatusBarScrim()
    }
}
