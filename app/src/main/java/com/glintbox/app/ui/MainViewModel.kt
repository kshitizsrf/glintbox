package com.glintbox.app.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glintbox.app.R
import com.glintbox.app.appContainer
import com.glintbox.app.data.StatusFolderMissingException
import com.glintbox.app.data.model.AccentPalette
import com.glintbox.app.data.model.AccessState
import com.glintbox.app.data.model.AppSettings
import com.glintbox.app.data.model.SaveResult
import com.glintbox.app.data.model.SaveTarget
import com.glintbox.app.data.model.StatusMedia
import com.glintbox.app.data.model.ThemeMode
import com.glintbox.app.data.model.WaSource
import com.glintbox.app.data.storage.Saf
import com.glintbox.app.util.InAppReview
import com.glintbox.app.work.AutoSaveWorker
import android.graphics.Bitmap
import com.glintbox.app.data.model.MediaType
import com.glintbox.app.media.StickerStore
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class StatusesState(
    val loading: Boolean = true,
    val source: WaSource = WaSource.WHATSAPP,
    val access: AccessState = AccessState.GRANTED,
    val installed: Boolean = true,
    val items: List<StatusMedia> = emptyList(),
)

@Immutable
data class SavedState(
    val loading: Boolean = true,
    val target: SaveTarget? = null,
    val pathLabel: String = "",
    val items: List<StatusMedia> = emptyList(),
) {
    val names: Set<String> = items.mapTo(HashSet()) { it.name }
}

