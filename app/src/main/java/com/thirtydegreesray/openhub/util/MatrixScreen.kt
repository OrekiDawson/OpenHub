package com.thirtydegreesray.openhub.util

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
import com.google.android.material.appbar.AppBarLayout
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.widget.MatrixRainView
import com.thirtydegreesray.openhub.ui.widget.MatrixWelcomeView

/** Matrix 页面装饰的统一控制入口。 */
object MatrixScreen {
    const val PREF_ENABLED = "matrixEffectsEnabled"
    const val BACKGROUND = 0xFF070B08.toInt()
    const val CARD = 0xFF111713.toInt()
    const val PREF_COLOR = "matrixAccentColor"
    const val CLASSIC_GREEN = 0xFF00FF41.toInt()

    @JvmStatic
    fun color(context: Context): Int = PreferenceManager
        .getDefaultSharedPreferences(context.applicationContext)
        .getInt(PREF_COLOR, 0).takeIf { it != 0 } ?: ViewUtils.getAccentColor(context)

    @JvmStatic
    fun textColor(context: Context): Int = ColorUtils.blendARGB(color(context), Color.WHITE, 0.75f)

    @JvmStatic
    fun trailColor(context: Context): Int = trailColor(color(context))

    internal fun trailColor(seed: Int): Int {
        if (ColorUtils.calculateContrast(seed, Color.BLACK) >= 3.0) return seed
        var low = 0f
        var high = 1f
        repeat(8) {
            val fraction = (low + high) / 2
            val candidate = ColorUtils.blendARGB(seed, Color.WHITE, fraction)
            if (ColorUtils.calculateContrast(candidate, Color.BLACK) < 3.0) low = fraction else high = fraction
        }
        return ColorUtils.blendARGB(seed, Color.WHITE, high)
    }

    /** 返回应用级 Matrix 视觉效果开关状态。 */
    @JvmStatic
    fun isOn(context: Context): Boolean = PreferenceManager
        .getDefaultSharedPreferences(context.applicationContext)
        .getBoolean(PREF_ENABLED, false)

    /** 判断当前 Matrix 页面是否使用深色背景。 */
    @JvmStatic
    fun isDark(context: Context): Boolean = isOn(context) && AppUtils.isNightMode(context)

    /** 为设置、关于和帮助页安装 Matrix 标题及装饰。 */
    @JvmStatic
    fun apply(activity: AppCompatActivity, root: ViewGroup, title: String, subtitle: String) {
        val block = install(activity, root, R.layout.layout_matrix_title) ?: return
        val titleView = block.findViewById<MatrixWelcomeView>(R.id.matrix_title)
        titleView.setTextSizeSp(22f)
        titleView.setAlignStart(true)
        titleView.setText(title)
        block.findViewById<TextView>(R.id.matrix_subtitle).apply {
            text = subtitle
            setTextColor(textColor(activity))
        }
        val cursor = block.findViewById<TextView>(R.id.matrix_cursor)
        cursor.setTextColor(textColor(activity))
        block.findViewById<View>(R.id.matrix_divider)
            .setBackgroundColor(ColorUtils.setAlphaComponent(trailColor(activity), 71))
        blink(cursor)
    }

    /** 安装页面背景雨幕和标题布局；开关关闭时不创建动画视图。 */
    @JvmStatic
    fun install(activity: AppCompatActivity, root: ViewGroup, blockLayout: Int): View? {
        if (!isOn(activity)) return null
        val appBar = root.findViewById<AppBarLayout>(R.id.app_bar) ?: return null
        if (appBar.getTag(R.id.matrix_screen_tag) != null) return null
        appBar.setTag(R.id.matrix_screen_tag, true)
        val toolbar = appBar.findViewById<Toolbar>(R.id.toolbar)
        val dark = AppUtils.isNightMode(activity)

        if (dark) {
            root.setBackgroundColor(BACKGROUND)
            EdgeToEdge.setBarColors(activity, Color.BLACK, BACKGROUND)
        } else {
            EdgeToEdge.setBarColors(activity, Color.BLACK, EdgeToEdge.navigationBarColor(activity))
        }

        val rain = MatrixRainView(activity)
        rain.setEdgeColumns(0, 0, 0)
        root.addView(rain, 0, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        rain.setHeader(appBar)

        appBar.setBackgroundColor(Color.TRANSPARENT)
        appBar.setStateListAnimator(null)
        ViewCompat.setElevation(appBar, 0f)
        toolbar?.setBackgroundColor(Color.TRANSPARENT)
        activity.supportActionBar?.setDisplayShowTitleEnabled(false)

        val block = LayoutInflater.from(activity).inflate(blockLayout, appBar, false)
        val index = if (toolbar != null) appBar.indexOfChild(toolbar) + 1 else 0
        appBar.addView(block, index)
        return block
    }

    /** 仅在系统允许动画时显示终端光标闪烁。 */
    @JvmStatic
    fun blink(cursor: View?) {
        if (cursor != null && ValueAnimator.areAnimatorsEnabled()) {
            cursor.startAnimation(AlphaAnimation(1f, 0f).apply {
                duration = 500
                repeatMode = Animation.REVERSE
                repeatCount = Animation.INFINITE
            })
        }
    }
}
