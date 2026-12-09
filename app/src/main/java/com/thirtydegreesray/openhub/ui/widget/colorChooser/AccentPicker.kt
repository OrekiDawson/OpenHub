package com.thirtydegreesray.openhub.ui.widget.colorChooser

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.widget.ScreenDialog
import java.util.Locale
import java.util.function.IntConsumer

internal object AccentPicker {
    private val presets = intArrayOf(
        0x0078D4, 0x2878A8, 0x5665A8, 0x607D9B, 0x258A8A, 0x32856A, 0x527D46, 0x858B48,
        0xBB923E, 0xC47C45, 0xB85B52, 0xB56183, 0x9275B5, 0x78658F, 0x927563, 0x697580,
    ).map { it or Color.BLACK }

    @JvmStatic
    fun show(
        context: Context, initial: Int, recent: List<Int>, save: IntConsumer,
    ) = show(context, initial, recent, save, R.string.theme_accent_color,
        context.getColor(R.color.openhub_default_accent))

    fun show(
        context: Context,
        initial: Int,
        recent: List<Int>,
        save: IntConsumer,
        title: Int,
        defaultColor: Int,
        extraPresets: List<Int> = emptyList(),
        resetLabel: Int = R.string.accent_reset,
        saveDefault: Runnable? = null,
        initialDefault: Boolean = false,
    ) {
        fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val hsv = FloatArray(3)
        Color.colorToHSV(initial, hsv)
        val preview = View(context)
        body.addView(preview, -1, dp(32))
        val selectionLabel = saveDefault?.let {
            TextView(context).apply { body.addView(this, -1, -2) }
        }
        val hue = SeekBar(context).apply {
            max = 359
            contentDescription = context.getString(R.string.accent_hue)
        }
        val hex = EditText(context).apply {
            hint = "#RRGGBB"
            contentDescription = "HEX"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val rgbRow = LinearLayout(context)
        val rgb = listOf("R", "G", "B").map { channel ->
            EditText(context).apply {
                hint = channel
                contentDescription = channel
                setSingleLine()
                inputType = InputType.TYPE_CLASS_NUMBER
                rgbRow.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        var color = initial
        var syncing = false
        var valid = true
        var defaultSelected = initialDefault
        var confirm: View? = null
        var refreshInputs: () -> Unit = {}
        val plane = SaturationPlane(context, hsv) {
            val wasDefault = defaultSelected
            defaultSelected = false
            val next = Color.HSVToColor(hsv)
            if (next != color || !valid || wasDefault) {
                color = next
                refreshInputs()
            }
        }
        body.addView(plane, -1, dp(152))
        body.addView(hue, -1, -2)
        body.addView(hex, -1, -2)
        body.addView(rgbRow, -1, -2)

        fun render() {
            preview.setBackgroundColor(color)
            preview.contentDescription = hexString(color)
            selectionLabel?.text = context.getString(
                if (defaultSelected) resetLabel else R.string.accent_fixed_color,
            )
            plane.invalidate()
            hue.progress = hsv[0].toInt()
            confirm?.isEnabled = valid
        }

        fun accept(next: Int, fromHex: Boolean = false, fromRgb: Boolean = false) {
            color = next
            valid = true
            syncing = true
            if (!fromHex) hex.setText(hexString(color))
            if (!fromRgb) {
                listOf(Color.red(color), Color.green(color), Color.blue(color)).forEachIndexed { i, value ->
                    rgb[i].setText(value.toString())
                }
            }
            render()
            syncing = false
        }

        refreshInputs = { accept(color) }
        fun select(value: Int, useDefault: Boolean = false) {
            defaultSelected = useDefault
            Color.colorToHSV(value, hsv)
            accept(value)
        }
        fun invalid() {
            valid = false
            render()
        }

        hex.doAfterTextChanged {
            if (!syncing) {
                defaultSelected = false
                val value = it.toString().trim().removePrefix("#")
                if (value.length == 6 && value.all { char -> char in "0123456789ABCDEFabcdef" }) {
                    val next = value.toInt(16) or Color.BLACK
                    Color.colorToHSV(next, hsv)
                    accept(next, fromHex = true)
                } else invalid()
            }
        }
        rgb.forEach { input ->
            input.doAfterTextChanged {
                if (!syncing) {
                    defaultSelected = false
                    val channels = rgb.map { field -> field.text.toString().toIntOrNull()?.takeIf { it in 0..255 } }
                    if (channels.all { it != null }) {
                        val next = Color.rgb(channels[0]!!, channels[1]!!, channels[2]!!)
                        Color.colorToHSV(next, hsv)
                        accept(next, fromRgb = true)
                    } else invalid()
                }
            }
        }
        hue.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(view: SeekBar, progress: Int, user: Boolean) {
                if (user) {
                    defaultSelected = false
                    hsv[0] = progress.toFloat()
                    accept(Color.HSVToColor(hsv))
                }
            }
            override fun onStartTrackingTouch(view: SeekBar) = Unit
            override fun onStopTrackingTouch(view: SeekBar) = Unit
        })

        fun swatches(colors: List<Int>) {
            for (rowColors in colors.chunked(4)) {
                val row = LinearLayout(context)
                body.addView(row)
                for (value in rowColors) {
                    val swatch = View(context).apply {
                        contentDescription = hexString(value)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(value)
                            setStroke(dp(1), Color.GRAY)
                        }
                        setOnClickListener { select(value) }
                        isFocusable = true
                    }
                    row.addView(swatch, LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    })
                }
            }
        }
        swatches(extraPresets + presets)
        if (recent.isNotEmpty()) {
            body.addView(TextView(context).apply { setText(R.string.accent_recent) })
            swatches(recent)
        }
        accept(initial)
        val dialog = ScreenDialog.Builder(context)
            .setTitle(title)
            .setView(ScrollView(context).apply { addView(body) })
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(resetLabel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                if (defaultSelected && saveDefault != null) saveDefault.run() else save.accept(color)
            }
            .create()
        dialog.setOnShowListener {
            confirm = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
            dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
                select(defaultColor, useDefault = true)
            }
        }
        dialog.show()
    }

    private fun hexString(color: Int) = String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)

    private class SaturationPlane(context: Context, private val hsv: FloatArray, private val changed: () -> Unit)
        : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val hueColor = floatArrayOf(0f, 1f, 1f)
        private var paintedHue = -1f
        private var paintedWidth = 0
        private var saturation: Shader? = null
        private var brightness: Shader? = null

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            brightness = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (paintedHue != hsv[0] || paintedWidth != width) {
                hueColor[0] = hsv[0]
                saturation = LinearGradient(0f, 0f, w, 0f, Color.WHITE, Color.HSVToColor(hueColor), Shader.TileMode.CLAMP)
                paintedHue = hsv[0]
                paintedWidth = width
            }
            paint.shader = saturation
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = brightness
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            val radius = 6 * resources.displayMetrics.density
            val x = (hsv[1] * w).coerceIn(radius, maxOf(radius, w - radius))
            val y = ((1f - hsv[2]) * h).coerceIn(radius, maxOf(radius, h - radius))
            paint.strokeWidth = 4f
            paint.color = Color.BLACK
            canvas.drawCircle(x, y, radius, paint)
            paint.strokeWidth = 2f
            paint.color = Color.WHITE
            canvas.drawCircle(x, y, radius, paint)
            paint.style = Paint.Style.FILL
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> parent.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent.requestDisallowInterceptTouchEvent(false)
                MotionEvent.ACTION_MOVE -> Unit
                else -> return super.onTouchEvent(event)
            }
            if (event.actionMasked == MotionEvent.ACTION_CANCEL) return true
            hsv[1] = (event.x / width).coerceIn(0f, 1f)
            hsv[2] = 1f - (event.y / height).coerceIn(0f, 1f)
            changed()
            if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }
}
