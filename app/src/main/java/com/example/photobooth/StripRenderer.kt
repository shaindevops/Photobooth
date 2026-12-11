package com.example.photobooth

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import java.io.File
import java.io.FileOutputStream

object StripRenderer {

    /**
     * ۴ تا عکس ورودی رو پشت سر هم روی یک نوار ۶۰۰x۱۸۰۰ پیکسل می‌چسبونه
     * و در outputFile ذخیره می‌کنه.
     */
    fun renderStrip(inputFiles: List<File>, outputFile: File): Boolean {
        if (inputFiles.isEmpty()) return false

        val stripWidth = 600
        val stripHeight = 1800
        val padding = 30
        val photoCount = inputFiles.size

        // ارتفاع در دسترس برای هر عکس
        val totalPadding = padding * (photoCount + 1)
        val photoHeight = (stripHeight - totalPadding) / photoCount
        val photoWidth = stripWidth - (padding * 2)

        val resultBitmap = Bitmap.createBitmap(stripWidth, stripHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultBitmap)

        // پس‌زمینه سفید نوار
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        for (i in inputFiles.indices) {
            val file = inputFiles[i]
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: continue

            val top = padding + i * (photoHeight + padding)
            val left = padding
            val right = left + photoWidth
            val bottom = top + photoHeight

            val destRect = Rect(left, top, right, bottom)
            val srcRect = Rect(0, 0, bitmap.width, bitmap.height)

            canvas.drawBitmap(bitmap, srcRect, destRect, paint)
            bitmap.recycle()
        }

        return try {
            FileOutputStream(outputFile).use { out ->
                resultBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            resultBitmap.recycle()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            resultBitmap.recycle()
            false
        }
    }
}
