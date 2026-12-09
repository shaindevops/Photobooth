package com.example.photobooth

import android.graphics.*
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.*
import java.io.File
import java.io.FileOutputStream

class PrintStripAdapter(private val strip: File) : PrintDocumentAdapter() {
    companion object { const val WIDTH_MILS = 2000; const val HEIGHT_MILS = 6000 }
    private var attributes: PrintAttributes? = null
    override fun onLayout(oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal, callback: LayoutResultCallback, extras: android.os.Bundle?) {
        if (cancellationSignal.isCanceled) { callback.onLayoutCancelled(); return }
        val size = newAttributes.mediaSize
        if (size == null || size.widthMils != WIDTH_MILS || size.heightMils != HEIGHT_MILS) {
            callback.onLayoutFailed("اندازه انتخاب‌شده باید دقیقاً ۲×۶ اینچ و عمودی باشد")
            return
        }
        attributes = newAttributes
        callback.onLayoutFinished(PrintDocumentInfo.Builder("نوار عکس ۲×۶") .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(1).build(), oldAttributes != newAttributes)
    }
    override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal, callback: WriteResultCallback) {
        if (cancellationSignal.isCanceled) { callback.onWriteCancelled(); return }
        try {
            val pdf = PdfDocument(); val page = pdf.startPage(PdfDocument.PageInfo.Builder(144,432,1).create())
            val bitmap = BitmapFactory.decodeFile(strip.path) ?: error("فایل نوار پیدا نشد")
            page.canvas.drawBitmap(bitmap, null, RectF(0f,0f,144f,432f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)); bitmap.recycle(); pdf.finishPage(page)
            FileOutputStream(destination.fileDescriptor).use { pdf.writeTo(it) }; pdf.close(); callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) { callback.onWriteFailed(e.message ?: "چاپ ناموفق بود") }
    }
}
