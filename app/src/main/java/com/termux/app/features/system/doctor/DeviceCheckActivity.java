package com.termux.app.features.system.doctor;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.termux.BuildConfig;
import com.termux.R;
import com.termux.app.TermuxService;
import com.termux.shared.activity.media.AppCompatActivityUtils;
import com.termux.shared.android.PermissionUtils;
import com.termux.shared.interact.ShareUtils;
import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE;
import com.termux.shared.theme.NightMode;
import com.termux.terminal.TerminalColors;
import com.termux.terminal.TextStyle;

import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Shows, as plain text in the colors of the terminal, what on the device can make Android stop
 * the shells of the app, like the phantom process killer of Android 12+, with a fix for each
 * problem: a button to the right page of Android settings, or commands to copy.
 *
 * The checks run in the background when the screen is resumed, so they also run again when the
 * user comes back from Android settings and after a rotation.
 */
public class DeviceCheckActivity extends AppCompatActivity {

    /** The time until checking again after asking the service to acquire the wake lock. */
    private static final long WAKE_LOCK_RECHECK_DELAY_MILLIS = 700;

    private static final int TEXT_SIZE_SP = 14;

    private static final String LOG_TAG = "DeviceCheckActivity";

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private ExecutorService mExecutor;
    /** Increased for each check, so only the result of the last one is shown. */
    private int mGeneration;

    private LinearLayout mContent;
    @Nullable private List<DeviceCheck.Result> mResults;
    @Nullable private String mCheckedAt;

    private int mBackgroundColor, mForegroundColor, mRedColor, mGreenColor, mYellowColor, mCyanColor;
    /** The width of a status tag and a space, to indent the text below it. */
    private int mIndent;

