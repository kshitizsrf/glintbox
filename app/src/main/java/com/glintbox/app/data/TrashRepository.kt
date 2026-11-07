package com.glintbox.app.data

import android.content.Context
import android.net.Uri
import com.glintbox.app.data.model.MediaType
import com.glintbox.app.data.model.SaveResult
import com.glintbox.app.data.model.SaveTarget
import com.glintbox.app.data.model.StatusMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * "Recently deleted": deleting a saved status first copies it into the app's private storage,
 * where it can be restored for [KEEP_DAYS] days. Nothing here ever leaves the device.
 */
class TrashRepository(private val context: Context, private val saves: SaveRepository) {

    @Serializable
    private data class Entry(
        val file: String,
        val name: String,
        val video: Boolean,
        val person: String? = null,
        val deletedAt: Long,
    )

    private val dir = File(context.filesDir, "trash")
    private val index = File(dir, "index.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()

    private fun read(): List<Entry> =
        runCatching { json.decodeFromString<List<Entry>>(index.readText()) }.getOrDefault(emptyList())

    private fun write(entries: List<Entry>) {
        dir.mkdirs()
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(json.encodeToString(entries))
        if (!tmp.renameTo(index)) {
            index.delete()
            tmp.renameTo(index)
        }
    }

    private fun Entry.toMedia() = StatusMedia(
        uri = Uri.fromFile(File(dir, file)),
        name = name,
        type = if (video) MediaType.VIDEO else MediaType.IMAGE,
        size = File(dir, file).length(),
        modified = deletedAt,
        source = null,
        person = person,
    )

    /** Items still restorable, newest deletion first. Expired ones are removed on the way. */
    suspend fun list(now: Long = System.currentTimeMillis()): List<StatusMedia> = withContext(Dispatchers.IO) {
        lock.withLock {
            val all = read()
            val cutoff = now - TimeUnit.DAYS.toMillis(KEEP_DAYS)
            val (keep, expired) = all.partition { it.deletedAt >= cutoff && File(dir, it.file).exists() }
            if (expired.isNotEmpty()) {
                expired.forEach { File(dir, it.file).delete() }
                write(keep)
            }
            keep.sortedByDescending { it.deletedAt }.map { it.toMedia() }
        }
    }

    /** Moves saved [items] to the bin. Returns how many were removed from the save folder. */
    suspend fun moveToTrash(items: List<StatusMedia>, target: SaveTarget): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            dir.mkdirs()
            val entries = read().toMutableList()
            var moved = 0
            for (item in items) {
                val file = "${UUID.randomUUID()}_${item.name}"
                val copy = File(dir, file)
                val copied = runCatching {
                    val input = context.contentResolver.openInputStream(item.uri) ?: throw IOException("Cannot read")
                    input.use { src -> copy.outputStream().use { src.copyTo(it, 64 * 1024) } }
                }.isSuccess
                if (!copied) {
                    copy.delete()
                    continue
                }
                if (saves.delete(item, target)) {
                    entries += Entry(file, item.name, item.isVideo, item.person, System.currentTimeMillis())
                    moved++
                } else {
                    copy.delete()
                }
            }
            write(entries)
            moved
        }
    }

    /** Copies [items] back into the save folder (into their person folder, if they had one). */
    suspend fun restore(items: List<StatusMedia>, target: SaveTarget, existingNames: Set<String>): Int =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val entries = read().toMutableList()
                val names = HashSet(existingNames)
                var restored = 0
                for (item in items) {
                    val entry = entries.firstOrNull { File(dir, it.file).toUri() == item.uri } ?: continue
                    val result = saves.save(item, target, names, item.person)
                    if (result is SaveResult.Saved || result == SaveResult.AlreadySaved) {
                        File(dir, entry.file).delete()
                        entries.remove(entry)
                        names += item.name
                        restored++
                    }
                }
                write(entries)
                restored
            }
        }

    suspend fun deleteForever(items: List<StatusMedia>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val uris = items.mapTo(HashSet()) { it.uri }
            val (gone, keep) = read().partition { File(dir, it.file).toUri() in uris }
            gone.forEach { File(dir, it.file).delete() }
            write(keep)
        }
    }

    private fun File.toUri(): Uri = Uri.fromFile(this)

    companion object {
        const val KEEP_DAYS = 30L
    }
}
