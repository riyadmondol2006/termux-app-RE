package com.termux.app.terminal;

import android.app.Service;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.app.TermuxService;
import com.termux.app.features.system.doctor.KillHint;
import com.termux.app.features.sessions.SessionNotifications;
import com.termux.app.features.sessions.SessionPersistence;
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession;
import com.termux.shared.termux.terminal.TermuxTerminalSessionClientBase;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;

/** The {@link TerminalSessionClient} implementation that may require a {@link Service} for its interface methods. */
public class TermuxTerminalSessionServiceClient extends TermuxTerminalSessionClientBase {

    private static final String LOG_TAG = "TermuxTerminalSessionServiceClient";

    private final TermuxService mService;

    public TermuxTerminalSessionServiceClient(TermuxService service) {
        this.mService = service;
    }

    @Override
    public void setTerminalShellPid(@NonNull TerminalSession terminalSession, int pid) {
        TermuxSession termuxSession = mService.getTermuxSessionForTerminalSession(terminalSession);
        if (termuxSession != null)
            termuxSession.getExecutionCommand().mPid = pid;

        SessionPersistence.onSessionStarted(mService, terminalSession);
    }

    @Override
    public void onSessionFinished(@NonNull TerminalSession finishedSession) {
        // The activity is not bound, so the line is shown when the user comes back to the session.
        KillHint.appendIfKilled(mService, finishedSession);
    }

    @Override
    public void onTerminalNotification(@NonNull TerminalSession session, @Nullable String title, @NonNull String body) {
        // The activity is not bound, so the session is not in view.
        SessionNotifications.onTerminalNotification(mService, session, title, body, false);
    }

}
