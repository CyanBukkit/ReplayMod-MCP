package com.replaymodmcp.model;

public final class CameraPose {
    public double x;
    public double y;
    public double z;
    public float yaw;
    public float pitch;
    public float roll;
    public float fov;

    public CameraPose() {}

    public CameraPose(double x, double y, double z, float yaw, float pitch, float roll, float fov) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.roll = roll;
        this.fov = fov;
    }
}
