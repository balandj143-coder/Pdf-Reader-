package com.example.studio.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.studio.drawing.BoardExporter
import com.example.studio.drawing.DrawStroke
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class PdfSearchHit(
    val pageIndex: Int,
    val snippet: String
)

enum class PdfViewMode {
    NORMAL,
    READING,
    NIGHT
}

class PdfEngine {
    private val renderMutex = Mutex()

    suspend fun getPageCount(file: File): Int = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrDefault(0)
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidth: Int = 1200
    ): Bitmap? = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@withContext null
                        renderer.openPage(pageIndex).use { page ->
                            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                            val outW = targetWidth.coerceAtLeast(100)
                            val outH = (page.height * scale).toInt().coerceAtLeast(100)
                            val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmap
                        }
                    }
                }
            }.getOrNull()
        }
    }

    suspend fun extractPageText(file: File, pageIndex: Int): String = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(file).use { doc ->
                if (pageIndex < 0 || pageIndex >= doc.numberOfPages) return@use ""
                val stripper = PDFTextStripper().apply {
                    startPage = pageIndex + 1
                    endPage = pageIndex + 1
                }
                stripper.getText(doc).trim()
            }
        }.getOrDefault("")
    }

    suspend fun searchPdfText(file: File, query: String): List<PdfSearchHit> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        runCatching {
            val hits = mutableListOf<PdfSearchHit>()
            PDDocument.load(file).use { doc ->
                val stripper = PDFTextStripper()
                for (pageNum in 1..doc.numberOfPages) {
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    val text = stripper.getText(doc)
                    val idx = text.indexOf(q, ignoreCase = true)
                    if (idx >= 0) {
                        val start = (idx - 35).coerceAtLeast(0)
                        val end = (idx + q.length + 55).coerceAtMost(text.length)
                        val snippet = text.substring(start, end)
                            .replace("\n", " ")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        hits.add(PdfSearchHit(pageIndex = pageNum - 1, snippet = "...$snippet..."))
                    }
                }
            }
            hits
        }.getOrDefault(emptyList())
    }

    suspend fun exportAnnotatedPdf(
        sourceFile: File,
        strokesByPage: Map<Int, List<DrawStroke>>,
        watermark: String,
        outputFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val outDoc = PdfDocument()
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val w = (page.width * 2).coerceIn(800, 1800)
                                val h = (page.height * 2).coerceIn(800, 2600)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val info = PdfDocument.PageInfo.Builder(w, h, i + 1).create()
                                val outPage = outDoc.startPage(info)
                                outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                                val pageStrokes = strokesByPage[i].orEmpty()
                                if (pageStrokes.isNotEmpty()) {
                                    BoardExporter.renderStrokesToAndroidCanvas(
                                        outPage.canvas,
                                        w.toFloat(),
                                        h.toFloat(),
                                        pageStrokes
                                    )
                                }
                                BoardExporter.drawWatermark(outPage.canvas, w, h, watermark, false)
                                outDoc.finishPage(outPage)
                                bmp.recycle()
                            }
                        }
                        outputFile.outputStream().use { out -> outDoc.writeTo(out) }
                        outDoc.close()
                    }
                }
                true
            }.getOrDefault(false)
        }
    }
}
