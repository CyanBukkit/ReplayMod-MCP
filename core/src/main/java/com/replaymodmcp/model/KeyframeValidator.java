package com.replaymodmcp.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class KeyframeValidator {
    public static final double MAX_ABS_COORD = 3.0e7;
    public static final float MIN_FOV = 30f;
    public static final float MAX_FOV = 110f;

    private KeyframeValidator() {}

    public static List<String> validate(CameraKeyframe keyframe, Integer durationMs) {
        List<String> errors = new ArrayList<String>();
        if (keyframe == null) {
            errors.add("keyframe is required");
            return errors;
        }
        if (keyframe.timeMs < 0) {
            errors.add("time_ms must be >= 0");
        }
        if (durationMs != null && durationMs.intValue() > 0 && keyframe.timeMs > durationMs.intValue()) {
            errors.add("time_ms " + keyframe.timeMs + " is past replay duration " + durationMs);
        }
        checkCoord("x", keyframe.x, errors);
        checkCoord("y", keyframe.y, errors);
        checkCoord("z", keyframe.z, errors);
        checkAngle("yaw", keyframe.yaw, errors);
        checkAngle("pitch", keyframe.pitch, errors);
        checkAngle("roll", keyframe.roll, errors);
        if (keyframe.fov != null) {
            float fov = keyframe.fov.floatValue();
            if (Float.isNaN(fov) || Float.isInfinite(fov)) {
                errors.add("fov must be a finite number");
            } else if (fov < MIN_FOV || fov > MAX_FOV) {
                errors.add("fov must be between " + MIN_FOV + " and " + MAX_FOV);
            }
        }
        return errors;
    }

    public static List<String> validatePath(List<CameraKeyframe> keyframes, Integer durationMs) {
        List<String> errors = new ArrayList<String>();
        if (keyframes == null || keyframes.isEmpty()) {
            errors.add("camera path must contain at least one keyframe");
            return errors;
        }
        Set<Long> times = new HashSet<Long>();
        for (int i = 0; i < keyframes.size(); i++) {
            CameraKeyframe keyframe = keyframes.get(i);
            List<String> one = validate(keyframe, durationMs);
            for (String error : one) {
                errors.add("keyframes[" + i + "]: " + error);
            }
            if (keyframe != null && !times.add(Long.valueOf(keyframe.timeMs))) {
                errors.add("duplicate time_ms " + keyframe.timeMs);
            }
        }
        return errors;
    }

    private static void checkCoord(String name, double value, List<String> errors) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            errors.add(name + " must be a finite number");
        } else if (Math.abs(value) > MAX_ABS_COORD) {
            errors.add(name + " is outside the supported world range");
        }
    }

    private static void checkAngle(String name, float value, List<String> errors) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            errors.add(name + " must be a finite number");
        }
    }
}
