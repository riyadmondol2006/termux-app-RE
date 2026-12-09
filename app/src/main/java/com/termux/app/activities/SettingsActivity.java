package com.termux.app.activities;

import android.content.Context;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.termux.BuildConfig;
import com.termux.R;
import com.termux.app.update.AppUpdateChecker;
import com.termux.shared.activities.ReportActivity;
import com.termux.shared.file.FileUtils;
import com.termux.shared.models.ReportInfo;
import com.termux.app.models.UserAction;
import com.termux.shared.interact.ShareUtils;
import com.termux.shared.android.PackageUtils;
import com.termux.shared.termux.settings.preferences.TermuxAPIAppSharedPreferences;
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences;
import com.termux.shared.termux.settings.preferences.TermuxFloatAppSharedPreferences;
import com.termux.shared.termux.settings.preferences.TermuxTaskerAppSharedPreferences;
import com.termux.shared.termux.settings.preferences.TermuxWidgetAppSharedPreferences;
import com.termux.shared.android.AndroidUtils;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxUtils;
import com.termux.shared.activity.media.AppCompatActivityUtils;
import com.termux.shared.theme.NightMode;

public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AppCompatActivityUtils.setNightMode(this, NightMode.getAppNightMode().getName(), true);

        setContentView(R.layout.activity_settings);
        if (savedInstanceState == null) {
            getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.settings, new RootPreferencesFragment())
                .commit();
        }

        AppCompatActivityUtils.setToolbar(this, com.termux.shared.R.id.toolbar);
        AppCompatActivityUtils.setShowBackButtonInActionBar(this, true);

        setupSearch();
    }

    /**
     * Set up the search of the root settings. The search box is only shown there, and keeps the
     * query while a screen opened from the results is shown, so back returns to the results.
     */
    private void setupSearch() {
        android.widget.EditText search = findViewById(R.id.settings_search);
        if (search == null) return;
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                androidx.fragment.app.Fragment f = getSupportFragmentManager().findFragmentById(R.id.settings);
                if (f instanceof RootPreferencesFragment)
                    ((RootPreferencesFragment) f).filterSettings(s.toString());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        androidx.fragment.app.FragmentManager fragmentManager = getSupportFragmentManager();
        Runnable updateSearchVisibility = () -> {
            boolean root = fragmentManager.getBackStackEntryCount() == 0;
            if (!root) hideSearchKeyboard();
            search.setVisibility(root ? android.view.View.VISIBLE : android.view.View.GONE);
        };
        fragmentManager.addOnBackStackChangedListener(updateSearchVisibility::run);
        updateSearchVisibility.run();

        // Show the option a screen was opened for from the search results.
        fragmentManager.registerFragmentLifecycleCallbacks(new androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
            @Override
            public void onFragmentViewCreated(@NonNull androidx.fragment.app.FragmentManager fm, @NonNull androidx.fragment.app.Fragment f,
                                              @NonNull android.view.View v, @androidx.annotation.Nullable Bundle savedInstanceState) {
                if (f instanceof PreferenceFragmentCompat)
                    SettingsSearchHighlight.showFromArguments((PreferenceFragmentCompat) f);
            }
        }, false);
    }

    /** The text in the search box. */
    @NonNull
    String getSearchQuery() {
        android.widget.EditText search = findViewById(R.id.settings_search);
        return search == null || search.getText() == null ? "" : search.getText().toString();
    }

    /** Open {@code screen} from the search results, scrolled to the option with {@code key}. */
    void openSearchResult(@NonNull SettingsSearchScreens.Screen screen, @NonNull String key) {
        hideSearchKeyboard();
        try {
            if (screen.fragment == null) {
                if (screen.activity != null)
                    startActivity(new android.content.Intent(this, screen.activity)
                        .putExtra(com.termux.app.features.sessions.SessionSettingsActivity.EXTRA_SCROLL_TO, key));
                return;
            }
            androidx.fragment.app.FragmentManager fragmentManager = getSupportFragmentManager();
            if (isFinishing() || fragmentManager.isStateSaved()) return;
            androidx.fragment.app.Fragment fragment = fragmentManager.getFragmentFactory()
                .instantiate(getClassLoader(), screen.fragment.getName());
            Bundle arguments = new Bundle();
            arguments.putString(SettingsSearchHighlight.ARG_SCROLL_TO, key);
            fragment.setArguments(arguments);
            fragmentManager.beginTransaction()
                .replace(R.id.settings, fragment)
                .addToBackStack(null)
                .commit();
        } catch (RuntimeException e) {
            com.termux.shared.logger.Logger.logStackTraceWithMessage("SettingsActivity", "Failed to open the " + screen.id + " settings", e);
        }
    }

    /** Open the tool with {@code id} in the terminal, like the Tools list does. */
    void openSearchTool(@NonNull String id) {
        hideSearchKeyboard();
        try {
            startActivity(com.termux.app.TermuxActivity.newOpenFeatureIntent(this, id));
        } catch (RuntimeException e) {
            com.termux.shared.logger.Logger.logStackTraceWithMessage("SettingsActivity", "Failed to open the tool " + id, e);
        }
    }

    private void hideSearchKeyboard() {
        android.widget.EditText search = findViewById(R.id.settings_search);
        if (search == null) return;
        android.view.inputmethod.InputMethodManager inputMethodManager = getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (inputMethodManager != null) inputMethodManager.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }

    public static class RootPreferencesFragment extends PreferenceFragmentCompat {

        private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

        /** The key of a search result: the screen id and the key of the option, see {@link #addSearchResults}. */
        static final String SEARCH_RESULT_KEY_PREFIX = "settings_search_result:";
        static final String SEARCH_TOOL_KEY_PREFIX = "settings_search_tool:";
        static final String SEARCH_SCREEN_KEY_PREFIX = "settings_search_screen:";
        static final String SEARCH_TOOLS_KEY = "settings_search_tools";
        static final String SEARCH_NO_RESULTS_KEY = "settings_search_no_results";

        /**
         * Which preferences were visible before searching. Taken once the preferences that are
         * only shown for installed plugins and some builds were set, see {@link #onConfigured}.
         */
        private final java.util.Map<String, Boolean> mVisibilitySnapshot = new java.util.HashMap<>();
        private boolean mConfigured;
        @NonNull private String mRawQuery = "";
        @NonNull private SettingsSearchIndex.Query mQuery = SettingsSearchIndex.Query.parse("");
        /** The options of all screens and the tools, read in the background, see {@link SettingsSearchScreens}. */
        @androidx.annotation.Nullable private SettingsSearchIndex mSearchIndex;
        /** The preferences added to the root list to show the search results, see {@link #addSearchResults}. */
        private final java.util.List<Preference> mSearchResults = new java.util.ArrayList<>();

        /**
         * Search the settings: show the matching rows of the root settings and, below them, the
         * matching options of all screens, grouped by screen, and the matching tools.
         */
        public void filterSettings(@NonNull String rawQuery) {
            if (rawQuery.equals(mRawQuery)) return;
            mRawQuery = rawQuery;
            SettingsSearchIndex.Query query = SettingsSearchIndex.Query.parse(rawQuery);
            if (query.equals(mQuery)) return;
            mQuery = query;
            // Until the configuration finishes, the visibility is not known yet. It filters then.
            if (mConfigured) applyFilter();
        }

        @Override
        public void onResume() {
            super.onResume();
            // The query may have been typed or restored while another screen was shown, like
            // after a rotation there, so this fragment was recreated without it.
            if (getActivity() instanceof SettingsActivity)
                filterSettings(((SettingsActivity) getActivity()).getSearchQuery());
        }

        /** Called on the main thread when the visibility of all preferences was set. */
        private void onConfigured(@androidx.annotation.Nullable SettingsSearchIndex searchIndex) {
            androidx.preference.PreferenceScreen screen = getPreferenceScreen();
            if (screen == null) return;
            mConfigured = true;
            mSearchIndex = searchIndex;
            snapshotVisibility(screen);
            // Like a query restored after a rotation, typed before the configuration finished.
            applyFilter();
        }

        private void applyFilter() {
            androidx.preference.PreferenceScreen screen = getPreferenceScreen();
            if (screen == null) return;
            removeSearchResults(screen);
            if (mQuery.isEmpty()) {
                restoreVisibility(screen);
            } else {
                boolean anyRowShown = filterGroup(screen, mQuery, false);
                addSearchResults(screen, anyRowShown);
            }
        }

        private void snapshotVisibility(androidx.preference.PreferenceGroup group) {
            for (int i = 0; i < group.getPreferenceCount(); i++) {
                Preference p = group.getPreference(i);
                if (p.getKey() != null) mVisibilitySnapshot.put(p.getKey(), p.isVisible());
                if (p instanceof androidx.preference.PreferenceGroup) snapshotVisibility((androidx.preference.PreferenceGroup) p);
            }
        }

        private void restoreVisibility(androidx.preference.PreferenceGroup group) {
            for (int i = 0; i < group.getPreferenceCount(); i++) {
                Preference p = group.getPreference(i);
                Boolean v = p.getKey() == null ? null : mVisibilitySnapshot.get(p.getKey());
                p.setVisible(v == null || v);
                if (p instanceof androidx.preference.PreferenceGroup) restoreVisibility((androidx.preference.PreferenceGroup) p);
            }
        }

        /**
         * Show the preferences of {@code group} that match {@code query}, or all of them with
         * {@code showAll}, like when the title of the category matches. Return whether any is shown.
         */
        private boolean filterGroup(androidx.preference.PreferenceGroup group, SettingsSearchIndex.Query query, boolean showAll) {
            boolean anyMatch = false;
            for (int i = 0; i < group.getPreferenceCount(); i++) {
                Preference p = group.getPreference(i);
                // Never surface preferences hidden for other reasons (e.g. uninstalled plugins).
                Boolean snap = p.getKey() == null ? null : mVisibilitySnapshot.get(p.getKey());
                boolean match;
                if (snap != null && !snap) {
                    match = false;
                } else if (p instanceof androidx.preference.PreferenceGroup) {
                    // A category is shown with the rows it shows, never as a bare header.
                    match = filterGroup((androidx.preference.PreferenceGroup) p, query, showAll || matches(p, query));
                } else {
                    match = showAll || matches(p, query);
                }
                p.setVisible(match);
                anyMatch = anyMatch || match;
            }
            return anyMatch;
        }

        private boolean matches(Preference p, SettingsSearchIndex.Query query) {
            return query.matchesAny(p.getTitle(), p.getSummary());
        }

        /** Whether the screen with {@code screenId} can be opened from the root settings now. */
        private boolean isScreenShown(@NonNull String screenId) {
            SettingsSearchScreens.Screen screen = SettingsSearchScreens.getScreen(screenId);
            if (screen == null) return false;
            Boolean visible = mVisibilitySnapshot.get(screen.rootKey);
            return visible != null && visible;
        }

        /**
         * Add the options of the other screens and the tools that match the query below the
         * matching rows of the root settings, or a row saying nothing matches.
         */
        private void addSearchResults(@NonNull androidx.preference.PreferenceScreen screen, boolean anyRowShown) {
            Context context = getPreferenceManager().getContext();
            SettingsSearchIndex.Results results = mSearchIndex == null ? null : mSearchIndex.search(mQuery, this::isScreenShown);

            if (results != null) {
                for (SettingsSearchIndex.ScreenResult screenResult : results.screens) {
                    SettingsSearchScreens.Screen resultScreen = SettingsSearchScreens.getScreen(screenResult.screenId);
                    if (resultScreen == null) continue;
                    androidx.preference.PreferenceCategory category = addSearchResultCategory(screen, context,
                        SEARCH_SCREEN_KEY_PREFIX + resultScreen.id, resultScreen.getTitle(context));
                    for (SettingsSearchIndex.Entry entry : screenResult.entries) {
                        Preference result = newSearchResult(context, SEARCH_RESULT_KEY_PREFIX + resultScreen.id + ":" + entry.key,
                            entry.title, entry.summary, resultScreen.icon);
                        result.setOnPreferenceClickListener(p -> {
                            if (getActivity() instanceof SettingsActivity)
                                ((SettingsActivity) getActivity()).openSearchResult(resultScreen, entry.key);
                            return true;
                        });
                        category.addPreference(result);
                    }
                }

                if (!results.tools.isEmpty()) {
                    androidx.preference.PreferenceCategory category = addSearchResultCategory(screen, context,
                        SEARCH_TOOLS_KEY, context.getString(R.string.action_open_tools));
                    for (SettingsSearchIndex.Tool tool : results.tools) {
                        Preference result = newSearchResult(context, SEARCH_TOOL_KEY_PREFIX + tool.id, tool.title, tool.summary, tool.icon);
                        result.setOnPreferenceClickListener(p -> {
                            if (getActivity() instanceof SettingsActivity)
                                ((SettingsActivity) getActivity()).openSearchTool(tool.id);
                            return true;
                        });
                        category.addPreference(result);
                    }
                }
            }

            if (!anyRowShown && (results == null || results.isEmpty())) {
                Preference noResults = newSearchResult(context, SEARCH_NO_RESULTS_KEY,
                    context.getString(R.string.settings_search_no_results, mRawQuery.trim()), null, 0);
                noResults.setSelectable(false);
                screen.addPreference(noResults);
                mSearchResults.add(noResults);
            }
        }

        @NonNull
        private androidx.preference.PreferenceCategory addSearchResultCategory(@NonNull androidx.preference.PreferenceScreen screen,
                                                                               @NonNull Context context, @NonNull String key, @NonNull String title) {
            androidx.preference.PreferenceCategory category = new androidx.preference.PreferenceCategory(context);
            category.setKey(key);
            category.setTitle(title);
            category.setPersistent(false);
            screen.addPreference(category);
            mSearchResults.add(category);
            return category;
        }

        @NonNull
        private static Preference newSearchResult(@NonNull Context context, @NonNull String key, @NonNull String title,
                                                  @androidx.annotation.Nullable String summary, int icon) {
            Preference result = new Preference(context);
            result.setKey(key);
            result.setPersistent(false);
            result.setTitle(title);
            if (summary != null && !summary.isEmpty()) result.setSummary(summary);
            if (icon != 0) result.setIcon(icon);
            return result;
        }

        private void removeSearchResults(@NonNull androidx.preference.PreferenceScreen screen) {
            for (Preference result : mSearchResults) screen.removePreference(result);
            mSearchResults.clear();
        }

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            Context context = getContext();
            if (context == null) return;

            setPreferencesFromResource(R.xml.root_preferences, rootKey);

            configureThemeStudioPreference(context);
            configureUpdatePreferences(context);
            configureFeatureLinks(context);

            configureAboutPreference(context);

            new Thread() {
                @Override
                public void run() {
                    // Looking up the plugins and the signing certificate is slow, so it is done
                    // here, and the preferences are changed on the main thread.
                    // If failed to get app preferences, then likely app is not installed, so do not show its preference
                    boolean termuxAPIInstalled = TermuxAPIAppSharedPreferences.build(context, false) != null;
                    boolean termuxFloatInstalled = TermuxFloatAppSharedPreferences.build(context, false) != null;
                    boolean termuxTaskerInstalled = TermuxTaskerAppSharedPreferences.build(context, false) != null;
                    boolean termuxWidgetInstalled = TermuxWidgetAppSharedPreferences.build(context, false) != null;
                    Boolean showDonate = shouldShowDonatePreference(context);
                    // The options of all screens, for the search.
                    SettingsSearchIndex searchIndex;
                    try {
                        searchIndex = SettingsSearchScreens.buildIndex(context);
                    } catch (RuntimeException | LinkageError e) {
                        // Then only the rows of the root settings are searched.
                        com.termux.shared.logger.Logger.logStackTraceWithMessage("SettingsActivity", "Failed to build the settings search index", e);
                        searchIndex = null;
                    }
                    SettingsSearchIndex finalSearchIndex = searchIndex;
                    MAIN_HANDLER.post(() -> {
                        setPreferenceVisible("termux_api", termuxAPIInstalled);
                        setPreferenceVisible("termux_float", termuxFloatInstalled);
                        setPreferenceVisible("termux_tasker", termuxTaskerInstalled);
                        setPreferenceVisible("termux_widget", termuxWidgetInstalled);
                        configureDonatePreference(context, showDonate);
                        onConfigured(finalSearchIndex);
                    });
                }
            }.start();
        }

        /** Links to the settings and screens of the features, so all of them can be found here. */
        private void configureFeatureLinks(@NonNull Context context) {
            setPreferenceClick("open_session_settings", () ->
                com.termux.app.features.sessions.SessionSettingsActivity.start(context, null));
            setPreferenceClick("open_terminal_profiles", () ->
                com.termux.app.features.sessions.ProfilesActivity.start(context));
            // These need the terminal, which opens them when it is shown.
            setPreferenceClick("open_package_manager", () ->
                startActivity(com.termux.app.TermuxActivity.newOpenFeatureIntent(context, "package_manager")));
            setPreferenceClick("open_package_repositories", () ->
                startActivity(com.termux.app.TermuxActivity.newOpenFeatureIntent(context, "package_repositories")));
            setPreferenceClick("open_all_tools", () ->
                startActivity(com.termux.app.TermuxActivity.newOpenFeatureIntent(context, com.termux.app.TermuxActivity.OPEN_FEATURE_TOOLS)));
            setPreferenceClick("open_device_check", () ->
                com.termux.app.features.system.doctor.DeviceCheckActivity.start(context));
        }

        private void setPreferenceClick(@NonNull String key, @NonNull Runnable action) {
            Preference preference = findPreference(key);
            if (preference == null) return;
            preference.setOnPreferenceClickListener(p -> {
                action.run();
                return true;
            });
        }

        private void configureThemeStudioPreference(@NonNull Context context) {
            Preference themeStudioPreference = findPreference("theme_studio");
            if (themeStudioPreference != null) {
                TermuxAppSharedPreferences prefs = TermuxAppSharedPreferences.build(context, false);
                // The preference is in pixels, show it in dp like Theme Studio.
                int fontSizePx = prefs != null ? prefs.getFontSize() : TermuxAppSharedPreferences.getDefaultFontSizes(context)[0];
                int fontSize = Math.round(fontSizePx / context.getResources().getDisplayMetrics().density);
                String themeName = com.termux.app.features.theme.TermuxThemeManager.getCurrentTheme(context).name;
                themeStudioPreference.setSummary(context.getString(R.string.feature_theme_settings_appearance_summary, themeName, fontSize));
                themeStudioPreference.setOnPreferenceClickListener(preference -> {
                    startActivity(new android.content.Intent(context, com.termux.app.features.theme.ThemeStudioActivity.class));
                    return true;
                });
            }
        }

        private void setPreferenceVisible(@NonNull String key, boolean visible) {
            Preference preference = findPreference(key);
            if (preference != null) preference.setVisible(visible);
        }

        private void configureUpdatePreferences(@NonNull Context context) {
            TermuxAppSharedPreferences preferences = TermuxAppSharedPreferences.build(context, false);

            SwitchPreferenceCompat updateCheckPreference = findPreference("update_check_enabled");
            if (updateCheckPreference != null) {
                updateCheckPreference.setVisible(preferences != null);
                if (preferences != null) {
                    updateCheckPreference.setChecked(preferences.isUpdateCheckEnabled());
                    updateCheckPreference.setOnPreferenceChangeListener((preference, newValue) -> {
                        preferences.setUpdateCheckEnabled((Boolean) newValue);
                        return true;
                    });
                }
            }

            Preference updateCheckNowPreference = findPreference("update_check_now");
            if (updateCheckNowPreference != null) {
                updateCheckNowPreference.setSummary(context.getString(R.string.update_check_now_preference_summary, BuildConfig.VERSION_NAME));
                updateCheckNowPreference.setOnPreferenceClickListener(preference -> {
                    if (getActivity() != null)
                        AppUpdateChecker.checkForUpdateNow(getActivity());
                    return true;
                });
            }
        }

        private void configureAboutPreference(@NonNull Context context) {
            Preference aboutPreference = findPreference("about");
            if (aboutPreference != null) {
                aboutPreference.setOnPreferenceClickListener(preference -> {
                    new Thread() {
                        @Override
                        public void run() {
                            String title = "About";

                            StringBuilder aboutString = new StringBuilder();
                            aboutString.append(TermuxUtils.getAppInfoMarkdownString(context, TermuxUtils.AppInfoMode.TERMUX_AND_PLUGIN_PACKAGES));
                            aboutString.append("\n\n").append(AndroidUtils.getDeviceInfoMarkdownString(context, true));
                            aboutString.append("\n\n").append(TermuxUtils.getImportantLinksMarkdownString(context));

                            String userActionName = UserAction.ABOUT.getName();

                            ReportInfo reportInfo = new ReportInfo(userActionName,
                                TermuxConstants.TERMUX_APP.TERMUX_SETTINGS_ACTIVITY_NAME, title);
                            reportInfo.setReportString(aboutString.toString());
                            reportInfo.setReportSaveFileLabelAndPath(userActionName,
                                Environment.getExternalStorageDirectory() + "/" +
                                    FileUtils.sanitizeFileName(TermuxConstants.TERMUX_APP_NAME + "-" + userActionName + ".log", true, true));

                            ReportActivity.startReportActivity(context, reportInfo);
                        }
                    }.start();

                    return true;
                });
            }
        }

        /**
         * Whether to show the donation link, or {@code null} to keep its visibility if the signing
         * certificate is not known.
         */
        @androidx.annotation.Nullable
        private static Boolean shouldShowDonatePreference(@NonNull Context context) {
            String signingCertificateSHA256Digest = PackageUtils.getSigningCertificateSHA256DigestForPackage(context);
            if (signingCertificateSHA256Digest == null) return null;
            // If APK is a Google Playstore release, then do not show the donation link
            // since Termux isn't exempted from the playstore policy donation links restriction
            // Check Fund solicitations: https://pay.google.com/intl/en_in/about/policy/
            String apkRelease = TermuxUtils.getAPKRelease(signingCertificateSHA256Digest);
            return !(apkRelease == null || apkRelease.equals(TermuxConstants.APK_RELEASE_GOOGLE_PLAYSTORE_SIGNING_CERTIFICATE_SHA256_DIGEST));
        }

        private void configureDonatePreference(@NonNull Context context, @androidx.annotation.Nullable Boolean showDonate) {
            Preference donatePreference = findPreference("donate");
            if (donatePreference != null) {
                if (showDonate != null) {
                    donatePreference.setVisible(showDonate);
                    if (!showDonate) return;
                }

                donatePreference.setOnPreferenceClickListener(preference -> {
                    ShareUtils.openUrl(context, TermuxConstants.TERMUX_DONATE_URL);
                    return true;
                });
            }
        }
    }

}
