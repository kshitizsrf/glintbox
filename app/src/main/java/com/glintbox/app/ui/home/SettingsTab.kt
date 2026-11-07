package com.glintbox.app.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DriveFolderUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.BuildConfig
import com.glintbox.app.R
import com.glintbox.app.data.SaveRepository
import com.glintbox.app.data.model.AccessState
import com.glintbox.app.data.model.SaveTarget
import com.glintbox.app.data.model.ThemeMode
import com.glintbox.app.data.model.WaSource
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.common.FolderAccess
import com.glintbox.app.ui.components.FilterPill
import com.glintbox.app.ui.components.Panel
import com.glintbox.app.ui.components.SectionLabel
import com.glintbox.app.ui.components.TopBar
import com.glintbox.app.ui.theme.PaletteOrder
import com.glintbox.app.ui.theme.isAppInDarkTheme
import com.glintbox.app.ui.theme.spec
import com.glintbox.app.util.Intents
import com.glintbox.app.util.Notifications

@Composable
fun SettingsTab(
    vm: MainViewModel,
    folderAccess: FolderAccess,
    onOpenAbout: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenStorage: () -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val saved by vm.saved.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dark = isAppInDarkTheme(s)
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val isCustom = (saved.target as? SaveTarget.Tree)?.isDefault == false
    var showDirectChat by rememberSaveable { mutableStateOf(false) }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setAutoSaveNotify(granted)
    }

    if (showDirectChat) DirectChatDialog(onDismiss = { showDirectChat = false })

    LazyColumn(
        // Centered, readable column on tablets and unfolded foldables.
        modifier = Modifier
            .fillMaxSize()
            .wrapContentWidth()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { TopBar(title = stringResource(R.string.settings_title)) }

        // -------------------------------------------------------------- saving
        item {
            SettingsSection(stringResource(R.string.section_saving)) {
                SettingRow(Icons.Rounded.Folder, stringResource(R.string.save_folder), saved.pathLabel)
                if (vm.needsSafForDefault && s.defaultTreeUri == null && !isCustom) {
                    SettingRow(
                        icon = Icons.Rounded.CreateNewFolder,
                        title = stringResource(R.string.action_setup_default),
                        subtitle = stringResource(R.string.setup_default_desc, SaveRepository.DEFAULT_FOLDER),
                        onClick = folderAccess.requestDefaultSaveFolder,
                    )
                }
                if (!vm.needsSafForDefault && !vm.hasLegacyWrite()) {
                    SettingRow(
                        icon = Icons.Rounded.LockOpen,
                        title = stringResource(R.string.action_allow_storage),
                        subtitle = null,
                        onClick = folderAccess.requestLegacyPermissions,
                    )
                }
                SettingRow(
                    icon = Icons.Rounded.DriveFolderUpload,
                    title = stringResource(R.string.action_choose_other_folder),
                    subtitle = null,
                    onClick = folderAccess.requestCustomSaveFolder,
                )
                if (isCustom) {
                    SettingRow(
                        icon = Icons.Rounded.Restore,
                        title = stringResource(R.string.action_use_default),
                        subtitle = null,
                        onClick = { vm.resetSaveLocation() },
                    )
                }
                Divider()
                SwitchRow(
                    icon = Icons.Rounded.AutoMode,
                    title = stringResource(R.string.setting_auto_save),
                    subtitle = stringResource(R.string.setting_auto_save_desc),
                    checked = s.autoSave,
                    onChange = { vm.setAutoSave(it) },
                )
                if (s.autoSave) {
                    SwitchRow(
                        icon = Icons.Rounded.Notifications,
                        title = stringResource(R.string.setting_auto_save_notify),
                        subtitle = stringResource(R.string.setting_auto_save_notify_desc),
                        checked = s.autoSaveNotify && Notifications.canPost(context),
                        onChange = { on ->
                            if (on && !Notifications.canPost(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                vm.setAutoSaveNotify(on)
                            }
                        },
                    )
                    SwitchRow(
                        icon = Icons.Rounded.Movie,
                        title = stringResource(R.string.setting_auto_save_videos),
                        subtitle = stringResource(R.string.setting_auto_save_videos_desc),
                        checked = s.autoSaveVideos,
                        onChange = { vm.setAutoSaveVideos(it) },
                    )
                }
            }
        }

        // -------------------------------------------------------------- privacy
        item {
            val activity = androidx.activity.compose.LocalActivity.current as? androidx.fragment.app.FragmentActivity
            val lockAvailable = canLockApp(context)
            val promptTitle = stringResource(R.string.lock_prompt_title)
            SettingsSection(stringResource(R.string.section_privacy)) {
                SwitchRow(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.setting_lock),
                    subtitle = stringResource(if (lockAvailable) R.string.setting_lock_desc else R.string.setting_lock_unavailable),
                    checked = s.lockSaved && lockAvailable,
                    onChange = { on ->
                        if (!lockAvailable) return@SwitchRow
                        // Confirm it's really the owner before turning the lock on or off.
                        if (activity != null) askToUnlock(activity, promptTitle) { vm.setLockSaved(on) } else vm.setLockSaved(on)
                    },
                )
                SettingRow(Icons.Rounded.Storage, stringResource(R.string.storage_title), stringResource(R.string.storage_row_desc), onClick = onOpenStorage)
            }
        }

        // ---------------------------------------------------------------- apps
        item {
            SettingsSection(stringResource(R.string.section_apps)) {
                WaSource.entries.forEach { source ->
                    val granted = access[source] == AccessState.GRANTED
                    val installed = vm.isInstalled(source)
                    val enabled = source in s.enabledSources
                    SettingRow(
                        icon = Icons.Rounded.Smartphone,
                        title = stringResource(source.labelRes),
                        subtitle = stringResource(
                            when {
                                !installed -> R.string.source_not_installed
                                !enabled -> R.string.source_hidden
                                granted -> R.string.source_access_granted
                                else -> R.string.source_access_needed
                            },
                        ),
                        onClick = if (enabled && installed) ({ folderAccess.requestStatusAccess(source) }) else null,
                        trailing = {
                            if (installed) Switch(checked = enabled, onCheckedChange = { vm.setSourceEnabled(source, it) })
                        },
                    )
                }
            }
        }

        // -------------------------------------------------------------- look
        item {
            SettingsSection(stringResource(R.string.section_look)) {
                SettingRow(Icons.Rounded.DarkMode, stringResource(R.string.setting_theme), null)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 56.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterPill(stringResource(R.string.theme_system), s.themeMode == ThemeMode.SYSTEM, { vm.setThemeMode(ThemeMode.SYSTEM) })
                    FilterPill(stringResource(R.string.theme_light), s.themeMode == ThemeMode.LIGHT, { vm.setThemeMode(ThemeMode.LIGHT) })
                    FilterPill(stringResource(R.string.theme_dark), s.themeMode == ThemeMode.DARK, { vm.setThemeMode(ThemeMode.DARK) })
                }

                SettingRow(
                    Icons.Rounded.Palette,
                    stringResource(R.string.setting_palette),
                    stringResource(if (s.dynamicColor) R.string.palette_wallpaper else s.palette.spec().nameRes),
                )
                FlowRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp, end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PaletteOrder.forEach { palette ->
                        val spec = palette.spec()
                        ColorSwatch(
                            color = if (dark) spec.dark else spec.light,
                            name = stringResource(spec.nameRes),
                            selected = palette == s.palette && !s.dynamicColor,
                            onClick = {
                                vm.setPalette(palette)
                                if (s.dynamicColor) vm.setDynamicColor(false)
                            },
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        ColorSwatch(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            name = stringResource(R.string.palette_wallpaper),
                            selected = s.dynamicColor,
                            icon = Icons.Rounded.Wallpaper,
                            onClick = { vm.setDynamicColor(true) },
                        )
                    }
                }

                if (dark) {
                    SwitchRow(
                        icon = Icons.Rounded.DarkMode,
                        title = stringResource(R.string.setting_amoled),
                        subtitle = stringResource(R.string.setting_amoled_desc),
                        checked = s.amoled,
                        onChange = { vm.setAmoled(it) },
                    )
                }
            }
        }

        // ---------------------------------------------------------------- more
        item {
            SettingsSection(stringResource(R.string.section_more)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    SettingRow(
                        Icons.Rounded.Translate,
                        stringResource(R.string.setting_language),
                        java.util.Locale.getDefault().let { it.getDisplayLanguage(it).replaceFirstChar(Char::uppercase) },
                        onClick = { Intents.openLanguageSettings(context) },
                    )
                }
                SettingRow(Icons.AutoMirrored.Rounded.Chat, stringResource(R.string.direct_chat_title), null, onClick = { showDirectChat = true })
                SettingRow(Icons.Rounded.Favorite, stringResource(R.string.support_title), stringResource(R.string.support_row_desc), onClick = onOpenSupport)
                SettingRow(Icons.Rounded.Star, stringResource(R.string.action_rate), null, onClick = { Intents.rateApp(context) })
                SettingRow(Icons.Rounded.Share, stringResource(R.string.action_share_app), null, onClick = { Intents.shareApp(context) })
                SettingRow(Icons.Rounded.Mail, stringResource(R.string.action_feedback), null, onClick = { Intents.emailSupport(context) })
                SettingRow(Icons.Rounded.Info, stringResource(R.string.about_title), null, onClick = onOpenAbout)
                SettingRow(Icons.Rounded.Policy, stringResource(R.string.privacy_title), null, onClick = onOpenPrivacy)
            }
        }

        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.version_label, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (s.totalSaved > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        pluralStringResource(R.plurals.lifetime_saves, s.totalSaved, s.totalSaved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionLabel(title)
        Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp), content = content)
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    },
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (!subtitle.isNullOrEmpty()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SettingRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        onClick = { onChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}

@Composable
private fun ColorSwatch(
    color: Color,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .border(2.dp, if (selected) colors.onSurface else Color.Transparent, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = name
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = if (icon != null) colors.onSurface else if (color.luminance() > 0.45f) Color.Black else Color.White,
                modifier = Modifier.size(20.dp),
            )
            icon != null -> Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}