    private final ActivityResultLauncher<String> mStoragePermissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestPermission(), this::onStoragePermissionResult);

    private final Runnable mRefreshRunnable = this::refresh;

    /** Open Device check. */
    public static void start(@NonNull Context context) {
        Intent intent = new Intent(context, DeviceCheckActivity.class);
        if (!(context instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (RuntimeException e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to open Device check", e);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppCompatActivityUtils.setNightMode(this, NightMode.getAppNightMode().getName(), true);
        setContentView(R.layout.feature_system_device_check);
        AppCompatActivityUtils.setToolbar(this, com.termux.shared.R.id.toolbar);
        AppCompatActivityUtils.setShowBackButtonInActionBar(this, true);
        setTitle(R.string.feature_device_check_title);

        // The colors the terminal uses, which are loaded from colors.properties by the terminal.
        int[] colors = TerminalColors.COLOR_SCHEME.mDefaultColors;
        mBackgroundColor = colors[TextStyle.COLOR_INDEX_BACKGROUND];
        mForegroundColor = colors[TextStyle.COLOR_INDEX_FOREGROUND];
        mRedColor = colors[1];
        mGreenColor = colors[2];
        mYellowColor = colors[3];
        mCyanColor = colors[6];

        findViewById(R.id.feature_device_check_scroll).setBackgroundColor(mBackgroundColor);
        mContent = findViewById(R.id.feature_device_check_content);
        mIndent = Math.round(newText("").getPaint().measureText(DeviceCheck.Status.OK.getTag() + " "));

        mExecutor = Executors.newSingleThreadExecutor();
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Also after coming back from Android settings, where the user may have fixed something.
        // Not in onStart(), since some settings, like the battery optimization prompt, are dialogs
        // that only pause this screen.
        refresh();
    }

    @Override
    protected void onDestroy() {
        mHandler.removeCallbacksAndMessages(null);
        mExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.feature_device_check_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.feature_device_check_action_refresh) {
            refresh();
            return true;
        } else if (id == R.id.feature_device_check_action_copy) {
            copy(buildReport());
            return true;
        }
        return super.onOptionsItemSelected(item);
    }



    /** Run the checks in the background and show the results. */
    private void refresh() {
        if (isFinishing() || isDestroyed()) return;
        final int generation = ++mGeneration;
        final Context context = getApplicationContext();
        try {
            mExecutor.execute(() -> {
                List<DeviceCheck.Result> results = null;
                try {
                    results = DeviceCheck.run(DeviceCheckProbes.read(context));
                } catch (Exception e) {
                    Logger.logStackTraceWithMessage(LOG_TAG, "Failed to run the checks", e);
                }
                final List<DeviceCheck.Result> finalResults = results;
                mHandler.post(() -> {
                    if (isDestroyed() || generation != mGeneration || finalResults == null) return;
                    mResults = finalResults;
                    mCheckedAt = DateFormat.getTimeFormat(this).format(new Date());
                    render();
                });
            });
        } catch (RejectedExecutionException e) {
            // The screen is being destroyed.
        }
    }

    private void render() {
        mContent.removeAllViews();
        mContent.addView(newText(getDeviceLine()));
        List<DeviceCheck.Result> results = mResults;
        if (results == null) {
            mContent.addView(newText(getString(R.string.feature_device_check_checking)));
            return;
        }

        mContent.addView(newText(getSummaryLine(results)));
        if (mCheckedAt != null)
            mContent.addView(newText(getString(R.string.feature_device_check_checked_at, mCheckedAt)));
        mContent.addView(newText(getString(R.string.feature_device_check_legend)));

        for (DeviceCheck.Result result : results) {
            View view = newResultView(result);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(20);
            mContent.addView(view, params);
        }
    }

    @NonNull
    private View newResultView(@NonNull DeviceCheck.Result result) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);

        SpannableStringBuilder header = new SpannableStringBuilder();
        appendStyled(header, result.status.getTag(), new ForegroundColorSpan(getStatusColor(result.status)));
        header.append(' ');
        appendStyled(header, getString(getCheckTitle(result.check)), new StyleSpan(Typeface.BOLD));
        TextView headerView = newText(header);
        // Screen readers would read the tag as punctuation.
        headerView.setContentDescription(getString(R.string.feature_device_check_status_description,
            getString(getStatusDescription(result.status)), getString(getCheckTitle(result.check))));
        layout.addView(headerView);

        // The text below the tag is indented, like the continuation lines of a terminal program.
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPaddingRelative(mIndent, 0, 0, 0);
        layout.addView(body);
        body.addView(newText(getFindingText(result)));

        if (result.status == DeviceCheck.Status.OK || !result.hasFix()) return layout;

        if (result.action == DeviceCheck.Action.OPEN_DEVELOPER_OPTIONS)
            body.addView(newText(getString(R.string.feature_device_check_phantom_fix_developer_options)));
        if (result.action != null) {
            final DeviceCheck.Action action = result.action;
            body.addView(newButton(getString(getActionLabel(action)), v -> runAction(action)));
        }
        if (!result.adbCommands.isEmpty()) {
            addCommands(body, R.string.feature_device_check_adb_label, result.adbCommands);
            if (result.check == DeviceCheck.Check.PHANTOM_PROCESSES)
                body.addView(newText(getString(R.string.feature_device_check_phantom_fix_adb)));
        }
        if (!result.shellCommands.isEmpty())
            addCommands(body, R.string.feature_device_check_shell_label, result.shellCommands);
        return layout;
    }

    private void addCommands(@NonNull LinearLayout parent, @StringRes int label, @NonNull List<String> commands) {
        TextView labelView = newText(getString(label));
        labelView.setPadding(0, dp(8), 0, 0);
        parent.addView(labelView);

        TextView commandsView = newText(formatCommands(commands));
        commandsView.setTextColor(mCyanColor);
        commandsView.setTextIsSelectable(true);
        parent.addView(commandsView);

        final String text = TextUtils.join("\n", commands);
        parent.addView(newButton(getResources().getQuantityString(R.plurals.feature_device_check_copy_commands,
            commands.size()), v -> copy(text)));
    }

    @NonNull
    private static String formatCommands(@NonNull List<String> commands) {
        StringBuilder builder = new StringBuilder();
        for (String command : commands) {
            if (builder.length() > 0) builder.append('\n');
            builder.append("$ ").append(command);
        }
        return builder.toString();
    }

    @NonNull
    private TextView newText(@NonNull CharSequence text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SIZE_SP);
        view.setTextColor(mForegroundColor);
        return view;
    }

    /** A button that looks like a button of a text interface, like {@code [ Copy command ]}. */
    @NonNull
    private MaterialButton newButton(@NonNull String label, @NonNull View.OnClickListener listener) {
        MaterialButton button = new MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        button.setText(getString(R.string.feature_device_check_button, label));
        button.setAllCaps(false);
        button.setTypeface(Typeface.MONOSPACE);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SIZE_SP);
        button.setTextColor(mCyanColor);
        button.setRippleColor(ColorStateList.valueOf(Color.argb(60, Color.red(mForegroundColor),
            Color.green(mForegroundColor), Color.blue(mForegroundColor))));
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setPaddingRelative(0, 0, dp(8), 0);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setOnClickListener(listener);
        button.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        return button;
    }

    private static void appendStyled(@NonNull SpannableStringBuilder builder, @NonNull String text, @NonNull Object span) {
        int start = builder.length();
        builder.append(text);
        builder.setSpan(span, start, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }



    @NonNull
    private String getDeviceLine() {
        String model = Build.MODEL != null ? Build.MODEL : "";
        String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER : "";
        String device = model.toLowerCase(Locale.ROOT).startsWith(manufacturer.toLowerCase(Locale.ROOT)) ? model : manufacturer + " " + model;
        return getString(R.string.feature_device_check_device, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE,
            Build.VERSION.SDK_INT, device.trim());
    }

    @NonNull
    private String getSummaryLine(@NonNull List<DeviceCheck.Result> results) {
        int problems = DeviceCheck.count(results, DeviceCheck.Status.PROBLEM);
        int unknown = DeviceCheck.count(results, DeviceCheck.Status.UNKNOWN);
        String line = problems == 0 ? getString(R.string.feature_device_check_no_problems) :
            getResources().getQuantityString(R.plurals.feature_device_check_problems, problems, problems);
        if (unknown > 0)
            line += " " + getResources().getQuantityString(R.plurals.feature_device_check_unknowns, unknown, unknown);
        return line;
    }

    private int getStatusColor(@NonNull DeviceCheck.Status status) {
        switch (status) {
            case OK: return mGreenColor;
            case PROBLEM: return mRedColor;
            case UNKNOWN: return mYellowColor;
            default: return mForegroundColor;
        }
    }

    @StringRes
    private static int getStatusDescription(@NonNull DeviceCheck.Status status) {
        switch (status) {
            case OK: return R.string.feature_device_check_status_ok;
            case PROBLEM: return R.string.feature_device_check_status_problem;
            case UNKNOWN: return R.string.feature_device_check_status_unknown;
            case INFO:
            default: return R.string.feature_device_check_status_info;
        }
    }

    @StringRes
    private static int getCheckTitle(@NonNull DeviceCheck.Check check) {
        switch (check) {
            case PHANTOM_PROCESSES: return R.string.feature_device_check_phantom_title;
            case BATTERY_OPTIMIZATION: return R.string.feature_device_check_battery_title;
            case WAKE_LOCK: return R.string.feature_device_check_wake_lock_title;
            case NOTIFICATIONS: return R.string.feature_device_check_notifications_title;
            case STORAGE: return R.string.feature_device_check_storage_title;
            case FREE_SPACE:
            default: return R.string.feature_device_check_free_space_title;
        }
    }

    @StringRes
    private static int getActionLabel(@NonNull DeviceCheck.Action action) {
        switch (action) {
            case OPEN_DEVELOPER_OPTIONS: return R.string.feature_device_check_action_developer_options;
            case OPEN_BATTERY_SETTINGS: return R.string.feature_device_check_action_battery;
            case ACQUIRE_WAKE_LOCK: return R.string.feature_device_check_action_wake_lock;
            case OPEN_NOTIFICATION_SETTINGS: return R.string.feature_device_check_action_notifications;
            case GRANT_STORAGE: return R.string.feature_device_check_action_storage;
            case OPEN_STORAGE_SETTINGS:
            default: return R.string.feature_device_check_action_storage_settings;
        }
    }

    @NonNull
    private String getFindingText(@NonNull DeviceCheck.Result result) {
        switch (result.finding) {
            case PHANTOM_NOT_APPLICABLE: return getString(R.string.feature_device_check_phantom_not_applicable);
            case PHANTOM_OFF: return getString(R.string.feature_device_check_phantom_off);
            case PHANTOM_LIMIT_RAISED: return getResources().getQuantityString(R.plurals.feature_device_check_phantom_limit_raised,
                (int) result.amount, (int) result.amount);
            case PHANTOM_LIMIT: return getResources().getQuantityString(R.plurals.feature_device_check_phantom_limit,
                (int) result.amount, (int) result.amount);
            case PHANTOM_ON: return getString(R.string.feature_device_check_phantom_on, (int) result.amount);
            case PHANTOM_UNKNOWN: return getString(R.string.feature_device_check_phantom_unknown);
            case BATTERY_UNRESTRICTED: return getString(R.string.feature_device_check_battery_unrestricted);
            case BATTERY_OPTIMIZED: return getString(R.string.feature_device_check_battery_optimized);
            case BATTERY_UNKNOWN: return getString(R.string.feature_device_check_battery_unknown);
            case WAKE_LOCK_HELD: return getString(R.string.feature_device_check_wake_lock_held);
            case WAKE_LOCK_NOT_HELD: return getString(R.string.feature_device_check_wake_lock_not_held);
            case NOTIFICATIONS_ON: return getString(R.string.feature_device_check_notifications_on);
            case NOTIFICATIONS_OFF: return getString(R.string.feature_device_check_notifications_off);
            case NOTIFICATIONS_UNKNOWN: return getString(R.string.feature_device_check_notifications_unknown);
            case STORAGE_GRANTED: return getString(R.string.feature_device_check_storage_granted);
            case STORAGE_NOT_GRANTED: return getString(R.string.feature_device_check_storage_not_granted);
            case STORAGE_UNKNOWN: return getString(R.string.feature_device_check_storage_unknown);
            case FREE_SPACE_OK: return getString(R.string.feature_device_check_free_space_ok,
                Formatter.formatShortFileSize(this, result.amount), Formatter.formatShortFileSize(this, result.total));
            case FREE_SPACE_LOW: return getString(R.string.feature_device_check_free_space_low,
                Formatter.formatShortFileSize(this, result.amount), Formatter.formatShortFileSize(this, result.total));
            case FREE_SPACE_UNKNOWN:
            default: return getString(R.string.feature_device_check_free_space_unknown);
        }
    }

    /** The results as plain text, for bug reports. */
    @NonNull
    private String buildReport() {
        StringBuilder report = new StringBuilder();
        report.append(getString(R.string.feature_device_check_title)).append('\n');
        report.append(getDeviceLine()).append('\n');
        List<DeviceCheck.Result> results = mResults;
        if (results == null) return report.toString();
        report.append(getSummaryLine(results)).append('\n');
        String indent = "     ";
        for (DeviceCheck.Result result : results) {
            report.append('\n').append(result.status.getTag()).append(' ').append(getString(getCheckTitle(result.check))).append('\n');
            report.append(indent).append(getFindingText(result)).append('\n');
            if (result.status == DeviceCheck.Status.OK) continue;
            for (String command : result.adbCommands) report.append(indent).append("$ ").append(command).append('\n');
            for (String command : result.shellCommands) report.append(indent).append("$ ").append(command).append('\n');
        }
        return report.toString();
    }

    private void copy(@NonNull String text) {
        try {
            // Android 13+ shows its own confirmation.
            ShareUtils.copyTextToClipboard(this, null, text,
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ? getString(R.string.feature_device_check_copied) : null);
        } catch (RuntimeException e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to copy to the clipboard", e);
        }
    }



    @SuppressLint("BatteryLife")
    private void runAction(@NonNull DeviceCheck.Action action) {
        switch (action) {
            case OPEN_DEVELOPER_OPTIONS:
                if (isDeveloperOptionsEnabled()) {
                    openFirst(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                        new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
                        new Intent(Settings.ACTION_SETTINGS));
                } else {
                    // The developer options screen closes at once while they are off, so open the
                    // screen where they are turned on instead.
                    Logger.showToast(this, getString(R.string.feature_device_check_developer_options_off), true);
                    openFirst(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
                        new Intent(Settings.ACTION_SETTINGS));
                }
                break;
            case OPEN_BATTERY_SETTINGS:
                openFirst(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, getPackageUri()),
                    new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    newAppDetailsIntent());
                break;
            case ACQUIRE_WAKE_LOCK:
                acquireWakeLock();
                break;
            case OPEN_NOTIFICATION_SETTINGS:
                openFirst(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ?
                        new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()) : null,
                    newAppDetailsIntent(),
                    new Intent(Settings.ACTION_SETTINGS));
                break;
            case GRANT_STORAGE:
                requestStoragePermission();
                break;
            case OPEN_STORAGE_SETTINGS:
                openFirst(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
                    new Intent(Settings.ACTION_SETTINGS));
                break;
        }
    }

    /** If Developer options are turned on. Assumes they are if the setting can't be read. */
    private boolean isDeveloperOptionsEnabled() {
        try {
            return Settings.Global.getInt(getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * Open the first of {@code intents} that a settings screen exists for, since device makers
     * remove or rename some of them. {@code null} intents are skipped.
     */
    private void openFirst(@Nullable Intent... intents) {
        if (intents != null) {
            for (Intent intent : intents) {
                if (intent == null) continue;
                try {
                    startActivity(intent);
                    return;
                } catch (RuntimeException e) {
                    // Like ActivityNotFoundException, or SecurityException for a screen that is not exported.
                    Logger.logWarn(LOG_TAG, "Failed to open " + intent.getAction() + ": " + e);
                }
            }
        }
        Logger.showToast(this, getString(R.string.feature_device_check_open_failed), true);
    }

    @NonNull
    private Uri getPackageUri() {
        return Uri.parse("package:" + getPackageName());
    }

    @NonNull
    private Intent newAppDetailsIntent() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, getPackageUri());
    }

    /** Ask the service to acquire the wake lock, like the button of its notification. */
    private void acquireWakeLock() {
        try {
            startService(new Intent(this, TermuxService.class).setAction(TERMUX_SERVICE.ACTION_WAKE_LOCK));
        } catch (RuntimeException e) {
            // Like IllegalStateException if Android does not allow starting the service.
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to acquire the wake lock", e);
            Logger.showToast(this, getString(R.string.feature_device_check_wake_lock_failed), true);
            return;
        }
        // The service acquires it asynchronously.
        mHandler.removeCallbacks(mRefreshRunnable);
        mHandler.postDelayed(mRefreshRunnable, WAKE_LOCK_RECHECK_DELAY_MILLIS);
    }

    private void requestStoragePermission() {
        boolean legacy = true;
        try {
            legacy = PermissionUtils.isLegacyExternalStoragePossible(this);
        } catch (RuntimeException e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to check if legacy storage is possible", e);
        }

        if (!legacy && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            openFirst(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, getPackageUri()),
                new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                newAppDetailsIntent());
            return;
        }

        try {
            mStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        } catch (RuntimeException e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to request the storage permission", e);
            openFirst(newAppDetailsIntent());
        }
    }

    private void onStoragePermissionResult(boolean granted) {
        if (isFinishing() || isDestroyed()) return;
        // After the permission was denied before, Android may not ask anymore, so open the app settings.
        if (!granted && PermissionUtils.isPermissionPermanentlyDenied(this, Manifest.permission.WRITE_EXTERNAL_STORAGE))
            openFirst(newAppDetailsIntent());
        refresh();
    }

}
