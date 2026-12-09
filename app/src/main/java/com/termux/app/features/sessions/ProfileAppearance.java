package com.termux.app.features.sessions;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.app.features.theme.TermuxThemeManager;
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession;
import com.termux.terminal.TerminalColorScheme;
import com.termux.terminal.TerminalSession;

import java.util.Arrays;
import java.util.List;

/**
 * The appearance of the sessions of {@link TerminalProfile}s: their colors, from a Theme Studio
 * theme, and their font size.
 *
 * The colors are set on the session (see {@link TerminalSession#setColorScheme}), so each session
 * and each split screen pane shows its own colors, and terminal resets, like OSC 104 or a reload
 * of the terminal style, go back to the colors of the profile. Sessions without a profile, or whose
 * profile uses the default colors or a theme that does not exist anymore, use the terminal colors.
 */
public final class ProfileAppearance {

    private ProfileAppearance() {}

    /**
     * Use the colors of the profile of {@code session}, or the terminal colors if it has none.
     *
     * @return If the colors of the session changed.
     */
    public static boolean applyColors(@NonNull Context context, @NonNull TerminalSession session) {
        SessionInfo info = SessionRegistry.peek(session.mHandle);
        TerminalProfile profile = info != null ? ProfileStore.getProfile(context, info.profileId) : null;
        TerminalColorScheme scheme = TermuxThemeManager.getColorScheme(context, profile != null ? profile.colorSchemeId : null);
        if (isSameScheme(session.getColorScheme(), scheme)) return false;
        session.setColorScheme(scheme);
        return true;
    }

    /**
     * Use the colors of the profiles of all {@code sessions}, like after a profile or theme changed.
     *
     * @return If the colors of a session changed.
     */
    public static boolean applyColors(@NonNull Context context, @NonNull List<TermuxSession> sessions) {
        boolean changed = false;
        for (TermuxSession session : sessions) changed |= applyColors(context, session.getTerminalSession());
        return changed;
    }

    /** If the schemes have the same colors, so the colors of a session don't need to be reset. */
    static boolean isSameScheme(@Nullable TerminalColorScheme first, @Nullable TerminalColorScheme second) {
        if (first == second) return true;
        if (first == null || second == null) return false;
        return Arrays.equals(first.mDefaultColors, second.mDefaultColors);
    }

    /**
     * Get the font size in pixels for a session of {@code profile}: the font size of the profile, or
     * {@code terminalFontSize} if it has none or the terminal is split, since both panes of the split
     * screen use the same font size.
     */
    static int getFontSize(@Nullable TerminalProfile profile, float density, int terminalFontSize, boolean split) {
        int fontSize = profile != null && !split ? TerminalProfile.clampFontSize(profile.fontSize) : 0;
        return fontSize > 0 ? Math.round(fontSize * density) : terminalFontSize;
    }

    /** Get the font size in pixels for {@code session}, see {@link #getFontSize(TerminalProfile, float, int, boolean)}. */
    public static int getFontSize(@NonNull Context context, @NonNull TerminalSession session, int terminalFontSize, boolean split) {
        SessionInfo info = SessionRegistry.peek(session.mHandle);
        TerminalProfile profile = info != null ? ProfileStore.getProfile(context, info.profileId) : null;
        return getFontSize(profile, context.getResources().getDisplayMetrics().density, terminalFontSize, split);
    }

}
