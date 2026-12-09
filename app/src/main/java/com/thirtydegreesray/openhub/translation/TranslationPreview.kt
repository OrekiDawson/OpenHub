package com.thirtydegreesray.openhub.translation

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.tabs.TabLayout
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.util.richtext.RichText
import java.text.NumberFormat

/** 同一份翻译结果可在原文、译文和双语之间切换。 */
internal object TranslationPreview {
    private val imageTag = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)

    fun create(
        activity: Activity,
        original: String,
        translation: String,
        originalHtml: String? = null,
        translationHtml: String? = null,
        startBilingual: Boolean = false,
        singleEngine: Boolean = false,
        usage: TranslationUsage? = null,
        onRetry: ((dismissPreviousPreview: () -> Unit) -> Unit)? = null,
        onDismiss: () -> Unit = {},
    ): AlertDialog {
        val padding = activity.resources.getDimensionPixelSize(R.dimen.spacing_large)
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, padding)
        }
        val scroll = ScrollView(activity).apply { addView(content) }
        val originalLabel = TextView(activity).apply {
            setText(R.string.translation_original)
            isAccessibilityHeading = true
        }
        val translationLabel = TextView(activity).apply {
            setText(R.string.translation_result)
            isAccessibilityHeading = true
            setPadding(0, padding, 0, 0)
        }
        fun bodyView(plainText: String, html: String?) = TextView(activity).apply {
            if (html == null) {
                text = plainText
                setTextIsSelectable(true)
            } else {
                RichText.show(this, imageTag.replace(html, ""), null)
            }
        }
        val originalView = bodyView(original, originalHtml).apply { id = R.id.translation_preview_original }
        val translationView = bodyView(translation, translationHtml).apply { id = R.id.translation_preview_translated }
        content.addView(originalLabel)
        content.addView(originalView)
        content.addView(translationLabel)
        content.addView(translationView)

        fun display(tab: Int) {
            val bilingual = tab == 2
            originalLabel.visibility = if (bilingual) View.VISIBLE else View.GONE
            translationLabel.visibility = if (bilingual) View.VISIBLE else View.GONE
            originalView.visibility = if (tab != 1) View.VISIBLE else View.GONE
            translationView.visibility = if (tab != 0) View.VISIBLE else View.GONE
            scroll.scrollTo(0, 0)
        }
        val tabs = TabLayout(activity).apply {
            id = R.id.translation_preview_modes
            tabMode = TabLayout.MODE_AUTO
            addTab(newTab().setText(R.string.translation_original).setContentDescription(R.string.translation_original), false)
            addTab(newTab().setText(R.string.translation_result).setContentDescription(R.string.translation_result), false)
            addTab(newTab().setText(R.string.translation_bilingual).setContentDescription(R.string.translation_bilingual), false)
            addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) = display(tab.position)
                override fun onTabUnselected(tab: TabLayout.Tab) = Unit
                override fun onTabReselected(tab: TabLayout.Tab) = Unit
            })
            selectTab(getTabAt(if (startBilingual) 2 else 1))
        }
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val match = LinearLayout.LayoutParams.MATCH_PARENT
            val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
            addView(tabs, LinearLayout.LayoutParams(match, wrap))
            if (usage != null) addView(TextView(activity).apply {
                val unknown = activity.getString(R.string.translation_usage_unknown)
                val format = NumberFormat.getIntegerInstance(resources.configuration.locales[0])
                text = if (usage.hasNewRequest) activity.getString(R.string.translation_usage_reported,
                    usage.inputTokens?.let(format::format) ?: unknown, usage.outputTokens?.let(format::format) ?: unknown)
                else activity.getString(R.string.translation_usage_reused)
                setPadding(padding, padding / 2, padding, 0)
                setTextAppearance(android.R.style.TextAppearance_Small)
            }, LinearLayout.LayoutParams(match, wrap))
            addView(scroll, LinearLayout.LayoutParams(match, wrap, 1f))
        }
        val builder = AlertDialog.Builder(activity).setTitle(R.string.translation_result).setView(layout)
            .setNeutralButton(R.string.translation_copy) { _, _ ->
                val clipboard = activity.getSystemService(ClipboardManager::class.java)
                val label = activity.getString(R.string.translation_result)
                clipboard.setPrimaryClip(if (translationHtml == null) ClipData.newPlainText(label, translation)
                    else ClipData.newHtmlText(label, translation, translationHtml))
            }
            .setPositiveButton(android.R.string.ok, null)
        if (onRetry != null) {
            builder.setNegativeButton(
                if (singleEngine) R.string.translation_retry_same_engine else R.string.translation_retry, null,
            )
        }
        val dialog = builder.create()
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        val observer = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = dialog.dismiss()
        }
        dialog.setOnShowListener {
            if (activity.isFinishing || activity.isDestroyed) dialog.dismiss()
            else {
                lifecycle?.addObserver(observer)
                if (onRetry != null) {
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { onRetry(dialog::dismiss) }
                }
            }
        }
        dialog.setOnDismissListener {
            lifecycle?.removeObserver(observer)
            onDismiss()
        }
        return dialog
    }
}
