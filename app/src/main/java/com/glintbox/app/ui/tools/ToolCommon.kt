package com.glintbox.app.ui.tools

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.glintbox.app.R
import com.glintbox.app.ui.components.AppBackground
import com.glintbox.app.ui.components.BarIcon
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.ui.components.TopBar
import java.io.File

/** Standard frame for a creator tool: back arrow + title, content, and an optional bottom bar. */
@Composable
fun ToolScreen(
    title: String,
    onBack: () -> Unit,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppBackground {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                // Shrink above the keyboard so text boxes and buttons stay visible.
                .imePadding(),
        ) {
            TopBar(
                title = title,
                modifier = Modifier.padding(horizontal = 8.dp),
                navigation = { BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), onBack) },
            )
            Column(Modifier.weight(1f), content = content)
            bottomBar?.let {
                Box(Modifier.padding(16.dp)) { it() }
            }
        }
    }
}

/**
 * Save (main action), Share, and "Send to WhatsApp" for a tool's output. [prepare] makes the files
 * (or returns ones already made); it runs once per tap, while the buttons show a spinner.
 */
@Composable
fun ResultActions(
    mime: String,
    prepare: suspend () -> List<File>,
    onSave: (List<File>) -> Unit,
    modifier: Modifier = Modifier,
    saveLabel: String = stringResource(R.string.action_save),
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    fun run(block: (List<File>) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val files = prepare()
            busy = false
            if (files.isNotEmpty()) block(files)
        }
    }

    val tonal = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrimaryButton(
            text = if (busy) stringResource(R.string.working) else saveLabel,
            onClick = { run(onSave) },
            icon = Icons.Rounded.Download,
            enabled = enabled && !busy,
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(onClick = { run { shareFiles(context, it, mime, whatsapp = false) } }, enabled = enabled && !busy, colors = tonal) {
            Icon(Icons.Rounded.Share, stringResource(R.string.action_share))
        }
        if (!mime.startsWith("audio")) {
            FilledTonalIconButton(onClick = { run { shareFiles(context, it, mime, whatsapp = true) } }, enabled = enabled && !busy, colors = tonal) {
                Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.action_send_whatsapp))
            }
        }
    }
}

/** Shares tool output from the app cache. With [whatsapp], goes straight to WhatsApp (where "My status" is offered). */
fun shareFiles(context: Context, files: List<File>, mime: String, whatsapp: Boolean): Boolean {
    if (files.isEmpty()) return false
    val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }.apply {
        type = mime
        clipData = ClipData.newRawUri(null, uris.first()).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val target = if (whatsapp) {
        listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
    } else {
        null
    }
    return runCatching {
        val launch = if (target != null) intent.setPackage(target)
        else Intent.createChooser(intent, context.getString(R.string.share_via))
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

@Composable
fun BoxScope.CenteredBusy(text: String) {
    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.CircularProgressIndicator()
        androidx.compose.material3.Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
