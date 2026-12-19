package com.doin.app.screentime;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reduces ordered usage events to time per package. A split-screen interval belongs
 * to the most recently resumed activity, so elapsed time can never count twice.
 * Events before midnight reconstruct state but do not contribute duration.
 */
final class ScreenTimeTimeline {
    enum Change { RESUME, PAUSE, SCREEN_ON, SCREEN_OFF, LOCK, UNLOCK, RESET }

    private final long end;
    private long cursor;
    private boolean interactive = true;
    private boolean locked;
    private final Map<String, Long> totals = new HashMap<>();
    private final LinkedHashMap<String, String> resumed = new LinkedHashMap<>();
    private String foreground;

    ScreenTimeTimeline(long start, long end) {
        if (end < start) throw new IllegalArgumentException("Inverted day range");
        this.end = end;
        cursor = start;
    }

    void accept(long at, Change change, String pkg, String activity) {
        if (at >= end) return;
        advance(at);
        switch (change) {
            case RESUME:
            case PAUSE:
                if (pkg == null || pkg.isEmpty()) return;
                String key = pkg + "/" + (activity == null ? "" : activity);
                if (change == Change.RESUME) {
                    resumed.remove(key);
                    resumed.put(key, pkg);
                    foreground = pkg;
                } else {
                    if (activity == null || activity.isEmpty()) {
                        resumed.values().removeIf(pkg::equals);
                    } else {
                        resumed.remove(key);
                    }
                    foreground = null;
                    for (String open : resumed.values()) foreground = open;
                }
                break;
            case SCREEN_ON:
                interactive = true;
                break;
            case SCREEN_OFF:
                interactive = false;
                break;
            case LOCK:
                locked = true;
                break;
            case UNLOCK:
                locked = false;
                interactive = true;
                break;
            case RESET:
                resumed.clear();
                foreground = null;
                interactive = true;
                locked = false;
                break;
        }
    }

    private void advance(long at) {
        if (at <= cursor) return;
        if (interactive && !locked && foreground != null &&
                !"com.android.systemui".equals(foreground) && !"android".equals(foreground)) {
            totals.merge(foreground, at - cursor, Long::sum);
        }
        cursor = at;
    }

    Map<String, Long> finish() {
        advance(end);
        return new HashMap<>(totals);
    }
}
