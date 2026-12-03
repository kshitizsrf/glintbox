package com.glintbox.app.ui.onboarding

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.R
import com.glintbox.app.data.model.AccessState
import com.glintbox.app.data.model.WaSource
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.common.rememberFolderAccess
import com.glintbox.app.ui.components.AppBackground
import com.glintbox.app.ui.components.IconBadge
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.PrimaryButton
import com.glintbox.app.ui.components.successColors
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 3

@Composable
fun OnboardingScreen(
    vm: MainViewModel,
    onFinish: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val pager = rememberPagerState { PAGE_COUNT }
    val scope = rememberCoroutineScope()
    val folderAccess = rememberFolderAccess(vm)
    val access by vm.access.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    AppBackground {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (page) {
                        0 -> WelcomePage()
                        1 -> NotePage(onOpenPrivacy)
                        else -> AccessPage(
                            sources = settings?.enabledSources.orEmpty().sortedBy { it.ordinal },
                            access = access,
                            isInstalled = vm::isInstalled,
                            onGrant = folderAccess.requestStatusAccess,
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PageDots(count = PAGE_COUNT, current = pager.currentPage, modifier = Modifier.weight(1f))
                val last = pager.currentPage == PAGE_COUNT - 1
                PrimaryButton(
                    text = stringResource(
                        when {
                            last -> R.string.action_get_started
                            pager.currentPage == 1 -> R.string.action_i_agree
                            else -> R.string.action_next
                        },
                    ),
                    onClick = {
                        if (last) onFinish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    },
                )
            }
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == current) 20.dp else 8.dp, label = "dot")
            Box(
                Modifier
                    .height(8.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            )
        }
    }
}

@Composable
private fun WelcomePage() {
    Column(Modifier.fillMaxWidth()) {
        AppIcon(size = 72.dp)
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.onboarding_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        Point(Icons.Rounded.Download, R.string.feature_save)
        Point(Icons.Rounded.Block, R.string.feature_no_ads)
        Point(Icons.Rounded.PhoneAndroid, R.string.feature_private)
    }
}

/**
 * The launcher icon, drawn from its two adaptive-icon layers (painterResource can't load mipmaps).
 * Launchers show only the middle 72 of the 108dp layers, so zoom by 1.5 to frame it the same way.
 */
@Composable
private fun AppIcon(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f)),
    ) {
        val launcherFraming = Modifier.matchParentSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
        Image(painterResource(R.drawable.ic_launcher_background), null, launcherFraming, contentScale = ContentScale.Crop)
        Image(painterResource(R.drawable.ic_launcher_foreground), null, launcherFraming, contentScale = ContentScale.Crop)
    }
}

@Composable
private fun Point(icon: ImageVector, text: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun NotePage(onOpenPrivacy: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.respect_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))
        Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            Bullet(Icons.Rounded.Info, stringResource(R.string.respect_point_affiliation))
            Bullet(Icons.Rounded.Handshake, stringResource(R.string.respect_point_consent))
            Bullet(Icons.Rounded.PhoneAndroid, stringResource(R.string.respect_point_local))
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onOpenPrivacy) { Text(stringResource(R.string.read_privacy_policy)) }
    }
}

@Composable
private fun Bullet(icon: ImageVector, text: String) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AccessPage(
    sources: List<WaSource>,
    access: Map<WaSource, AccessState>,
    isInstalled: (WaSource) -> Boolean,
    onGrant: (WaSource) -> Unit,
) {
    val (success, _) = successColors()
    // Only offer the apps that are actually on this phone (fall back to all if neither is).
    val shown = sources.filter(isInstalled).ifEmpty { sources }
    Column(Modifier.fillMaxWidth()) {
        IconBadge(Icons.Rounded.LockOpen, size = 56.dp)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.onboarding_access_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.onboarding_access_desc),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        shown.forEach { source ->
            val granted = access[source] == AccessState.GRANTED
            Panel(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(source.labelRes),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (granted) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.source_access_granted),
                            tint = success,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(28.dp),
                        )
                    } else {
                        PrimaryButton(text = stringResource(R.string.action_allow), onClick = { onGrant(source) })
                    }
                }
            }
        }
        Text(
            stringResource(R.string.onboarding_access_skip),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
