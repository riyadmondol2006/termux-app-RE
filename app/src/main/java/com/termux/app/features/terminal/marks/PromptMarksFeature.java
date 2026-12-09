package com.termux.app.features.terminal.marks;

import android.view.KeyEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.app.features.TermuxFeature;
import com.termux.shared.data.DataUtils;
import com.termux.shared.interact.ShareUtils;
import com.termux.shared.logger.Logger;
import com.termux.terminal.TerminalEmulator;
import com.termux.view.TerminalView;

/**
 * Moves between the prompts of the shell and copies or selects the output of the last command,
 * from the marks that shells set with OSC 133, see {@link PromptMarks}. One feature per action, so
 * each one is listed in Tools and can be added to the command palette and the toolbar.
 *
 * The app's shell integration marks prompts in bash, zsh and fish sessions it starts, see
 * {@code SessionLaunchPlan}, and fish 4.0 and later mark them itself.
 */
public final class PromptMarksFeature extends TermuxFeature {

    private static final String LOG_TAG = "PromptMarksFeature";

    public static final int ACTION_PREVIOUS_PROMPT = 0;
    public static final int ACTION_NEXT_PROMPT = 1;
    public static final int ACTION_COPY_OUTPUT = 2;
    public static final int ACTION_SELECT_OUTPUT = 3;

    private final int mAction;

    public PromptMarksFeature(int action) {
        mAction = action;
    }

    @NonNull
    @Override
    public String getId() {
        switch (mAction) {
            case ACTION_PREVIOUS_PROMPT: return "terminal_prompt_previous";
            case ACTION_NEXT_PROMPT: return "terminal_prompt_next";
            case ACTION_COPY_OUTPUT: return "terminal_output_copy";
            default: return "terminal_output_select";
        }
    }

    @Override
    public int getTitle() {
        switch (mAction) {
            case ACTION_PREVIOUS_PROMPT: return R.string.feature_terminal_prompt_previous_title;
            case ACTION_NEXT_PROMPT: return R.string.feature_terminal_prompt_next_title;
            case ACTION_COPY_OUTPUT: return R.string.feature_terminal_output_copy_title;
            default: return R.string.feature_terminal_output_select_title;
        }
    }

    @Override
    public int getSummary() {
        switch (mAction) {
            case ACTION_PREVIOUS_PROMPT: return R.string.feature_terminal_prompt_previous_summary;
            case ACTION_NEXT_PROMPT: return R.string.feature_terminal_prompt_next_summary;
            case ACTION_COPY_OUTPUT: return R.string.feature_terminal_output_copy_summary;
            default: return R.string.feature_terminal_output_select_summary;
        }
    }

    @Override
    public int getIcon() {
        switch (mAction) {
            case ACTION_PREVIOUS_PROMPT: return R.drawable.feature_terminal_ic_arrow_up;
            case ACTION_NEXT_PROMPT: return R.drawable.feature_terminal_ic_arrow_down;
            case ACTION_COPY_OUTPUT: return R.drawable.feature_terminal_ic_clipboard;
            default: return R.drawable.feature_terminal_ic_select;
        }
    }

    @Override
    public boolean isAvailable(@NonNull TermuxActivity activity) {
        return activity.getCurrentSession() != null;
    }

    @Override
    public void open(@NonNull TermuxActivity activity) {
        run(activity, mAction);
    }

