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
            { chosen ->
                val preferences = PreferenceManager.getDefaultSharedPreferences(context)
                val override = chosen.takeUnless { it == themeColor } ?: 0
                if (preferences.getInt(MatrixScreen.PREF_COLOR, 0) != override) {
                    preferences.edit().putInt(MatrixScreen.PREF_COLOR, override).apply()
                    var owner: Context? = context
                    while (owner is ContextWrapper && owner !is Activity) owner = owner.baseContext
                    (owner as? Activity)?.let { if (!it.isFinishing && !it.isDestroyed) it.recreate() }
                }
            },
            title = R.string.matrix_accent_title,
            defaultColor = themeColor,
            extraPresets = listOf(MatrixScreen.CLASSIC_GREEN),
        )
    }
}
