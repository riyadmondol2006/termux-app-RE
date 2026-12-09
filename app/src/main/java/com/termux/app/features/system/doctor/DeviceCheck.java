package com.termux.app.features.system.doctor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The checks of the Device check screen, as plain logic: the values read from the device, in
 * {@link Inputs}, go in and a list of {@link Result}s comes out. The values are read by
 * {@link DeviceCheckProbes} and the results are shown by {@link DeviceCheckActivity}, so this class
 * has no Android dependencies and can be tested on the JVM.
 *
 * The checks are about what makes Android stop the shells of the app, shown in the terminal as
 * {@code [Process completed (signal 9) - press Enter]}, and about the permissions that the app
 * commonly needs.
 */
public final class DeviceCheck {

    /** The signal Android sends to stop processes. */
    public static final int SIGKILL = 9;

    /** Android 12, the first version with the phantom process killer. */
    public static final int SDK_ANDROID_12 = 31;
    /** Android 12L, the first version with the feature flag to turn the phantom process killer off. */
    public static final int SDK_ANDROID_12L = 32;
    /** Android 13. */
    public static final int SDK_ANDROID_13 = 33;
    /** Android 14, the first version with the "Disable child process restrictions" developer option. */
    public static final int SDK_ANDROID_14 = 34;

    /** The default max_phantom_processes value of Android. */
    public static final int DEFAULT_MAX_PHANTOM_PROCESSES = 32;

    /** Free space below this in the prefix is a problem, since installing packages may fail. */
    public static final long LOW_FREE_SPACE_BYTES = 512L * 1024 * 1024;

    /** The adb command that turns the phantom process killer off, on Android 12L and later. */
    public static final String ADB_DISABLE_PHANTOM_MONITOR =
        "adb shell settings put global settings_enable_monitor_phantom_procs false";
    /** The adb commands that raise the phantom process limit, on Android 12 and 13. */
    public static final String ADB_DISABLE_DEVICE_CONFIG_SYNC =
        "adb shell \"/system/bin/device_config set_sync_disabled_for_tests persistent\"";
    public static final String ADB_RAISE_MAX_PHANTOM_PROCESSES =
        "adb shell \"/system/bin/device_config put activity_manager max_phantom_processes 2147483647\"";
    /** The command, run in the terminal, that requests the storage permission and sets up ~/storage. */
    public static final String SHELL_SETUP_STORAGE = "termux-setup-storage";
    /** The command, run in the terminal, that frees the space used by downloaded package files. */
    public static final String SHELL_CLEAN_PACKAGES = "pkg clean";

    private DeviceCheck() {}

    /** The state of a check, shown as a tag in front of it. */
    public enum Status {
        /** Nothing to do. */
        OK("[ok]"),
        /** A problem, with a fix. */
        PROBLEM("[!!]"),
        /** The state could not be read. The fix is shown in case it is a problem. */
        UNKNOWN("[??]"),
        /** Not a problem, but something that can be changed if needed. */
        INFO("[--]");

        private final String mTag;

        Status(@NonNull String tag) {
            mTag = tag;
        }

        /** The tag shown in front of the check, like {@code [ok]}. */
        @NonNull
        public String getTag() {
            return mTag;
        }
    }

    /** The checks, in the order they are shown. */
    public enum Check {
        PHANTOM_PROCESSES,
        BATTERY_OPTIMIZATION,
        WAKE_LOCK,
        NOTIFICATIONS,
        STORAGE,
        FREE_SPACE
    }

    /** The state of an Android feature flag. */
    public enum Flag {
        ON,
        OFF,
        /** The flag does not exist on the device, like on Android 12. */
        UNSUPPORTED,
        /** The flag could not be read. */
        UNKNOWN
    }

    /** What a check found, which selects the text shown for it. */
    public enum Finding {
        /** Android older than 12, which does not have the phantom process killer. */
        PHANTOM_NOT_APPLICABLE,
        /** The phantom process killer is turned off with its feature flag. */
        PHANTOM_OFF,
        /** The limit is raised above the default. {@link Result#amount} is the limit. */
        PHANTOM_LIMIT_RAISED,
        /** The limit is the default or lower. {@link Result#amount} is the limit. */
        PHANTOM_LIMIT,
        /** The phantom process killer is on, and the limit could not be read. */
        PHANTOM_ON,
        /** Neither the feature flag nor the limit could be read. */
        PHANTOM_UNKNOWN,

