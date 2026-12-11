package com.example.photobooth

import android.graphics.*
import java.io.File
import java.io.FileOutputStream

object StripRenderer {

    // رزولوشن استاندارد چاپ برای نوار ۲ در ۶ اینچ با کیفیت ۳۰۰ DPI
    const val STRIP_WIDTH = 600
    const val STRIP_HEIGHT = 1800

    fun renderStrip(
        inputFiles: List<File>,
        outputFile: File,
        settings: EventSettings,
        activeFilter: PhotoFilter = settings.defaultFilter
    ): Boolean {
        if (inputFiles.isEmpty()) return false

        return try {
            val bitmap = Bitmap.createBitmap(STRIP_WIDTH, STRIP_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // ۱. لایه پس‌زمینه
            val bgPaint = Paint().apply {
                color = try {
                    Color.parseColor(settings.backgroundColorHex)
                } catch (e: Exception) {
                    Color.WHITE
                }
                style = Paint.Style.FILL
            }
            canvas.drawRect(0f, 0f, STRIP_WIDTH.toFloat(), STRIP_HEIGHT.toFloat(), bgPaint)

            // ۲. تنظیم فیلتر رنگی (در صورت نیاز)
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            applyFilterToPaint(photoPaint, activeFilter)

            // ۳. چیدمان ۴ شات عکس
            val photoMarginX = 30f
            val photoWidth = STRIP_WIDTH - (photoMarginX * 2)
            val photoHeight = 340f
            val topOffset = 40f
            val spacing = 20f

            for (i in 0 until minOf(4, inputFiles.size)) {
                val rawBitmap = BitmapFactory.decodeFile(inputFiles[i].absolutePath)
                if (rawBitmap != null) {
                    val destRect = RectF(
                        photoMarginX,
                        topOffset + (i * (photoHeight + spacing)),
                        photoMarginX + photoWidth,
                        topOffset + (i * (photoHeight + spacing)) + photoHeight
                    )

                    // برش متناسب وسط‌چین (Center Crop)
                    drawCenterCrop(canvas, rawBitmap, destRect, photoPaint)
                    rawBitmap.recycle()
                }
            }

            // ۴. لایه اورلی PNG (در صورت وجود فریم طراحی‌شده مجلس)
            if (!settings.overlayPath.isNullOrEmpty()) {
                val overlayFile = File(settings.overlayPath)
                if (overlayFile.exists()) {
                    val overlayBmp = BitmapFactory.decodeFile(overlayFile.absolutePath)
                    if (overlayBmp != null) {
                        val overlayRect = Rect(0, 0, STRIP_WIDTH, STRIP_HEIGHT)
                        canvas.drawBitmap(overlayBmp, null, overlayRect, Paint(Paint.FILTER_BITMAP_FLAG))
                        overlayBmp.recycle()
                    }
                }
            }

            // ۵. لایه لوگوی آتلیه / برند
            if (!settings.logoPath.isNullOrEmpty()) {
                val logoFile = File(settings.logoPath)
                if (logoFile.exists()) {
                    val logoBmp = BitmapFactory.decodeFile(logoFile.absolutePath)
                    if (logoBmp != null) {
                        val logoSize = 100f
                        val logoRect = RectF(
                            (STRIP_WIDTH - logoSize) / 2f,
                            1500f,
                            (STRIP_WIDTH + logoSize) / 2f,
                            1600f
                        )
                        canvas.drawBitmap(logoBmp, null, logoRect, Paint(Paint.FILTER_BITMAP_FLAG))
                        logoBmp.recycle()
                    }
                }
            }

            // ۶. لایه متن‌ها (نام مجلس، محل و تاریخ)
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#333333")
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#666666")
                textSize = 20f
                textAlign = Paint.Align.CENTER
            }

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#999999")
                textSize = 16f
                textAlign = Paint.Align.CENTER
            }

            val textBaseY = if (!settings.logoPath.isNullOrEmpty()) 1640f else 1560f
            if (settings.eventTitle.isNotEmpty()) {
                canvas.drawText(settings.eventTitle, STRIP_WIDTH / 2f, textBaseY, titlePaint)
            }
            if (settings.venueSubtitle.isNotEmpty()) {
                canvas.drawText(settings.venueSubtitle, STRIP_WIDTH / 2f, textBaseY + 40f, subtitlePaint)
            }
            if (settings.footerText.isNotEmpty()) {
                canvas.drawText(settings.footerText, STRIP_WIDTH / 2f, textBaseY + 80f, footerPaint)
            }

            // ذخیره روی دیسک
            val fos = FileOutputStream(outputFile)
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
            fos.flush()
            fos.close()
            bitmap.recycle()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun applyFilterToPaint(paint: Paint, filter: PhotoFilter) {
        val matrix = ColorMatrix()
        when (filter) {
            PhotoFilter.NORMAL -> return
            PhotoFilter.BW_GLAM -> {
                // کنتراست تقویت‌شده و تبدیل به مونوکروم جذاب
                matrix.setSaturation(0f)
                val contrast = 1.35f
                val translate = (-0.5f * contrast + 0.5f) * 255f
                val contrastMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                matrix.postConcat(contrastMatrix)
            }
            PhotoFilter.SEPIA -> {
                val sepiaMatrix = ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                matrix.postConcat(sepiaMatrix)
            }
            PhotoFilter.COOL_VINTAGE -> {
                matrix.setSaturation(0.7f)
                val coolMatrix = ColorMatrix(
                    floatArrayOf(
                        0.9f, 0f, 0f, 0f, 0f,
                        0f, 1.0f, 0f, 0f, 0f,
                        0f, 0f, 1.2f, 0f, 15f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                matrix.postConcat(coolMatrix)
            }
        }
        paint.colorFilter = ColorMatrixColorFilter(matrix)
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dst: RectF, paint: Paint) {
        val srcWidth = src.width.toFloat()
        val srcHeight = src.height.toFloat()
        val dstWidth = dst.width()
        val dstHeight = dst.height()

        val srcAspect = srcWidth / srcHeight
        val dstAspect = dstWidth / dstHeight

        val cropRect = if (srcAspect > dstAspect) {
            val scaledWidth = srcHeight * dstAspect
            val left = (srcWidth - scaledWidth) / 2f
            Rect(left.toInt(), 0, (left + scaledWidth).toInt(), src.height)
        } else {
            val scaledHeight = srcWidth / dstAspect
            val top = (srcHeight - scaledHeight) / 2f
            Rect(0, top.toInt(), src.width, (top + scaledHeight).toInt())
        }

        canvas.drawBitmap(src, cropRect, dst, paint)
    }
}
