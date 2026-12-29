package com.replaymodmcp.model;

import com.replaymodmcp.json.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class KeyframeJson {
    private KeyframeJson() {}

    public static CameraKeyframe parse(Map<String, Object> obj) {
        if (obj == null) {
            throw new Json.JsonException("keyframe object is required");
        }
        CameraKeyframe keyframe = new CameraKeyframe();
        Long time = firstLong(obj, "time_ms", "timeMs", "time");
        if (time == null) {
            throw new Json.JsonException("time_ms is required");
        }
        keyframe.timeMs = time.longValue();
        keyframe.x = requiredDouble(obj, "x");
        keyframe.y = requiredDouble(obj, "y");
        keyframe.z = requiredDouble(obj, "z");
        keyframe.yaw = requiredFloat(obj, "yaw");
        keyframe.pitch = requiredFloat(obj, "pitch");
        Double roll = firstDouble(obj, "roll");
        keyframe.roll = roll == null ? 0f : roll.floatValue();
        Double fov = firstDouble(obj, "fov");
        keyframe.fov = fov == null ? null : Float.valueOf(fov.floatValue());
        Boolean spectator = Json.asBoolean(obj.get("spectator"));
        keyframe.spectator = spectator != null && spectator.booleanValue();
        Long timestamp = firstLong(obj, "timestamp_ms", "timestampMs");
        if (timestamp != null) {
            keyframe.timestampMs = Integer.valueOf(timestamp.intValue());
        }
        return keyframe;
    }

    public static List<CameraKeyframe> parsePath(Object value) {
        List<Object> array = Json.asArray(value);
        if (array == null) {
            throw new Json.JsonException("keyframes must be an array");
        }
        List<CameraKeyframe> keyframes = new ArrayList<CameraKeyframe>();
        for (Object item : array) {
            keyframes.add(parse(Json.asObject(item)));
        }
        return keyframes;
    }

    public static Map<String, Object> toJson(CameraKeyframe keyframe) {
        Map<String, Object> obj = Json.obj(
                "time_ms", Long.valueOf(keyframe.timeMs),
                "x", Double.valueOf(keyframe.x),
                "y", Double.valueOf(keyframe.y),
                "z", Double.valueOf(keyframe.z),
                "yaw", Float.valueOf(keyframe.yaw),
                "pitch", Float.valueOf(keyframe.pitch),
                "roll", Float.valueOf(keyframe.roll),
                "spectator", Boolean.valueOf(keyframe.spectator)
        );
        if (keyframe.fov != null) {
            obj.put("fov", keyframe.fov);
        }
        return obj;
    }

    public static Map<String, Object> poseJson(CameraPose pose) {
        if (pose == null) {
            return null;
        }
        return Json.obj(
                "x", Double.valueOf(pose.x),
                "y", Double.valueOf(pose.y),
                "z", Double.valueOf(pose.z),
                "yaw", Float.valueOf(pose.yaw),
                "pitch", Float.valueOf(pose.pitch),
                "roll", Float.valueOf(pose.roll),
                "fov", Float.valueOf(pose.fov)
        );
    }

    private static Long firstLong(Map<String, Object> obj, String... keys) {
        for (String key : keys) {
            if (obj.containsKey(key)) {
                return Json.asLong(obj.get(key));
            }
        }
        return null;
    }

    private static Double firstDouble(Map<String, Object> obj, String... keys) {
        for (String key : keys) {
            if (obj.containsKey(key)) {
                return Json.asDouble(obj.get(key));
            }
        }
        return null;
    }

    private static double requiredDouble(Map<String, Object> obj, String key) {
        Double value = Json.asDouble(obj.get(key));
        if (value == null) {
            throw new Json.JsonException(key + " is required");
        }
        return value.doubleValue();
    }

    private static float requiredFloat(Map<String, Object> obj, String key) {
        Double value = Json.asDouble(obj.get(key));
        if (value == null) {
            throw new Json.JsonException(key + " is required");
        }
        return value.floatValue();
    }
}
