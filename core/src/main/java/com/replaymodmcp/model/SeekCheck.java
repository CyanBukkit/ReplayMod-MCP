package com.replaymodmcp.model;

/**
 * Replay packet timestamps land on nearby packet times, not always the exact
 * requested millisecond. A seek counts as reached when the replay clock is
 * within this tolerance of the requested time.
 */
public final class SeekCheck {
    public static final int TOLERANCE_MS = 100;

    private SeekCheck() {
    }

    public static boolean reached(long requestedMs, long actualMs) {
        return reached(requestedMs, actualMs, TOLERANCE_MS);
    }

    public static boolean reached(long requestedMs, long actualMs, int toleranceMs) {
        long delta = actualMs - requestedMs;
        if (delta < 0) {
            delta = -delta;
        }
        return delta <= toleranceMs;
    }

    public static String mismatchMessage(long requestedMs, long actualMs) {
        return "Seek did not reach time_ms " + requestedMs + "; current_time_ms is " + actualMs + ".";
    }
}
