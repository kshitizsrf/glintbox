package com.glintbox.app.ui.tools

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.DisposableEffect
import com.glintbox.app.ui.components.SecondaryButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import com.glintbox.app.R
import com.glintbox.app.media.MediaTools
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.IconBadge
import java.io.File

enum class QuickTool { AUDIO, FIT }

/** One-step tools: pick a file, it's processed straight away, then save or share the result. */
@Composable
fun QuickToolScreen(vm: MainViewModel, tool: QuickTool, uri: String, onBack: () -> Unit) {
    val context = LocalContext.current
    var result by remember { mutableStateOf<File?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(uri) {
        val source = uri.toUri()
        result = when (tool) {
            QuickTool.AUDIO -> MediaTools.extractAudio(context, source)
            QuickTool.FIT -> MediaTools.fitToStatus(context, source)
        }
        failed = result == null
    }

    ToolScreen(
        title = stringResource(if (tool == QuickTool.AUDIO) R.string.tool_audio else R.string.tool_fit),
        onBack = onBack,
        bottomBar = result?.let { file ->
            {
                ResultActions(
                    mime = if (tool == QuickTool.AUDIO) "audio/mp4" else "image/*",
                    prepare = { listOf(file) },
                    onSave = { if (tool == QuickTool.AUDIO) vm.saveAudio(file) else vm.saveCreated(listOf(file)) },
                )
            }
        },
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val file = result
            when {
                failed -> Message(Icons.Rounded.ErrorOutline, stringResource(R.string.tool_failed))
                file == null -> CenteredBusy(stringResource(R.string.working))
                tool == QuickTool.AUDIO -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Message(Icons.Rounded.AudioFile, stringResource(R.string.audio_ready, file.name))
                    AudioPreview(file)
                }
                else -> AsyncImage(
                    model = Uri.fromFile(file),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(9f / 16f)
                        .shadow(8.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}

@Composable
private fun Message(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        IconBadge(icon, size = 72.dp)
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** Play / pause the extracted audio so it can be checked before saving. */
@Composable
private fun AudioPreview(file: File) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    val player = remember(file) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.release() }
    }
    SecondaryButton(
        text = stringResource(if (playing) R.string.action_pause else R.string.action_play),
        icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        onClick = {
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == androidx.media3.common.Player.STATE_ENDED) player.seekTo(0)
                player.play()
            }
        },
    )
}
