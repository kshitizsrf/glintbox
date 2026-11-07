package com.glintbox.app.ui.tools

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import com.glintbox.app.R
import com.glintbox.app.media.MediaTools
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.FilterPill
import com.glintbox.app.ui.components.PrimaryButton
import kotlinx.coroutines.launch
import java.io.File

/** Status-sized pieces people actually use. */
private val PartLengths = listOf(15_000L, 30_000L, 60_000L, 90_000L)

@Composable
fun SplitScreen(vm: MainViewModel, uri: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val video = uri.toUri()
    var duration by remember { mutableLongStateOf(0L) }
    var partMs by remember { mutableLongStateOf(30_000L) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var parts by remember { mutableStateOf<List<File>>(emptyList()) }
    var failed by remember { mutableIntStateOf(0) }

    LaunchedEffect(video) { duration = MediaTools.durationMs(context, video) }
    val plan = remember(duration, partMs) { MediaTools.splitPlan(duration, partMs) }

    ToolScreen(
        title = stringResource(R.string.tool_split),
        onBack = onBack,
        bottomBar = {
            when {
                parts.isNotEmpty() -> ResultActions(
                    mime = "video/*",
                    prepare = { parts },
                    onSave = { vm.saveCreated(it) },
                    saveLabel = stringResource(R.string.action_save_all),
                )
                progress == null -> PrimaryButton(
                    text = pluralStringResource(R.plurals.split_into, plan.size, plan.size),
                    enabled = plan.size > 1,
                    onClick = {
                        scope.launch {
                            val result = MediaTools.splitVideo(context, video, partMs) { done, total -> progress = done to total }
                            failed = plan.size - result.size
                            parts = result
                            progress = null
                            if (result.isEmpty()) vm.message(R.string.msg_trim_failed)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> Unit
            }
        },
    ) {
        if (parts.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(video).videoFrameMillis(1_000).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    stringResource(R.string.split_desc, clock(duration)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PartLengths.forEach { len ->
                        FilterPill(stringResource(R.string.seconds_short, (len / 1000).toInt()), len == partMs, { partMs = len })
                    }
                }
                progress?.let { (done, total) ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.split_progress, (done + 1).coerceAtMost(total), total), style = MaterialTheme.typography.titleSmall)
                        LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        } else {
            if (failed > 0) {
                Text(
                    stringResource(R.string.split_some_failed, failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(108.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(parts) { i, f ->
                    Box(
                        Modifier
                            .aspectRatio(0.8f)
                            .clip(RoundedCornerShape(12.dp)),
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(Uri.fromFile(f)).videoFrameMillis(500).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Text(
                            "${i + 1}/${parts.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

fun clock(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(t / 60, t % 60)
}
