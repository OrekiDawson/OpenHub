package com.thirtydegreesray.openhub.ui.widget

import android.content.Context
import androidx.preference.PreferenceManager

internal data class MatrixRainOptions(
    val speed: Int = 100,
    val density: Int = 100,
    val opacity: Int = 100,
) {
    init {
        require(speed in SPEED && density in DENSITY && opacity in OPACITY)
    }

    fun save(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext).edit()
            .putInt(SPEED_KEY, speed).putInt(DENSITY_KEY, density).putInt(OPACITY_KEY, opacity)
            .apply()
    }

    /** 按比例分配雨滴，避免较稀疏模式只保留屏幕一侧的雨幕。 */
    fun dropsBefore(column: Int, baseDrops: Int): Int =
        (column * baseDrops * density + 99) / 100

    companion object {
        val SPEED = 50..200
        val DENSITY = 50..150
        val OPACITY = 20..100
        private const val SPEED_KEY = "matrixRainSpeed"
        private const val DENSITY_KEY = "matrixRainDensity"
        private const val OPACITY_KEY = "matrixRainOpacity"

        @JvmStatic
        fun read(context: Context): MatrixRainOptions {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            return MatrixRainOptions(
                prefs.getInt(SPEED_KEY, 100).coerceIn(SPEED),
                prefs.getInt(DENSITY_KEY, 100).coerceIn(DENSITY),
                prefs.getInt(OPACITY_KEY, 100).coerceIn(OPACITY),
            )
        }
    }
}
