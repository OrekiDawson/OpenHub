

package com.thirtydegreesray.openhub.ui.widget.colorChooser;

import androidx.core.graphics.BlendModeCompat;
import androidx.core.graphics.BlendModeColorFilterCompat;
import android.content.Context;
import androidx.annotation.ColorInt;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;
import android.util.AttributeSet;
import android.view.View;

import com.thirtydegreesray.openhub.R;
import com.thirtydegreesray.openhub.util.PrefUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Created on 2017/8/4.
 *
 * @author ThirtyDegreesRay
 */

public class ColorChooserPreference extends Preference {

    private ColorChooserCallback colorChooserCallback;

    public ColorChooserPreference(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        init();
    }

    public ColorChooserPreference(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public ColorChooserPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ColorChooserPreference(Context context) {
        super(context);
        init();
    }

    public void setColorChooserCallback(ColorChooserCallback colorChooserCallback) {
        this.colorChooserCallback = colorChooserCallback;
    }

    private void init() {
        setWidgetLayoutResource(R.layout.preference_widget_color);
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        View colorView = holder.findViewById(R.id.color_view);
        colorView.setBackgroundResource(R.drawable.shape_circle);
        colorView.getBackground().setColorFilter(BlendModeColorFilterCompat
                .createBlendModeColorFilterCompat(getSelectedColor(), BlendModeCompat.SRC_IN));
    }

    @Override
    protected void onClick() {
        super.onClick();
        int original = getSelectedColor();
        AccentPicker.show(getContext(), original, getRecentColors(), color -> onColorSelection(original, color));
    }

    private void onColorSelection(@ColorInt int original, @ColorInt int selected) {
        if (original == selected) return;
        List<Integer> recent = getRecentColors();
        recent.remove(Integer.valueOf(selected));
        recent.add(0, selected);
        StringBuilder savedRecent = new StringBuilder();
        for (int color : recent.subList(0, Math.min(4, recent.size()))) {
            if (savedRecent.length() > 0) savedRecent.append(',');
            savedRecent.append(String.format(Locale.ROOT, "%06X", color & 0xFFFFFF));
        }
        int defaultColor = getContext().getColor(R.color.openhub_default_accent);
        PrefUtils.getDefaultSp().edit()
                .putInt(PrefUtils.ACCENT_COLOR, PrefUtils.LIGHT_BLUE)
                .putInt(PrefUtils.ACCENT_SEED, selected == defaultColor ? 0 : selected)
                .putString(PrefUtils.RECENT_ACCENTS, savedRecent.toString())
                .apply();
        notifyChanged();
        if (colorChooserCallback != null) colorChooserCallback.onColorChanged(original, selected);
    }

    private int getSelectedColor() {
        int seed = PrefUtils.getDefaultSp().getInt(PrefUtils.ACCENT_SEED, 0);
        if (seed != 0) return seed;
        int[] legacy = getContext().getResources().getIntArray(R.array.accent_color_array);
        int index = PrefUtils.getAccentColor();
        return legacy[index >= 0 && index < legacy.length ? index : 0];
    }

    private List<Integer> getRecentColors() {
        List<Integer> list = new ArrayList<>();
        String saved = PrefUtils.getDefaultSp().getString(PrefUtils.RECENT_ACCENTS, "");
        for (String value : saved.split(",")) {
            if (value.matches("[0-9A-Fa-f]{6}")) list.add(0xFF000000 | Integer.parseInt(value, 16));
        }
        return list;
    }

    public interface ColorChooserCallback {
        void onColorChanged(@ColorInt int oriColor, @ColorInt int selectedColor);
    }
}
