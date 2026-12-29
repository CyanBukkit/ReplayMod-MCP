package com.replaymodmcp.model;

/**
 * One camera keyframe on the ReplayMod simple-pathing timeline.
 * Time is milliseconds on the replay timeline, matching ReplayMod's SPTimeline.
 */
public final class CameraKeyframe {
    public long timeMs;
    public double x;
    public double y;
    public double z;
    public float yaw;
    public float pitch;
    public float roll;
    /** Optional. ReplayMod's camera path does not store FOV; the addon keeps it as a sidecar value. */
    public Float fov;
    /** Optional recording timestamp used when a matching time keyframe is written. Defaults to timeMs. */
    public Integer timestampMs;
    public boolean spectator;

    public CameraKeyframe() {}

    public CameraKeyframe(long timeMs, double x, double y, double z, float yaw, float pitch, float roll, Float fov) {
        this.timeMs = timeMs;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
        this.fov = fov;
    }

    public CameraKeyframe copy() {
        CameraKeyframe copy = new CameraKeyframe(timeMs, x, y, z, yaw, pitch, roll, fov);
        copy.spectator = spectator;
        copy.timestampMs = timestampMs;
        return copy;
    }
}
