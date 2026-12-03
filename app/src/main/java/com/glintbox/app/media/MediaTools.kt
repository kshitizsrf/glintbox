package com.glintbox.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.mlkit.vision.common.InputImage
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** WhatsApp status frame. */
const val STATUS_WIDTH = 1080
const val STATUS_HEIGHT = 1920

/** Everything the creator tools do to media. All of it runs on the phone; nothing is uploaded. */
object MediaTools {

    /** Fresh output folder per tool, cleared each run so the cache never grows. */
    fun outputDir(context: Context, tool: String): File =
        File(context.cacheDir, "tools/$tool").apply {
            deleteRecursively()
            mkdirs()
        }

    private fun stamp() = System.currentTimeMillis()

    // ------------------------------------------------------------------ video

    suspend fun durationMs(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        runCatching {
            MediaMetadataRetriever().use { r ->
                r.setDataSource(context, uri)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }
        }.getOrDefault(0L)
    }

    /** Runs one Media3 Transformer export. Transformer needs a Looper thread, so this hops to Main. */
    @OptIn(UnstableApi::class)
    private suspend fun export(context: Context, item: EditedMediaItem, out: File): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        out.delete()
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()
            transformer.start(item, out.path)
            cont.invokeOnCancellation { transformer.cancel() }
        }
    }

    private fun clipped(uri: Uri, startMs: Long, endMs: Long): MediaItem =
        MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
            )
            .build()

    /** Plan of [partMs]-long pieces. A tiny leftover (< 2 s) is folded into the previous piece. */
    fun splitPlan(durationMs: Long, partMs: Long): List<LongRange> {
        if (durationMs <= 0) return emptyList()
        val count = max(1, ceil(durationMs.toDouble() / partMs).toInt())
        val ranges = (0 until count).map { i -> (i * partMs) until min(durationMs, (i + 1) * partMs) }.toMutableList()
        if (ranges.size > 1 && ranges.last().last - ranges.last().first < 2_000) {
            val tail = ranges.removeAt(ranges.lastIndex)
            ranges[ranges.lastIndex] = ranges.last().first..tail.last
        }
        return ranges
    }

    /** Cuts a video into status-length parts. [onProgress] gets (finished, total). */
    @OptIn(UnstableApi::class)
    suspend fun splitVideo(
        context: Context,
        uri: Uri,
        partMs: Long,
        onProgress: (Int, Int) -> Unit,
    ): List<File> {
        val plan = splitPlan(durationMs(context, uri), partMs)
        val dir = outputDir(context, "split")
        val time = stamp()
        val parts = ArrayList<File>()
        plan.forEachIndexed { i, range ->
            onProgress(i, plan.size)
            val out = File(dir, "Glintbox_part_${i + 1}_of_${plan.size}_$time.mp4")
            if (export(context, EditedMediaItem.Builder(clipped(uri, range.first, range.last + 1)).build(), out)) parts += out
        }
        onProgress(plan.size, plan.size)
        return parts
    }

    /** Keeps only the sound of a video, as an .m4a file (AAC). */
    @OptIn(UnstableApi::class)
    suspend fun extractAudio(context: Context, uri: Uri): File? {
        val out = File(outputDir(context, "audio"), "Glintbox_audio_${stamp()}.m4a")
        val item = EditedMediaItem.Builder(MediaItem.fromUri(uri)).setRemoveVideo(true).build()
        return out.takeIf { export(context, item, it) && it.length() > 0 }
    }

    /** Trim to [startMs]..[endMs]. */
    @OptIn(UnstableApi::class)
    suspend fun trim(context: Context, uri: Uri, startMs: Long, endMs: Long): File? {
        val out = File(outputDir(context, "clips"), "Glintbox_clip_${stamp()}.mp4")
        return out.takeIf { export(context, EditedMediaItem.Builder(clipped(uri, startMs, endMs)).build(), it) }
    }

    // ----------------------------------------------------------------- images

    /** Decodes [uri] no bigger than about [maxSide] px, upright according to its EXIF data. */
    suspend fun loadBitmap(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@runCatching null
            val rotation = context.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
            if (rotation == 0) bitmap
            else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        }.getOrNull()
    }

    private fun save(bitmap: Bitmap, file: File, format: Bitmap.CompressFormat, quality: Int): File {
        FileOutputStream(file).use { bitmap.compress(format, quality, it) }
        return file
    }

    /** Cheap, good-looking blur: shrink a lot, then scale back up with filtering. */
    private fun blurred(source: Bitmap, width: Int, height: Int): Bitmap {
        val small = Bitmap.createScaledBitmap(source, max(1, width / 28), max(1, height / 28), true)
        return Bitmap.createScaledBitmap(small, width, height, true)
    }

    private fun drawCover(canvas: Canvas, bitmap: Bitmap, dst: RectF, paint: Paint? = null) {
        val scale = max(dst.width() / bitmap.width, dst.height() / bitmap.height)
        val w = dst.width() / scale
        val h = dst.height() / scale
        val left = (bitmap.width - w) / 2f
        val top = (bitmap.height - h) / 2f
        canvas.drawBitmap(bitmap, Rect(left.roundToInt(), top.roundToInt(), (left + w).roundToInt(), (top + h).roundToInt()), dst, paint)
    }

    private fun fitRect(bitmap: Bitmap, box: RectF): RectF {
        val scale = min(box.width() / bitmap.width, box.height() / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        return RectF(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2)
    }

    /** Puts a photo in a 9:16 status frame with a soft blurred copy of itself behind it (no cropping). */
    suspend fun fitToStatus(context: Context, uri: Uri): File? = withContext(Dispatchers.Default) {
        val photo = loadBitmap(context, uri) ?: return@withContext null
        val out = Bitmap.createBitmap(STATUS_WIDTH, STATUS_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val frame = RectF(0f, 0f, STATUS_WIDTH.toFloat(), STATUS_HEIGHT.toFloat())
        drawCover(canvas, blurred(photo, STATUS_WIDTH / 2, STATUS_HEIGHT / 2), frame, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.drawColor(Color.argb(70, 0, 0, 0))
        canvas.drawBitmap(photo, null, fitRect(photo, frame), Paint(Paint.FILTER_BITMAP_FLAG))
        save(out, File(outputDir(context, "fit"), "Glintbox_status_${stamp()}.jpg"), Bitmap.CompressFormat.JPEG, 92)
    }

    /** Renders a text status (see [TextStatusSpec]) to a 1080×1920 image. */
    suspend fun renderTextStatus(context: Context, spec: TextStatusSpec): File = withContext(Dispatchers.Default) {
        save(drawTextStatus(spec), File(outputDir(context, "text"), "Glintbox_text_${stamp()}.png"), Bitmap.CompressFormat.PNG, 100)
    }

    fun drawTextStatus(spec: TextStatusSpec, width: Int = STATUS_WIDTH, height: Int = STATUS_HEIGHT): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bg = Paint()
        if (spec.background.size == 1) {
            bg.color = spec.background.first()
        } else {
            bg.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), spec.background.toIntArray(), null, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)

        val margin = width * 0.1f
        val maxWidth = (width - margin * 2).toInt()
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.textColor
            typeface = spec.font.typeface
        }
        val alignment = when (spec.align) {
            TextAlign.START -> Layout.Alignment.ALIGN_NORMAL
            TextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
        }
        // Start big and shrink until the text fits comfortably.
        var size = width * spec.sizeFactor
        var layout: StaticLayout
        do {
            paint.textSize = size
            layout = StaticLayout.Builder.obtain(spec.text, 0, spec.text.length, paint, maxWidth)
                .setAlignment(alignment)
                .setLineSpacing(0f, 1.15f)
                .build()
            size *= 0.92f
        } while (layout.height > height * 0.8f && size > 24f)

        canvas.save()
        canvas.translate(margin, (height - layout.height) / 2f)
        layout.draw(canvas)
        canvas.restore()
        return out
    }

    /** Photo collage in a 9:16 frame. */
    suspend fun collage(context: Context, uris: List<Uri>, layout: CollageLayout, gapPx: Int, background: Int): File? =
        withContext(Dispatchers.Default) {
            val photos = uris.mapNotNull { loadBitmap(context, it, maxSide = 1400) }
            if (photos.isEmpty()) return@withContext null
            val out = Bitmap.createBitmap(STATUS_WIDTH, STATUS_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(background)
            val cells = layout.cells(photos.size, STATUS_WIDTH.toFloat(), STATUS_HEIGHT.toFloat(), gapPx.toFloat())
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            val radius = if (gapPx > 0) 28f else 0f
            cells.forEachIndexed { i, cell ->
                val photo = photos[i % photos.size]
                canvas.save()
                if (radius > 0) canvas.clipPath(Path().apply { addRoundRect(cell, radius, radius, Path.Direction.CW) })
                drawCover(canvas, photo, cell, paint)
                canvas.restore()
            }
            save(out, File(outputDir(context, "collage"), "Glintbox_collage_${stamp()}.jpg"), Bitmap.CompressFormat.JPEG, 92)
        }

    // --------------------------------------------------------------- stickers

    /** Result of a background cut-out attempt. */
    sealed interface Cutout {
        data class Done(val bitmap: Bitmap) : Cutout

        /** Nothing stands out from the background. */
        data object NothingFound : Cutout

        /** Google Play Services is still fetching the model (first use only). */
        data object NotReady : Cutout
    }

    /**
     * Cuts the main subject (person, pet, object) out of a photo with ML Kit subject segmentation.
     * The model runs on the phone inside Google Play Services; nothing is uploaded.
     */
    suspend fun removeBackground(context: Context, bitmap: Bitmap): Cutout = withContext(Dispatchers.Default) {
        val segmenter = SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build(),
        )
        try {
            val result = suspendCancellableCoroutine<Result<Bitmap?>> { cont ->
                segmenter.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { if (cont.isActive) cont.resume(Result.success(it.foregroundBitmap)) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(Result.failure(it)) }
            }
            result.fold(
                onSuccess = { fg ->
                    if (fg == null || opaqueBounds(fg) == null) Cutout.NothingFound else Cutout.Done(fg)
                },
                onFailure = { e ->
                    if (e is MlKitException && e.errorCode == MlKitException.UNAVAILABLE) {
                        // Ask Play Services to fetch it now; the next try will work.
                        ModuleInstall.getClient(context).installModules(
                            ModuleInstallRequest.newBuilder().addApi(segmenter).build(),
                        )
                        Cutout.NotReady
                    } else {
                        Cutout.NothingFound
                    }
                },
            )
        } finally {
            segmenter.close()
        }
    }

    private fun opaqueBounds(bitmap: Bitmap): Rect? {
        val w = bitmap.width
        val h = bitmap.height
        val row = IntArray(w)
        var top = -1
        var bottom = -1
        var left = w
        var right = -1
        for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            var any = false
            for (x in 0 until w) {
                if (row[x] ushr 24 > 24) {
                    any = true
                    if (x < left) left = x
                    if (x > right) right = x
                }
            }
            if (any) {
                if (top < 0) top = y
                bottom = y
            }
        }
        return if (top < 0) null else Rect(left, top, right + 1, bottom + 1)
    }

    /**
     * Builds a WhatsApp-ready sticker: 512×512 WebP under 100 KB. With [cutout] the person is cut out
     * and given a white outline; otherwise the photo is cropped to [shape].
     */
    suspend fun makeSticker(source: Bitmap, cutout: Bitmap?, shape: StickerShape): Bitmap = withContext(Dispatchers.Default) {
        val size = 512
        val margin = 20f
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val box = RectF(margin, margin, size - margin, size - margin)

        if (cutout != null) {
            val bounds = opaqueBounds(cutout) ?: Rect(0, 0, cutout.width, cutout.height)
            val subject = Bitmap.createBitmap(cutout, bounds.left, bounds.top, bounds.width(), bounds.height())
            val dst = fitRect(subject, box)
            // White outline: the silhouette drawn in white around the subject.
            val silhouette = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            Canvas(silhouette).apply {
                drawBitmap(subject, null, dst, paint)
                drawColor(Color.WHITE, PorterDuff.Mode.SRC_IN)
            }
            val ring = 10f
            for (step in 0 until 16) {
                val a = Math.toRadians(step * 22.5)
                canvas.drawBitmap(silhouette, (Math.cos(a) * ring).toFloat(), (Math.sin(a) * ring).toFloat(), paint)
            }
            canvas.drawBitmap(subject, null, dst, paint)
        } else {
            val clip = Path().apply {
                when (shape) {
                    StickerShape.CIRCLE -> addOval(box, Path.Direction.CW)
                    StickerShape.ROUNDED -> addRoundRect(box, 64f, 64f, Path.Direction.CW)
                    StickerShape.SQUARE -> addRect(box, Path.Direction.CW)
                }
            }
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 14f
            }
            canvas.save()
            canvas.clipPath(clip)
            drawCover(canvas, source, box, paint)
            canvas.restore()
            canvas.drawPath(clip, border)
        }
        out
    }

    /** Writes a sticker as WebP, lowering quality until it's under WhatsApp's 100 KB limit. */
    fun writeWebp(bitmap: Bitmap, file: File, maxBytes: Int = 100 * 1024) {
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        var quality = 90
        do {
            FileOutputStream(file).use { bitmap.compress(format, quality, it) }
            quality -= 10
        } while (file.length() > maxBytes && quality >= 20)
    }

    /** 96×96 PNG tray icon for a sticker pack. */
    fun writeTrayIcon(sticker: Bitmap, file: File) {
        val tray = Bitmap.createScaledBitmap(sticker, 96, 96, true)
        FileOutputStream(file).use { tray.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

// ---------------------------------------------------------------- specs

enum class StatusFont(val typeface: Typeface) {
    CLEAN(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)),
    CLASSIC(Typeface.create(Typeface.SERIF, Typeface.BOLD)),
    LIGHT(Typeface.create("sans-serif-light", Typeface.NORMAL)),
    MONO(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)),
    CONDENSED(Typeface.create("sans-serif-condensed", Typeface.BOLD)),
}

