package com.glintbox.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

// ======================================================================= photos

/** Looks for the photo editor. Each is a colour matrix, so they stack with the adjustment sliders. */
enum class PhotoFilter {
    ORIGINAL, VIVID, WARM, COOL, MONO, NOIR, VINTAGE, FADE;

    fun matrix(): ColorMatrix = ColorMatrix().apply {
        when (this@PhotoFilter) {
            ORIGINAL -> Unit
            VIVID -> {
                setSaturation(1.45f)
                postConcat(contrast(1.12f))
            }
            WARM -> set(floatArrayOf(1.10f, 0f, 0f, 0f, 8f, 0f, 1.02f, 0f, 0f, 4f, 0f, 0f, 0.88f, 0f, -6f, 0f, 0f, 0f, 1f, 0f))
            COOL -> set(floatArrayOf(0.90f, 0f, 0f, 0f, -4f, 0f, 1.0f, 0f, 0f, 2f, 0f, 0f, 1.12f, 0f, 10f, 0f, 0f, 0f, 1f, 0f))
            MONO -> setSaturation(0f)
            NOIR -> {
                setSaturation(0f)
                postConcat(contrast(1.35f))
            }
            VINTAGE -> {
                // Sepia, then lift the shadows a little for a faded print look.
                set(floatArrayOf(0.393f, 0.769f, 0.189f, 0f, 18f, 0.349f, 0.686f, 0.168f, 0f, 12f, 0.272f, 0.534f, 0.131f, 0f, 6f, 0f, 0f, 0f, 1f, 0f))
                postConcat(contrast(0.9f))
            }
            FADE -> {
                setSaturation(0.75f)
                postConcat(contrast(0.82f))
            }
        }
    }
}

/** Contrast around mid-grey; 1 = unchanged. */
fun contrast(amount: Float): ColorMatrix {
    val t = 128f * (1f - amount)
    return ColorMatrix(floatArrayOf(amount, 0f, 0f, 0f, t, 0f, amount, 0f, 0f, t, 0f, 0f, amount, 0f, t, 0f, 0f, 0f, 1f, 0f))
}

/** Output shape for edited photos. 0 means keep the photo's own shape. */
enum class PhotoAspect(val ratio: Float) { ORIGINAL(0f), STATUS(9f / 16f), PORTRAIT(4f / 5f), SQUARE(1f) }

enum class CaptionPlace { TOP, CENTER, BOTTOM }

data class PhotoEdit(
    val filter: PhotoFilter = PhotoFilter.ORIGINAL,
    /** -1..1, 0 = unchanged. */
    val brightness: Float = 0f,
    /** -1..1, 0 = unchanged. */
    val contrast: Float = 0f,
    /** -1..1, 0 = unchanged. */
    val saturation: Float = 0f,
    /** Quarter turns clockwise. */
    val turns: Int = 0,
    val aspect: PhotoAspect = PhotoAspect.ORIGINAL,
    val caption: String = "",
    val captionPlace: CaptionPlace = CaptionPlace.BOTTOM,
    val captionColor: Int = Color.WHITE,
)

object PhotoEditor {

    private fun adjustments(edit: PhotoEdit): ColorMatrix = edit.filter.matrix().apply {
        postConcat(ColorMatrix().apply { setSaturation(1f + edit.saturation) })
        postConcat(contrast(1f + edit.contrast * 0.6f))
        val b = edit.brightness * 70f
        postConcat(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, b, 0f, 1f, 0f, 0f, b, 0f, 0f, 1f, 0f, b, 0f, 0f, 0f, 1f, 0f)))
    }

    /** Applies [edit] to [source]: rotate, crop to shape, colour, then caption. */
    fun render(source: Bitmap, edit: PhotoEdit): Bitmap {
        val turned = if (edit.turns % 4 == 0) source
        else Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postRotate(90f * (edit.turns % 4)) }, true)

        // Centre crop to the chosen shape.
        var w = turned.width
        var h = turned.height
        if (edit.aspect.ratio > 0f) {
            if (w.toFloat() / h > edit.aspect.ratio) w = (h * edit.aspect.ratio).toInt() else h = (w / edit.aspect.ratio).toInt()
        }
        val left = (turned.width - w) / 2
        val top = (turned.height - h) / 2

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(adjustments(edit)) }
        canvas.drawBitmap(turned, android.graphics.Rect(left, top, left + w, top + h), RectF(0f, 0f, w.toFloat(), h.toFloat()), paint)
        if (edit.caption.isNotBlank()) drawCaption(canvas, w, h, edit)
        return out
    }

    private fun drawCaption(canvas: Canvas, w: Int, h: Int, edit: PhotoEdit) {
        val darkText = Color.luminance(edit.captionColor) > 0.5f
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = edit.captionColor
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = w * 0.062f
            // A soft shadow keeps the words readable on any photo.
            setShadowLayer(w * 0.012f, 0f, w * 0.003f, if (darkText) Color.argb(160, 0, 0, 0) else Color.argb(140, 255, 255, 255))
        }
        val maxWidth = (w * 0.86f).toInt()
        val layout = StaticLayout.Builder.obtain(edit.caption, 0, edit.caption.length, text, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.1f)
            .build()
        val y = when (edit.captionPlace) {
            CaptionPlace.TOP -> h * 0.08f
            CaptionPlace.CENTER -> (h - layout.height) / 2f
            CaptionPlace.BOTTOM -> h * 0.92f - layout.height
        }
        canvas.save()
        canvas.translate((w - maxWidth) / 2f, y)
        layout.draw(canvas)
        canvas.restore()
    }

    suspend fun export(context: Context, source: Uri, edit: PhotoEdit): File? = withContext(Dispatchers.Default) {
        val bitmap = MediaTools.loadBitmap(context, source, maxSide = 2560) ?: return@withContext null
        val file = File(MediaTools.outputDir(context, "photo"), "Glintbox_edit_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { render(bitmap, edit).compress(Bitmap.CompressFormat.JPEG, 93, it) }
        file
    }
}

