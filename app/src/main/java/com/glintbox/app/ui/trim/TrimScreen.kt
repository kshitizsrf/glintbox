package com.glintbox.app.ui.trim

import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.glintbox.app.R
import com.glintbox.app.data.model.MediaType
import com.glintbox.app.data.model.StatusMedia
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.ui.components.SecondaryButton
import com.glintbox.app.util.Intents
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

private const val MIN_CLIP_MS = 1_000L

/** Cuts [uri] to [startMs]..[endMs] into the app cache with Media3 Transformer (no re-encode when possible). */
@OptIn(UnstableApi::class)
private suspend fun exportClip(context: Context, uri: Uri, startMs: Long, endMs: Long): File? {
    val dir = File(context.cacheDir, "clips").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() } // only the latest clip is kept
    val out = File(dir, "Glintbox_clip_${System.currentTimeMillis()}.mp4")
    val item = MediaItem.Builder()
        .setUri(uri)
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
        )
        .build()
    return suspendCancellableCoroutine { cont ->
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (cont.isActive) cont.resume(out)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    out.delete()
                    if (cont.isActive) cont.resume(null)
                }
            })
            .build()
        transformer.start(EditedMediaItem.Builder(item).build(), out.path)
        cont.invokeOnCancellation { transformer.cancel() }
    }
}

private fun clock(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(t / 60, t % 60)
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun TrimScreen(vm: MainViewModel, uri: Uri, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var duration by remember { mutableLongStateOf(0L) }
    var range by remember { mutableStateOf(0f..1f) }
    var busy by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (player.duration > 0 && duration == 0L) duration = player.duration
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    val startMs = (range.start * duration).toLong()
    val endMs = (range.endInclusive * duration).toLong()

    // Loop the preview inside the chosen range.
    LaunchedEffect(duration) {
        while (duration > 0) {
            val pos = player.currentPosition
            if (pos < startMs - 200 || pos >= endMs) {
                player.seekTo(startMs)
                player.play()
            }
            delay(100)
        }
    }

    fun export(then: (File) -> Unit) {
        if (busy || duration == 0L) return
        busy = true
        player.pause()
        scope.launch {
            val clip = exportClip(context, uri, startMs, endMs)
            busy = false
            if (clip == null) vm.message(R.string.msg_trim_failed) else then(clip)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back), tint = Color.White)
                }
                Text(stringResource(R.string.trim_title), color = Color.White, style = MaterialTheme.typography.titleLarge)
            }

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
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )

            Column(Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) {
                Text(
                    stringResource(R.string.trim_range, clock(startMs), clock(endMs), clock(endMs - startMs)),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
                RangeSlider(
                    value = range,
                    onValueChange = { new ->
                        // Keep at least one second selected.
                        val minGap = if (duration > 0) MIN_CLIP_MS.toFloat() / duration else 0f
                        if (new.endInclusive - new.start >= minGap) {
                            if (new.start != range.start) player.seekTo((new.start * duration).toLong())
                            range = new
                        }
                    },
                    enabled = duration > 0 && !busy,
                    // The start handle sits near the screen edge; don't let dragging it trigger "back".
                    modifier = Modifier.systemGestureExclusion(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
                )
                Spacer(Modifier.height(8.dp))
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(50.dp)) {
                        CircularProgressIndicator(color = Color.White)
                        Text("  " + stringResource(R.string.trimming), color = Color.White)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryButton(
                            text = stringResource(R.string.action_share),
                            icon = Icons.Rounded.Share,
                            onClick = {
                                export { clip ->
                                    val media = StatusMedia(Uri.fromFile(clip), clip.name, MediaType.VIDEO, clip.length(), clip.lastModified(), null)
                                    if (!Intents.share(context, listOf(media))) vm.message(R.string.msg_share_failed)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            text = stringResource(R.string.action_save_clip),
                            icon = Icons.Rounded.Download,
                            onClick = {
                                export { clip ->
                                    vm.saveAll(listOf(StatusMedia(Uri.fromFile(clip), clip.name, MediaType.VIDEO, clip.length(), clip.lastModified(), null)))
                                    onBack()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
