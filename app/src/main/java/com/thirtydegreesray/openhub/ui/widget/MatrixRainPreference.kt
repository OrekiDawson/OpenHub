package com.thirtydegreesray.openhub.ui.widget

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.AttributeSet
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import com.thirtydegreesray.openhub.R

class MatrixRainPreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {
    override fun onClick() {
        var owner: Context? = context
        repeat(10) {
            if (owner !is Activity) owner = (owner as? ContextWrapper)?.baseContext
        }
        val activity = owner as? Activity ?: return
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val initial = MatrixRainOptions.read(context)
        fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val preview = MatrixRainView(context).apply {
            setEdgeColumns(0, 0, 0)
            setShade(false)
            setHeader(this)
        }
        content.addView(preview, -1, dp(120))
        var selected = initial
        fun slider(label: Int, range: IntRange, original: Int, update: (Int) -> Unit): SeekBar {
            val title = TextView(context)
            content.addView(title)
            fun updateLabel(value: Int) {
                title.text = context.getString(R.string.matrix_rain_percent, context.getString(label), value)
            }
            updateLabel(original)
            return SeekBar(context).apply {
                min = range.first
                max = range.last
                progress = original
                contentDescription = context.getString(label)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                        updateLabel(value)
                        update(value)
                        preview.updateMotion(selected)
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
                content.addView(this, -1, -2)
            }
        }
        val speed = slider(R.string.matrix_rain_speed, MatrixRainOptions.SPEED, initial.speed) {
            selected = selected.copy(speed = it)
        }
        val density = slider(R.string.matrix_rain_density, MatrixRainOptions.DENSITY, initial.density) {
            selected = selected.copy(density = it)
        }
        val opacity = slider(R.string.matrix_rain_opacity, MatrixRainOptions.OPACITY, initial.opacity) {
            selected = selected.copy(opacity = it)
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.matrix_rain_title)
            .setView(ScrollView(context).apply { addView(content) })
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.accent_reset, null)
            .setPositiveButton(R.string.save) { _, _ ->
                if (selected != initial) {
                    selected.save(context)
                    activity.window.decorView.post {
                        if (!activity.isFinishing && !activity.isDestroyed) activity.recreate()
                    }
                }
            }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val defaults = MatrixRainOptions()
                speed.progress = defaults.speed
                density.progress = defaults.density
                opacity.progress = defaults.opacity
            }
        }
        val observer = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                owner.lifecycle.removeObserver(this)
                dialog.dismiss()
            }
        }
        dialog.setOnDismissListener { lifecycle.removeObserver(observer) }
        lifecycle.addObserver(observer)
        dialog.show()
    }
}
