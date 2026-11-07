package com.glintbox.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import coil3.video.videoFrameMillis
import com.glintbox.app.R
import com.glintbox.app.data.model.StatusMedia
import com.glintbox.app.util.relativeTime

private val Overlay = Color.Black.copy(alpha = 0.5f)

/** Pulsing grey tile shown while statuses load. [alpha] comes from one shared transition. */
@Composable
fun PlaceholderTile(alpha: () -> Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(0.8f)
            .graphicsLayer { this.alpha = alpha() }
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StatusTile(
    item: StatusMedia,
    isSaved: Boolean,
    isSaving: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    showQuickSave: Boolean,
    showTime: Boolean = true,
    favorite: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQuickSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val (success, onSuccess) = successColors()
    val shape = RoundedCornerShape(12.dp)
    val scale by animateFloatAsState(if (selected) 0.94f else 1f, label = "tile-scale")
    val description = stringResource(
        if (item.isVideo) R.string.cd_video_status else R.string.cd_image_status,
        relativeTime(item.modified),
    )

    Box(
        modifier = modifier
            .aspectRatio(0.8f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .then(if (selected) Modifier.border(3.dp, colors.primary, shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = description },
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.uri)
                .size(Size(480, 600))
                .videoFrameMillis(1_000)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Overlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, stringResource(R.string.badge_video), tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }

        if (showTime) Text(
            text = relativeTime(item.modified),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Overlay)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )

        if (showQuickSave && !selectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(44.dp) // touch target
                    .clip(CircleShape)
                    .clickable(enabled = !isSaving && !isSaved, role = Role.Button, onClick = onQuickSave),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isSaved) success else Overlay),
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = if (isSaved) onSuccess else Color.White
                    when {
                        isSaving -> CircularProgressIndicator(Modifier.size(16.dp), color = tint, strokeWidth = 2.dp)
                        isSaved -> Icon(Icons.Rounded.Check, stringResource(R.string.cd_saved), tint = tint, modifier = Modifier.size(20.dp))
                        else -> Icon(Icons.Rounded.Download, stringResource(R.string.action_save), tint = tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        if (favorite && !selectionMode) {
            Icon(
                Icons.Rounded.Star,
                contentDescription = stringResource(R.string.filter_favorites),
                tint = Color(0xFFFFC94D),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Overlay)
                    .padding(3.dp),
            )
        }

        AnimatedVisibility(
            visible = selectionMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.primary else Overlay)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.cd_selected),
                        tint = colors.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
