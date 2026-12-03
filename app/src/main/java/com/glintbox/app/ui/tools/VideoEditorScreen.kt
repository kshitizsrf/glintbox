package com.glintbox.app.ui.tools

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.glintbox.app.R
import com.glintbox.app.media.VideoEdit
import com.glintbox.app.media.VideoEditor
import com.glintbox.app.media.VideoFilter
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.FilterPill

private val VideoFilterNames = mapOf(
    VideoFilter.ORIGINAL to R.string.filter_original,
    VideoFilter.VIVID to R.string.filter_vivid,
    VideoFilter.WARM to R.string.filter_warm,
    VideoFilter.COOL to R.string.filter_cool,
    VideoFilter.MONO to R.string.filter_mono,
)

private val Speeds = listOf(0.5f, 1f, 1.5f, 2f)

@OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(vm: MainViewModel, uri: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val source = uri.toUri()
    var filter by rememberSaveable { mutableStateOf(VideoFilter.ORIGINAL) }
    var speed by rememberSaveable { mutableStateOf(1f) }
    var mute by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(source))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    // The preview shows exactly what will be exported.
    LaunchedEffect(filter) { runCatching { player.setVideoEffects(filter.effects()) } }
    LaunchedEffect(speed) { player.playbackParameters = PlaybackParameters(speed) }
    LaunchedEffect(mute) { player.volume = if (mute) 0f else 1f }

    ToolScreen(
        title = stringResource(R.string.tool_video_edit),
        onBack = onBack,
        bottomBar = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (progress in 0..99) {
                    Text(stringResource(R.string.making_progress, progress), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
                ResultActions(
                    mime = "video/*",
                    prepare = {
                        player.pause()
                        progress = 0
                        listOfNotNull(VideoEditor.export(context, source, VideoEdit(filter, speed, mute)) { progress = it })
                            .also { if (it.isEmpty()) vm.message(R.string.tool_failed) }
                    },
                    onSave = { vm.saveCreated(it) },
                )
            }
        },
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        this.player = player
                    }
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.edit_filters), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoFilter.entries.forEach { f -> FilterPill(stringResource(VideoFilterNames.getValue(f)), f == filter, { filter = f }) }
            }
            Text(stringResource(R.string.edit_speed), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Speeds.forEach { s ->
                    FilterPill(if (s % 1f == 0f) "${s.toInt()}x" else "${s}x", s == speed, { speed = s })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.edit_mute), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = mute, onCheckedChange = { mute = it })
            }
        }
    }
}
