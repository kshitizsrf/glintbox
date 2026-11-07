package com.glintbox.app.media

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.glintbox.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Sticker packs made in Glintbox, stored in the app's private files. WhatsApp reads them through
 * [StickerProvider] once the user taps "Add to WhatsApp". A pack holds 3–30 stickers.
 */
class StickerStore(private val context: Context) {

    @Serializable
    data class Pack(
        val id: String,
        val name: String,
        val stickers: List<String> = emptyList(),
        /** WhatsApp re-reads the pack when this changes. */
        val version: Int = 1,
    ) {
        val canAddToWhatsApp: Boolean get() = stickers.size >= MIN_STICKERS
    }

    private val root = File(context.filesDir, "stickers")
    private val index = File(root, "packs.json")
    private val lock = Mutex()

    fun packDir(id: String) = File(root, id)

    fun readPacks(): List<Pack> =
        runCatching { json.decodeFromString<List<Pack>>(index.readText()) }.getOrDefault(emptyList())

    private fun write(packs: List<Pack>) {
        root.mkdirs()
        index.writeText(json.encodeToString(packs))
    }

    suspend fun packs(): List<Pack> = withContext(Dispatchers.IO) { lock.withLock { readPacks() } }

    /** Adds a finished 512×512 sticker to the newest pack that still has room. */
    suspend fun add(sticker: Bitmap, packName: (Int) -> String): Pack = withContext(Dispatchers.IO) {
        lock.withLock {
            val packs = readPacks().toMutableList()
            var pack = packs.lastOrNull()?.takeIf { it.stickers.size < MAX_STICKERS }
            if (pack == null) {
                val number = packs.size + 1
                pack = Pack(id = "glintbox_pack_$number", name = packName(number))
                packs += pack
            }
            val dir = packDir(pack.id).apply { mkdirs() }
            val file = "sticker_${System.currentTimeMillis()}.webp"
            MediaTools.writeWebp(sticker, File(dir, file))
            if (pack.stickers.isEmpty()) MediaTools.writeTrayIcon(sticker, File(dir, TRAY))
            val updated = pack.copy(stickers = pack.stickers + file, version = pack.version + 1)
            packs[packs.indexOfFirst { it.id == pack.id }] = updated
            write(packs)
            updated
        }
    }

    suspend fun remove(packId: String, file: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val packs = readPacks().toMutableList()
            val i = packs.indexOfFirst { it.id == packId }
            if (i < 0) return@withLock
            File(packDir(packId), file).delete()
            val left = packs[i].stickers - file
            if (left.isEmpty()) {
                packDir(packId).deleteRecursively()
                packs.removeAt(i)
            } else {
                // Keep the tray icon in sync with the first sticker.
                BitmapFactory.decodeFile(File(packDir(packId), left.first()).path)?.let {
                    MediaTools.writeTrayIcon(it, File(packDir(packId), TRAY))
                }
                packs[i] = packs[i].copy(stickers = left, version = packs[i].version + 1)
            }
            write(packs)
        }
    }

    companion object {
        const val MIN_STICKERS = 3
        const val MAX_STICKERS = 30
        const val TRAY = "tray.png"
        val AUTHORITY = "${BuildConfig.APPLICATION_ID}.stickers"
        private val json = Json { ignoreUnknownKeys = true }
    }
}

/**
 * The content provider WhatsApp queries for sticker packs (contract from WhatsApp's open-source
 * sticker sample). Only WhatsApp can read it: it holds the com.whatsapp.sticker.READ permission.
 */
