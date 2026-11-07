package com.glintbox.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.R
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.common.rememberFolderAccess
import com.glintbox.app.ui.components.AppBackground
import com.glintbox.app.ui.components.StatusBarScrim
import com.glintbox.app.ui.tools.ToolLaunch
import com.glintbox.app.ui.tools.ToolsTab

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenViewer: (index: Int, savedMode: Boolean) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTrash: () -> Unit,
    onLaunchTool: (ToolLaunch) -> Unit,
    onOpenSupport: () -> Unit,
    onOpenStorage: () -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val savedUnlocked by vm.savedUnlocked.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabRequest by vm.tabRequest.collectAsStateWithLifecycle()
    LaunchedEffect(tabRequest) {
        tabRequest?.let {
            tab = it
            vm.consumeTabRequest()
        }
    }
    val folderAccess = rememberFolderAccess(vm)

    // Registered first so that tab-level handlers (e.g. clearing a selection) take priority.
    BackHandler(enabled = tab != 0) { tab = 0 }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    AppBackground {
        Column {
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "home-tabs",
                ) { current ->
                    when (current) {
                        TAB_STATUSES -> StatusesTab(vm, folderAccess, onOpenViewer)
                        TAB_SAVED ->
                            if (settings?.lockSaved == true && !savedUnlocked) {
                                LockedSaved(onUnlocked = vm::unlockSaved)
                            } else {
                                SavedTab(vm, folderAccess, onOpenViewer, onOpenSettings = { tab = TAB_SETTINGS }, onOpenTrash = onOpenTrash)
                            }
                        TAB_CREATE -> ToolsTab(onLaunch = onLaunchTool)
                        else -> SettingsTab(vm, folderAccess, onOpenAbout, onOpenPrivacy, onOpenSupport, onOpenStorage)
                    }
                }
                StatusBarScrim()
            }
            HomeNavBar(selected = tab, onSelect = { tab = it })
        }
    }
}

private data class NavEntry(val icon: ImageVector, val label: Int)

const val TAB_STATUSES = 0
const val TAB_SAVED = 1
const val TAB_CREATE = 2
const val TAB_SETTINGS = 3

private val NavEntries = listOf(
    NavEntry(Icons.Rounded.DonutLarge, R.string.tab_statuses),
    NavEntry(Icons.Rounded.PhotoLibrary, R.string.tab_saved),
    NavEntry(Icons.Rounded.AutoFixHigh, R.string.tab_create),
    NavEntry(Icons.Rounded.Settings, R.string.tab_settings),
)

@Composable
private fun HomeNavBar(selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.outlineVariant)
        NavigationBar(containerColor = colors.surfaceContainerLow, tonalElevation = 0.dp) {
            NavEntries.forEachIndexed { index, entry ->
                NavigationBarItem(
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    icon = { Icon(entry.icon, contentDescription = null) },
                    label = { Text(stringResource(entry.label)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onPrimaryContainer,
                        selectedTextColor = colors.onSurface,
                        indicatorColor = colors.primaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