        BATTERY_UNRESTRICTED,
        BATTERY_OPTIMIZED,
        BATTERY_UNKNOWN,

        WAKE_LOCK_HELD,
        WAKE_LOCK_NOT_HELD,

        NOTIFICATIONS_ON,
        NOTIFICATIONS_OFF,
        NOTIFICATIONS_UNKNOWN,

        STORAGE_GRANTED,
        STORAGE_NOT_GRANTED,
        STORAGE_UNKNOWN,

        /** {@link Result#amount} is the free and {@link Result#total} the total bytes. */
        FREE_SPACE_OK,
        /** {@link Result#amount} is the free and {@link Result#total} the total bytes. */
        FREE_SPACE_LOW,
        FREE_SPACE_UNKNOWN
    }

    /** A button that fixes a problem, mostly by opening the right page of Android settings. */
    public enum Action {
        /** Open developer options, for "Disable child process restrictions" on Android 14+. */
        OPEN_DEVELOPER_OPTIONS,
        /** Ask to turn off battery optimization for the app. */
        OPEN_BATTERY_SETTINGS,
        /** Acquire the wake lock of the service, like the button of its notification. */
        ACQUIRE_WAKE_LOCK,
        /** Open the notification settings of the app. */
        OPEN_NOTIFICATION_SETTINGS,
        /** Request the storage permission. */
        GRANT_STORAGE,
        /** Open the storage settings of the device. */
        OPEN_STORAGE_SETTINGS
    }

    /** The values read from the device. A {@code null} or negative value means it could not be read. */
    public static final class Inputs {
        /** {@code Build.VERSION.SDK_INT}. */
        public int sdkInt;
        /** The package name of the app, for adb commands. */
        @NonNull public String packageName = "";
        /** The {@code settings_enable_monitor_phantom_procs} feature flag. */
        @NonNull public Flag phantomMonitor = Flag.UNKNOWN;
        /** The enforced max_phantom_processes, which can only be read with the DUMP permission. */
        @Nullable public Integer maxPhantomProcesses;
        /** If battery optimization is turned off for the app. */
        @Nullable public Boolean batteryUnrestricted;
        /** If the wake lock of the service is held. */
        public boolean wakeLockHeld;
        /** If notifications of the app are enabled. */
        @Nullable public Boolean notificationsEnabled;
        /** If the storage permission is granted. */
        @Nullable public Boolean storageGranted;
        /** The free bytes in the prefix, or -1. */
        public long freeBytes = -1;
        /** The total bytes of the file system of the prefix, or -1. */
        public long totalBytes = -1;
    }

    /** The result of a check. */
    public static final class Result {
        @NonNull public final Check check;
        @NonNull public final Status status;
        @NonNull public final Finding finding;
        /** A number for the text of the finding, like the limit or the free bytes, or -1. */
        public final long amount;
        /** A second number for the text of the finding, like the total bytes, or -1. */
        public final long total;
        /** A button that fixes the problem, or {@code null}. */
        @Nullable public final Action action;
        /** Commands that fix the problem, to run on a computer connected with adb. */
        @NonNull public final List<String> adbCommands;
        /** Commands that fix the problem, to run in the terminal. */
        @NonNull public final List<String> shellCommands;

        Result(@NonNull Check check, @NonNull Status status, @NonNull Finding finding, long amount, long total,
               @Nullable Action action, @NonNull List<String> adbCommands, @NonNull List<String> shellCommands) {
            this.check = check;
            this.status = status;
            this.finding = finding;
            this.amount = amount;
            this.total = total;
            this.action = action;
            this.adbCommands = Collections.unmodifiableList(new ArrayList<>(adbCommands));
            this.shellCommands = Collections.unmodifiableList(new ArrayList<>(shellCommands));
        }

        /** If the check shows how to fix it. */
        public boolean hasFix() {
            return action != null || !adbCommands.isEmpty() || !shellCommands.isEmpty();
        }