@Immutable
data class UiMessage(@param:StringRes val res: Int, val args: List<Any> = emptyList())

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val container = app.appContainer
    private val settingsRepo = container.settings
    private val statusRepo = container.statuses
    private val saveRepo = container.saves
    private val trashRepo = container.trash
    val stickerStore = container.stickers
    val support = container.support

    val settings: StateFlow<AppSettings?> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _statuses = MutableStateFlow(StatusesState())
    val statuses: StateFlow<StatusesState> = _statuses.asStateFlow()

    private val _saved = MutableStateFlow(SavedState())
    val saved: StateFlow<SavedState> = _saved.asStateFlow()

    private val _access = MutableStateFlow<Map<WaSource, AccessState>>(emptyMap())
    val access: StateFlow<Map<WaSource, AccessState>> = _access.asStateFlow()

    private val _savedUnlocked = MutableStateFlow(false)

    /** With the Saved lock on: has the user unlocked it since the app was last in the background? */
    val savedUnlocked: StateFlow<Boolean> = _savedUnlocked.asStateFlow()

    fun unlockSaved() {
        _savedUnlocked.value = true
    }

    /** Called when the app goes to the background. */
    fun relockSaved() {
        _savedUnlocked.value = false
    }

    fun setLockSaved(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setLockSaved(enabled)
        if (enabled) _savedUnlocked.value = true
    }

    private val _stickerPacks = MutableStateFlow<List<StickerStore.Pack>>(emptyList())
    val stickerPacks: StateFlow<List<StickerStore.Pack>> = _stickerPacks.asStateFlow()

    fun loadStickerPacks() {
        viewModelScope.launch { _stickerPacks.value = stickerStore.packs() }
    }

    fun addSticker(sticker: Bitmap, onAdded: (StickerStore.Pack) -> Unit = {}) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val pack = stickerStore.add(sticker) { n -> app.getString(R.string.sticker_pack_name, n) }
            _stickerPacks.value = stickerStore.packs()
            _messages.emit(UiMessage(R.string.msg_sticker_added))
            onAdded(pack)
        }
    }

    fun removeSticker(packId: String, file: String) {
        viewModelScope.launch {
            stickerStore.remove(packId, file)
            _stickerPacks.value = stickerStore.packs()
        }
    }

    private val _tabRequest = MutableStateFlow<Int?>(null)

    /** A home tab asked for from outside (home-screen widget, Quick Settings tile, notification). */
    val tabRequest: StateFlow<Int?> = _tabRequest.asStateFlow()

    fun requestTab(tab: Int) {
        _tabRequest.value = tab
    }

    fun consumeTabRequest() {
        _tabRequest.value = null
    }

    private val _trash = MutableStateFlow<List<StatusMedia>>(emptyList())

    /** "Recently deleted" items, loaded when that screen opens. */
    val trash: StateFlow<List<StatusMedia>> = _trash.asStateFlow()

    private val _saving = MutableStateFlow<Set<String>>(emptySet())
    val saving: StateFlow<Set<String>> = _saving.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private val _reviewRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Fires when it's a good moment to show Google Play's in-app review sheet. */
    val reviewRequests: SharedFlow<Unit> = _reviewRequests.asSharedFlow()

    /** Items the full-screen viewer pages through; set right before navigating. */
    var viewerItems by mutableStateOf<List<StatusMedia>>(emptyList())
        private set

    private var refreshJob: Job? = null

    val usesSaf: Boolean get() = statusRepo.usesSaf
    val needsSafForDefault: Boolean get() = saveRepo.needsSafForDefault

    init {
        viewModelScope.launch {
            settings.filterNotNull()
                .map { RefreshKey(it.activeSource, it.statusTreeUris, it.defaultTreeUri, it.customTreeUri, it.useCustomLocation) }
                .distinctUntilChanged()
                .collect { refresh() }
        }
    }

    private data class RefreshKey(
        val source: WaSource,
        val trees: Map<WaSource, String>,
        val defaultTree: String?,
        val customTree: String?,
        val useCustom: Boolean,
    )

    private suspend fun currentSettings(): AppSettings = settings.value ?: settingsRepo.settings.first()

    fun isInstalled(source: WaSource) = statusRepo.isInstalled(source)

    fun hasLegacyWrite() = saveRepo.hasLegacyWritePermission()

    // ------------------------------------------------------------ refreshing

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val s = currentSettings()
            _access.value = WaSource.entries.associateWith { statusRepo.accessState(it, s) }
            refreshSaved(s)
            refreshStatuses(s)
        }
    }

    private suspend fun refreshStatuses(s: AppSettings) {
        val source = s.activeSource
        val installed = statusRepo.isInstalled(source)
        _statuses.update { it.copy(loading = true, source = source, installed = installed) }
        val access = statusRepo.accessState(source, s)
        if (access != AccessState.GRANTED) {
            _statuses.value = StatusesState(false, source, access, installed, emptyList())
            return
        }
        val result = statusRepo.load(source, s)
        _statuses.value = result.fold(
            onSuccess = { StatusesState(false, source, AccessState.GRANTED, installed, it) },
            onFailure = { e ->
                val state = if (e is StatusFolderMissingException) AccessState.FOLDER_MISSING else AccessState.NEEDS_ACCESS
                StatusesState(false, source, state, installed, emptyList())
            },
        )
    }

    private suspend fun refreshSaved(s: AppSettings) {
        val target = saveRepo.resolveTarget(s)
        _saved.update { it.copy(loading = true, target = target, pathLabel = saveRepo.describe(target)) }
        val items = saveRepo.listSaved(target)
        _saved.value = SavedState(false, target, saveRepo.describe(target), items)
    }

    private suspend fun reloadSaved() = refreshSaved(currentSettings())

    // ----------------------------------------------------------------- saving

    fun save(item: StatusMedia, person: String? = null) = saveAll(listOf(item), announceSingle = true, person = person)

    /** Saves [items]; with [person], into that person's folder (and remembers the name for next time). */
    fun saveAll(items: List<StatusMedia>, announceSingle: Boolean = false, person: String? = null) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val s = currentSettings()
            val who = person?.trim()?.takeIf { it.isNotEmpty() }
            if (who != null) settingsRepo.rememberPerson(who)
            val target = saveRepo.resolveTarget(s)
            val existing = HashSet(_saved.value.names)
            var ok = 0
            var already = 0
            var failed = 0
            _saving.update { it + items.map(StatusMedia::id) }
            for (item in items) {
                when (saveRepo.save(item, target, existing, who)) {
                    is SaveResult.Saved -> { ok++; existing += item.name }
                    SaveResult.AlreadySaved -> already++
                    is SaveResult.Failed -> failed++
                }
                _saving.update { it - item.id }
            }
            if (ok > 0) settingsRepo.addSaved(ok)
            reloadSaved()
            val msg = when {
                failed > 0 && ok == 0 -> UiMessage(R.string.msg_save_failed)
                failed > 0 -> UiMessage(R.string.msg_saved_partial, listOf(ok, failed))
                ok == 0 && already > 0 -> UiMessage(R.string.msg_already_saved)
                // Say where files go the first time; after that the tile's tick is enough.
                (announceSingle || ok == 1) && s.totalSaved == 0 -> UiMessage(R.string.msg_saved_to, listOf(saveRepo.describe(target)))
                who != null -> UiMessage(R.string.msg_saved_for, listOf(who))
                announceSingle || ok == 1 -> UiMessage(R.string.msg_saved_one)
                else -> UiMessage(R.string.msg_saved_many, listOf(ok))
            }
            _messages.emit(msg)
            if (ok > 0) maybeAskForReview()
        }
    }

    private suspend fun maybeAskForReview() {
        val s = settingsRepo.settings.first()
        if (!InAppReview.shouldAsk(getApplication(), s.totalSaved, s.reviewAskedAt)) return
        settingsRepo.setReviewAskedAt(System.currentTimeMillis())
        delay(1_500) // let the "Saved" confirmation register first
        _reviewRequests.emit(Unit)
    }

    /** Moves saved items to "Recently deleted" (restorable for 30 days). */
    fun delete(items: List<StatusMedia>, onDone: (() -> Unit)? = null) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val target = _saved.value.target ?: saveRepo.resolveTarget(currentSettings())
            val deleted = trashRepo.moveToTrash(items, target)
            val ids = items.mapTo(HashSet()) { it.id }
            viewerItems = viewerItems.filterNot { it.id in ids }
            reloadSaved()
            _messages.emit(
                if (deleted == items.size) UiMessage(R.string.msg_deleted, listOf(deleted))
                else UiMessage(R.string.msg_delete_failed),
            )
            onDone?.invoke()
        }
    }

    fun loadTrash() {
        viewModelScope.launch { _trash.value = trashRepo.list() }
    }

    fun restoreFromTrash(items: List<StatusMedia>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val target = saveRepo.resolveTarget(currentSettings())
            val restored = trashRepo.restore(items, target, _saved.value.names)
            _trash.value = trashRepo.list()
            reloadSaved()
            _messages.emit(UiMessage(R.string.msg_restored, listOf(restored)))
        }
    }

    fun deleteForever(items: List<StatusMedia>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            trashRepo.deleteForever(items)
            _trash.value = trashRepo.list()
        }
    }

    /** Saves files a creator tool produced (images or videos) into the save folder. */
    fun saveCreated(files: List<File>) {
        saveAll(
            files.map { f ->
                val video = f.extension.equals("mp4", ignoreCase = true)
                StatusMedia(Uri.fromFile(f), f.name, if (video) MediaType.VIDEO else MediaType.IMAGE, f.length(), f.lastModified(), null)
            },
        )
    }

    fun saveAudio(file: File) {
        viewModelScope.launch {
            val where = saveRepo.saveAudio(file)
            _messages.emit(if (where != null) UiMessage(R.string.msg_saved_to, listOf(where)) else UiMessage(R.string.msg_save_failed))
        }
    }

    fun moveToPerson(item: StatusMedia, person: String?, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val who = person?.trim()?.takeIf { it.isNotEmpty() }
            if (who != null) settingsRepo.rememberPerson(who)
            val target = saveRepo.resolveTarget(currentSettings())
            val ok = saveRepo.moveToPerson(item, target, who)
            reloadSaved()
            viewerItems = _saved.value.items.filter { viewerItems.any { v -> v.name == it.name } }
            _messages.emit(
                when {
                    !ok -> UiMessage(R.string.msg_save_failed)
                    who != null -> UiMessage(R.string.msg_moved_to, listOf(who))
                    else -> UiMessage(R.string.msg_moved_out)
                },
            )
            onDone()
        }
    }

    // ---------------------------------------------------------------- storage

    /** Writes every saved file into a ZIP at [destination] (a file the user created with the system picker). */
    fun exportZip(destination: Uri) {
        viewModelScope.launch {
            val items = _saved.value.items
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openOutputStream(destination)?.use { raw ->
                        ZipOutputStream(raw.buffered()).use { zip ->
                            val used = HashSet<String>()
                            for (item in items) {
                                val base = listOfNotNull(item.person, item.name).joinToString("/")
                                var entry = base
                                var n = 1
                                while (!used.add(entry)) entry = "${base.substringBeforeLast('.')}_${n++}.${base.substringAfterLast('.')}"
                                zip.putNextEntry(ZipEntry(entry))
                                resolver.openInputStream(item.uri)?.use { it.copyTo(zip, 64 * 1024) }
                                zip.closeEntry()
                            }
                        }
                    } ?: error("no output")
                }.isSuccess
            }
            _messages.emit(if (ok) UiMessage(R.string.msg_exported, listOf(items.size)) else UiMessage(R.string.msg_export_failed))
        }
    }

    /** Moves saves older than [days] days to Recently deleted. */
    fun cleanUpOlderThan(days: Int) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong())
        val old = _saved.value.items.filter { it.modified in 1 until cutoff }
        if (old.isEmpty()) message(R.string.msg_nothing_to_clean) else delete(old)
    }

    /** Finds byte-identical saves (same size and same content) and moves the extra copies to Recently deleted. */
    fun removeDuplicates() {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val extra = withContext(Dispatchers.IO) {
                _saved.value.items.groupBy { it.size }.values.filter { it.size > 1 }.flatMap { sameSize ->
                    sameSize.groupBy { item ->
                        runCatching {
                            resolver.openInputStream(item.uri)?.use { input ->
                                val digest = MessageDigest.getInstance("SHA-256")
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    digest.update(buf, 0, n)
                                }
                                digest.digest().joinToString("") { "%02x".format(it) }
                            }
                        }.getOrNull() ?: item.id
                    }.values.flatMap { copies -> copies.sortedByDescending { it.modified }.drop(1) }
                }
            }
            if (extra.isEmpty()) _messages.emit(UiMessage(R.string.msg_no_duplicates)) else delete(extra)
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            trashRepo.deleteForever(trashRepo.list())
            _trash.value = emptyList()
            _messages.emit(UiMessage(R.string.msg_bin_emptied))
        }
    }

    fun toggleFavorite(item: StatusMedia) = viewModelScope.launch {
        settingsRepo.setFavorite(item.name, item.name !in currentSettings().favorites)
    }

    fun setSavedOldestFirst(enabled: Boolean) = viewModelScope.launch { settingsRepo.setSavedOldestFirst(enabled) }
    fun dismissFolderTip() = viewModelScope.launch { settingsRepo.dismissFolderTip() }
    fun setAutoSaveNotify(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoSaveNotify(enabled) }

    fun openViewer(items: List<StatusMedia>) {
        viewerItems = items
    }

    fun message(@StringRes res: Int, vararg args: Any) {
        _messages.tryEmit(UiMessage(res, args.toList()))
    }

    // ------------------------------------------------------------ folder access

    fun onStatusFolderPicked(source: WaSource, uri: Uri) {
        viewModelScope.launch {
            statusRepo.forget(uri)
            if (!Saf.persist(getApplication(), uri, write = false)) {
                _messages.emit(UiMessage(R.string.msg_access_failed))
                return@launch
            }
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                statusRepo.resolveStatusesDir(uri) != null
            }
            if (!ok) {
                Saf.release(getApplication(), uri)
                _messages.emit(UiMessage(R.string.msg_wrong_status_folder))
                return@launch
            }
            val old = currentSettings().statusTreeUris[source]
            if (old != null && old != uri.toString() && currentSettings().statusTreeUris.values.count { it == old } == 1) {
                Saf.release(getApplication(), old.toUri())
            }
            settingsRepo.setStatusTree(source, uri.toString())
            settingsRepo.setActiveSource(source)
            _messages.emit(UiMessage(R.string.msg_access_granted))
            refresh()
        }
    }

    fun onSaveFolderPicked(uri: Uri, fromDefaultFlow: Boolean) {
        viewModelScope.launch {
            if (!Saf.persist(getApplication(), uri, write = true)) {
                _messages.emit(UiMessage(R.string.msg_access_failed))
                return@launch
            }
            val s = currentSettings()
            val isDefault = needsSafForDefault && saveRepo.isDefaultFolderTree(uri)
            if (isDefault) {
                settingsRepo.setDefaultTree(uri.toString())
                s.customTreeUri?.let { Saf.release(getApplication(), it.toUri()) }
                settingsRepo.setCustomTree(null)
                _messages.emit(UiMessage(R.string.msg_default_folder_ready))
            } else {
                if (fromDefaultFlow) _messages.emit(UiMessage(R.string.msg_not_default_folder))
                s.customTreeUri?.takeIf { it != uri.toString() }?.let { Saf.release(getApplication(), it.toUri()) }
                settingsRepo.setCustomTree(uri.toString())
                if (!fromDefaultFlow) _messages.emit(UiMessage(R.string.msg_custom_folder_set))
            }
            refresh()
        }
    }

    fun resetSaveLocation() {
        viewModelScope.launch {
            currentSettings().customTreeUri?.let { Saf.release(getApplication(), it.toUri()) }
            settingsRepo.setCustomTree(null)
            _messages.emit(UiMessage(R.string.msg_location_reset))
        }
    }

    fun onLegacyPermissionsResult() = refresh()

    // --------------------------------------------------------------- settings

    fun setActiveSource(source: WaSource) = viewModelScope.launch { settingsRepo.setActiveSource(source) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setPalette(palette: AccentPalette) = viewModelScope.launch { settingsRepo.setPalette(palette) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    fun setAmoled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAmoled(enabled) }
    fun setGridColumns(columns: Int) = viewModelScope.launch { settingsRepo.setGridColumns(columns) }
    fun setHaptics(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHaptics(enabled) }
    fun setConfirmDelete(enabled: Boolean) = viewModelScope.launch { settingsRepo.setConfirmDelete(enabled) }
    fun setAutoSaveVideos(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoSaveVideos(enabled) }

    fun setAutoSave(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAutoSave(enabled)
        if (enabled) AutoSaveWorker.schedule(getApplication()) else AutoSaveWorker.cancel(getApplication())
        _messages.emit(UiMessage(if (enabled) R.string.msg_auto_save_on else R.string.msg_auto_save_off))
    }

    fun setSourceEnabled(source: WaSource, enabled: Boolean) = viewModelScope.launch {
        val current = currentSettings().enabledSources
        val next = if (enabled) current + source else current - source
        if (next.isEmpty()) {
            _messages.emit(UiMessage(R.string.msg_keep_one_source))
            return@launch
        }
        settingsRepo.setEnabledSources(next)
    }

    fun completeOnboarding() = viewModelScope.launch { settingsRepo.setOnboardingDone() }
}
