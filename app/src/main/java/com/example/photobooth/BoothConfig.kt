package com.example.photobooth

import android.content.Context
import android.content.SharedPreferences

enum class PhotoFilter {
    NORMAL,
    BW_GLAM,      // سیاه و سفید کنتراست بالا استایل کارداشیان
    SEPIA,        // تم گرم و نوستالژیک
    COOL_VINTAGE  // تم سرد و مات
}

data class EventSettings(
    val eventTitle: String,
    val venueSubtitle: String,
    val footerText: String,
    val countdownSeconds: Int,
    val printCopies: Int,
    val defaultFilter: PhotoFilter,
    val overlayPath: String?,
    val logoPath: String?,
    val backgroundColorHex: String
)

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("photobooth_event_prefs", Context.MODE_PRIVATE)

    fun getSettings(): EventSettings {
        val filterName = prefs.getString("filter", PhotoFilter.NORMAL.name) ?: PhotoFilter.NORMAL.name
        val filter = try {
            PhotoFilter.valueOf(filterName)
        } catch (e: Exception) {
            PhotoFilter.NORMAL
        }

        return EventSettings(
            eventTitle = prefs.getString("event_title", "جشن عروسی شاهین و طناز") ?: "",
            venueSubtitle = prefs.getString("venue_subtitle", "باغ تالار هشت بهشت") ?: "",
            footerText = prefs.getString("footer_text", "ثبت خاطرات شیرین • ۱۴۰۴") ?: "",
            countdownSeconds = prefs.getInt("countdown", 3),
            printCopies = prefs.getInt("copies", 2),
            defaultFilter = filter,
            overlayPath = prefs.getString("overlay_path", null),
            logoPath = prefs.getString("logo_path", null),
            backgroundColorHex = prefs.getString("bg_color", "#FFFFFF") ?: "#FFFFFF"
        )
    }

    fun saveSettings(settings: EventSettings) {
        prefs.edit()
            .putString("event_title", settings.eventTitle)
            .putString("venue_subtitle", settings.venueSubtitle)
            .putString("footer_text", settings.footerText)
            .putInt("countdown", settings.countdownSeconds)
            .putInt("copies", settings.printCopies)
            .putString("filter", settings.defaultFilter.name)
            .putString("overlay_path", settings.overlayPath)
            .putString("logo_path", settings.logoPath)
            .putString("bg_color", settings.backgroundColorHex)
            .apply()
    }
}
