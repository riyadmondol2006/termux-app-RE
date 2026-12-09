package com.termux.app.features.system.doctor;

import android.content.Context;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;

import com.termux.R;
import com.termux.shared.logger.Logger;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;

import java.nio.charset.StandardCharsets;

/**
 * Adds a line after {@code [Process completed (signal 9) - press Enter]} that points to Device
 * check, when the shell of a session was killed by something other than the app, which on Android
 * 12+ is usually the phantom process killer.
 */
public final class KillHint {

    private static final String LOG_TAG = "KillHint";

    private KillHint() {}

    /**
     * Add the line to the terminal of {@code session} if it was killed with SIGKILL by something
     * other than the app. Call it when the session has finished, on the main thread, which also
     * changes the terminal. The session stays as it is otherwise, so pressing Enter still closes it.
     */
    @MainThread
    public static void appendIfKilled(@NonNull Context context, @NonNull TerminalSession session) {
        try {
            if (session.isRunning() ||
                !DeviceCheck.shouldShowKillHint(session.getExitStatus(), session.isFinishRequested()))
                return;
            TerminalEmulator emulator = session.getEmulator();
            if (emulator == null) return;

            byte[] bytes = ("\r\n" + context.getString(R.string.feature_device_check_kill_hint))
                .getBytes(StandardCharsets.UTF_8);
            emulator.append(bytes, bytes.length);
            session.notifyScreenUpdate();
        } catch (Exception e) {
            // Never break finishing a session for a hint.
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to add the kill hint", e);
        }
    }

}
