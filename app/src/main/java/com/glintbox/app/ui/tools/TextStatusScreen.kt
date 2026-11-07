package com.glintbox.app.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glintbox.app.R
import com.glintbox.app.media.MediaTools
import com.glintbox.app.media.StatusFont
import com.glintbox.app.media.TextAlign
import com.glintbox.app.media.TextStatusSpec
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.components.FilterPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Backgrounds: calm solids first, then a few soft two-colour gradients. */
private val Backgrounds: List<List<Color>> = listOf(
    listOf(Color(0xFF111827)),
    listOf(Color(0xFF075E54)),
    listOf(Color(0xFF1E3A8A)),
    listOf(Color(0xFF7F1D1D)),
    listOf(Color(0xFFF5F0E6)),
    listOf(Color(0xFF4C1D95), Color(0xFFDB2777)),
    listOf(Color(0xFF0F766E), Color(0xFF65A30D)),
    listOf(Color(0xFFEA580C), Color(0xFFFBBF24)),
    listOf(Color(0xFF0EA5E9), Color(0xFF6366F1)),
    listOf(Color(0xFF1F2937), Color(0xFF4B5563)),
    listOf(Color(0xFFFDA4AF), Color(0xFFFDE68A)),
)

private val FontNames = mapOf(
    StatusFont.CLEAN to (FontFamily.SansSerif to FontWeight.Bold),
    StatusFont.CLASSIC to (FontFamily.Serif to FontWeight.Bold),
    StatusFont.LIGHT to (FontFamily.SansSerif to FontWeight.Light),
    StatusFont.MONO to (FontFamily.Monospace to FontWeight.Bold),
    StatusFont.CONDENSED to (FontFamily.SansSerif to FontWeight.Black),
)

@Composable
fun TextStatusScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val hint = stringResource(R.string.text_status_hint)
    var text by rememberSaveable { mutableStateOf("") }
    var bg by rememberSaveable { mutableIntStateOf(5) }
    var font by rememberSaveable { mutableStateOf(StatusFont.CLEAN) }
    var align by rememberSaveable { mutableStateOf(TextAlign.CENTER) }

    val colors = Backgrounds[bg]
    // Dark text on the light backgrounds, white everywhere else.
    val light = colors.first().let { (it.red * 0.3f + it.green * 0.59f + it.blue * 0.11f) > 0.7f }
    val spec = TextStatusSpec(
        text = text.ifBlank { hint },
        background = colors.map { it.toArgb() },
        textColor = if (light) Color(0xFF1F2937).toArgb() else Color.White.toArgb(),
        font = font,
        align = align,
    )
    // Live preview drawn by the same code that makes the final image, at a third of the size.
    val preview by produceState<Bitmap?>(null, spec) {
        value = withContext(Dispatchers.Default) { MediaTools.drawTextStatus(spec, 360, 640) }
    }

    ToolScreen(
        title = stringResource(R.string.tool_text),
        onBack = onBack,
        bottomBar = {
            ResultActions(
                mime = "image/*",
                enabled = text.isNotBlank(),
                prepare = { listOf(MediaTools.renderTextStatus(context, spec)) },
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
            preview?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(9f / 16f)
                        .shadow(8.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }

        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(700) },
            placeholder = { Text(hint) },
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Backgrounds.forEachIndexed { i, c ->
                val shape = CircleShape
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(shape)
                        .background(if (c.size == 1) Brush.linearGradient(listOf(c[0], c[0])) else Brush.linearGradient(c), shape)
                        .border(if (i == bg) 3.dp else 1.dp, if (i == bg) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, shape)
                        .clickable(role = Role.RadioButton) { bg = i },
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusFont.entries.forEach { f ->
                    val (family, weight) = FontNames.getValue(f)
                    FilterPill(text = "Aa", selected = f == font, onClick = { font = f }, fontFamily = family, fontWeight = weight)
                }
            }
            IconButton(onClick = {
                align = when (align) {
                    TextAlign.START -> TextAlign.CENTER
                    TextAlign.CENTER -> TextAlign.END
                    TextAlign.END -> TextAlign.START
                }
            }) {
                Icon(
                    when (align) {
                        TextAlign.START -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                        TextAlign.CENTER -> Icons.Rounded.FormatAlignCenter
                        TextAlign.END -> Icons.AutoMirrored.Rounded.FormatAlignRight
                    },
                    contentDescription = stringResource(R.string.text_align),
                )
            }
        }
    }
}
