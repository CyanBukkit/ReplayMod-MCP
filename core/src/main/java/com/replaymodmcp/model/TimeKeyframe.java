package com.replaymodmcp.model;

/**
 * One ReplayMod time keyframe on the green hourglass track.
 *
 * <p>{@code timeMs} is the keyframe position on the camera-path / video timeline.
 * {@code timestampMs} is the recording timestamp that should be shown at that path time.
 * These are different clocks: a path can linger, skip, or slow down relative to the recording.
 */
public final class TimeKeyframe {
    public long timeMs;
    public int timestampMs;

    public TimeKeyframe() {}

    public TimeKeyframe(long timeMs, int timestampMs) {
        this.timeMs = timeMs;
        this.timestampMs = timestampMs;
    }

    public TimeKeyframe copy() {
        return new TimeKeyframe(timeMs, timestampMs);
    }
}
