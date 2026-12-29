package com.replaymodmcp.tools;

import com.replaymodmcp.bridge.GameBridge;
import com.replaymodmcp.json.Json;
import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.CameraPose;
import com.replaymodmcp.model.KeyframeJson;
import com.replaymodmcp.model.ReplayStatus;
import com.replaymodmcp.model.SeekCheck;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

public final class ToolDispatcher {
    private final GameBridge bridge;

    public ToolDispatcher(GameBridge bridge) {
        this.bridge = bridge;
    }

    public Map<String, Object> call(String name, Map<String, Object> arguments) {
        if (arguments == null) {
            arguments = Json.obj();
        }
        try {
            if ("replay_status".equals(name)) {
                return textResult(statusJson(bridge.status()), false);
            }
            if ("capture_all_directions".equals(name)) {
                int face = 256;
                Long faceSize = Json.asLong(arguments.get("face_size"));
                if (faceSize != null) {
                    face = faceSize.intValue();
                }
                GameBridge.CaptureResult capture = bridge.captureAllDirections(face);
                List<Object> content = new ArrayList<Object>();
                content.add(Json.obj(
                        "type", "text",
                        "text", "Saved " + capture.savedPath + " (" + capture.width + "x" + capture.height
                                + ") at time_ms=" + capture.timeMs + ". Layout: " + capture.layout
                ));
                content.add(Json.obj(
                        "type", "image",
                        "data", Base64.getEncoder().encodeToString(capture.png),
                        "mimeType", "image/png"
                ));
                return Json.obj("content", content, "isError", Boolean.FALSE);
            }
            if ("seek_timeline".equals(name)) {
                Long time = Json.asLong(arguments.get("time_ms"));
                if (time == null) {
                    return error("time_ms is required");
                }
                bridge.seekTimeline(time.longValue());
                return seekResult(time.longValue());
            }
            if ("set_camera".equals(name)) {
                CameraPose pose = poseFrom(arguments);
                Long time = Json.asLong(arguments.get("time_ms"));
                bridge.setCamera(pose, time);
                if (time != null) {
                    return seekResult(time.longValue());
                }
                return textResult(statusJson(bridge.status()), false);
            }
            if ("list_keyframes".equals(name)) {
                List<CameraKeyframe> keyframes = bridge.listKeyframes();
                List<Object> array = new ArrayList<Object>();
                for (CameraKeyframe keyframe : keyframes) {
                    array.add(KeyframeJson.toJson(keyframe));
                }
                return textResult(Json.obj("keyframes", array), false);
            }
            if ("add_keyframe".equals(name)) {
                CameraKeyframe keyframe = KeyframeJson.parse(arguments);
                bridge.addKeyframe(keyframe);
                return writeResult(keyframe.timeMs, Json.obj("ok", Boolean.TRUE, "keyframe", KeyframeJson.toJson(keyframe)));
            }
            if ("update_keyframe".equals(name)) {
                CameraKeyframe keyframe = KeyframeJson.parse(arguments);
                bridge.updateKeyframe(keyframe);
                return writeResult(keyframe.timeMs, Json.obj("ok", Boolean.TRUE, "keyframe", KeyframeJson.toJson(keyframe)));
            }
            if ("remove_keyframe".equals(name)) {
                Long time = Json.asLong(arguments.get("time_ms"));
                if (time == null) {
                    return error("time_ms is required");
                }
                bridge.removeKeyframe(time.longValue());
                return textResult(Json.obj("ok", Boolean.TRUE, "time_ms", time), false);
            }
            if ("apply_camera_path".equals(name)) {
                List<CameraKeyframe> keyframes = KeyframeJson.parsePath(arguments.get("keyframes"));
                bridge.applyCameraPath(keyframes);
                List<CameraKeyframe> stored = bridge.listKeyframes();
                for (CameraKeyframe keyframe : keyframes) {
                    if (!containsTime(stored, keyframe.timeMs)) {
                        return error("Keyframe at time_ms " + keyframe.timeMs + " was not stored on the ReplayMod position timeline.");
                    }
                }
                return textResult(Json.obj("ok", Boolean.TRUE, "count", Integer.valueOf(keyframes.size()), "keyframes", keyframeArray(stored)), false);
            }
            return error("Unknown tool: " + name);
        } catch (Throwable t) {
            return error(t.getMessage() == null ? t.toString() : t.getMessage());
        }
    }

    public static Map<String, Object> statusJson(ReplayStatus status) {
        Map<String, Object> obj = Json.obj(
                "replay_open", Boolean.valueOf(status.replayOpen),
                "replaymod_present", Boolean.valueOf(status.replayModPresent),
                "minecraft_version", status.minecraftVersion,
                "loader", status.loader,
                "replaymod_version", status.replayModVersion,
                "duration_ms", Integer.valueOf(status.durationMs),
                "current_time_ms", Integer.valueOf(status.currentTimeMs),
                "paused", Boolean.valueOf(status.paused),
                "camera", KeyframeJson.poseJson(status.camera),
                "message", status.message,
                "mcp_port", Integer.valueOf(status.mcpPort),
                "mcp_url", status.mcpUrl
        );
        return obj;
    }

    private static CameraPose poseFrom(Map<String, Object> arguments) {
        CameraPose pose = new CameraPose();
        pose.x = required(arguments, "x");
        pose.y = required(arguments, "y");
        pose.z = required(arguments, "z");
        pose.yaw = (float) required(arguments, "yaw");
        pose.pitch = (float) required(arguments, "pitch");
        Double roll = Json.asDouble(arguments.get("roll"));
        pose.roll = roll == null ? 0f : roll.floatValue();
        Double fov = Json.asDouble(arguments.get("fov"));
        pose.fov = fov == null ? 70f : fov.floatValue();
        return pose;
    }

    private static double required(Map<String, Object> arguments, String key) {
        Double value = Json.asDouble(arguments.get(key));
        if (value == null) {
            throw new Json.JsonException(key + " is required");
        }
        return value.doubleValue();
    }

    private Map<String, Object> seekResult(long requestedMs) {
        ReplayStatus status = bridge.status();
        if (!SeekCheck.reached(requestedMs, status.currentTimeMs)) {
            return error(SeekCheck.mismatchMessage(requestedMs, status.currentTimeMs));
        }
        return textResult(statusJson(status), false);
    }

    private Map<String, Object> writeResult(long timeMs, Map<String, Object> payload) throws Exception {
        List<CameraKeyframe> stored = bridge.listKeyframes();
        if (!containsTime(stored, timeMs)) {
            return error("Keyframe at time_ms " + timeMs + " was not stored on the ReplayMod position timeline.");
        }
        payload.put("keyframes", keyframeArray(stored));
        return textResult(payload, false);
    }

    private static boolean containsTime(List<CameraKeyframe> keyframes, long timeMs) {
        for (CameraKeyframe keyframe : keyframes) {
            if (keyframe.timeMs == timeMs) {
                return true;
            }
        }
        return false;
    }

    private static List<Object> keyframeArray(List<CameraKeyframe> keyframes) {
        List<Object> array = new ArrayList<Object>();
        for (CameraKeyframe keyframe : keyframes) {
            array.add(KeyframeJson.toJson(keyframe));
        }
        return array;
    }

    private static Map<String, Object> textResult(Object payload, boolean error) {
        String text = payload instanceof String ? (String) payload : Json.stringifyPretty(payload);
        return Json.obj(
                "content", Json.arr(Json.obj("type", "text", "text", text)),
                "isError", Boolean.valueOf(error)
        );
    }

    private static Map<String, Object> error(String message) {
        return textResult(message, true);
    }
}
