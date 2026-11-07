package com.glintbox.app.ui.tools

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.R
import com.glintbox.app.data.model.MediaType
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.SectionLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StorageScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val saved by vm.saved.collectAsStateWithLifecycle()
    val bin by vm.trash.collectAsStateWithLifecycle()
    var askCleanup by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadTrash() }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::exportZip)
    }

    val photos = saved.items.filter { it.type == MediaType.IMAGE }
    val videos = saved.items.filter { it.type == MediaType.VIDEO }
    val photoBytes = photos.sumOf { it.size }
    val videoBytes = videos.sumOf { it.size }
    val binBytes = bin.sumOf { it.size }
    val total = (photoBytes + videoBytes + binBytes).coerceAtLeast(1)
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    if (askCleanup) {
        AlertDialog(
            onDismissRequest = { askCleanup = false },
            title = { Text(stringResource(R.string.storage_cleanup)) },
            text = {
                Column {
                    listOf(30, 90, 180).forEach { days ->
                        Text(
                            stringResource(R.string.storage_older_than, days),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    vm.cleanUpOlderThan(days)
                                    askCleanup = false
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { askCleanup = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    ToolScreen(title = stringResource(R.string.storage_title), onBack = onBack) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Panel(Modifier.fillMaxWidth()) {
                Text(size(photoBytes + videoBytes + binBytes), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.storage_used), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                // One stacked bar: photos, videos, bin.
                val photoColor = MaterialTheme.colorScheme.primary
                val videoColor = Color(0xFF26A69A)
                val binColor = MaterialTheme.colorScheme.outline
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    listOf(photoBytes to photoColor, videoBytes to videoColor, binBytes to binColor).forEach { (bytes, color) ->
                        if (bytes > 0) Box(Modifier.weight(bytes.toFloat() / total).height(10.dp).background(color))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Legend(photoColor, stringResource(R.string.storage_photos, photos.size), size(photoBytes))
                Legend(videoColor, stringResource(R.string.storage_videos, videos.size), size(videoBytes))
                Legend(binColor, stringResource(R.string.trash_title), size(binBytes))
            }

            SectionLabel(stringResource(R.string.storage_actions), Modifier.padding(top = 8.dp))
            Panel(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
                ActionRow(Icons.Rounded.FolderZip, stringResource(R.string.storage_export), stringResource(R.string.storage_export_desc)) {
                    val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    export.launch("Glintbox_saves_$day.zip")
                }
                ActionRow(Icons.Rounded.ContentCopy, stringResource(R.string.storage_duplicates), stringResource(R.string.storage_duplicates_desc)) {
                    vm.removeDuplicates()
                }
                ActionRow(Icons.Rounded.CleaningServices, stringResource(R.string.storage_cleanup), stringResource(R.string.storage_cleanup_desc)) {
                    askCleanup = true
                }
                if (bin.isNotEmpty()) {
                    ActionRow(Icons.Rounded.DeleteSweep, stringResource(R.string.storage_empty_bin), size(binBytes)) { vm.emptyTrash() }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, value: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
