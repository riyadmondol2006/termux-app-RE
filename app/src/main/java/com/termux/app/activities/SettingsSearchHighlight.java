package com.termux.app.activities;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

/** Shows an option found by Settings search on its screen: scrolls to it and briefly highlights it. */
public final class SettingsSearchHighlight {

    /** The fragment argument with the key of the option to show, see {@link #showFromArguments}. */
    public static final String ARG_SCROLL_TO = "scroll_to";

    private static final long HIGHLIGHT_DELAY_MS = 150;
    private static final long HIGHLIGHT_RETRY_MS = 100;
    private static final int HIGHLIGHT_ATTEMPTS = 6;
    private static final long HIGHLIGHT_HOLD_MS = 1200;
    private static final long HIGHLIGHT_FADE_MS = 300;

    private SettingsSearchHighlight() {}

    /**
     * Show the option named by {@link #ARG_SCROLL_TO} in the arguments of {@code fragment}, once.
     * The argument is removed, so it is not shown again when the screen is recreated.
     */
    static void showFromArguments(@NonNull PreferenceFragmentCompat fragment) {
        if (fragment.getArguments() == null) return;
        String key = fragment.getArguments().getString(ARG_SCROLL_TO);
        if (key == null) return;
        fragment.getArguments().remove(ARG_SCROLL_TO);
        show(fragment, key);
    }

    /**
     * Scroll {@code fragment} to the preference with {@code key} and, unless it is a category,
     * highlight it for a moment. Call it once the list of the fragment was created, like from
     * {@code onViewCreated}.
     */
    public static void show(@NonNull PreferenceFragmentCompat fragment, @NonNull String key) {
        Preference preference = fragment.findPreference(key);
        if (preference == null) return;
        fragment.scrollToPreference(preference);
        // Scrolling is enough to find a category, which is a header.
        if (preference instanceof PreferenceGroup || !preference.isVisible()) return;
        RecyclerView list = fragment.getListView();
        if (list != null) highlightWhenShown(list, preference, HIGHLIGHT_ATTEMPTS);
    }

    /** Highlight the row of {@code preference} once it was scrolled to and laid out. */
    private static void highlightWhenShown(@NonNull RecyclerView list, @NonNull Preference preference, int attempts) {
        list.postDelayed(() -> {
            if (!list.isAttachedToWindow()) return;
            RecyclerView.Adapter<?> adapter = list.getAdapter();
            if (!(adapter instanceof PreferenceGroup.PreferencePositionCallback)) return;
            int position = ((PreferenceGroup.PreferencePositionCallback) adapter).getPreferenceAdapterPosition(preference);
            RecyclerView.ViewHolder holder = position == RecyclerView.NO_POSITION ? null : list.findViewHolderForAdapterPosition(position);
            if (holder != null && holder.itemView.getWidth() > 0) highlight(holder.itemView);
            else if (attempts > 1) highlightWhenShown(list, preference, attempts - 1);
        }, attempts == HIGHLIGHT_ATTEMPTS ? HIGHLIGHT_DELAY_MS : HIGHLIGHT_RETRY_MS);
    }

    private static void highlight(@NonNull View row) {
        int color = MaterialColors.getColor(row, androidx.appcompat.R.attr.colorPrimary, 0xFF808080);
        ColorDrawable overlay = new ColorDrawable(ColorUtils.setAlphaComponent(color, 0x3D));
        overlay.setBounds(0, 0, row.getWidth(), row.getHeight());
        row.getOverlay().add(overlay);
        // Works also with animations turned off: the fade then ends at once, after the hold.
        row.postDelayed(() -> {
            ValueAnimator fade = ValueAnimator.ofInt(255, 0);
            fade.setDuration(HIGHLIGHT_FADE_MS);
            fade.addUpdateListener(animation -> overlay.setAlpha((int) animation.getAnimatedValue()));
            fade.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    row.getOverlay().remove(overlay);
                }
            });
            fade.start();
        }, HIGHLIGHT_HOLD_MS);
        // Move a screen reader to the option too. Does nothing if none is running.
        row.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
    }

}
