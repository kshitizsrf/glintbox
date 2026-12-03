package com.glintbox.app.ui.tools

import android.app.Activity
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import com.glintbox.app.R
import com.glintbox.app.media.MediaTools
import com.glintbox.app.media.StickerShape
import com.glintbox.app.media.StickerStore
import com.glintbox.app.media.addStickerPackIntent
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.FilterPill
import com.glintbox.app.ui.home.MessageCard
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.ui.components.SecondaryButton
import java.io.File

/** Checkerboard-free "transparent" backdrop so cut-outs read clearly in both themes. */
private val StickerBackdrop = Color(0x14808080)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerScreen(vm: MainViewModel, startWith: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val packs by vm.stickerPacks.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(startWith?.let(Uri::parse)) }
    var removing by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) { vm.loadStickerPacks() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> editing = uri }
    val addToWhatsApp = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_CANCELED && result.data?.getStringExtra("validation_error") != null) {
            vm.message(R.string.msg_sticker_rejected)
        }
    }

    fun sendToWhatsApp(pack: StickerStore.Pack) {
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
        if (pkg == null) {
            vm.message(R.string.app_not_installed, "WhatsApp")
            return
        }
        try {
            addToWhatsApp.launch(addStickerPackIntent(pack, pkg))
        } catch (_: ActivityNotFoundException) {
            vm.message(R.string.msg_sticker_rejected)
        }
    }

    editing?.let { uri ->
        StickerEditor(
            uri = uri,
            onCancel = { editing = null },
            onAdd = { sticker ->
                vm.addSticker(sticker)
                editing = null
            },
        )
        return
    }

    removing?.let { (packId, file) ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.sticker_remove_title)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeSticker(packId, file)
                    removing = null
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    ToolScreen(
        title = stringResource(R.string.tool_sticker),
        onBack = onBack,
        bottomBar = {
            PrimaryButton(
                text = stringResource(R.string.sticker_new),
                icon = Icons.Rounded.AddPhotoAlternate,
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        if (packs.isEmpty()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                MessageCard(Icons.Rounded.EmojiEmotions, stringResource(R.string.sticker_empty_title), stringResource(R.string.sticker_empty_desc))
            }
            return@ToolScreen
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(84.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            packs.forEach { pack ->
                item(key = "head-${pack.id}", span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(pack.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (pack.canAddToWhatsApp) pluralStringResource(R.plurals.sticker_count, pack.stickers.size, pack.stickers.size)
                                else pluralStringResource(R.plurals.sticker_need_more, StickerStore.MIN_STICKERS - pack.stickers.size, StickerStore.MIN_STICKERS - pack.stickers.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (pack.canAddToWhatsApp) {
                            SecondaryButton(text = stringResource(R.string.sticker_add_whatsapp), onClick = { sendToWhatsApp(pack) })
                        }
                    }
                }
                items(pack.stickers, key = { "${pack.id}/$it" }) { file ->
                    AsyncImage(
                        model = File(vm.stickerStore.packDir(pack.id), file),
                        contentDescription = null,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(StickerBackdrop)
                            .combinedClickable(onClick = {}, onLongClick = { removing = pack.id to file })
                            .padding(6.dp),
                    )
                }
            }
            item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.sticker_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** Preview of one sticker with "remove background" and shape options. */
@Composable
private fun StickerEditor(uri: Uri, onCancel: () -> Unit, onAdd: (Bitmap) -> Unit) {
    val context = LocalContext.current
    var cutoutOn by remember { mutableStateOf(true) }
    var shape by remember { mutableStateOf(StickerShape.ROUNDED) }

    BackHandler(onBack = onCancel)

    val source by produceState<Bitmap?>(null, uri) { value = MediaTools.loadBitmap(context, uri, maxSide = 1024) }
    // The person cut-out runs once per photo; until it finishes the preview shows a spinner.
    var cutout by remember { mutableStateOf<Bitmap?>(null) }
    var cutoutDone by remember { mutableStateOf(false) }
    var notReady by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        val s = source ?: return@LaunchedEffect
        // First use downloads the model through Play services; keep retrying quietly for ~2 min
        // so the cut-out appears on its own instead of asking the user to pick the photo again.
        repeat(30) { attempt ->
            if (attempt > 0) delay(4_000)
            when (val r = MediaTools.removeBackground(context, s)) {
                is MediaTools.Cutout.Done -> { cutout = r.bitmap; notReady = false; cutoutDone = true; return@LaunchedEffect }
                MediaTools.Cutout.NothingFound -> { notReady = false; cutoutDone = true; return@LaunchedEffect }
                MediaTools.Cutout.NotReady -> { notReady = true; cutoutDone = true }
            }
        }
    }
    val noPerson = cutoutDone && cutout == null
    val useCutout = cutoutOn && cutout != null
    val sticker by produceState<Bitmap?>(null, source, cutoutDone, useCutout, shape) {
        val s = source ?: return@produceState
        if (!cutoutDone) return@produceState
        value = MediaTools.makeSticker(s, if (useCutout) cutout else null, shape)
    }

    ToolScreen(
        title = stringResource(R.string.sticker_new),
        onBack = onCancel,
        bottomBar = {
            PrimaryButton(
                text = stringResource(R.string.sticker_add_to_pack),
                enabled = sticker != null,
                onClick = { sticker?.let(onAdd) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            val s = sticker
            if (s == null) {
                CenteredBusy(stringResource(R.string.working))
            } else {
                Image(
                    s.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(StickerBackdrop),
                )
            }
        }
        Panel(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.sticker_remove_bg), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(
                            when {
                                notReady -> R.string.sticker_cutout_not_ready
                                noPerson -> R.string.sticker_no_person
                                else -> R.string.sticker_remove_bg_desc
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = useCutout, enabled = cutout != null, onCheckedChange = { cutoutOn = it })
            }
            if (!useCutout) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPill(stringResource(R.string.shape_rounded), shape == StickerShape.ROUNDED, { shape = StickerShape.ROUNDED })
                    FilterPill(stringResource(R.string.shape_circle), shape == StickerShape.CIRCLE, { shape = StickerShape.CIRCLE })
                    FilterPill(stringResource(R.string.shape_square), shape == StickerShape.SQUARE, { shape = StickerShape.SQUARE })
                }
            }
        }
        Spacer(Modifier.size(8.dp))
    }
}
