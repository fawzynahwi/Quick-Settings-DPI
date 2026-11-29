package com.example.qsdpi

import android.app.Activity
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Dedicated settings page: appearance (theme + accent) and advanced module options. */
class PreferencesActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var targetInput: EditText

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }

    private fun text(s: String, sp: Float, color: Int = Ui.FG, weight: Int = 400): TextView =
        Ui.text(this, s, sp, color, weight)

    private fun gap(topDp: Float) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(topDp).toInt() }

    private fun card(vararg children: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.glass(this@PreferencesActivity, 24f)
        setPadding(dp(18f).toInt(), dp(16f).toInt(), dp(18f).toInt(), dp(16f).toInt())
        children.forEachIndexed { i, v -> addView(v, if (i == 0) LinearLayout.LayoutParams(MATCH, WRAP) else gap(16f)) }
    }

    private fun sectionLabel(s: String) =
        text(s.uppercase(), 12f, Ui.alpha(Ui.FG, 0x99), 600).apply { letterSpacing = 0.12f }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        prefs = Prefs.open(this).first
        Ui.sync(this, prefs)

        val root = FrameLayout(this).apply { setBackgroundColor(Ui.BG) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f).toInt(), dp(12f).toInt(), dp(20f).toInt(), dp(24f).toInt())
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            isFillViewport = true
            addView(content, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))

        content.addView(buildHeader(), gap(8f))
        content.addView(sectionLabel("Appearance"), gap(24f))
        content.addView(buildAppearance(), gap(10f))
        content.addView(sectionLabel("Advanced"), gap(24f))
        content.addView(buildAdvanced(), gap(10f))

        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            scroll.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            WindowInsets.CONSUMED
        }
        setContentView(root)
        Ui.styleWindow(this)
    }

    // ---------------------------------------------------------------- header

    private fun buildHeader(): View {
        val back = ImageView(this).apply {
            setImageResource(R.drawable.ic_back)
            imageTintList = ColorStateList.valueOf(Ui.FG)
            background = Ui.glass(this@PreferencesActivity, 20f)
            val pad = dp(8f).toInt()
            setPadding(pad, pad, pad, pad)
            contentDescription = "Back"
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(back, LinearLayout.LayoutParams(dp(40f).toInt(), dp(40f).toInt()))
            addView(
                text("Settings", 28f, Ui.FG, 800),
                LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(14f).toInt() },
            )
        }
    }

    // ---------------------------------------------------------------- appearance

    private fun buildAppearance(): View {
        // theme: segmented control
        val current = prefs.getString(Prefs.KEY_THEME, Prefs.THEME_SYSTEM)
        val options = listOf(
            Prefs.THEME_SYSTEM to "System",
            Prefs.THEME_LIGHT to "Light",
            Prefs.THEME_DARK to "Dark",
        )
        val segmented = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(16f)
                setColor(Ui.alpha(Ui.FG, 0x14))
            }
            setPadding(dp(4f).toInt(), dp(4f).toInt(), dp(4f).toInt(), dp(4f).toInt())
        }
        for ((key, label) in options) {
            val selected = key == current
            val seg = text(
                label, 14f,
                if (selected) Ui.onColor(Ui.accent) else Ui.alpha(Ui.FG, 0xCC),
                if (selected) 700 else 500,
            ).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(10f).toInt(), 0, dp(10f).toInt())
                if (selected) {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12f)
                        setColor(Ui.accent)
                    }
                }
                isClickable = true
                setOnClickListener {
                    if (key != current) {
                        prefs.edit().putString(Prefs.KEY_THEME, key).commit()
                        recreate()
                    }
                }
            }
            segmented.addView(seg, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        val themeBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text("Theme", 16f, Ui.FG, 600))
            addView(
                text("Dark is pure AMOLED black; System follows your phone", 12f, Ui.alpha(Ui.FG, 0x99)),
            )
            addView(segmented, gap(12f))
        }

        // accent: swatches
        val storedAccent = prefs.getInt(Prefs.KEY_ACCENT, Ui.DEFAULT_ACCENT)
        val swatchRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Ui.PRESETS.toList().chunked(5).forEachIndexed { r, rowColors ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for (c in rowColors) row.addView(swatch(c, c == storedAccent), LinearLayout.LayoutParams(0, dp(48f).toInt(), 1f))
            // pad the short row so swatches keep the same width
            repeat(5 - rowColors.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(48f).toInt(), 1f)) }
            swatchRows.addView(row, if (r == 0) LinearLayout.LayoutParams(MATCH, WRAP) else gap(4f))
        }

        // accent: custom hex
        val isPreset = Ui.PRESETS.contains(storedAccent)
        val hex = EditText(this).apply {
            setText(if (!isPreset) hexOf(storedAccent) else "")
            hint = "#RRGGBB"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE
            textSize = 14f
            setTextColor(Ui.FG)
            setHintTextColor(Ui.alpha(Ui.FG, 0x70))
            background = Ui.glass(this@PreferencesActivity, 14f)
            setPadding(dp(14f).toInt(), dp(12f).toInt(), dp(14f).toInt(), dp(12f).toInt())
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            textCursorDrawable = GradientDrawable().apply {
                setColor(Ui.accent)
                setSize(dp(2f).toInt().coerceAtLeast(2), -1)
            }
            setOnEditorActionListener { v, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    val parsed = parseHex(v.text.toString())
                    if (parsed != null) {
                        prefs.edit().putInt(Prefs.KEY_ACCENT, parsed).commit()
                        recreate()
                    } else {
                        v.error = "Use 6 hex digits, e.g. #3B82F6"
                    }
                    true
                } else {
                    false
                }
            }
        }
        val accentBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text("Accent color", 16f, Ui.FG, 600))
            addView(
                text("Everything that isn’t white or black uses this", 12f, Ui.alpha(Ui.FG, 0x99)),
            )
            addView(swatchRows, gap(10f))
            addView(text("Custom hex", 12f, Ui.alpha(Ui.FG, 0xB0), 500), gap(14f))
            addView(hex, gap(6f))
        }
        return card(themeBlock, accentBlock)
    }

    private fun swatch(stored: Int, selected: Boolean): View {
        val shown = Ui.resolve(this, stored)
        val d = dp(36f).toInt()
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(shown)
            }
        }
        val ring = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(dp(2.5f).toInt(), if (selected) Ui.FG else Color.TRANSPARENT)
        }
        val frame = FrameLayout(this).apply {
            background = ring
            isClickable = true
            isFocusable = true
            contentDescription = if (stored == 0) "System accent" else hexOf(stored)
            setOnClickListener {
                prefs.edit().putInt(Prefs.KEY_ACCENT, stored).commit()
                recreate()
            }
            val inset = dp(5f).toInt()
            addView(dot, FrameLayout.LayoutParams(MATCH, MATCH).apply { setMargins(inset, inset, inset, inset) })
            if (stored == 0) {
                // "A" mark = follow the system (Material You) accent
                addView(
                    text("A", 12f, Ui.onColor(shown), 800).apply { gravity = Gravity.CENTER },
                    FrameLayout.LayoutParams(MATCH, MATCH),
                )
            }
        }
        return FrameLayout(this).apply {
            addView(frame, FrameLayout.LayoutParams(d, d, Gravity.CENTER))
        }
    }

    private fun hexOf(c: Int) = String.format("#%06X", c and 0xFFFFFF)

    private fun parseHex(raw: String): Int? {
        val t = raw.trim().removePrefix("#")
        if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return 0xFF000000.toInt() or t.toInt(16)
    }

    // ---------------------------------------------------------------- advanced

    private fun buildAdvanced(): View {
        targetInput = EditText(this).apply {
            setText(prefs.getString(Prefs.KEY_TARGET, Prefs.DEFAULT_TARGET))
            hint = Prefs.DEFAULT_TARGET
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_DONE
            textSize = 14f
            setTextColor(Ui.FG)
            setHintTextColor(Ui.alpha(Ui.FG, 0x70))
            background = Ui.glass(this@PreferencesActivity, 14f)
            setPadding(dp(14f).toInt(), dp(12f).toInt(), dp(14f).toInt(), dp(12f).toInt())
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            textCursorDrawable = GradientDrawable().apply {
                setColor(Ui.accent)
                setSize(dp(2f).toInt().coerceAtLeast(2), -1)
            }
            setOnEditorActionListener { v, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    saveTarget()
                    v.clearFocus()
                    true
                } else {
                    false
                }
            }
        }
        val targetBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text("Target package", 16f, Ui.FG, 600))
            addView(text("Restart System UI after changing this", 12f, Ui.alpha(Ui.FG, 0x99)))
            addView(targetInput, gap(10f))
        }

        val debugSwitch = Ui.switch(this).apply {
            isChecked = prefs.getBoolean(Prefs.KEY_DEBUG, false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(Prefs.KEY_DEBUG, checked).commit()
            }
        }
        val debugRow = Ui.settingRow(
            this, "Verbose logging",
            text("Writes QsDpi lines to the LSPosed log", 12f, Ui.alpha(Ui.FG, 0x99)),
            debugSwitch,
        )
        return card(targetBlock, debugRow)
    }

    private fun saveTarget() {
        val v = targetInput.text.toString().trim().ifEmpty { Prefs.DEFAULT_TARGET }
        prefs.edit().putString(Prefs.KEY_TARGET, v).commit()
    }

    override fun onPause() {
        if (::targetInput.isInitialized) saveTarget()
        super.onPause()
    }
}
