package com.termux.app.activities;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Finds the options of every settings screen and the Tools for a query typed in Settings.
 *
 * It does not use Android, so it is tested on the JVM. {@link SettingsSearchScreens} reads the
 * entries from the preference XMLs of the screens.
 *
 * Case and accents are ignored and every word of the query must be found, in any order. Options
 * whose title matches are listed before options whose summary matches, and those before options
 * found only by their key, like "transcript" for the "save_transcripts" option.
 */
public final class SettingsSearchIndex {

    // The score of a word found in each field. An option is ranked by the sum for all words.
    private static final int SCORE_TITLE_WORD_START = 8;
    private static final int SCORE_TITLE = 6;
    private static final int SCORE_SUMMARY_WORD_START = 4;
    private static final int SCORE_SUMMARY = 3;
    private static final int SCORE_KEY = 2;
    private static final int SCORE_CONTEXT = 1;

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** An option on one of the settings screens. */
    public static final class Entry {
        /** The screen the option is on, see {@link SettingsSearchScreens}. */
        @NonNull public final String screenId;
        @NonNull public final String key;
        @NonNull public final String title;
        /** The summary shown below the title, may be empty. */
        @NonNull public final String summary;
        /** Whether the option is hidden on its screen, so it must not be found. */
        public final boolean hidden;

        @NonNull private final String mTitle;
        @NonNull private final String mSummary;
        @NonNull private final String mKey;
        @NonNull private final String mContext;

        /**
         * @param otherSummaries Other text searched like the summary but not shown, like the
         *                       summaries of a switch when it is on and off.
         * @param context Where the option is, like the titles of the screen and of its category.
         *                A word found only there does not find the option, but can narrow it down,
         *                like "notifications" in "notifications seconds".
         */
        public Entry(@NonNull String screenId, @NonNull String key, @NonNull String title,
                     @Nullable String summary, @Nullable String otherSummaries,
                     @Nullable String context, boolean hidden) {
            this.screenId = screenId;
            this.key = key;
            this.title = title;
            this.summary = summary == null ? "" : summary;
            this.hidden = hidden;
            mTitle = normalize(title);
            mSummary = normalize(this.summary + "\n" + (otherSummaries == null ? "" : otherSummaries));
            mKey = normalize(key.replace('_', ' ').replace('-', ' '));
            mContext = normalize(context);
        }

        @Override @NonNull
        public String toString() {
            return screenId + "/" + key;
        }
    }

    /** A tool of the Tools list. */
    public static final class Tool {
        @NonNull public final String id;
        @NonNull public final String title;
        @NonNull public final String summary;
        public final int icon;

        @NonNull private final String mTitle;
        @NonNull private final String mSummary;

        public Tool(@NonNull String id, @NonNull String title, @Nullable String summary, int icon) {
            this.id = id;
            this.title = title;
            this.summary = summary == null ? "" : summary;
            this.icon = icon;
            mTitle = normalize(title);
            mSummary = normalize(this.summary);
        }

        @Override @NonNull
        public String toString() {
            return id;
        }
    }

    /** The options found on one screen, best match first. */
    public static final class ScreenResult {
        @NonNull public final String screenId;
        @NonNull public final List<Entry> entries;
        private final int mBestScore;
        private final int mFirstIndex;

        private ScreenResult(@NonNull String screenId, @NonNull List<Entry> entries, int bestScore, int firstIndex) {
            this.screenId = screenId;
            this.entries = Collections.unmodifiableList(entries);
            mBestScore = bestScore;
            mFirstIndex = firstIndex;
        }
    }

    /** The screens with matching options, best match first, and then the matching tools. */
    public static final class Results {
        @NonNull public final List<ScreenResult> screens;
        @NonNull public final List<Tool> tools;

        private Results(@NonNull List<ScreenResult> screens, @NonNull List<Tool> tools) {
            this.screens = Collections.unmodifiableList(screens);
            this.tools = Collections.unmodifiableList(tools);
        }

        public boolean isEmpty() {
            return screens.isEmpty() && tools.isEmpty();
        }
    }

    /** A query split into normalized words. */
    public static final class Query {
        @NonNull private final String[] mWords;

        private Query(@NonNull String[] words) {
            mWords = words;
        }

        @NonNull
        public static Query parse(@Nullable String text) {
            String normalized = normalize(text).trim();
            return new Query(normalized.isEmpty() ? new String[0] : SPACES.split(normalized));
        }

        public boolean isEmpty() {
            return mWords.length == 0;
        }

        /** Whether every word is found in at least one of {@code texts}. */
        public boolean matchesAny(@Nullable CharSequence... texts) {
            if (isEmpty()) return false;
            List<String> normalized = new ArrayList<>();
            if (texts != null) for (CharSequence text : texts) normalized.add(normalize(text));
            for (String word : mWords) {
                boolean found = false;
                for (String text : normalized) {
                    if (text.contains(word)) {
                        found = true;
                        break;
                    }
                }
                if (!found) return false;
            }
            return true;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Query && java.util.Arrays.equals(mWords, ((Query) o).mWords);
        }

        @Override
        public int hashCode() {
            return java.util.Arrays.hashCode(mWords);
        }
    }

