package com.thirtydegreesray.openhub.util

import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.preference.PreferenceManager
import com.google.android.material.navigation.NavigationView
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.widget.MatrixRainView

/** 侧栏账户页眉的 Matrix 雨幕及主题背景管理。 */
object DrawerHeader {
    const val PREF = "menuHeaderStyle"
    const val STYLE_MATRIX = "matrix"
    const val STYLE_THEME = "theme"
    @JvmField val STYLES = arrayOf(STYLE_MATRIX, STYLE_THEME)
    private const val MATRIX_MENU_BACKGROUND = 0xFF070B08.toInt()

    @JvmStatic
    fun getStyle(context: android.content.Context): String = PreferenceManager
        .getDefaultSharedPreferences(context.applicationContext)
        .getString(PREF, STYLE_MATRIX) ?: STYLE_MATRIX

    /** 更新侧栏雨幕；关闭总开关时移除视图以停止动画任务。 */
    @JvmStatic
    fun apply(nav: NavigationView) {
        if (nav.headerCount == 0) return
        val header = nav.getHeaderView(0)
        val matrix = MatrixScreen.isOn(nav.context) && getStyle(nav.context) != STYLE_THEME
        var rain: MatrixRainView? = null
        for (index in 0 until nav.childCount) {
            val child = nav.getChildAt(index)
            if (child is MatrixRainView) {
                rain = child
                break
            }
        }
        if (matrix && rain == null) {
            rain = MatrixRainView(nav.context)
            nav.addView(rain, 0, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        } else if (!matrix && rain != null) {
            nav.removeView(rain)
            rain = null
        }
        rain?.setHeader(header)

        if (matrix) header.background = null else header.setBackgroundResource(R.drawable.side_nav_bar)
        if (nav.getTag(R.id.menu_background_tag) == null) {
            nav.setTag(R.id.menu_background_tag, arrayOf(nav.background))
        }
        if (matrix && AppUtils.isNightMode(nav.context)) {
            nav.setBackgroundColor(MATRIX_MENU_BACKGROUND)
        } else {
            @Suppress("UNCHECKED_CAST")
            val original = (nav.getTag(R.id.menu_background_tag) as Array<Drawable?>)[0]
            nav.background = original
        }
        header.findViewById<View>(R.id.matrix_welcome)?.visibility =
            if (matrix) View.VISIBLE else View.GONE
    }

    @JvmStatic
    fun label(style: String): Int =
        if (style == STYLE_THEME) R.string.menu_header_theme else R.string.menu_header_matrix
}
