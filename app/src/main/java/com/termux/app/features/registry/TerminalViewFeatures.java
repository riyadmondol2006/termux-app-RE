package com.termux.app.features.registry;

import androidx.annotation.NonNull;

import com.termux.app.features.TermuxFeature;
import com.termux.app.features.terminal.clipboard.ClipboardHistoryFeature;
import com.termux.app.features.terminal.marks.PromptMarksFeature;
import com.termux.app.features.terminal.search.TerminalSearchFeature;
import com.termux.app.features.terminal.split.SplitScreenFeature;

import java.util.List;

/** Features for: Terminal search, split-screen terminal, enhanced copy and paste, prompt marks. */
public final class TerminalViewFeatures {

    private TerminalViewFeatures() {}

    /** Add the features of this area to {@code features}, in the order they should be listed. */
    public static void register(@NonNull List<TermuxFeature> features) {
        features.add(new TerminalSearchFeature());
        features.add(new SplitScreenFeature());
        features.add(new ClipboardHistoryFeature());
        features.add(new PromptMarksFeature(PromptMarksFeature.ACTION_PREVIOUS_PROMPT));
        features.add(new PromptMarksFeature(PromptMarksFeature.ACTION_NEXT_PROMPT));
        features.add(new PromptMarksFeature(PromptMarksFeature.ACTION_COPY_OUTPUT));
        features.add(new PromptMarksFeature(PromptMarksFeature.ACTION_SELECT_OUTPUT));
    }

}
