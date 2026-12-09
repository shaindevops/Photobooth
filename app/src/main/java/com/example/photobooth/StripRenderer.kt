package com.example.photobooth

import android.graphics.*
import android.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/** Builds the logical 300 dpi strip: 600 x 1800 px, portrait, JPEG. */
object StripRenderer {
    suspend fun render(files: List<File>, output: File): Bitmap = withContext(Dispatchers.Default) {
        val canvasBitmap = Bitmap.createBitmap(600, 1800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap); canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val margin = 24; val gap = 12; val cellH = (1800 - 2 * margin - 3 * gap) / 4
        files.forEachIndexed { index, file ->
            val source = loadOrientedSampled(file, 600, cellH)
            val srcRatio = source.width.toFloat() / source.height
            val dstRatio = (600 - 2 * margin).toFloat() / cellH
            val src = if (srcRatio > dstRatio) {
                val width = (source.height * dstRatio).toInt(); Rect((source.width-width)/2,0,(source.width+width)/2,source.height)
            } else { val height = (source.width / dstRatio).toInt(); Rect(0,(source.height-height)/2,source.width,(source.height+height)/2) }
            val top = margin + index * (cellH + gap)
            canvas.drawBitmap(source, src, Rect(margin, top, 600-margin, top+cellH), paint)
            source.recycle()
        }
        FileOutputStream(output).use { canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        canvasBitmap
    }
    private fun loadOrientedSampled(file: File, reqW: Int, reqH: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1; while (bounds.outWidth / sample > reqW * 2 || bounds.outHeight / sample > reqH * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var bitmap = BitmapFactory.decodeFile(file.path, opts) ?: error("خواندن عکس ممکن نشد")
        val orientation = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix().apply { when (orientation) { ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f); ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f); ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f); ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f,1f) } }
        if (!matrix.isIdentity) { val fixed = Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true); if (fixed !== bitmap) bitmap.recycle(); bitmap=fixed }
        return bitmap
    }
}
