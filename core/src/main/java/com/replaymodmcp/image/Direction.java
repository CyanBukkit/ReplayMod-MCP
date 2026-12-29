package com.replaymodmcp.image;

/**
 * Minecraft yaw/pitch for the six cubemap faces plus the live camera view.
 * Yaw 0 looks toward +Z (south). Positive pitch looks down.
 */
public enum Direction {
    UP("UP", "上", 0f, -90f),
    NORTH("NORTH", "北", 180f, 0f),
    DOWN("DOWN", "下", 0f, 90f),
    WEST("WEST", "西", 90f, 0f),
    SOUTH("SOUTH", "南", 0f, 0f),
    EAST("EAST", "东", -90f, 0f),
    CURRENT("CURRENT", "当前", Float.NaN, Float.NaN);

    public final String id;
    public final String zh;
    public final float yaw;
    public final float pitch;

    Direction(String id, String zh, float yaw, float pitch) {
        this.id = id;
        this.zh = zh;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public String label() {
        if (this == CURRENT) {
            return "CURRENT 当前视角";
        }
        return id + " " + zh + " yaw=" + trim(yaw) + " pitch=" + trim(pitch);
    }

    private static String trim(float value) {
        if (value == (int) value) {
            return Integer.toString((int) value);
        }
        return Float.toString(value);
    }
}
