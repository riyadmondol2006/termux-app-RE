package com.termux.app.features.terminal;

import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.app.features.terminal.clipboard.ClipboardHistory;
import com.termux.app.features.terminal.clipboard.ClipboardHistoryDialog;
import com.termux.app.features.terminal.marks.PromptMarksFeature;
import com.termux.app.features.terminal.search.TerminalSearchController;
import com.termux.app.features.terminal.split.SplitScreenController;
import com.termux.app.features.terminal.split.SplitTerminalLayout;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;
import com.termux.view.textselection.TextSelectionActionProvider;

/**
 * The terminal view features of a {@link TermuxActivity}: terminal search, split screen, the
 * enhanced copy and paste and prompt marks.
 *
 * The activity and its terminal clients call the {@code on*} hook methods. They do nothing that
 * changes the behaviour of the single terminal view while the features are not used.
 */
public final class TerminalFeaturesController {

    /** The ids of the items added to the context menu of the terminal, above the ids used by the activity. */
    private static final int CONTEXT_MENU_SEARCH_ID = 1000;
    private static final int CONTEXT_MENU_PASTE_FROM_HISTORY_ID = 1001;
    private static final int CONTEXT_MENU_PROMPTS_ID = 1002;
    /** The ids of the prompt marks actions, the action is the id minus this. */
    private static final int CONTEXT_MENU_PROMPT_ACTIONS_ID = 1003;

    /** The ids of the actions added to the text selection toolbar. */
    private static final int SELECTION_ACTION_SEARCH_ID = TextSelectionActionProvider.FIRST_ACTION_ID;
    private static final int SELECTION_ACTION_PASTE_FROM_HISTORY_ID = TextSelectionActionProvider.FIRST_ACTION_ID + 1;

    private final TermuxActivity mActivity;
    private final TerminalSearchController mSearchController;
    private final SplitScreenController mSplitScreenController;

    public TerminalFeaturesController(@NonNull TermuxActivity activity) {
        mActivity = activity;
        ViewGroup container = activity.findViewById(R.id.feature_terminal_container);
        mSearchController = new TerminalSearchController(activity, container);
        SplitTerminalLayout splitLayout = activity.findViewById(R.id.feature_terminal_split_layout);
        // The search follows the focused pane.
        mSplitScreenController = new SplitScreenController(activity, splitLayout, mSearchController::onTerminalViewChanged);

        // Keep a history of the text copied and pasted in the app.
        ClipboardHistory.install(activity);

        activity.getTerminalView().setTextSelectionActionProvider(new SelectionActionProvider());
    }

    @NonNull
    public TerminalSearchController getSearchController() {
        return mSearchController;
    }

    @NonNull
    public SplitScreenController getSplitScreenController() {
        return mSplitScreenController;
    }



    /** Called when the text of {@code session} changed, while the activity is visible. */
    public void onTextChanged(@NonNull TerminalSession session) {
        mSplitScreenController.onTextChanged(session);
        mSearchController.onTextChanged(session);
    }

    /**
     * Called before {@code session} is set as the current session of the terminal view.
     *
     * @return Whether it was handled, like by moving the focus to the split screen pane showing it.
     */
    public boolean onSetCurrentSession(@Nullable TerminalSession session) {
        return mSplitScreenController.onSetCurrentSession(session);
    }

    /**
     * Called when the activity starts, after the terminal view was refreshed. The features did not
     * get the changes of the output while the activity was not visible.
     */
    public void onStart() {
        mSearchController.onStart();
    }

    /** Called when sessions were added, removed or renamed. */
    public void onSessionsChanged() {
        mSplitScreenController.onSessionsChanged();
    }

    /** Called when the activity connected to the service and the current session is set. */
    public void onServiceConnected() {
        mSplitScreenController.onServiceConnected();
    }

    /**
     * Called for every key event of the activity before it is dispatched, for the keyboard shortcuts
     * of the features.
     *
     * @return Whether the event was consumed.
     */
    public boolean onDispatchKeyEvent(@NonNull KeyEvent event) {
        if (mActivity.getProperties() == null || mActivity.getProperties().areHardwareKeyboardShortcutsDisabled())
            return false;

        // Ctrl+Shift+V: paste. Ctrl+Shift+C: copy the selected text, if any.
        if (onCopyPasteShortcut(event)) return true;

        // Ctrl+Shift+Up and Ctrl+Shift+Down: previous and next prompt.
        if (PromptMarksFeature.onKeyEvent(mActivity, event)) return true;

        // Ctrl+Shift+F: search.
        if (event.getKeyCode() == KeyEvent.KEYCODE_F && event.isCtrlPressed() && event.isShiftPressed() && !event.isAltPressed()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                mSearchController.toggleOrFocus();
            return true;
        }

        // Ctrl+Shift+O: type in the other pane of the split screen.
        if (event.getKeyCode() == KeyEvent.KEYCODE_O && event.isCtrlPressed() && event.isShiftPressed() && !event.isAltPressed()
            && mSplitScreenController.isSplit()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                mSplitScreenController.focusSecondaryPane(false);
            return true;
        }
        return false;
    }

    /**
     * Called when the back button is pressed.
     *
     * @return Whether it was handled, like by closing the search bar.
     */
    public boolean onBackPressed() {
        if (mSearchController.isOpen()) {
            mSearchController.close();
            return true;
        }
        return false;
    }

    /** Add the items of the features to the context menu of the terminal. */
    public void onCreateContextMenu(@NonNull Menu menu) {
        menu.add(Menu.NONE, CONTEXT_MENU_SEARCH_ID, Menu.NONE, R.string.feature_terminal_search_action);
        menu.add(Menu.NONE, CONTEXT_MENU_PASTE_FROM_HISTORY_ID, Menu.NONE, R.string.feature_terminal_clipboard_paste_action);
        addPromptMarksContextMenu(menu);
    }

