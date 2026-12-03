package com.glintbox.app.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.glintbox.app.R
import com.glintbox.app.media.CaptionPlace
import com.glintbox.app.media.MediaTools
import com.glintbox.app.media.PhotoAspect
import com.glintbox.app.media.PhotoEdit
import com.glintbox.app.media.PhotoEditor
import com.glintbox.app.media.PhotoFilter
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.FilterPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class PhotoTab(val label: Int) { FILTERS(R.string.edit_filters), ADJUST(R.string.edit_adjust), CROP(R.string.edit_crop), TEXT(R.string.edit_text) }

private val FilterNames = mapOf(
    PhotoFilter.ORIGINAL to R.string.filter_original,
    PhotoFilter.VIVID to R.string.filter_vivid,
    PhotoFilter.WARM to R.string.filter_warm,
    PhotoFilter.COOL to R.string.filter_cool,
    PhotoFilter.MONO to R.string.filter_mono,
    PhotoFilter.NOIR to R.string.filter_noir,
    PhotoFilter.VINTAGE to R.string.filter_vintage,
    PhotoFilter.FADE to R.string.filter_fade,
)

private val CaptionColors = listOf(Color.White, Color(0xFF111827), Color(0xFFFFD54F), Color(0xFFFF8A80), Color(0xFF80D8FF))

@Composable
fun PhotoEditorScreen(vm: MainViewModel, uri: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val source = uri.toUri()
    var tab by rememberSaveable { mutableStateOf(PhotoTab.FILTERS) }
    var edit by remember { mutableStateOf(PhotoEdit()) }

    // Work on a screen-sized copy for the preview; the full photo is only used when saving.
    val small by produceState<Bitmap?>(null, source) { value = MediaTools.loadBitmap(context, source, maxSide = 1280) }
    val thumb by produceState<Bitmap?>(null, small) {
        value = small?.let { s -> withContext(Dispatchers.Default) { Bitmap.createScaledBitmap(s, 144, (144f * s.height / s.width).toInt().coerceAtLeast(1), true) } }
    }
    val preview by produceState<Bitmap?>(null, small, edit) {
        value = small?.let { s -> withContext(Dispatchers.Default) { PhotoEditor.render(s, edit) } }
    }

    ToolScreen(
        title = stringResource(R.string.tool_photo_edit),
        onBack = onBack,
        bottomBar = {
            ResultActions(
                mime = "image/*",
                enabled = small != null,
                prepare = { listOfNotNull(PhotoEditor.export(context, source, edit)) },
                onSave = { vm.saveCreated(it) },
            )
        },
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val p = preview
            if (p == null) {
                CenteredBusy(stringResource(R.string.working))
            } else {
                Image(
                    p.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp)),
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhotoTab.entries.forEach { t -> FilterPill(stringResource(t.label), t == tab, { tab = t }) }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            when (tab) {
                PhotoTab.FILTERS -> Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PhotoFilter.entries.forEach { f ->
                        FilterThumb(
                            label = stringResource(FilterNames.getValue(f)),
                            bitmap = thumb?.let { remember(it, f) { PhotoEditor.render(it, PhotoEdit(filter = f)) } },
                            selected = edit.filter == f,
                            onClick = { edit = edit.copy(filter = f) },
                        )
                    }
                }
                PhotoTab.ADJUST -> Column {
                    AdjustRow(stringResource(R.string.adjust_brightness), edit.brightness) { edit = edit.copy(brightness = it) }
                    AdjustRow(stringResource(R.string.adjust_contrast), edit.contrast) { edit = edit.copy(contrast = it) }
                    AdjustRow(stringResource(R.string.adjust_saturation), edit.saturation) { edit = edit.copy(saturation = it) }
                }
                PhotoTab.CROP -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill(stringResource(R.string.aspect_original), edit.aspect == PhotoAspect.ORIGINAL, { edit = edit.copy(aspect = PhotoAspect.ORIGINAL) })
                        FilterPill(stringResource(R.string.aspect_status), edit.aspect == PhotoAspect.STATUS, { edit = edit.copy(aspect = PhotoAspect.STATUS) })
                        FilterPill("4:5", edit.aspect == PhotoAspect.PORTRAIT, { edit = edit.copy(aspect = PhotoAspect.PORTRAIT) })
                        FilterPill("1:1", edit.aspect == PhotoAspect.SQUARE, { edit = edit.copy(aspect = PhotoAspect.SQUARE) })
                    }
                    TextButton(onClick = { edit = edit.copy(turns = (edit.turns + 1) % 4) }) {
                        androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.RotateRight, null)
                        Text("  " + stringResource(R.string.action_rotate))
                    }
                }
                PhotoTab.TEXT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = edit.caption,
                        onValueChange = { edit = edit.copy(caption = it.take(140)) },
                        placeholder = { Text(stringResource(R.string.caption_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill(stringResource(R.string.place_top), edit.captionPlace == CaptionPlace.TOP, { edit = edit.copy(captionPlace = CaptionPlace.TOP) })
                        FilterPill(stringResource(R.string.place_middle), edit.captionPlace == CaptionPlace.CENTER, { edit = edit.copy(captionPlace = CaptionPlace.CENTER) })
                        FilterPill(stringResource(R.string.place_bottom), edit.captionPlace == CaptionPlace.BOTTOM, { edit = edit.copy(captionPlace = CaptionPlace.BOTTOM) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CaptionColors.forEach { c ->
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        if (edit.captionColor == c.toArgb()) 3.dp else 1.dp,
                                        if (edit.captionColor == c.toArgb()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        CircleShape,
                                    )
                                    .clickable(role = Role.RadioButton) { edit = edit.copy(captionColor = c.toArgb()) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterThumb(label: String, bitmap: Bitmap?, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(72.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            bitmap?.let {
                Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun AdjustRow(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(96.dp))
        Slider(value = value, onValueChange = onChange, valueRange = -1f..1f, modifier = Modifier.weight(1f))
    }
}
