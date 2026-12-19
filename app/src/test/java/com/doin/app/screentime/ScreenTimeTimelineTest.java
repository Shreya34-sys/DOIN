package com.doin.app.screentime;

import java.util.Map;
import java.util.Random;

import static com.doin.app.screentime.ScreenTimeTimeline.Change.*;

public class ScreenTimeTimelineTest {
    private static void check(Map<String, Long> actual, Map<String, Long> expected) {
        if (!actual.equals(expected)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    @org.junit.Test public void emptyAndMissingPackage() {
        ScreenTimeTimeline t = new ScreenTimeTimeline(0, 20);
        t.accept(1, RESUME, null, "A");
        t.accept(4, PAUSE, "news", "N");
        check(t.finish(), Map.of());
    }

    @org.junit.Test public void midnightClipsAndOngoingSessionEndsAtNow() {
        ScreenTimeTimeline t = new ScreenTimeTimeline(100, 160);
        t.accept(10, RESUME, "music", "M");
        t.accept(80, PAUSE, "music", "M");
        t.accept(90, RESUME, "maps", "A");
        t.accept(115, PAUSE, "maps", "A");
        t.accept(120, RESUME, "notes", "N");
        t.accept(180, RESUME, "ignored", "I");
        check(t.finish(), Map.of("maps", 15L, "notes", 40L));
        check(t.finish(), Map.of("maps", 15L, "notes", 40L));
    }

    @org.junit.Test public void lockedPhoneAndAmbientDisplayAreExcluded() {
        ScreenTimeTimeline t = new ScreenTimeTimeline(0, 90);
        t.accept(0, RESUME, "reader", "A");
        t.accept(10, SCREEN_OFF, null, null);
        t.accept(12, LOCK, null, null);
        t.accept(40, SCREEN_ON, null, null);
        t.accept(60, UNLOCK, null, null);
        t.accept(70, SCREEN_OFF, null, null);
        check(t.finish(), Map.of("reader", 20L));
    }

    @org.junit.Test public void splitScreenAndRepeatedEventsDoNotDoubleCount() {
        ScreenTimeTimeline t = new ScreenTimeTimeline(0, 100);
        t.accept(0, RESUME, "chat", "A");
        t.accept(2, RESUME, "chat", "A");
        t.accept(20, RESUME, "editor", "E");
        t.accept(60, PAUSE, "editor", "E");
        t.accept(61, PAUSE, "editor", "E");
        t.accept(75, RESUME, "chat", "B");
        t.accept(80, PAUSE, "chat", "A");
        t.accept(90, PAUSE, "chat", null);
        check(t.finish(), Map.of("chat", 50L, "editor", 40L));
    }

    @org.junit.Test public void rebootAndSystemOverlays() {
        ScreenTimeTimeline t = new ScreenTimeTimeline(0, 100);
        t.accept(0, RESUME, "study", "A");
        t.accept(10, RESUME, "com.android.systemui", "B");
        t.accept(30, PAUSE, "com.android.systemui", "B");
        t.accept(35, RESET, null, null);
        t.accept(80, RESET, null, null);
        t.accept(95, RESUME, "study", "A");
        check(t.finish(), Map.of("study", 20L));
    }

    @org.junit.Test public void noAssumptionThatDaysAre24HoursLong() {
        for (long hours : new long[] {23, 24, 25}) {
            long span = hours * 3600000L;
            ScreenTimeTimeline t = new ScreenTimeTimeline(1000, 1000 + span);
            t.accept(500, RESUME, "clock", "A");
            check(t.finish(), Map.of("clock", span));
        }
    }

    @org.junit.Test public void randomizedDaysStayWithinElapsedTime() {
        Random random = new Random(31);
        for (int run = 0; run < 1000; run++) {
            ScreenTimeTimeline t = new ScreenTimeTimeline(100, 900);
            for (int ms = 0; ms < 950; ms += 10) {
                int id = random.nextInt(4);
                ScreenTimeTimeline.Change[] changes = ScreenTimeTimeline.Change.values();
                t.accept(ms, changes[random.nextInt(changes.length)], "app" + id, "page" + id);
            }
            long sum = 0;
            for (long time : t.finish().values()) {
                if (time <= 0) throw new AssertionError("Non-positive interval");
                sum += time;
            }
            if (sum > 800) throw new AssertionError("Overlapping time");
        }
    }
}