    @NonNull private final List<Entry> mEntries;
    @NonNull private final List<Tool> mTools;

    /**
     * @param entries The options of all screens, in the order of the screens and of the options
     *                on them.
     * @param tools The tools, in the order of the Tools list.
     */
    public SettingsSearchIndex(@NonNull List<Entry> entries, @NonNull List<Tool> tools) {
        mEntries = Collections.unmodifiableList(new ArrayList<>(entries));
        mTools = Collections.unmodifiableList(new ArrayList<>(tools));
    }

    @NonNull
    public List<Entry> getEntries() {
        return mEntries;
    }

    /**
     * Find the options and tools matching {@code query}.
     *
     * @param isScreenShown Whether the screen with an id can be opened now, like the screen of a
     *                      plugin only if the plugin is installed. Options of other screens are
     *                      not found.
     */
    @NonNull
    public Results search(@NonNull Query query, @NonNull Predicate<String> isScreenShown) {
        if (query.isEmpty()) return new Results(new ArrayList<>(), new ArrayList<>());

        // Group by screen, keeping the order the screens were indexed in.
        Map<String, List<Scored<Entry>>> byScreen = new LinkedHashMap<>();
        Map<String, Integer> firstIndex = new LinkedHashMap<>();
        for (int i = 0; i < mEntries.size(); i++) {
            Entry entry = mEntries.get(i);
            if (entry.hidden || !isScreenShown.test(entry.screenId)) continue;
            int score = score(query, entry);
            if (score <= 0) continue;
            List<Scored<Entry>> list = byScreen.get(entry.screenId);
            if (list == null) {
                list = new ArrayList<>();
                byScreen.put(entry.screenId, list);
                firstIndex.put(entry.screenId, i);
            }
            list.add(new Scored<>(entry, score, i));
        }

        List<ScreenResult> screens = new ArrayList<>();
        for (Map.Entry<String, List<Scored<Entry>>> screen : byScreen.entrySet()) {
            List<Scored<Entry>> scored = screen.getValue();
            Collections.sort(scored, Scored::compare);
            List<Entry> entries = new ArrayList<>();
            for (Scored<Entry> s : scored) entries.add(s.item);
            //noinspection ConstantConditions
            screens.add(new ScreenResult(screen.getKey(), entries, scored.get(0).score, firstIndex.get(screen.getKey())));
        }
        Collections.sort(screens, (a, b) -> a.mBestScore != b.mBestScore ?
            Integer.compare(b.mBestScore, a.mBestScore) : Integer.compare(a.mFirstIndex, b.mFirstIndex));

        List<Scored<Tool>> scoredTools = new ArrayList<>();
        for (int i = 0; i < mTools.size(); i++) {
            Tool tool = mTools.get(i);
            int score = score(query, tool.mTitle, tool.mSummary, "", "");
            if (score > 0) scoredTools.add(new Scored<>(tool, score, i));
        }
        Collections.sort(scoredTools, Scored::compare);
        List<Tool> tools = new ArrayList<>();
        for (Scored<Tool> s : scoredTools) tools.add(s.item);

        return new Results(screens, tools);
    }

    /** The score of {@code entry} for {@code query}, or 0 if it does not match. */
    static int score(@NonNull Query query, @NonNull Entry entry) {
        return score(query, entry.mTitle, entry.mSummary, entry.mKey, entry.mContext);
    }

    private static int score(@NonNull Query query, @NonNull String title, @NonNull String summary,
                             @NonNull String key, @NonNull String context) {
        int total = 0;
        boolean foundInOption = false;
        for (String word : query.mWords) {
            int score;
            if (containsAtWordStart(title, word)) score = SCORE_TITLE_WORD_START;
            else if (title.contains(word)) score = SCORE_TITLE;
            else if (containsAtWordStart(summary, word)) score = SCORE_SUMMARY_WORD_START;
            else if (summary.contains(word)) score = SCORE_SUMMARY;
            else if (key.contains(word)) score = SCORE_KEY;
            else if (context.contains(word)) score = SCORE_CONTEXT;
            else return 0;
            if (score > SCORE_CONTEXT) foundInOption = true;
            total += score;
        }
        return foundInOption ? total : 0;
    }

    private static boolean containsAtWordStart(@NonNull String text, @NonNull String word) {
        int index = text.indexOf(word);
        while (index >= 0) {
            if (index == 0 || !Character.isLetterOrDigit(text.charAt(index - 1))) return true;
            index = text.indexOf(word, index + 1);
        }
        return false;
    }

    /** Lower case without accents, so "Résumé" and "resume" are the same. */
    @NonNull
    static String normalize(@Nullable CharSequence text) {
        if (text == null) return "";
        String lower = text.toString().toLowerCase(Locale.ROOT);
        return MARKS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("");
    }

    private static final class Scored<T> {
        final T item;
        final int score;
        final int index;

        Scored(T item, int score, int index) {
            this.item = item;
            this.score = score;
            this.index = index;
        }

        /** Best score first, then in the original order. */
        static int compare(Scored<?> a, Scored<?> b) {
            return a.score != b.score ? Integer.compare(b.score, a.score) : Integer.compare(a.index, b.index);
        }
    }

}
