package com.example.studio.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.studio.data.VideoResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

data class VideoEditConfig(
    val sourceUri: Uri,
    val totalDurationMs: Long,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val cutMiddleEnabled: Boolean,
    val cutStartMs: Long,
    val cutEndMs: Long,
    val includeIntroOutro: Boolean,
    val titleText: String,
    val subtitleText: String,
    val watermarkText: String,
    val exportResolution: VideoResolution
)

@OptIn(UnstableApi::class)
object VideoEditorEngine {

    suspend fun probeVideoDurationMs(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()
            dur
        }.getOrDefault(0L)
    }

    private fun renderTitleCardPng(
        file: File,
        heading: String,
        subHeading: String,
        footer: String
    ): File {
        val w = 1280
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#0B2545"))

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D63ED")
        }
        canvas.drawRoundRect(RectF(80f, 120f, 1200f, 600f), 36f, 36f, accentPaint)

        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#101C2E")
        }
        canvas.drawRoundRect(RectF(88f, 128f, 1192f, 592f), 32f, 32f, innerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 62f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(heading.ifBlank { "RJ Smart Teaching Studio" }, w / 2f, 320f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#93C5FD")
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(subHeading, w / 2f, 390f, subPaint)

        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(footer, w / 2f, 520f, footPaint)

        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    private fun renderOverlayBitmap(
        title: String,
        subtitle: String,
        watermark: String
    ): Bitmap {
        val w = 1280
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        if (watermark.isNotBlank()) {
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(150, 11, 37, 69)
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val textW = textPaint.measureText(watermark)
            canvas.drawRoundRect(
                RectF(w - textW - 60f, 24f, w - 24f, 74f),
                16f,
                16f,
                pillPaint
            )
            canvas.drawText(watermark, w - textW - 42f, 58f, textPaint)
        }

        if (title.isNotBlank() || subtitle.isNotBlank()) {
            val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(175, 7, 23, 44)
            }
            canvas.drawRoundRect(RectF(32f, h - 130f, w - 32f, h - 28f), 18f, 18f, bannerPaint)

            if (title.isNotBlank()) {
                val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 32f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                canvas.drawText(title, 56f, h - 82f, tPaint)
            }
            if (subtitle.isNotBlank()) {
                val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#93C5FD")
                    textSize = 24f
                }
                canvas.drawText(subtitle, 56f, h - 46f, sPaint)
            }
        }
        return bmp
    }

    suspend fun exportEditedVideo(
        context: Context,
        config: VideoEditConfig,
        outputFile: File,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.Main) {
        val mainEffects = mutableListOf<Effect>()
        mainEffects.add(Presentation.createForHeight(config.exportResolution.height))

        if (config.watermarkText.isNotBlank() || config.titleText.isNotBlank() || config.subtitleText.isNotBlank()) {
            val overlayBmp = renderOverlayBitmap(
                title = config.titleText.trim(),
                subtitle = config.subtitleText.trim(),
                watermark = config.watermarkText.trim()
            )
            val overlay = BitmapOverlay.createStaticBitmapOverlay(overlayBmp)
            mainEffects.add(OverlayEffect(listOf(overlay)))
        }

        val effectsObj = Effects(emptyList(), mainEffects)
        val sequenceItems = mutableListOf<EditedMediaItem>()

        if (config.includeIntroOutro) {
            val introFile = renderTitleCardPng(
                file = File(context.cacheDir, "rj_intro_${System.currentTimeMillis()}.png"),
                heading = config.titleText.ifBlank { "Welcome to Class" },
                subHeading = config.subtitleText.ifBlank { "Digital Lesson" },
                footer = config.watermarkText.ifBlank { "RJ Smart Teaching Studio" }
            )
            val introItem = MediaItem.Builder()
                .setUri(Uri.fromFile(introFile))
                .setImageDurationMs(2500L)
                .build()
            sequenceItems.add(
                EditedMediaItem.Builder(introItem)
                    .setFrameRate(30)
                    .setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(config.exportResolution.height))))
                    .build()
            )
        }

        if (config.cutMiddleEnabled && config.cutStartMs > config.trimStartMs && config.cutEndMs < config.trimEndMs && config.cutEndMs > config.cutStartMs) {
            val part1 = MediaItem.Builder()
                .setUri(config.sourceUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(config.trimStartMs)
                        .setEndPositionMs(config.cutStartMs)
                        .build()
                )
                .build()
            val part2 = MediaItem.Builder()
                .setUri(config.sourceUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(config.cutEndMs)
                        .setEndPositionMs(config.trimEndMs)
                        .build()
                )
                .build()
            sequenceItems.add(EditedMediaItem.Builder(part1).setEffects(effectsObj).build())
            sequenceItems.add(EditedMediaItem.Builder(part2).setEffects(effectsObj).build())
        } else {
            val clipped = MediaItem.Builder()
                .setUri(config.sourceUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(config.trimStartMs)
                        .setEndPositionMs(config.trimEndMs.coerceAtLeast(config.trimStartMs + 500L))
                        .build()
                )
                .build()
            sequenceItems.add(EditedMediaItem.Builder(clipped).setEffects(effectsObj).build())
        }

        if (config.includeIntroOutro) {
            val outroFile = renderTitleCardPng(
                file = File(context.cacheDir, "rj_outro_${System.currentTimeMillis()}.png"),
                heading = "Thank You for Watching",
                subHeading = "Subscribe & Share Notes",
                footer = config.watermarkText.ifBlank { "RJ Coaching Classes" }
            )
            val outroItem = MediaItem.Builder()
                .setUri(Uri.fromFile(outroFile))
                .setImageDurationMs(2500L)
                .build()
            sequenceItems.add(
                EditedMediaItem.Builder(outroItem)
                    .setFrameRate(30)
                    .setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(config.exportResolution.height))))
                    .build()
            )
        }

        val composition = Composition.Builder(EditedMediaItemSequence.Builder(sequenceItems).build()).build()

        suspendCancellableCoroutine { cont ->
            val handler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var transformerRef: Transformer? = null

            val pollRunnable = object : Runnable {
                override fun run() {
                    val t = transformerRef ?: return
                    if (t.getProgress(progressHolder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progressHolder.progress / 100f)
                    }
                    handler.postDelayed(this, 250L)
                }
            }

            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        handler.removeCallbacks(pollRunnable)
                        onProgress(1f)
                        if (cont.isActive) cont.resume(Result.success(outputFile))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        handler.removeCallbacks(pollRunnable)
                        if (cont.isActive) cont.resume(Result.failure(exportException))
                    }
                })
                .build()

            transformerRef = transformer
            transformer.start(composition, outputFile.absolutePath)
            handler.post(pollRunnable)

            cont.invokeOnCancellation {
                handler.removeCallbacks(pollRunnable)
                transformer.cancel()
            }
        }
    }
}