        @NonNull
        @Override
        public String toString() {
            return status.getTag() + " " + check + ": " + finding;
        }
    }

    /** Run all checks with the values in {@code in}, in the order they are shown. */
    @NonNull
    public static List<Result> run(@NonNull Inputs in) {
        List<Result> results = new ArrayList<>();
        results.add(checkPhantomProcesses(in));
        results.add(checkBatteryOptimization(in));
        results.add(checkWakeLock(in));
        results.add(checkNotifications(in));
        results.add(checkStorage(in));
        results.add(checkFreeSpace(in));
        return results;
    }

    /**
     * Android 12+ stops the processes that apps start, like shells, when all apps together run
     * more than max_phantom_processes of them, or when one uses a lot of CPU in the background.
     * Turning off the settings_enable_monitor_phantom_procs feature flag, on 12L+, turns off both.
     */
    @NonNull
    static Result checkPhantomProcesses(@NonNull Inputs in) {
        Check check = Check.PHANTOM_PROCESSES;
        if (in.sdkInt < SDK_ANDROID_12)
            return ok(check, Finding.PHANTOM_NOT_APPLICABLE);
        if (in.phantomMonitor == Flag.OFF)
            return ok(check, Finding.PHANTOM_OFF);

        Integer limit = in.maxPhantomProcesses;
        if (limit != null && limit > DEFAULT_MAX_PHANTOM_PROCESSES)
            return new Result(check, Status.OK, Finding.PHANTOM_LIMIT_RAISED, limit, -1,
                null, Collections.emptyList(), Collections.emptyList());

        Status status;
        Finding finding;
        long amount = -1;
        if (limit != null) {
            status = Status.PROBLEM;
            finding = Finding.PHANTOM_LIMIT;
            amount = limit;
        } else if (in.phantomMonitor == Flag.ON || in.phantomMonitor == Flag.UNSUPPORTED) {
            // Without the flag, like on Android 12, the killer cannot be turned off, so it is on.
            status = Status.PROBLEM;
            finding = Finding.PHANTOM_ON;
            amount = DEFAULT_MAX_PHANTOM_PROCESSES;
        } else {
            status = Status.UNKNOWN;
            finding = Finding.PHANTOM_UNKNOWN;
        }

        // Android 14+ has a developer option for the flag. On 12L+ the flag can be set with adb,
        // if the device has it. On 12 and 13, or without the flag, the limit can be raised with adb.
        Action action = in.sdkInt >= SDK_ANDROID_14 ? Action.OPEN_DEVELOPER_OPTIONS : null;
        List<String> adbCommands = new ArrayList<>();
        if (in.sdkInt >= SDK_ANDROID_12L && in.phantomMonitor != Flag.UNSUPPORTED)
            adbCommands.add(ADB_DISABLE_PHANTOM_MONITOR);
        if (in.sdkInt <= SDK_ANDROID_13 || in.phantomMonitor == Flag.UNSUPPORTED) {
            adbCommands.add(ADB_DISABLE_DEVICE_CONFIG_SYNC);
            adbCommands.add(ADB_RAISE_MAX_PHANTOM_PROCESSES);
        }
        return new Result(check, status, finding, amount, -1, action, adbCommands, Collections.emptyList());
    }

    /** Android may stop a battery optimized app, and so its shells, in the background or in Doze. */
    @NonNull
    static Result checkBatteryOptimization(@NonNull Inputs in) {
        Check check = Check.BATTERY_OPTIMIZATION;
        if (in.batteryUnrestricted == null)
            return new Result(check, Status.UNKNOWN, Finding.BATTERY_UNKNOWN, -1, -1,
                Action.OPEN_BATTERY_SETTINGS, Collections.emptyList(), Collections.emptyList());
        if (in.batteryUnrestricted)
            return ok(check, Finding.BATTERY_UNRESTRICTED);
        return new Result(check, Status.PROBLEM, Finding.BATTERY_OPTIMIZED, -1, -1, Action.OPEN_BATTERY_SETTINGS,
            Collections.singletonList("adb shell dumpsys deviceidle whitelist +" + in.packageName), Collections.emptyList());
    }