class StickerProvider : ContentProvider() {

    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private lateinit var store: StickerStore

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        store = StickerStore(ctx)
        val auth = StickerStore.AUTHORITY
        matcher.addURI(auth, METADATA, ALL_PACKS)
        matcher.addURI(auth, "$METADATA/*", ONE_PACK)
        matcher.addURI(auth, "$STICKERS/*", PACK_STICKERS)
        matcher.addURI(auth, "$STICKERS_ASSET/*/*", ASSET)
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        val packs = store.readPacks()
        return when (matcher.match(uri)) {
            ALL_PACKS -> packCursor(packs)
            ONE_PACK -> packCursor(packs.filter { it.id == uri.lastPathSegment })
            PACK_STICKERS -> MatrixCursor(arrayOf(STICKER_FILE_NAME, STICKER_EMOJI, STICKER_ACCESSIBILITY)).apply {
                packs.firstOrNull { it.id == uri.lastPathSegment }?.stickers?.forEach { addRow(arrayOf(it, "😀", "")) }
            }
            else -> null
        }?.apply { setNotificationUri(context?.contentResolver, uri) }
    }

    private fun packCursor(packs: List<StickerStore.Pack>): Cursor {
        val c = MatrixCursor(
            arrayOf(
                PACK_ID, PACK_NAME, PACK_PUBLISHER, PACK_ICON, ANDROID_STORE_LINK, IOS_LINK, PUBLISHER_EMAIL,
                PUBLISHER_WEBSITE, PRIVACY_POLICY, LICENSE, IMAGE_DATA_VERSION, AVOID_CACHE, ANIMATED,
            ),
        )
        packs.forEach { p ->
            c.addRow(
                arrayOf<Any>(
                    p.id, p.name, "Glintbox", StickerStore.TRAY,
                    "https://play.google.com/store/apps/details?id=com.glintbox.app", "", "", "", "", "",
                    p.version.toString(), 0, 0,
                ),
            )
        }
        return c
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != ASSET) return null
        val segments = uri.pathSegments
        val packId = segments[segments.size - 2]
        val name = segments.last()
        // Only files that belong to a known pack, never arbitrary paths.
        val pack = store.readPacks().firstOrNull { it.id == packId } ?: return null
        if (name != StickerStore.TRAY && name !in pack.stickers) return null
        val file = File(store.packDir(packId), name)
        if (!file.exists()) return null
        return AssetFileDescriptor(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY), 0, file.length())
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        ALL_PACKS -> "vnd.android.cursor.dir/vnd.${StickerStore.AUTHORITY}.$METADATA"
        ONE_PACK -> "vnd.android.cursor.item/vnd.${StickerStore.AUTHORITY}.$METADATA"
        PACK_STICKERS -> "vnd.android.cursor.dir/vnd.${StickerStore.AUTHORITY}.$STICKERS"
        ASSET -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

    private companion object {
        const val METADATA = "metadata"
        const val STICKERS = "stickers"
        const val STICKERS_ASSET = "stickers_asset"
        const val ALL_PACKS = 1
        const val ONE_PACK = 2
        const val PACK_STICKERS = 3
        const val ASSET = 4

        const val PACK_ID = "sticker_pack_identifier"
        const val PACK_NAME = "sticker_pack_name"
        const val PACK_PUBLISHER = "sticker_pack_publisher"
        const val PACK_ICON = "sticker_pack_icon"
        const val ANDROID_STORE_LINK = "android_play_store_link"
        const val IOS_LINK = "ios_app_download_link"
        const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val PRIVACY_POLICY = "sticker_pack_privacy_policy_website"
        const val LICENSE = "sticker_pack_license_agreement_website"
        const val IMAGE_DATA_VERSION = "image_data_version"
        const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val ANIMATED = "animated_sticker_pack"
        const val STICKER_FILE_NAME = "sticker_file_name"
        const val STICKER_EMOJI = "sticker_emoji"
        const val STICKER_ACCESSIBILITY = "sticker_accessibility_text"
    }
}

/** Intent WhatsApp listens for to show its "Add sticker pack" sheet. */
fun addStickerPackIntent(pack: StickerStore.Pack, whatsappPackage: String) =
    android.content.Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
        .setPackage(whatsappPackage)
        .putExtra("sticker_pack_id", pack.id)
        .putExtra("sticker_pack_authority", StickerStore.AUTHORITY)
        .putExtra("sticker_pack_name", pack.name)
