package com.example.photobooth

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class PrintStripAdapter(
    private val context: Context,
    private val imageFile: File
) : PrintDocumentAdapter() {

    private var printAttributes: PrintAttributes? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onLayoutCancelled()
            return
        }

        printAttributes = newAttributes

        val info = PrintDocumentInfo.Builder("photobooth_strip.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()

        callback?.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onWriteCancelled()
            return
        }

        val pdfDocument = PdfDocument()
        // ابعاد استاندارد ۲ در ۶ اینچ در مقیاس Point پرینتر (144x432)
        val pageInfo = PdfDocument.PageInfo.Builder(144, 432, 1).create()
        val page = pdfDocument.startPage(pageInfo)

        if (cancellationSignal?.isCanceled == true) {
            pdfDocument.close()
            callback?.onWriteCancelled()
            return
        }

        val canvas = page.canvas
        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath)

        if (bitmap != null) {
            val srcRect = Rect(0, 0, bitmap.width, bitmap.height)
            val destRect = Rect(0, 0, 144, 432)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bitmap, srcRect, destRect, paint)
        }

        pdfDocument.finishPage(page)

        try {
            destination?.fileDescriptor?.let { fd ->
                FileOutputStream(fd).use { out ->
                    pdfDocument.writeTo(out)
                }
            }
            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: IOException) {
            callback?.onWriteFailed(e.message)
        } finally {
            pdfDocument.close()
        }
    }
}
