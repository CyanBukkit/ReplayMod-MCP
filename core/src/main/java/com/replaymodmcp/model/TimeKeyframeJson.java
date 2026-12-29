package com.replaymodmcp.model;

import com.replaymodmcp.json.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TimeKeyframeJson {
    private TimeKeyframeJson() {}

    public static TimeKeyframe parse(Map<String, Object> obj) {
        if (obj == null) {
            throw new Json.JsonException("time keyframe object is required");
        }
        Long time = firstLong(obj, "time_ms", "timeMs");
        Long timestamp = firstLong(obj, "timestamp_ms", "timestampMs", "replay_timestamp_ms");
        if (time == null) {
            throw new Json.JsonException("time_ms is required. time_ms is the camera-path timeline position, not the recording timestamp.");
        }
        if (timestamp == null) {
            throw new Json.JsonException("timestamp_ms is required. timestamp_ms is the replay recording timestamp shown at time_ms.");
        }
        return new TimeKeyframe(time.longValue(), timestamp.intValue());
    }

    public static List<TimeKeyframe> parsePath(Object value) {
        List<Object> array = Json.asArray(value);
        if (array == null) {
            throw new Json.JsonException("time_keyframes must be an array");
        }
        List<TimeKeyframe> keyframes = new ArrayList<TimeKeyframe>();
        for (Object item : array) {
            keyframes.add(parse(Json.asObject(item)));
        }
        return keyframes;
    }

    public static Map<String, Object> toJson(TimeKeyframe keyframe) {
        return Json.obj(
                "time_ms", Long.valueOf(keyframe.timeMs),
                "timestamp_ms", Integer.valueOf(keyframe.timestampMs)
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
}