    /** Add a submenu with the prompt marks actions, so the context menu gets only one more item. */
    private void addPromptMarksContextMenu(@NonNull Menu menu) {
        SubMenu prompts = menu.addSubMenu(Menu.NONE, CONTEXT_MENU_PROMPTS_ID, Menu.NONE, R.string.feature_terminal_prompts_menu);
        prompts.add(Menu.NONE, CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_PREVIOUS_PROMPT, Menu.NONE, R.string.feature_terminal_prompt_previous_title);
        prompts.add(Menu.NONE, CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_NEXT_PROMPT, Menu.NONE, R.string.feature_terminal_prompt_next_title);
        prompts.add(Menu.NONE, CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_COPY_OUTPUT, Menu.NONE, R.string.feature_terminal_output_copy_title);
        prompts.add(Menu.NONE, CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_SELECT_OUTPUT, Menu.NONE, R.string.feature_terminal_output_select_title);
    }

    /** @return Whether {@code item} is an item of the features, which has been handled. */
    public boolean onContextItemSelected(@NonNull MenuItem item) {
        switch (item.getItemId()) {
            case CONTEXT_MENU_SEARCH_ID:
                mSearchController.open(null);
                return true;
            case CONTEXT_MENU_PASTE_FROM_HISTORY_ID:
                ClipboardHistoryDialog.show(mActivity);
                return true;
            case CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_PREVIOUS_PROMPT:
            case CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_NEXT_PROMPT:
            case CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_COPY_OUTPUT:
            case CONTEXT_MENU_PROMPT_ACTIONS_ID + PromptMarksFeature.ACTION_SELECT_OUTPUT:
                PromptMarksFeature.run(mActivity, item.getItemId() - CONTEXT_MENU_PROMPT_ACTIONS_ID);
                return true;
            default:
                return false;
        }
    }




    /** Adds search and paste from history to the text selection toolbar. */
    private final class SelectionActionProvider implements TextSelectionActionProvider {

        @Override
        public void onCreateTextSelectionActions(@NonNull TerminalView terminalView, @NonNull Menu menu) {
            menu.add(Menu.NONE, SELECTION_ACTION_SEARCH_ID, SELECTION_ACTION_SEARCH_ID, R.string.feature_terminal_clipboard_search_action)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM | MenuItem.SHOW_AS_ACTION_WITH_TEXT);
            menu.add(Menu.NONE, SELECTION_ACTION_PASTE_FROM_HISTORY_ID, SELECTION_ACTION_PASTE_FROM_HISTORY_ID,
                R.string.feature_terminal_clipboard_paste_action);
        }

        @Override
        public boolean onTextSelectionActionClicked(@NonNull TerminalView terminalView, @NonNull MenuItem item,
                                                    @Nullable String selectedText) {
            switch (item.getItemId()) {
                case SELECTION_ACTION_SEARCH_ID:
                    mSearchController.open(getSearchText(selectedText));
                    return true;
                case SELECTION_ACTION_PASTE_FROM_HISTORY_ID:
                    ClipboardHistoryDialog.show(mActivity);
                    return true;
                default:
                    return false;
            }
        }

    }

    /** Whether a Ctrl+Shift+C key press copied, so its repeats and release are consumed too. */
    private boolean mCopyShortcutConsumed;

    /**
     * Ctrl+Shift+V pastes the clipboard, asking first like the other pastes if the text could run
     * commands. Ctrl+Shift+C copies the selected text while text is selected, and otherwise goes to
     * the terminal unchanged. Both only while a terminal has focus, so text fields like the search
     * bar keep their own shortcuts.
     *
     * @return Whether the event was consumed.
     */
    private boolean onCopyPasteShortcut(@NonNull KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (keyCode == KeyEvent.KEYCODE_C) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                mCopyShortcutConsumed = false;
            } else {
                // Do not send Ctrl+C to the terminal when holding or releasing keys that copied.
                boolean consumed = mCopyShortcutConsumed;
                if (event.getAction() == KeyEvent.ACTION_UP) mCopyShortcutConsumed = false;
                return consumed;
            }
        }
        if (keyCode != KeyEvent.KEYCODE_C && keyCode != KeyEvent.KEYCODE_V) return false;
        if (!event.isCtrlPressed() || !event.isShiftPressed() || event.isAltPressed()) return false;
        if (!(mActivity.getCurrentFocus() instanceof TerminalView)) return false;
        TerminalView terminalView = (TerminalView) mActivity.getCurrentFocus();

        if (keyCode == KeyEvent.KEYCODE_V) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                && mActivity.getTermuxTerminalViewClient() != null) {
                if (terminalView.isSelectingText()) terminalView.stopTextSelectionMode();
                mActivity.getTermuxTerminalViewClient().doPaste();
            }
            return true;
        }

        // Ctrl+Shift+C key down.
        if (!terminalView.isSelectingText()) return false;
        String text = terminalView.getSelectedText();
        TerminalSession session = terminalView.getCurrentSession();
        // Like the copy action of the text selection toolbar.
        if (text != null && session != null) session.onCopyTextToClipboard(text);
        terminalView.stopTextSelectionMode();
        mCopyShortcutConsumed = true;
        return true;
    }

    /** Get the text to search for from selected text, its first line, since a match can't span lines. */
    @Nullable
    static String getSearchText(@Nullable String selectedText) {
        if (selectedText == null) return null;
        String text = selectedText.trim();
        int newline = text.indexOf('\n');
        if (newline >= 0) text = text.substring(0, newline).trim();
        return text.isEmpty() ? null : text;
    }

}
