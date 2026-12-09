package com.termux.app.features.system.doctor;

import static com.termux.app.features.system.doctor.DeviceCheck.ADB_DISABLE_DEVICE_CONFIG_SYNC;
import static com.termux.app.features.system.doctor.DeviceCheck.ADB_DISABLE_PHANTOM_MONITOR;
import static com.termux.app.features.system.doctor.DeviceCheck.ADB_RAISE_MAX_PHANTOM_PROCESSES;

import com.termux.app.features.system.doctor.DeviceCheck.Action;
import com.termux.app.features.system.doctor.DeviceCheck.Check;
import com.termux.app.features.system.doctor.DeviceCheck.Finding;
import com.termux.app.features.system.doctor.DeviceCheck.Flag;
import com.termux.app.features.system.doctor.DeviceCheck.Inputs;
import com.termux.app.features.system.doctor.DeviceCheck.Result;
import com.termux.app.features.system.doctor.DeviceCheck.Status;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class DeviceCheckTest {

    private static final String PACKAGE = "com.termux.re";
    private static final long MIB = 1024L * 1024;

    /** Inputs of a device without problems. */
    private static Inputs healthy(int sdkInt) {
        Inputs in = new Inputs();
        in.sdkInt = sdkInt;
        in.packageName = PACKAGE;
        in.phantomMonitor = Flag.OFF;
        in.batteryUnrestricted = true;
        in.wakeLockHeld = true;
        in.notificationsEnabled = true;
        in.storageGranted = true;
        in.freeBytes = 4096 * MIB;
        in.totalBytes = 65536 * MIB;
        return in;
    }

    private static Result find(List<Result> results, Check check) {
        for (Result result : results)
            if (result.check == check) return result;
        throw new AssertionError("No result for " + check);
    }

    private static void assertResult(Result result, Status status, Finding finding, Action action,
                                     List<String> adbCommands, List<String> shellCommands) {
        String message = result.toString();
        Assert.assertEquals(message, status, result.status);
        Assert.assertEquals(message, finding, result.finding);
        Assert.assertEquals(message, action, result.action);
        Assert.assertEquals(message, adbCommands, result.adbCommands);
        Assert.assertEquals(message, shellCommands, result.shellCommands);
    }

    @Test
    public void testHealthyDeviceHasNoProblems() {
        for (int sdk : new int[]{24, 30, 31, 32, 33, 34, 35, 37}) {
            List<Result> results = DeviceCheck.run(healthy(sdk));
            Assert.assertEquals(Check.values().length, results.size());
            Assert.assertEquals("API " + sdk, results.size(), DeviceCheck.count(results, Status.OK));
            for (Result result : results)
                Assert.assertFalse(result.toString(), result.status != Status.OK && result.hasFix());
        }
    }

    @Test
    public void testResultsAreInDisplayOrder() {
        List<Result> results = DeviceCheck.run(healthy(35));
        for (int i = 0; i < results.size(); i++)
            Assert.assertEquals(Check.values()[i], results.get(i).check);
    }

    /** One row of the phantom process table: the inputs and the expected result. */
    private static final class PhantomCase {
        final int sdk; final Flag flag; final Integer limit;
        final Status status; final Finding finding; final long amount; final Action action; final List<String> adb;

        PhantomCase(int sdk, Flag flag, Integer limit, Status status, Finding finding, long amount, Action action, String... adb) {
            this.sdk = sdk; this.flag = flag; this.limit = limit;
            this.status = status; this.finding = finding; this.amount = amount; this.action = action;
            this.adb = Arrays.asList(adb);
        }
    }

    @Test
    public void testPhantomProcessTable() {
        Action dev = Action.OPEN_DEVELOPER_OPTIONS;
        String flagOff = ADB_DISABLE_PHANTOM_MONITOR, sync = ADB_DISABLE_DEVICE_CONFIG_SYNC, raise = ADB_RAISE_MAX_PHANTOM_PROCESSES;
        PhantomCase[] cases = {
            // Android 11 and older do not have it, whatever the other values are.
            new PhantomCase(30, Flag.UNKNOWN, null, Status.OK, Finding.PHANTOM_NOT_APPLICABLE, -1, null),
            new PhantomCase(24, Flag.ON, 32, Status.OK, Finding.PHANTOM_NOT_APPLICABLE, -1, null),

            // Turned off with the flag.
            new PhantomCase(32, Flag.OFF, null, Status.OK, Finding.PHANTOM_OFF, -1, null),
            new PhantomCase(35, Flag.OFF, 32, Status.OK, Finding.PHANTOM_OFF, -1, null),

            // A raised limit, read with the DUMP permission.
            new PhantomCase(31, Flag.UNSUPPORTED, 2147483647, Status.OK, Finding.PHANTOM_LIMIT_RAISED, 2147483647, null),
            new PhantomCase(35, Flag.ON, 64, Status.OK, Finding.PHANTOM_LIMIT_RAISED, 64, null),

            // The default limit, read with the DUMP permission.
            new PhantomCase(31, Flag.UNSUPPORTED, 32, Status.PROBLEM, Finding.PHANTOM_LIMIT, 32, null, sync, raise),
            new PhantomCase(33, Flag.ON, 32, Status.PROBLEM, Finding.PHANTOM_LIMIT, 32, null, flagOff, sync, raise),
            new PhantomCase(35, Flag.ON, 16, Status.PROBLEM, Finding.PHANTOM_LIMIT, 16, dev, flagOff),

            // On, and the limit is not readable, which is the usual case.
            new PhantomCase(31, Flag.UNSUPPORTED, null, Status.PROBLEM, Finding.PHANTOM_ON, 32, null, sync, raise),
            new PhantomCase(32, Flag.ON, null, Status.PROBLEM, Finding.PHANTOM_ON, 32, null, flagOff, sync, raise),
            new PhantomCase(33, Flag.UNSUPPORTED, null, Status.PROBLEM, Finding.PHANTOM_ON, 32, null, sync, raise),
            new PhantomCase(34, Flag.ON, null, Status.PROBLEM, Finding.PHANTOM_ON, 32, dev, flagOff),
            new PhantomCase(37, Flag.ON, null, Status.PROBLEM, Finding.PHANTOM_ON, 32, dev, flagOff),
            // A device maker removed the flag on Android 14+: only the limit can be raised.
            new PhantomCase(35, Flag.UNSUPPORTED, null, Status.PROBLEM, Finding.PHANTOM_ON, 32, dev, sync, raise),

            // Nothing could be read: unknown, with the fixes in case it is on.
            new PhantomCase(31, Flag.UNKNOWN, null, Status.UNKNOWN, Finding.PHANTOM_UNKNOWN, -1, null, sync, raise),
            new PhantomCase(33, Flag.UNKNOWN, null, Status.UNKNOWN, Finding.PHANTOM_UNKNOWN, -1, null, flagOff, sync, raise),
            new PhantomCase(35, Flag.UNKNOWN, null, Status.UNKNOWN, Finding.PHANTOM_UNKNOWN, -1, dev, flagOff),
        };

        for (PhantomCase c : cases) {
            Inputs in = healthy(c.sdk);
            in.phantomMonitor = c.flag;
            in.maxPhantomProcesses = c.limit;
            Result result = find(DeviceCheck.run(in), Check.PHANTOM_PROCESSES);
            String message = "API " + c.sdk + ", flag " + c.flag + ", limit " + c.limit + ": " + result;
            Assert.assertEquals(message, c.status, result.status);
            Assert.assertEquals(message, c.finding, result.finding);
            Assert.assertEquals(message, c.amount, result.amount);
            Assert.assertEquals(message, c.action, result.action);
            Assert.assertEquals(message, c.adb, result.adbCommands);
            Assert.assertTrue(message, result.shellCommands.isEmpty());
            // Every problem has a fix.
            if (c.status != Status.OK) Assert.assertTrue(message, result.hasFix());
        }
    }

    @Test
    public void testBatteryOptimization() {
        Inputs in = healthy(35);
        assertResult(find(DeviceCheck.run(in), Check.BATTERY_OPTIMIZATION),
            Status.OK, Finding.BATTERY_UNRESTRICTED, null, Collections.emptyList(), Collections.emptyList());

        in.batteryUnrestricted = false;
        assertResult(find(DeviceCheck.run(in), Check.BATTERY_OPTIMIZATION),
            Status.PROBLEM, Finding.BATTERY_OPTIMIZED, Action.OPEN_BATTERY_SETTINGS,
            Collections.singletonList("adb shell dumpsys deviceidle whitelist +" + PACKAGE), Collections.emptyList());

        in.batteryUnrestricted = null;
        assertResult(find(DeviceCheck.run(in), Check.BATTERY_OPTIMIZATION),
            Status.UNKNOWN, Finding.BATTERY_UNKNOWN, Action.OPEN_BATTERY_SETTINGS, Collections.emptyList(), Collections.emptyList());
    }

    @Test
    public void testWakeLockIsOptional() {
        Inputs in = healthy(35);
        assertResult(find(DeviceCheck.run(in), Check.WAKE_LOCK),
            Status.OK, Finding.WAKE_LOCK_HELD, null, Collections.emptyList(), Collections.emptyList());

        in.wakeLockHeld = false;
        List<Result> results = DeviceCheck.run(in);
        assertResult(find(results, Check.WAKE_LOCK),
            Status.INFO, Finding.WAKE_LOCK_NOT_HELD, Action.ACQUIRE_WAKE_LOCK, Collections.emptyList(), Collections.emptyList());
        // Not counted as a problem.
        Assert.assertEquals(0, DeviceCheck.count(results, Status.PROBLEM));
    }

    @Test
    public void testNotifications() {
        Inputs in = healthy(33);
        assertResult(find(DeviceCheck.run(in), Check.NOTIFICATIONS),
            Status.OK, Finding.NOTIFICATIONS_ON, null, Collections.emptyList(), Collections.emptyList());

        in.notificationsEnabled = false;
        assertResult(find(DeviceCheck.run(in), Check.NOTIFICATIONS),
            Status.PROBLEM, Finding.NOTIFICATIONS_OFF, Action.OPEN_NOTIFICATION_SETTINGS, Collections.emptyList(), Collections.emptyList());

        in.notificationsEnabled = null;
        assertResult(find(DeviceCheck.run(in), Check.NOTIFICATIONS),
            Status.UNKNOWN, Finding.NOTIFICATIONS_UNKNOWN, Action.OPEN_NOTIFICATION_SETTINGS, Collections.emptyList(), Collections.emptyList());
    }

    @Test
    public void testStorage() {
        Inputs in = healthy(29);
        assertResult(find(DeviceCheck.run(in), Check.STORAGE),
            Status.OK, Finding.STORAGE_GRANTED, null, Collections.emptyList(), Collections.emptyList());

        in.storageGranted = false;
        assertResult(find(DeviceCheck.run(in), Check.STORAGE),
            Status.PROBLEM, Finding.STORAGE_NOT_GRANTED, Action.GRANT_STORAGE, Collections.emptyList(),
            Collections.singletonList(DeviceCheck.SHELL_SETUP_STORAGE));

        in.storageGranted = null;
        assertResult(find(DeviceCheck.run(in), Check.STORAGE),
            Status.UNKNOWN, Finding.STORAGE_UNKNOWN, Action.GRANT_STORAGE, Collections.emptyList(),
            Collections.singletonList(DeviceCheck.SHELL_SETUP_STORAGE));
    }

    @Test
    public void testFreeSpace() {
        Inputs in = healthy(35);
        Result result = find(DeviceCheck.run(in), Check.FREE_SPACE);
        assertResult(result, Status.OK, Finding.FREE_SPACE_OK, null, Collections.emptyList(), Collections.emptyList());
        Assert.assertEquals(4096 * MIB, result.amount);
        Assert.assertEquals(65536 * MIB, result.total);

        // The threshold itself is enough.
        in.freeBytes = DeviceCheck.LOW_FREE_SPACE_BYTES;
        Assert.assertEquals(Status.OK, find(DeviceCheck.run(in), Check.FREE_SPACE).status);

        in.freeBytes = DeviceCheck.LOW_FREE_SPACE_BYTES - 1;
        result = find(DeviceCheck.run(in), Check.FREE_SPACE);
        assertResult(result, Status.PROBLEM, Finding.FREE_SPACE_LOW, Action.OPEN_STORAGE_SETTINGS,
            Collections.emptyList(), Collections.singletonList(DeviceCheck.SHELL_CLEAN_PACKAGES));
        Assert.assertEquals(DeviceCheck.LOW_FREE_SPACE_BYTES - 1, result.amount);

        in.freeBytes = 0;
        Assert.assertEquals(Status.PROBLEM, find(DeviceCheck.run(in), Check.FREE_SPACE).status);

        in.freeBytes = -1;
        assertResult(find(DeviceCheck.run(in), Check.FREE_SPACE),
            Status.UNKNOWN, Finding.FREE_SPACE_UNKNOWN, Action.OPEN_STORAGE_SETTINGS, Collections.emptyList(), Collections.emptyList());
    }

    @Test
    public void testNothingReadable() {
        Inputs in = new Inputs();
        in.sdkInt = 35;
        in.packageName = PACKAGE;
        List<Result> results = DeviceCheck.run(in);
        // The wake lock is always known, and is optional.
        Assert.assertEquals(Status.INFO, find(results, Check.WAKE_LOCK).status);
        Assert.assertEquals(results.size() - 1, DeviceCheck.count(results, Status.UNKNOWN));
        for (Result result : results)
            Assert.assertTrue(result.toString(), result.hasFix());
    }

    @Test
    public void testCount() {
        Inputs in = healthy(35);
        in.phantomMonitor = Flag.ON;
        in.batteryUnrestricted = false;
        in.notificationsEnabled = null;
        in.wakeLockHeld = false;
        List<Result> results = DeviceCheck.run(in);
        Assert.assertEquals(2, DeviceCheck.count(results, Status.PROBLEM));
        Assert.assertEquals(1, DeviceCheck.count(results, Status.UNKNOWN));
        Assert.assertEquals(1, DeviceCheck.count(results, Status.INFO));
        Assert.assertEquals(2, DeviceCheck.count(results, Status.OK));
    }

    @Test
    public void testStatusTags() {
        Assert.assertEquals("[ok]", Status.OK.getTag());
        Assert.assertEquals("[!!]", Status.PROBLEM.getTag());
        Assert.assertEquals("[??]", Status.UNKNOWN.getTag());
        Assert.assertEquals("[--]", Status.INFO.getTag());
        // All tags have the same width, so the text below them lines up.
        for (Status status : Status.values())
            Assert.assertEquals(Status.OK.getTag().length(), status.getTag().length());
    }

    @Test
    public void testKillHintOnlyForSignal9NotSentByTheApp() {
        // Killed with SIGKILL by something else than the app, like Android.
        Assert.assertTrue(DeviceCheck.shouldShowKillHint(-9, false));
        // Killed by the app, like closing the session or Kill process.
        Assert.assertFalse(DeviceCheck.shouldShowKillHint(-9, true));

        // Normal exits are unchanged.
        for (int exitStatus : new int[]{0, 1, 2, 127, 130})
            Assert.assertFalse("exit " + exitStatus, DeviceCheck.shouldShowKillHint(exitStatus, false));
        // Exit code 137 is a shell that exited by itself after a program it ran was killed, not a killed shell.
        Assert.assertFalse(DeviceCheck.shouldShowKillHint(137, false));
        Assert.assertFalse(DeviceCheck.shouldShowKillHint(9, false));
        // Other signals are unchanged.
        for (int signal : new int[]{1, 2, 3, 6, 11, 13, 15})
            Assert.assertFalse("signal " + signal, DeviceCheck.shouldShowKillHint(-signal, false));
    }

}
