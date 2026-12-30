package com.via.guardias

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object ExportHelper {

    fun shareMonthAsImage(context: Context, title: String, lines: List<String>) {
        val width = 1080
        val height = 1400
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawSchedule(canvas, width.toFloat(), height.toFloat(), title, lines)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "via_horario.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shareFile(context, file, "image/png")
    }

    fun shareMonthAsPdf(context: Context, title: String, lines: List<String>) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        drawSchedule(page.canvas, 595f, 842f, title, lines)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "via_horario.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf")
    }

    private fun drawSchedule(canvas: Canvas, w: Float, h: Float, title: String, lines: List<String>) {
        canvas.drawColor(Color.parseColor("#08130D"))
        val pHeader = Paint().apply { color = Color.parseColor("#0D2818") }
        canvas.drawRect(0f, 0f, w, h * 0.14f, pHeader)

        val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B8F26C")
            textSize = w * 0.045f
            isFakeBoldText = true
        }
        canvas.drawText("∞ Vía — $title", w * 0.06f, h * 0.075f, pTitle)

        val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CB3A5")
            textSize = w * 0.026f
        }
        canvas.drawText("Tu ritmo, en orden.", w * 0.06f, h * 0.11f, pSub)

        val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = w * 0.028f
        }
        var y = h * 0.19f
        val step = h * 0.032f
        for (line in lines.take(22)) {
            canvas.drawText(line, w * 0.06f, y, pLine)
            y += step
        }
    }

    private fun shareFile(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir horario Vía"))
    }
}