// ======================================================================= videos

/** Looks for the video editor, as Media3 GL effects (also used for the live preview). */
@OptIn(UnstableApi::class)
enum class VideoFilter {
    ORIGINAL, VIVID, WARM, COOL, MONO;

    fun effects(): List<Effect> = when (this) {
        ORIGINAL -> emptyList()
        VIVID -> listOf(HslAdjustment.Builder().adjustSaturation(35f).build(), Contrast(0.15f))
        WARM -> listOf(tint(1.10f, 1.02f, 0.88f))
        COOL -> listOf(tint(0.90f, 1.0f, 1.12f))
        MONO -> listOf(RgbFilter.createGrayscaleFilter())
    }

    private fun tint(r: Float, g: Float, b: Float): Effect {
        // Column-major 4x4 matrix that scales each channel.
        val m = floatArrayOf(r, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 1f)
        return RgbMatrix { _, _ -> m }
    }
}

data class VideoEdit(
    val filter: VideoFilter = VideoFilter.ORIGINAL,
    val speed: Float = 1f,
    val mute: Boolean = false,
)

@OptIn(UnstableApi::class)
private class ConstantSpeed(private val speed: Float) : SpeedProvider {
    override fun getSpeed(timeUs: Long): Float = speed
    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
}

/** Media3 export for edited videos and status mixes, with progress. */
@OptIn(UnstableApi::class)
object VideoEditor {

    fun effectsFor(edit: VideoEdit, extraVideo: List<Effect> = emptyList()): Effects {
        val audio = mutableListOf<AudioProcessor>()
        val video = mutableListOf<Effect>()
        if (edit.speed != 1f) {
            if (!edit.mute) audio += SpeedChangingAudioProcessor(ConstantSpeed(edit.speed))
            video += SpeedChangeEffect(edit.speed)
        }
        video += edit.filter.effects()
        video += extraVideo
        return Effects(audio, video)
    }

    suspend fun export(context: Context, source: Uri, edit: VideoEdit, onProgress: (Int) -> Unit): File? {
        val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
            .setRemoveAudio(edit.mute)
            .setEffects(effectsFor(edit))
            .build()
        val out = File(MediaTools.outputDir(context, "video"), "Glintbox_video_${System.currentTimeMillis()}.mp4")
        return out.takeIf { run(context, Composition.Builder(EditedMediaItemSequence.Builder(item).build()).build(), it, onProgress) }
    }

    /**
     * Status mixer: plays [clips] one after another in a 9:16 frame. Photos show for [photoMs];
     * [music] (any audio or video file) loops under everything; [keepClipSound] mixes in the clips' own sound.
     */
    suspend fun mix(
        context: Context,
        clips: List<MixClip>,
        photoMs: Long,
        music: Uri?,
        keepClipSound: Boolean,
        onProgress: (Int) -> Unit,
    ): File? {
        if (clips.isEmpty()) return null
        val frame = Presentation.createForWidthAndHeight(STATUS_WIDTH, STATUS_HEIGHT, Presentation.LAYOUT_SCALE_TO_FIT)
        val removeClipSound = music != null && !keepClipSound
        val items = clips.map { clip ->
            if (clip.video) {
                EditedMediaItem.Builder(MediaItem.fromUri(clip.uri))
                    .setRemoveAudio(removeClipSound)
                    .setEffects(Effects(emptyList(), listOf(frame)))
                    .build()
            } else {
                val mime = context.contentResolver.getType(clip.uri) ?: "image/jpeg"
                EditedMediaItem.Builder(MediaItem.Builder().setUri(clip.uri).setMimeType(mime).setImageDurationMs(photoMs).build())
                    .setFrameRate(30)
                    .setEffects(Effects(emptyList(), listOf(frame)))
                    .build()
            }
        }
        val sequences = mutableListOf(
            // Photos have no sound; a silent track keeps the timeline continuous.
            EditedMediaItemSequence.Builder(items).experimentalSetForceAudioTrack(true).build(),
        )
        if (music != null) {
            sequences += EditedMediaItemSequence.Builder(
                EditedMediaItem.Builder(MediaItem.fromUri(music)).setRemoveVideo(true).build(),
            ).setIsLooping(true).build()
        }
        val out = File(MediaTools.outputDir(context, "mix"), "Glintbox_mix_${System.currentTimeMillis()}.mp4")
        return out.takeIf { run(context, Composition.Builder(sequences).build(), it, onProgress) }
    }

    /** Runs one export on the main thread (Transformer needs a Looper) and reports 0–100 progress. */
    private suspend fun run(context: Context, composition: Composition, out: File, onProgress: (Int) -> Unit): Boolean =
        withContext(Dispatchers.Main) {
            var transformer: Transformer? = null
            val ticker = launch {
                val holder = ProgressHolder()
                while (true) {
                    delay(250)
                    val t = transformer ?: continue
                    if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
                }
            }
            try {
                suspendCancellableCoroutine { cont ->
                    val t = Transformer.Builder(context)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                android.util.Log.w("Glintbox", "export failed", exportException)
                                out.delete()
                                if (cont.isActive) cont.resume(false)
                            }
                        })
                        .build()
                    transformer = t
                    t.start(composition, out.path)
                    cont.invokeOnCancellation { t.cancel() }
                }
            } finally {
                ticker.cancel()
                onProgress(100)
            }
        }
}

/** One photo or video in a status mix. */
data class MixClip(val uri: Uri, val video: Boolean)
