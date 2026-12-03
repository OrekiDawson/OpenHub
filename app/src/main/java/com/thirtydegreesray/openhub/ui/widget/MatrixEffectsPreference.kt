package com.thirtydegreesray.openhub.ui.widget

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import androidx.preference.SwitchPreference

/** 切换 Matrix 总开关后重建宿主页面，使动画视图立即创建或释放。 */
class MatrixEffectsPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SwitchPreference(context, attrs) {
    override fun onClick() {
        val wasChecked = isChecked
        super.onClick()
        if (isChecked == wasChecked) return
        Handler(Looper.getMainLooper()).post {
            var current: Context? = context
            val visited = java.util.Collections.newSetFromMap(
                java.util.IdentityHashMap<Context, Boolean>()
            )
            while (current != null && visited.add(current)) {
                if (current is Activity) {
                    if (!current.isFinishing && !current.isDestroyed) current.recreate()
                    return@post
                }
                current = (current as? ContextWrapper)?.baseContext
            }
        }
    }
}
