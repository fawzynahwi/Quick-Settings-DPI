package com.example.qsdpi

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

internal fun Context.dp(v: Float): Float = v * resources.displayMetrics.density
internal fun View.dp(v: Float): Float = context.dp(v)

/**
 * Two colours only: the foreground (white on AMOLED black, black on white) and one accent.
 * Call [sync] once before building any view; every view reads these at construction time.
 */
internal object Ui {
    const val DEFAULT_ACCENT = 0xFF3B82F6.toInt()

    /** Preset swatches shown in the settings page. 0 = system (Material You) accent. */
    val PRESETS = intArrayOf(
        0,
        0xFF3B82F6.toInt(), 0xFF06B6D4.toInt(), 0xFF22C55E.toInt(), 0xFFF59E0B.toInt(),
        0xFFF97316.toInt(), 0xFFEF4444.toInt(), 0xFFEC4899.toInt(), 0xFF8B5CF6.toInt(),
    )

    var dark = true
        private set
    var accent = DEFAULT_ACCENT
        private set

    /** Changes whenever theme or accent changes; activities compare it to know when to recreate. */
    val signature: Int get() = accent * 31 + if (dark) 1 else 0

    val BG: Int get() = if (dark) Color.BLACK else Color.WHITE
    val FG: Int get() = if (dark) Color.WHITE else Color.BLACK
    val GRAY: Int get() = if (dark) 0xFF8E8E93.toInt() else 0xFF8A8A8E.toInt()

    /** Readable content colour on top of a filled [color]. */
    fun onColor(color: Int): Int {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return if (lum > 0.6) Color.BLACK else Color.WHITE
    }

    /**
     * Reads theme + accent from [prefs]. Returns true if either changed since the last call,
     * so a resumed activity knows to recreate itself.
     */
    fun sync(ctx: Context, prefs: SharedPreferences): Boolean {
        val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val newDark = when (prefs.getString(Prefs.KEY_THEME, Prefs.THEME_SYSTEM)) {
            Prefs.THEME_LIGHT -> false
            Prefs.THEME_DARK -> true
            else -> night
        }
        val stored = prefs.getInt(Prefs.KEY_ACCENT, DEFAULT_ACCENT)
        val newAccent = if (stored == 0) systemAccent(ctx) else stored
        val changed = newDark != dark || newAccent != accent
        dark = newDark
        accent = newAccent
        return changed
    }

    private fun systemAccent(ctx: Context): Int = try {
        ctx.getColor(android.R.color.system_accent1_500)
    } catch (e: Exception) {
        DEFAULT_ACCENT
    }

    /** Resolves a stored accent value (0 = system) to a real colour for display. */
    fun resolve(ctx: Context, stored: Int): Int = if (stored == 0) systemAccent(ctx) else stored

    /** Window background + status/navigation bar icon contrast. Call after setContentView. */
    fun styleWindow(a: Activity) {
        a.window.setBackgroundDrawable(ColorDrawable(BG))
        val light = if (dark) 0 else
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        a.window.insetsController?.setSystemBarsAppearance(
            light,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
        )
    }

    fun alpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    fun lerp(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt(),
        )
    }

    /** Subtle card: faint foreground tint with a hairline border. */
    fun glass(ctx: Context, radiusDp: Float, strong: Boolean = false): GradientDrawable {
        val density = ctx.resources.displayMetrics.density
        return GradientDrawable().apply {
            cornerRadius = radiusDp * density
            setColor(alpha(FG, if (strong) 0x1C else 0x12))
            setStroke(maxOf(1, density.toInt()), alpha(FG, 0x26))
        }
    }

    fun text(ctx: Context, s: String, sp: Float, color: Int = FG, weight: Int = 400): TextView =
        TextView(ctx).apply {
            text = s
            textSize = sp
            setTextColor(color)
            typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        }

    fun switch(ctx: Context): Switch = Switch(ctx).apply {
        val checked = intArrayOf(android.R.attr.state_checked)
        thumbTintList = ColorStateList(
            arrayOf(checked, intArrayOf()),
            intArrayOf(onColor(accent), if (dark) alpha(Color.WHITE, 0xC0) else Color.WHITE),
        )
        trackTintList = ColorStateList(
            arrayOf(checked, intArrayOf()),
            intArrayOf(accent, alpha(FG, 0x40)),
        )
    }

    fun settingRow(ctx: Context, title: String, desc: TextView, sw: Switch): LinearLayout {
        val labels = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(ctx, title, 16f, FG, 600))
            addView(desc)
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(sw)
        }
    }
}