    /** Without the wake lock, programs may pause while the screen is off. It costs battery, so it is optional. */
    @NonNull
    static Result checkWakeLock(@NonNull Inputs in) {
        Check check = Check.WAKE_LOCK;
        if (in.wakeLockHeld)
            return ok(check, Finding.WAKE_LOCK_HELD);
        return new Result(check, Status.INFO, Finding.WAKE_LOCK_NOT_HELD, -1, -1, Action.ACQUIRE_WAKE_LOCK,
            Collections.emptyList(), Collections.emptyList());
    }

    /** Without notifications, the notification of the service, with its wake lock and exit buttons, is hidden. */
    @NonNull
    static Result checkNotifications(@NonNull Inputs in) {
        Check check = Check.NOTIFICATIONS;
        if (in.notificationsEnabled == null)
            return new Result(check, Status.UNKNOWN, Finding.NOTIFICATIONS_UNKNOWN, -1, -1,
                Action.OPEN_NOTIFICATION_SETTINGS, Collections.emptyList(), Collections.emptyList());
        if (in.notificationsEnabled)
            return ok(check, Finding.NOTIFICATIONS_ON);
        return new Result(check, Status.PROBLEM, Finding.NOTIFICATIONS_OFF, -1, -1,
            Action.OPEN_NOTIFICATION_SETTINGS, Collections.emptyList(), Collections.emptyList());
    }

    /** Without the storage permission, shared storage, like Downloads, cannot be reached from ~/storage. */
    @NonNull
    static Result checkStorage(@NonNull Inputs in) {
        Check check = Check.STORAGE;
        if (in.storageGranted == null)
            return new Result(check, Status.UNKNOWN, Finding.STORAGE_UNKNOWN, -1, -1, Action.GRANT_STORAGE,
                Collections.emptyList(), Collections.singletonList(SHELL_SETUP_STORAGE));
        if (in.storageGranted)
            return ok(check, Finding.STORAGE_GRANTED);
        return new Result(check, Status.PROBLEM, Finding.STORAGE_NOT_GRANTED, -1, -1, Action.GRANT_STORAGE,
            Collections.emptyList(), Collections.singletonList(SHELL_SETUP_STORAGE));
    }

    /** With little free space in the prefix, installing and updating packages fails. */
    @NonNull
    static Result checkFreeSpace(@NonNull Inputs in) {
        Check check = Check.FREE_SPACE;
        if (in.freeBytes < 0)
            return new Result(check, Status.UNKNOWN, Finding.FREE_SPACE_UNKNOWN, -1, -1,
                Action.OPEN_STORAGE_SETTINGS, Collections.emptyList(), Collections.emptyList());
        if (in.freeBytes >= LOW_FREE_SPACE_BYTES)
            return new Result(check, Status.OK, Finding.FREE_SPACE_OK, in.freeBytes, in.totalBytes,
                null, Collections.emptyList(), Collections.emptyList());
        return new Result(check, Status.PROBLEM, Finding.FREE_SPACE_LOW, in.freeBytes, in.totalBytes,
            Action.OPEN_STORAGE_SETTINGS, Collections.emptyList(), Collections.singletonList(SHELL_CLEAN_PACKAGES));
    }

    @NonNull
    private static Result ok(@NonNull Check check, @NonNull Finding finding) {
        return new Result(check, Status.OK, finding, -1, -1, null, Collections.emptyList(), Collections.emptyList());
    }

    /** The number of results with {@code status}. */
    public static int count(@NonNull List<Result> results, @NonNull Status status) {
        int count = 0;
        for (Result result : results)
            if (result.status == status) count++;
        return count;
    }

    /**
     * If the line that points to Device check should be added after the exit line of a finished
     * session. Only for a shell that was killed with SIGKILL, which is how Android stops processes,
     * and not by the app itself, like when the user closed the session or chose Kill process.
     *
     * @param exitStatus The exit status of the shell: the exit code, or the negated signal that killed it.
     * @param killedByApp If the app sent the signal, see {@code TerminalSession.isFinishRequested()}.
     */
    public static boolean shouldShowKillHint(int exitStatus, boolean killedByApp) {
        return exitStatus == -SIGKILL && !killedByApp;
    }

}
