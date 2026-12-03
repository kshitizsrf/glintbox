package com.glintbox.app.ui.tools

import android.net.Uri
import android.provider.OpenableColumns
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import com.glintbox.app.R
import com.glintbox.app.media.MixClip
import com.glintbox.app.media.VideoEditor
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.FilterPill
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.PrimaryButton
import kotlinx.coroutines.launch
import java.io.File

private const val MAX_CLIPS = 12

/**
 * Status mixer: put photos and videos one after another, add a song, get one 9:16 video.
 * Order is changed with the arrows on each clip.
 */
@OptIn(UnstableApi::class)
@Composable
fun StatusMixerScreen(vm: MainViewModel, uris: List<String>, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun clipFor(uri: Uri) = MixClip(uri, context.contentResolver.getType(uri)?.startsWith("video") == true)

    var clips by remember { mutableStateOf(uris.map { clipFor(Uri.parse(it)) }) }
    var photoMs by remember { mutableLongStateOf(3_000L) }
    var music by remember { mutableStateOf<Uri?>(null) }
    var musicName by remember { mutableStateOf("") }
    var keepSound by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var result by remember { mutableStateOf<File?>(null) }

    val addMore = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_CLIPS)) { picked ->
        clips = (clips + picked.map(::clipFor)).take(MAX_CLIPS)
        result = null
    }
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            music = uri
            musicName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment.orEmpty()
            result = null
        }
    }

    fun make() {
        progress = 0
        result = null
        scope.launch {
            val file = VideoEditor.mix(context, clips, photoMs, music, keepSound) { progress = it }
            progress = -1
            if (file == null) vm.message(R.string.tool_failed) else result = file
        }
    }

    ToolScreen(
        title = stringResource(R.string.tool_mixer),
        onBack = onBack,
        bottomBar = {
            val made = result
            when {
                progress >= 0 -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.making_progress, progress.coerceIn(0, 99)), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
                made != null -> ResultActions(mime = "video/*", prepare = { listOf(made) }, onSave = { vm.saveCreated(it) })
                else -> PrimaryButton(
                    text = stringResource(R.string.mixer_make),
                    icon = Icons.Rounded.PlayArrow,
                    enabled = clips.size >= 2,
                    onClick = ::make,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        val made = result
        if (made != null) {
            MixPreview(made, Modifier.weight(1f))
            TextButton(onClick = { result = null }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.mixer_change))
            }
            return@ToolScreen
        }

        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                pluralStringResource(R.plurals.mixer_clip_count, clips.size, clips.size),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(clips, key = { i, c -> "$i-${c.uri}" }) { i, clip ->
                    ClipCard(
                        clip = clip,
                        number = i + 1,
                        onLeft = if (i > 0) ({ clips = clips.toMutableList().apply { add(i - 1, removeAt(i)) } }) else null,
                        onRight = if (i < clips.lastIndex) ({ clips = clips.toMutableList().apply { add(i + 1, removeAt(i)) } }) else null,
                        onRemove = { clips = clips.toMutableList().apply { removeAt(i) } },
                    )
                }
                if (clips.size < MAX_CLIPS) item {
                    Box(
                        Modifier
                            .width(96.dp)
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { addMore.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, stringResource(R.string.mixer_add)) }
                }
            }

            Text(stringResource(R.string.mixer_photo_time), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2_000L, 3_000L, 5_000L).forEach { ms ->
                    FilterPill(stringResource(R.string.seconds_short, (ms / 1000).toInt()), ms == photoMs, { photoMs = ms })
                }
            }

            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(stringResource(R.string.mixer_music), style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (music == null) stringResource(R.string.mixer_music_none) else musicName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (music == null) {
                        TextButton(onClick = { pickMusic.launch(arrayOf("audio/*", "video/*")) }) { Text(stringResource(R.string.mixer_music_add)) }
                    } else {
                        IconButton(onClick = { music = null }) { Icon(Icons.Rounded.Close, stringResource(R.string.action_delete)) }
                    }
                }
                if (music != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text(stringResource(R.string.mixer_keep_sound), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = keepSound, onCheckedChange = { keepSound = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipCard(clip: MixClip, number: Int, onLeft: (() -> Unit)?, onRight: (() -> Unit)?, onRemove: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.width(96.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(clip.uri).videoFrameMillis(500).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Text(
                "$number",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            if (clip.video) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .size(20.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    stringResource(R.string.action_delete),
                    tint = Color.White,
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .padding(3.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { onLeft?.invoke() }, enabled = onLeft != null) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.mixer_move_earlier))
            }
            IconButton(onClick = { onRight?.invoke() }, enabled = onRight != null) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.mixer_move_later))
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MixPreview(file: File, modifier: Modifier) {
    val context = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp)),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
