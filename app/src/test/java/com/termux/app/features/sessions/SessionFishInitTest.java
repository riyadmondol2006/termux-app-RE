package com.termux.app.features.sessions;

import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Checks the fish init script as text, since fish is usually not installed where the tests run.
 * fish 4.0 and later mark the prompt and the output of commands themselves.
 */
public class SessionFishInitTest {

    @Test
    public void testPromptMarksOnlyForFishBefore4() throws Exception {
        String script;
        try (InputStream in = new FileInputStream("src/main/res/raw/feature_sessions_init_fish")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            script = new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
        Assert.assertTrue(script.contains("if set -q TERMUX_RE_PROMPT_MARKS; and not set -q __termux_re_prompt_marks\n" +
            "    and test (string match -r -- '^[0-9]+' $version) -lt 4\n"));
        Assert.assertTrue(script.contains("--on-event fish_prompt\n        printf '\\e]133;A\\a'\n"));
        Assert.assertTrue(script.contains("--on-event fish_preexec\n        printf '\\e]133;C\\a'\n"));
        Assert.assertTrue(script.contains("--on-event fish_postexec\n        printf '\\e]133;D;%s\\a' $status\n"));
        // Not passed to the programs started in the session.
        Assert.assertTrue(script.contains("set -e TERMUX_RE_PROMPT_MARKS\n"));
    }

}
