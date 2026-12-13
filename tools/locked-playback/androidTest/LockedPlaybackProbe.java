package com.example.grounding.feature.home;

import android.app.KeyguardManager;
import android.app.UiAutomation;
import android.graphics.Rect;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

/** Run only on a fresh, muted API 35 test emulator. Never sets, reads or enters a credential. */
@RunWith(AndroidJUnit4.class)
public final class LockedPlaybackProbe {
    private final UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
    private final KeyguardManager guard = InstrumentationRegistry.getInstrumentation()
            .getContext().getSystemService(KeyguardManager.class);
    private static final String PACKAGE = "com.example.grounding";
    private static final Pattern STATE = Pattern.compile(
            "state=(PLAYING|PAUSED)\\(\\d+\\), position=(\\d+).*?updated=(\\d+)");

    private String shell(String command) throws Exception {
        try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command));
             Scanner scanner = new Scanner(in).useDelimiter("\\A")) {
            return scanner.hasNext() ? scanner.next().trim() : "";
        }
    }

    private void assertLocked() {
        assertTrue("A secure lock is required", guard.isDeviceSecure());
        assertTrue("The user must still be locked", guard.isDeviceLocked());
        assertTrue("The lock screen must remain in place", guard.isKeyguardLocked());
    }

    private void assertSystemControlsOnly() throws Exception {
        long end = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < end) {
            assertLocked();
            String activities = shell("dumpsys activity activities");
            String remaining = activities.replace(PACKAGE + "/.app.service.LockedPlayActivity", "")
                    .replace(PACKAGE + "/" + PACKAGE + ".app.service.LockedPlayActivity", "");
            assertFalse("Protected activity opened", remaining.contains(PACKAGE + "/.")
                    || remaining.contains(PACKAGE + "/" + PACKAGE + "."));
            if (remaining.equals(activities)) return;
            SystemClock.sleep(120);
        }
        fail("Playback did not hand off to the system lock screen");
    }

    private void pressStartTile() throws Exception {
        shell("cmd statusbar expand-settings");
        pressControl("Start Cove");
        SystemClock.sleep(900);
        shell("cmd statusbar collapse");
    }

    private void pressControl(String label) throws Exception {
        // The progress indicator is animated and the entire system window may never go idle.
        SystemClock.sleep(450);
        Rect previous = new Rect();
        long end = SystemClock.elapsedRealtime() + 6000;
        while (SystemClock.elapsedRealtime() < end) {
            AccessibilityNodeInfo root = ui.getRootInActiveWindow();
            if (root != null) {
                for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(label)) {
                    if (!"com.android.systemui".contentEquals(String.valueOf(node.getPackageName()))
                            || !node.isVisibleToUser()) continue;
                    if (!label.contentEquals(String.valueOf(node.getContentDescription()))
                            && !label.contentEquals(String.valueOf(node.getText()))) continue;
                    while (node != null && !node.isClickable()) node = node.getParent();
                    if (node != null && node.isEnabled() && node.refresh()) {
                        // Exercise System UI's actual touch handling after the panel has settled.
                        Rect bounds = new Rect();
                        node.getBoundsInScreen(bounds);
                        if (bounds.isEmpty()) continue;
                        if (!bounds.equals(previous)) {
                            previous.set(bounds);
                            continue;
                        }
                        assertLocked();
                        shell("input tap " + bounds.centerX() + " " + bounds.centerY());
                        return;
                    }
                }
            }
            SystemClock.sleep(120);
        }
        fail(label + " unavailable on the lock screen");
    }

    private long[] state(String expected) throws Exception {
        long end = SystemClock.elapsedRealtime() + 7000;
        while (SystemClock.elapsedRealtime() < end) {
            String dump = shell("dumpsys media_session");
            int at = dump.indexOf("package=" + PACKAGE + "\n");
            if (at < 0 && expected.equals("ENDED")) {
                assertSystemControlsOnly();
                return new long[0];
            }
            if (at >= 0) {
                int boundary = dump.indexOf("queueTitle=", at);
                String session = dump.substring(at, boundary < 0 ? dump.length() : boundary);
                Matcher matcher = STATE.matcher(session);
                if (session.contains("active=true") && matcher.find() && expected.equals(matcher.group(1))) {
                    assertSystemControlsOnly();
                    assertTrue("Missing Stop", session.contains("Stop"));
                    return new long[]{Long.parseLong(matcher.group(2)), Long.parseLong(matcher.group(3))};
                }
            }
            SystemClock.sleep(120);
        }
        fail("Cove media session did not reach " + expected);
        return null;
    }

    @Test public void lockScreenPlayback() throws Exception {
        exercise(false);
    }

    @Test public void repeatedTileTap() throws Exception {
        exercise(true);
    }

    private void exercise(boolean repeat) throws Exception {
        assertEquals("Only use the disposable emulator", "1", shell("getprop ro.kernel.qemu"));
        assertEquals("CoveLockedQA", shell("getprop ro.boot.qemu.avd_name"));
        assertEquals("35", shell("getprop ro.build.version.sdk"));
        assertSystemControlsOnly();
        assertFalse(shell("cmd media_session list-sessions").contains(PACKAGE));
        pressStartTile();
        long[] initial = state("PLAYING");
        SystemClock.sleep(1500);
        if (repeat) {
            pressStartTile();
            assertArrayEquals("Second tap restarted playback", initial, state("PLAYING"));
        }
        pressControl("Pause");
        long[] paused = state("PAUSED");
        assertTrue("Playback never advanced", paused[0] > 0);
        SystemClock.sleep(1400);
        assertArrayEquals("Playback moved while paused", paused, state("PAUSED"));
        pressControl("Play");
        long[] resumed = state("PLAYING");
        assertEquals("Resume lost its place", paused[0], resumed[0]);
        SystemClock.sleep(1400);
        assertArrayEquals("Playback restarted on its own", resumed, state("PLAYING"));
        pressControl("Stop");
        state("ENDED");
        SystemClock.sleep(500);
        assertFalse(shell("cmd media_session list-sessions").contains(PACKAGE));
        assertLocked();
    }
}
