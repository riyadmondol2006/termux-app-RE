package com.termux.app.features.sessions;

import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Runs the zsh init scripts with the zsh of the computer the tests run on, like a session started
 * with the shell integration: zsh started with the environment of {@link SessionLaunchPlan}.
 * Skipped if zsh is not installed.
 */
public class SessionZshInitTest {

    @Rule public TemporaryFolder mTemporaryFolder = new TemporaryFolder();

    private File mHome;
    private File mShellDir;

    @Before
    public void setUp() throws Exception {
        Assume.assumeTrue("zsh is not installed", isZshInstalled());
        File root = mTemporaryFolder.getRoot();
        mHome = new File(root, "home");
        mShellDir = new File(root, "shell");
        Assert.assertTrue(mHome.mkdirs() && new File(mShellDir, "zsh").mkdirs());
        write(new File(mShellDir, "zsh/.zshenv"), expand("src/main/res/raw/feature_sessions_zshenv"));
        write(new File(mShellDir, "init.zsh"), expand("src/main/res/raw/feature_sessions_init_zsh"));
    }

    @Test
    public void testPromptMarks() throws Exception {
        // A prompt, a precmd function that changes the exit status and other hook functions of the user.
        write(new File(mHome, ".zshrc"), "PROMPT='custom> '\n" +
            "precmd() { return 7 }\n" +
            "user_precmd() { : }\n" +
            "user_preexec() { : }\n" +
            "precmd_functions+=(user_precmd)\n" +
            "preexec_functions+=(user_preexec)\n");

        String output = runSession("print -r -- \"prompt=$PROMPT precmd=${(j:,:)precmd_functions}" +
                " preexec=${(j:,:)preexec_functions} exported=$(env | grep -c -E '^TERMUX_RE_')\"\n" +
            "true\n" +
            "\n" +
            "false\n");

        // The prompt and the hook functions of the user are kept, and nothing is exported.
        assertContains(output, "prompt=custom>  precmd=__termux_re_precmd,user_precmd,__termux_re_prompt_start" +
            " preexec=user_preexec,__termux_re_preexec exported=0\n");
        // The first prompt is marked, the output of each command starts after it was entered.
        Assert.assertTrue(output, output.startsWith("\033]133;A\007\033]133;C\007prompt="));
        // The exit status is the one of the command, not of the precmd function of the user.
        assertContains(output, "\033]133;C\007\033]133;D;0\007\033]133;A\007");
        assertContains(output, "\033]133;C\007\033]133;D;1\007\033]133;A\007");
        // Five prompts and four commands with exit, three of which finished. The empty line is not a command.
        Assert.assertEquals(5, count(output, "\033]133;A\007"));
        Assert.assertEquals(4, count(output, "\033]133;C\007"));
        Assert.assertEquals(3, count(output, "\033]133;D;"));
        Assert.assertFalse(output.contains("\033]777;"));
    }

    @Test
    public void testNotificationsWithoutPromptMarks() throws Exception {
        write(new File(mHome, ".zshrc"), "");
        String output = runSession("true\n", false);
        assertContains(output, "\033]777;notify;Command finished;true · 0s\007");
        Assert.assertFalse(output.contains("\033]133;"));
    }

    private String runSession(String commands) throws Exception {
        return runSession(commands, true);
    }

    /** Run {@code commands} in a session and get what it wrote to stdout. */
    private String runSession(String commands, boolean promptMarks) throws Exception {
        File stdout = new File(mTemporaryFolder.getRoot(), "stdout");
        ProcessBuilder builder = new ProcessBuilder("zsh", "-i").directory(mHome)
            .redirectOutput(stdout).redirectError(new File(mTemporaryFolder.getRoot(), "stderr"));
        Map<String, String> environment = builder.environment();
        String path = environment.get("PATH");
        environment.clear();
        environment.put("PATH", path != null ? path : "/usr/bin:/bin");
        environment.put("HOME", mHome.getPath());
        environment.put("TERM", "dumb");
        environment.putAll(SessionLaunchPlan.create(new SessionLaunchPlan.Paths("/unused", mShellDir.getPath()),
            "/bin/zsh", true, Collections.emptyList(), promptMarks ? 0 : 1, promptMarks, null).environment);
        // Notify about all commands.
        if (!promptMarks) environment.put(SessionLaunchPlan.ENV_NOTIFY_AFTER, "0");

        Process process = builder.start();
        try (OutputStream in = process.getOutputStream()) {
            in.write((commands + "exit\n").getBytes(StandardCharsets.UTF_8));
        }
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroy();
            Assert.fail("zsh did not exit");
        }
        return read(stdout);
    }

    private String expand(String path) throws IOException {
        return SessionStartup.expandShellFile(read(new File(path)), mShellDir.getPath(), "/unused");
    }

    private static boolean isZshInstalled() {
        try {
            Process process = new ProcessBuilder("zsh", "-c", "exit 0").redirectErrorStream(true).start();
            return process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static int count(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) count++;
        return count;
    }

    private static void assertContains(String text, String expected) {
        Assert.assertTrue("Expected \"" + expected + "\" in:\n" + text, text.contains(expected));
    }

    private static void write(File file, String text) throws IOException {
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

}