enum class TextAlign { START, CENTER, END }

data class TextStatusSpec(
    val text: String,
    val background: List<Int>,
    val textColor: Int,
    val font: StatusFont,
    val align: TextAlign,
    /** Starting text size as a fraction of the frame width. */
    val sizeFactor: Float = 0.11f,
)

enum class StickerShape { ROUNDED, CIRCLE, SQUARE }

enum class CollageLayout(val maxPhotos: Int) {
    /** Photos stacked in rows. */
    ROWS(4),

    /** One big photo on top, the rest in a row below. */
    HERO(4),

    /** Two columns. */
    GRID(6);

    fun cells(count: Int, w: Float, h: Float, gap: Float): List<RectF> {
        val n = count.coerceIn(1, maxPhotos)
        fun rows(top: Float, bottom: Float, k: Int): List<RectF> {
            val rowH = (bottom - top - gap * (k + 1)) / k
            return (0 until k).map { i -> RectF(gap, top + gap + i * (rowH + gap), w - gap, top + gap + i * (rowH + gap) + rowH) }
        }
        fun cols(top: Float, bottom: Float, k: Int): List<RectF> {
            val colW = (w - gap * (k + 1)) / k
            return (0 until k).map { i -> RectF(gap + i * (colW + gap), top + gap, gap + i * (colW + gap) + colW, bottom - gap) }
        }
        return when (this) {
            ROWS -> rows(0f, h, n)
            HERO -> if (n == 1) rows(0f, h, 1) else rows(0f, h * 0.6f, 1) + cols(h * 0.6f - gap, h, n - 1)
            GRID -> {
                val r = ceil(n / 2.0).toInt()
                val rowH = (h - gap * (r + 1)) / r
                (0 until n).map { i ->
                    val row = i / 2
                    val inRow = if (row == r - 1 && n % 2 == 1) 1 else 2
                    val colW = (w - gap * (inRow + 1)) / inRow
                    val col = i % 2
                    val top = gap + row * (rowH + gap)
                    RectF(gap + col * (colW + gap), top, gap + col * (colW + gap) + colW, top + rowH)
                }
            }
        }
    }
}
