package com.gonatice.widgetplanner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads an uploaded schedule and returns the events found in it.
 * Photos/screenshots and PDFs are read with on-device text recognition (ML Kit, offline);
 * .ics calendar files, CSV and plain text are parsed directly.
 */
object ScheduleImporter {

    data class Result(val items: List<ImportItem>, val source: String, val rawText: String)

    suspend fun read(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        val name = displayName(context, uri).lowercase()
        val mime = context.contentResolver.getType(uri)?.lowercase() ?: ""
        when {
            mime.startsWith("image/") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp") -> {
                val cells = ocr(InputImage.fromFilePath(context, uri))
                Result(ScheduleParser.parseCells(cells), "photo", cells.joinToString("\n") { it.text })
            }
            mime == "application/pdf" || name.endsWith(".pdf") -> {
                val cells = ArrayList<TextCell>()
                var yOffset = 0
                pdfPages(context, uri).forEach { bmp ->
                    ocr(InputImage.fromBitmap(bmp, 0)).forEach { c -> cells += c.copy(top = c.top + yOffset, bottom = c.bottom + yOffset) }
                    yOffset += bmp.height + 40
                    bmp.recycle()
                }
                Result(ScheduleParser.parseCells(cells), "PDF", cells.joinToString("\n") { it.text })
            }
            name.endsWith(".ics") || mime.contains("calendar") -> {
                val text = readText(context, uri)
                Result(ScheduleParser.parseIcs(text), "calendar file", text)
            }
            name.endsWith(".csv") || mime.contains("csv") || mime.contains("comma-separated") -> {
                val text = readText(context, uri)
                Result(ScheduleParser.parseCsv(text), "CSV", text)
            }
            else -> {
                val text = readText(context, uri)
                val items = if (text.contains("BEGIN:VEVENT")) ScheduleParser.parseIcs(text) else ScheduleParser.parseLines(text.lines())
                Result(items, "text", text)
            }
        }
    }

    fun parsePasted(text: String): List<ImportItem> =
        if (text.contains("BEGIN:VEVENT")) ScheduleParser.parseIcs(text)
        else if (text.lines().firstOrNull()?.count { it == ',' } ?: 0 >= 2) ScheduleParser.parseCsv(text)
        else ScheduleParser.parseLines(text.lines())

    private fun displayName(context: Context, uri: Uri): String = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment ?: ""
    } catch (e: Exception) {
        uri.lastPathSegment ?: ""
    }

    private fun readText(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } ?: ""

    /** Renders up to 4 PDF pages at ~2x for good recognition. */
    private fun pdfPages(context: Context, uri: Uri): List<Bitmap> {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList()
        return pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                (0 until minOf(renderer.pageCount, 4)).map { i ->
                    renderer.openPage(i).use { page ->
                        val scale = (2200f / maxOf(page.width, page.height)).coerceIn(1f, 3f)
                        val bmp = Bitmap.createBitmap((page.width * scale).toInt(), (page.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }
    }

    private suspend fun ocr(image: InputImage): List<TextCell> = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { text ->
                val cells = text.textBlocks.flatMap { b -> b.lines }.mapNotNull { line ->
                    val box = line.boundingBox ?: return@mapNotNull null
                    TextCell(line.text, box.left, box.top, box.right, box.bottom)
                }
                recognizer.close()
                if (cont.isActive) cont.resume(cells)
            }
            .addOnFailureListener { e ->
                recognizer.close()
                if (cont.isActive) cont.resumeWithException(e)
            }
    }
}
