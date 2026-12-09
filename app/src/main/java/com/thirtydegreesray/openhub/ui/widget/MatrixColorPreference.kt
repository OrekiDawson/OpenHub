package com.thirtydegreesray.openhub.ui.widget

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.AttributeSet
import androidx.preference.Preference
import androidx.preference.PreferenceManager
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.widget.colorChooser.AccentPicker
import com.thirtydegreesray.openhub.util.MatrixScreen
import com.thirtydegreesray.openhub.util.ViewUtils

/** Matrix 配色与应用主题分别保存。 */
class MatrixColorPreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {
    override fun onClick() {
        val themeColor = ViewUtils.getAccentColor(context)
        AccentPicker.show(
            context, MatrixScreen.color(context), emptyList(),
            ::saveColor,
            title = R.string.matrix_accent_title,
            defaultColor = themeColor,
            extraPresets = listOf(MatrixScreen.CLASSIC_GREEN),
            resetLabel = R.string.matrix_accent_follow_theme,
            saveDefault = { saveColor(0) },
            initialDefault = PreferenceManager.getDefaultSharedPreferences(context)
                .getInt(MatrixScreen.PREF_COLOR, 0) == 0,
        )
    }

    private fun saveColor(color: Int) {
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        if (preferences.getInt(MatrixScreen.PREF_COLOR, 0) == color) return
        preferences.edit().putInt(MatrixScreen.PREF_COLOR, color).apply()
        var owner: Context? = context
        repeat(10) {
            val candidate = owner
            if (candidate is Activity) {
                if (!candidate.isFinishing && !candidate.isDestroyed) candidate.recreate()
                return
            }
            owner = (candidate as? ContextWrapper)?.baseContext ?: return
        }
    }
}