    /**
     * Handle the keyboard shortcuts: Ctrl+Shift+Up and Ctrl+Shift+Down for the previous and next
     * prompt. Programs on the alternate screen, like editors, still get the keys.
     *
     * @return Whether the event was consumed.
     */
    public static boolean onKeyEvent(@NonNull TermuxActivity activity, @NonNull KeyEvent event) {
        int keyCode = event.getKeyCode();
        if ((keyCode != KeyEvent.KEYCODE_DPAD_UP && keyCode != KeyEvent.KEYCODE_DPAD_DOWN) ||
            !event.isCtrlPressed() || !event.isShiftPressed() || event.isAltPressed() || event.isMetaPressed())
            return false;
        TerminalEmulator emulator = getEmulator(activity);
        if (emulator == null || emulator.isAlternateBufferActive()) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN)
            run(activity, keyCode == KeyEvent.KEYCODE_DPAD_UP ? ACTION_PREVIOUS_PROMPT : ACTION_NEXT_PROMPT);
        return true;
    }

    /** Run {@code action}, one of the {@code ACTION_*} constants, in the current session. */
    public static void run(@NonNull TermuxActivity activity, int action) {
        try {
            TerminalView view = activity.getTerminalView();
            TerminalEmulator emulator = getEmulator(activity);
            if (view == null || emulator == null) {
                activity.showToast(activity.getString(R.string.feature_terminal_prompts_no_session), false);
                return;
            }
            if (emulator.isAlternateBufferActive()) {
                activity.showToast(activity.getString(R.string.feature_terminal_prompts_full_screen), false);
                return;
            }
            PromptMarks.Rows rows = PromptMarks.of(emulator);
            if (!PromptMarks.hasMarks(rows)) {
                activity.showToast(activity.getString(R.string.feature_terminal_prompts_none), true);
                return;
            }
            switch (action) {
                case ACTION_PREVIOUS_PROMPT:
                case ACTION_NEXT_PROMPT:
                    scrollToPrompt(activity, view, rows, action == ACTION_PREVIOUS_PROMPT);
                    break;
                case ACTION_COPY_OUTPUT:
                case ACTION_SELECT_OUTPUT:
                    useLastOutput(activity, view, emulator, rows, action == ACTION_COPY_OUTPUT);
                    break;
                default:
                    break;
            }
        } catch (RuntimeException e) {
            // An extra action must not crash the terminal.
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to run the prompt action " + action, e);
            activity.showToast(activity.getString(R.string.feature_terminal_prompts_failed), false);
        }
    }

    private static void scrollToPrompt(@NonNull TermuxActivity activity, @NonNull TerminalView view,
                                       @NonNull PromptMarks.Rows rows, boolean previous) {
        int topRow = PromptMarks.findPromptTopRow(rows, view.getTopRow(), previous);
        if (topRow == PromptMarks.NONE) {
            activity.showToast(activity.getString(previous ? R.string.feature_terminal_prompts_no_previous :
                R.string.feature_terminal_prompts_no_next), false);
            return;
        }
        view.setTopRow(topRow);
        view.invalidate();
    }

    private static void useLastOutput(@NonNull TermuxActivity activity, @NonNull TerminalView view,
                                      @NonNull TerminalEmulator emulator, @NonNull PromptMarks.Rows rows, boolean copy) {
        PromptMarks.Output output = PromptMarks.findLastOutput(rows, emulator.getCursorRow(), emulator.getCursorCol());
        if (output == null) {
            activity.showToast(activity.getString(R.string.feature_terminal_output_none), false);
            return;
        }
        PromptMarks.Range range = output.range;
        String text = range == null ? "" : PromptMarks.trimEnd(emulator.getScreen().getSelectedText(range.startColumn, range.startRow,
            range.endColumn, range.endRow));
        if (range == null || text.isEmpty()) {
            activity.showToast(activity.getString(R.string.feature_terminal_output_empty), false);
            return;
        }

        if (copy) {
            ShareUtils.copyTextToClipboard(activity, text);
            if (text.length() >= DataUtils.TRANSACTION_SIZE_LIMIT_IN_BYTES) {
                activity.showToast(activity.getString(R.string.feature_terminal_output_copied_truncated), true);
            } else {
                int lines = PromptMarks.countLines(text);
                activity.showToast(activity.getResources().getQuantityString(R.plurals.feature_terminal_output_copied, lines, lines), false);
            }
            return;
        }

        // Show the start of the output, then select it once a dialog that ran the action is gone.
        if (range.startRow < view.getTopRow() || range.startRow >= view.getTopRow() + emulator.mRows) {
            view.setTopRow(Math.max(rows.getFirstRow(), Math.min(0, range.startRow)));
            view.invalidate();
        }
        view.post(() -> {
            try {
                if (view.mEmulator == emulator && !emulator.isAlternateBufferActive())
                    view.selectText(range.startColumn, range.startRow, range.endColumn, range.endRow);
            } catch (RuntimeException e) {
                Logger.logStackTraceWithMessage(LOG_TAG, "Failed to select the output", e);
            }
        });
    }

    @Nullable
    private static TerminalEmulator getEmulator(@NonNull TermuxActivity activity) {
        TerminalView view = activity.getTerminalView();
        return view == null || activity.getCurrentSession() == null ? null : view.mEmulator;
    }

}
