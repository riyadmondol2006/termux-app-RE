package com.termux.app.features.terminal.clipboard;

import android.content.res.Resources;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.shared.logger.Logger;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalView;

/**
 * Pastes text into a session like the clipboard is pasted, but first asks the user when the
 * text could run commands as soon as it is pasted, see {@link PasteGuard}. The question shows a
 * preview of the text and offers to paste it, paste it as one line, or cancel.
 */
public final class PasteGuardDialog {

    private static final String LOG_TAG = "PasteGuardDialog";

    private PasteGuardDialog() {}

    /**
     * Paste {@code text} into {@code session}. Without a question, this pastes right away exactly
     * like {@link TerminalEmulator#paste(String)}, with bracketed paste if the program enabled it.
     *
     * @param onPasted Run after the text was pasted, and not if the user cancelled.
     */
    public static void paste(@NonNull TermuxActivity activity, @Nullable TerminalSession session,
                             @Nullable String text, @Nullable Runnable onPasted) {
        if (text == null || text.isEmpty()) return;
        TerminalEmulator emulator = getEmulator(session);
        if (emulator == null) return;

        if (!PasteGuardPreferences.isEnabled(activity) || !PasteGuard.needsConfirmation(text, emulator.isBracketedPasteMode())) {
            emulator.paste(text);
            if (onPasted != null) onPasted.run();
            return;
        }

        // Called from key and touch callbacks, which can still come while the activity is closing.
        if (activity.isFinishing() || activity.isDestroyed()) return;
        show(activity, session, emulator, text, onPasted);
    }

    private static void show(@NonNull TermuxActivity activity, @NonNull TerminalSession session,
                             @NonNull TerminalEmulator emulator, @NonNull String text, @Nullable Runnable onPasted) {
        Resources resources = activity.getResources();
        PasteGuard.Preview preview = PasteGuard.preview(text);

        View view = LayoutInflater.from(activity).inflate(R.layout.feature_terminal_paste_guard, null, false);

        TextView messageView = view.findViewById(R.id.feature_terminal_paste_guard_message);
        if (preview.hasLineBreaks && preview.hasControlCharacters)
            messageView.setText(R.string.feature_terminal_paste_guard_line_breaks_and_control_characters);
        else if (preview.hasLineBreaks)
            messageView.setText(R.string.feature_terminal_paste_guard_line_breaks);
        else
            messageView.setText(R.string.feature_terminal_paste_guard_control_characters);

        // The text as the terminal shows it: its font family and colors.
        TextView previewView = view.findViewById(R.id.feature_terminal_paste_guard_preview);
        previewView.setText(preview.text);
        int[] colors = emulator.mColors.mCurrentColors;
        GradientDrawable background = new GradientDrawable();
        background.setColor(colors[TextStyle.COLOR_INDEX_BACKGROUND] | 0xff000000);
        background.setCornerRadius(8 * resources.getDisplayMetrics().density);
        previewView.setBackground(background);
        previewView.setTextColor(colors[TextStyle.COLOR_INDEX_FOREGROUND] | 0xff000000);

        TextView infoView = view.findViewById(R.id.feature_terminal_paste_guard_info);
        String info = preview.isTruncated()
            ? resources.getQuantityString(R.plurals.feature_terminal_paste_guard_lines_truncated,
                preview.totalLines, preview.shownLines, preview.totalLines)
            : resources.getQuantityString(R.plurals.feature_terminal_paste_guard_lines,
                preview.totalLines, preview.totalLines);
        if (preview.lineCut) info += "\n" + activity.getString(R.string.feature_terminal_paste_guard_lines_cut);
        infoView.setText(info);

        final String oneLine = PasteGuard.toOneLine(text);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.feature_terminal_paste_guard_title)
            .setView(view)
            .setPositiveButton(R.string.feature_terminal_paste_guard_paste,
                (dialog, which) -> pasteConfirmed(activity, session, text, onPasted))
            .setNegativeButton(android.R.string.cancel, null);
        // Nothing is left of text with only line breaks and control characters.
        if (!oneLine.isEmpty())
            builder.setNeutralButton(R.string.feature_terminal_paste_guard_paste_one_line,
                (dialog, which) -> pasteConfirmed(activity, session, oneLine, onPasted));

        try {
            builder.show();
        } catch (RuntimeException e) {
            // Like a BadTokenException when the window of the activity is already gone.
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to show the paste confirmation", e);
        }
    }

    /** Paste after the user confirmed, if the activity and the session are still there. */
    private static void pasteConfirmed(@NonNull TermuxActivity activity, @NonNull TerminalSession session,
                                       @NonNull String text, @Nullable Runnable onPasted) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        // The session may have ended while the question was shown.
        TerminalEmulator emulator = getEmulator(session);
        if (emulator == null) {
            activity.showToast(activity.getString(R.string.feature_terminal_clipboard_no_session), false);
            return;
        }
        emulator.paste(text);
        if (onPasted != null) onPasted.run();
        TerminalView terminalView = activity.getTerminalView();
        if (terminalView != null) terminalView.requestFocus();
    }

    @Nullable
    private static TerminalEmulator getEmulator(@Nullable TerminalSession session) {
        if (session == null || !session.isRunning()) return null;
        return session.getEmulator();
    }

}
