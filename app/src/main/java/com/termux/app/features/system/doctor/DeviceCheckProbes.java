package com.termux.app.features.system.doctor;

import android.content.Context;
import android.os.Build;
import android.os.StatFs;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;

import com.termux.app.TermuxService;
import com.termux.shared.android.FeatureFlagUtils;
import com.termux.shared.android.PermissionUtils;
import com.termux.shared.android.PhantomProcessUtils;
import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxConstants;

import java.io.File;

/**
 * Reads the values for {@link DeviceCheck} from the device. Each value is read on its own and any
 * error only makes that value unknown, since hidden settings and permission checks can throw or
 * behave differently depending on the Android version and the device maker.
 */
final class DeviceCheckProbes {

    private static final String LOG_TAG = "DeviceCheckProbes";

    private DeviceCheckProbes() {}

    /** Read all values. This can be slow, like running dumpsys, so it must not run on the main thread. */
    @WorkerThread
    @NonNull
    static DeviceCheck.Inputs read(@NonNull Context context) {
        DeviceCheck.Inputs in = new DeviceCheck.Inputs();
        in.sdkInt = Build.VERSION.SDK_INT;
        in.packageName = context.getPackageName();

        if (in.sdkInt >= DeviceCheck.SDK_ANDROID_12) {
            try {
                in.phantomMonitor = toFlag(PhantomProcessUtils.getFeatureFlagMonitorPhantomProcsValueString(context));
            } catch (Exception | LinkageError e) {
                Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read the phantom process monitor flag", e);
            }
            try {
                // Only readable if the DUMP and PACKAGE_USAGE_STATS permissions were granted with adb.
                in.maxPhantomProcesses = PhantomProcessUtils.getActivityManagerMaxPhantomProcesses(context);
            } catch (Exception | LinkageError e) {
                Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read the phantom process limit", e);
            }
        }

        try {
            in.batteryUnrestricted = PermissionUtils.checkIfBatteryOptimizationsDisabled(context);
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read the battery optimization state", e);
        }

        in.wakeLockHeld = TermuxService.isWakeLockHeld();

        try {
            in.notificationsEnabled = PermissionUtils.checkNotificationsEnabled(context);
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read if notifications are enabled", e);
        }

        try {
            in.storageGranted = PermissionUtils.checkStoragePermission(context,
                PermissionUtils.isLegacyExternalStoragePossible(context));
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read the storage permission", e);
        }

        try {
            // The prefix does not exist before the bootstrap is installed, but is on the same file system.
            File prefix = new File(TermuxConstants.TERMUX_PREFIX_DIR_PATH);
            File path = prefix.isDirectory() ? prefix : new File(TermuxConstants.TERMUX_FILES_DIR_PATH);
            StatFs statFs = new StatFs(path.getAbsolutePath());
            in.freeBytes = statFs.getAvailableBytes();
            in.totalBytes = statFs.getTotalBytes();
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to read the free space", e);
        }

        return in;
    }

    @NonNull
    private static DeviceCheck.Flag toFlag(@NonNull FeatureFlagUtils.FeatureFlagValue value) {
        switch (value) {
            case TRUE: return DeviceCheck.Flag.ON;
            case FALSE: return DeviceCheck.Flag.OFF;
            case UNSUPPORTED: return DeviceCheck.Flag.UNSUPPORTED;
            default: return DeviceCheck.Flag.UNKNOWN;
        }
    }

}
