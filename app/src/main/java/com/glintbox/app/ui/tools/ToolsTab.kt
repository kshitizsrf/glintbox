package com.glintbox.app.ui.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop169
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.glintbox.app.R
import com.glintbox.app.ui.components.TopBar
import com.glintbox.app.ui.theme.LocalGlint

/** What the Create tab can open. Single-file tools carry the picked file. */
sealed interface ToolLaunch {
    data object TextStatus : ToolLaunch
    data class Collage(val uris: List<String>) : ToolLaunch
    data class Split(val uri: String) : ToolLaunch
    data class Trim(val uri: String) : ToolLaunch
    data object Stickers : ToolLaunch
    data class Mixer(val uris: List<String>) : ToolLaunch
    data class PhotoEdit(val uri: String) : ToolLaunch
    data class VideoEdit(val uri: String) : ToolLaunch

    /** Sticker maker opened straight on one photo (from the viewer). */
    data class Sticker(val uri: String) : ToolLaunch
    data class Audio(val uri: String) : ToolLaunch
    data class Fit(val uri: String) : ToolLaunch
}

private data class Tool(
    val icon: ImageVector,
    val title: Int,
    val desc: Int,
    /** Each tool gets its own hue so the grid is easy to scan. */
    val hue: Color,
    val open: () -> Unit,
)

@Composable
fun ToolsTab(onLaunch: (ToolLaunch) -> Unit) {
    val videoForSplit = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onLaunch(ToolLaunch.Split(it.toString())) }
    }
    val videoForTrim = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onLaunch(ToolLaunch.Trim(it.toString())) }
    }
    val videoForAudio = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onLaunch(ToolLaunch.Audio(it.toString())) }
    }
    val photoForFit = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onLaunch(ToolLaunch.Fit(it.toString())) }
    }
    val photosForCollage = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        if (uris.isNotEmpty()) onLaunch(ToolLaunch.Collage(uris.map { it.toString() }))
    }
    val clipsForMixer = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris ->
        if (uris.isNotEmpty()) onLaunch(ToolLaunch.Mixer(uris.map { it.toString() }))
    }
    val photoForEdit = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onLaunch(ToolLaunch.PhotoEdit(it.toString())) }
    }
    val videoForEdit = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onLaunch(ToolLaunch.VideoEdit(it.toString())) }
    }
    val both = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
    val videos = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    val tools = listOf(
        Tool(Icons.Rounded.TextFields, R.string.tool_text, R.string.tool_text_desc, Color(0xFF7C4DFF)) { onLaunch(ToolLaunch.TextStatus) },
        Tool(Icons.Rounded.MovieFilter, R.string.tool_mixer, R.string.tool_mixer_desc, Color(0xFF0097A7)) { clipsForMixer.launch(both) },
        Tool(Icons.Rounded.Tune, R.string.tool_photo_edit, R.string.tool_photo_edit_desc, Color(0xFF43A047)) { photoForEdit.launch(images) },
        Tool(Icons.Rounded.VideoSettings, R.string.tool_video_edit, R.string.tool_video_edit_desc, Color(0xFF3949AB)) { videoForEdit.launch(videos) },
        Tool(Icons.Rounded.Splitscreen, R.string.tool_split, R.string.tool_split_desc, Color(0xFF1E88E5)) { videoForSplit.launch(videos) },
        Tool(Icons.Rounded.EmojiEmotions, R.string.tool_sticker, R.string.tool_sticker_desc, Color(0xFFF4511E)) { onLaunch(ToolLaunch.Stickers) },
        Tool(Icons.Rounded.Dashboard, R.string.tool_collage, R.string.tool_collage_desc, Color(0xFFD81B60)) { photosForCollage.launch(images) },
        Tool(Icons.Rounded.ContentCut, R.string.tool_trim, R.string.tool_trim_desc, Color(0xFF00897B)) { videoForTrim.launch(videos) },
        Tool(Icons.Rounded.Crop169, R.string.tool_fit, R.string.tool_fit_desc, Color(0xFFF9A825)) { photoForFit.launch(images) },
        Tool(Icons.Rounded.AudioFile, R.string.tool_audio, R.string.tool_audio_desc, Color(0xFF5E35B1)) { videoForAudio.launch(videos) },
    )

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                TopBar(title = stringResource(R.string.tab_create))
                Text(
                    stringResource(R.string.create_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
        }
        // The two most used tools get full-width cards; the rest sit two to a row.
        tools.take(2).forEach { tool ->
            item(key = tool.title, span = { GridItemSpan(maxLineSpan) }) { ToolCard(tool, wide = true) }
        }
        items(tools.drop(2), key = { it.title }) { tool -> ToolCard(tool) }
    }
}

@Composable
private fun ToolCard(tool: Tool, wide: Boolean = false) {
    val dark = LocalGlint.current.isDark
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    // A soft wash of the tool's colour, fading into the card.
    val wash = Brush.linearGradient(
        listOf(
            tool.hue.copy(alpha = if (dark) 0.30f else 0.16f).compositeOver(surface),
            tool.hue.copy(alpha = if (dark) 0.06f else 0.03f).compositeOver(surface),
        ),
    )
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (wide) 120.dp else 150.dp)
            .clip(shape)
            .background(wash, shape)
            .border(1.dp, tool.hue.copy(alpha = if (dark) 0.25f else 0.14f), shape)
            .clickable(role = Role.Button, onClick = tool.open)
            .padding(16.dp),
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tool.hue),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Icon(tool.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(tool.title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(
            stringResource(tool.desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
