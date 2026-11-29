package com.example.qsdpi

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val MODULE_PACKAGE = "com.example.qsdpi"
    const val FILE = "settings"

    const val KEY_DPI = "panel_dpi"            // Int, 0 = disabled (this is what the hook reads)
    const val KEY_LAST_DPI = "last_dpi"        // Int, slider position remembered while disabled (UI only)
    const val KEY_TARGET = "target_package"    // String
    const val KEY_DEBUG = "debug_log"          // Boolean

    const val KEY_THEME = "ui_theme"           // String: THEME_SYSTEM / THEME_LIGHT / THEME_DARK (UI only)
    const val KEY_ACCENT = "ui_accent"         // Int ARGB, 0 = system (Material You) accent (UI only)

    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"              // AMOLED black

    const val SYSTEMUI = "com.android.systemui"

    /** On HyperOS the control center / quick settings UI lives in this plugin APK. */
    const val DEFAULT_TARGET = "miui.systemui.plugin"

    /** Range the hook accepts. */
    const val MIN_DPI = 120
    const val MAX_DPI = 1000

    /** Range of the slider in the app. */
    const val UI_MIN = 400
    const val UI_MAX = 600

    /**
     * Opens the shared prefs the hook reads. Second value is false when LSPosed denied
     * world-readable access (module not active).
     */
    @SuppressLint("WorldReadableFiles")
    @Suppress("DEPRECATION")
    fun open(ctx: Context): Pair<SharedPreferences, Boolean> = try {
        ctx.getSharedPreferences(FILE, Context.MODE_WORLD_READABLE) to true
    } catch (e: SecurityException) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE) to false
    }
}
