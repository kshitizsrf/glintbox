package com.glintbox.app.ui.tools

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.glintbox.app.R
import com.glintbox.app.media.CollageLayout
import com.glintbox.app.media.MediaTools
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.FilterPill
import java.io.File

private val CollageBackgrounds = listOf(Color.White, Color(0xFF111827), Color(0xFFF5F0E6), Color(0xFF075E54), Color(0xFFDB2777))

@Composable
fun CollageScreen(vm: MainViewModel, uris: List<String>, onBack: () -> Unit) {
    val context = LocalContext.current
    val photos = uris.map(String::toUri)
    var layout by rememberSaveable { mutableStateOf(if (photos.size <= 3) CollageLayout.ROWS else CollageLayout.GRID) }
    var gaps by rememberSaveable { mutableStateOf(true) }
    var bg by rememberSaveable { mutableIntStateOf(0) }

    suspend fun render(): File? =
        MediaTools.collage(context, photos, layout, if (gaps) 24 else 0, CollageBackgrounds[bg].toArgb())

    val preview by produceState<File?>(null, layout, gaps, bg) { value = render() }
    val bitmap by produceState<android.graphics.Bitmap?>(null, preview) {
        value = preview?.let { MediaTools.loadBitmap(context, Uri.fromFile(it), maxSide = 900) }
    }

    ToolScreen(
        title = stringResource(R.string.tool_collage),
        onBack = onBack,
        bottomBar = {
            ResultActions(
                mime = "image/*",
                prepare = { listOfNotNull(preview ?: render()) },
                onSave = { vm.saveCreated(it) },
            )
        },
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            bitmap?.let {
                Image(
                    it.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(9f / 16f)
                        .shadow(8.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterPill(stringResource(R.string.collage_rows), layout == CollageLayout.ROWS, { layout = CollageLayout.ROWS })
            FilterPill(stringResource(R.string.collage_hero), layout == CollageLayout.HERO, { layout = CollageLayout.HERO })
            FilterPill(stringResource(R.string.collage_grid), layout == CollageLayout.GRID, { layout = CollageLayout.GRID })
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CollageBackgrounds.forEachIndexed { i, c ->
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (i == bg) 3.dp else 1.dp, if (i == bg) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(role = Role.RadioButton) { bg = i },
                )
            }
            Text(
                stringResource(R.string.collage_gaps),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            Switch(checked = gaps, onCheckedChange = { gaps = it })
        }
    }
}
