package com.replaymodmcp.tools;

import com.replaymodmcp.bridge.GameBridge;
import com.replaymodmcp.json.Json;
import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.CameraPose;
import com.replaymodmcp.model.KeyframeJson;
import com.replaymodmcp.model.PlaybackStatus;
import com.replaymodmcp.model.RenderRequest;
import com.replaymodmcp.model.RenderStatus;
import com.replaymodmcp.model.ReplayStatus;
import com.replaymodmcp.model.SeekCheck;
import com.replaymodmcp.model.StoryboardRequest;
import com.replaymodmcp.model.TimeKeyframe;
import com.replaymodmcp.model.TimeKeyframeJson;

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
                boolean writeTimes = true;
                Boolean flag = Json.asBoolean(arguments.get("write_time_keyframes"));
                if (flag != null) {
                    writeTimes = flag.booleanValue();
                }
                List<TimeKeyframe> times = null;
                if (arguments.get("time_keyframes") != null) {
                    times = TimeKeyframeJson.parsePath(arguments.get("time_keyframes"));
                    writeTimes = true;
                }
                bridge.applyCameraPath(keyframes, times, writeTimes);
                List<CameraKeyframe> stored = bridge.listKeyframes();
                for (CameraKeyframe keyframe : keyframes) {
                    if (!containsTime(stored, keyframe.timeMs)) {
                        return error("Keyframe at time_ms " + keyframe.timeMs + " was not stored on the ReplayMod position timeline.");
                    }
                }
                List<TimeKeyframe> storedTimes = bridge.listTimeKeyframes();
                if (writeTimes) {
                    List<TimeKeyframe> expected = times != null && !times.isEmpty() ? times : defaultTimeKeyframes(keyframes);
                    for (TimeKeyframe keyframe : expected) {
                        if (!containsTimeKeyframe(storedTimes, keyframe.timeMs)) {
                            return error("Time keyframe at time_ms " + keyframe.timeMs + " was not stored on the ReplayMod time timeline.");
                        }
                    }
                }
                return textResult(Json.obj(
                        "ok", Boolean.TRUE,
                        "count", Integer.valueOf(keyframes.size()),
                        "keyframes", keyframeArray(stored),
                        "time_keyframes", timeKeyframeArray(storedTimes)
                ), false);
            }
            if ("list_time_keyframes".equals(name)) {
                return textResult(Json.obj("time_keyframes", timeKeyframeArray(bridge.listTimeKeyframes())), false);
            }
            if ("add_time_keyframe".equals(name)) {
                TimeKeyframe keyframe = TimeKeyframeJson.parse(arguments);
                bridge.addTimeKeyframe(keyframe);
                return timeWriteResult(keyframe.timeMs);
            }
            if ("update_time_keyframe".equals(name)) {
                TimeKeyframe keyframe = TimeKeyframeJson.parse(arguments);
                bridge.updateTimeKeyframe(keyframe);
                return timeWriteResult(keyframe.timeMs);
            }
            if ("remove_time_keyframe".equals(name)) {
                Long time = Json.asLong(arguments.get("time_ms"));
                if (time == null) {
                    return error("time_ms is required");
                }
                bridge.removeTimeKeyframe(time.longValue());
                return textResult(Json.obj("ok", Boolean.TRUE, "time_ms", time, "time_keyframes", timeKeyframeArray(bridge.listTimeKeyframes())), false);
            }
            if ("set_replay_paused".equals(name)) {
                Boolean paused = Json.asBoolean(arguments.get("paused"));
                if (paused == null) {
                    return error("paused is required");
                }
                bridge.setReplayPaused(paused.booleanValue());
                return textResult(statusJson(bridge.status()), false);
            }
            if ("play_path".equals(name)) {
                Long from = Json.asLong(arguments.get("from_ms"));
                return textResult(playbackJson(bridge.playPath(from)), false);
            }
            if ("stop_path".equals(name)) {
                return textResult(playbackJson(bridge.stopPath()), false);
            }
            if ("playback_status".equals(name)) {
                return textResult(playbackJson(bridge.playbackStatus()), false);
            }
            if ("preview_keyframes".equals(name)) {
                StoryboardRequest request = storyboardFrom(arguments);
                List<String> errors = request.validate();
                if (!errors.isEmpty()) {
                    return error(errors.toString());
                }
                GameBridge.CaptureResult capture = bridge.previewKeyframes(request);
                List<Object> content = new ArrayList<Object>();
                content.add(Json.obj(
                        "type", "text",
                        "text", "Saved storyboard " + capture.savedPath + " (" + capture.width + "x" + capture.height + "). " + capture.layout
                ));
                content.add(Json.obj(
                        "type", "image",
                        "data", Base64.getEncoder().encodeToString(capture.png),
                        "mimeType", "image/png"
                ));
                return Json.obj("content", content, "isError", Boolean.FALSE);
            }
            if ("start_render".equals(name)) {
                RenderRequest request = renderFrom(arguments);
                List<String> errors = request.validate();
                if (!errors.isEmpty()) {
                    return error(errors.toString());
                }
                RenderStatus status = bridge.startRender(request);
                if ("failed".equals(status.state)) {
                    return error(status.error == null || status.error.length() == 0 ? "Render failed to start." : status.error);
                }
                return textResult(renderJson(status), false);
            }
            if ("render_status".equals(name)) {
                return textResult(renderJson(bridge.renderStatus()), false);
            }
            if ("cancel_render".equals(name)) {
                return textResult(renderJson(bridge.cancelRender()), false);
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

    private Map<String, Object> timeWriteResult(long timeMs) throws Exception {
        List<TimeKeyframe> stored = bridge.listTimeKeyframes();
        if (!containsTimeKeyframe(stored, timeMs)) {
            return error("Time keyframe at time_ms " + timeMs + " was not stored on the ReplayMod time timeline.");
        }
        return textResult(Json.obj("ok", Boolean.TRUE, "time_keyframes", timeKeyframeArray(stored)), false);
    }

    private static List<TimeKeyframe> defaultTimeKeyframes(List<CameraKeyframe> keyframes) {
        List<TimeKeyframe> times = new ArrayList<TimeKeyframe>();
        for (CameraKeyframe keyframe : keyframes) {
            int timestamp = keyframe.timestampMs == null ? (int) keyframe.timeMs : keyframe.timestampMs.intValue();
            times.add(new TimeKeyframe(keyframe.timeMs, timestamp));
        }
        return times;
    }

    private static boolean containsTimeKeyframe(List<TimeKeyframe> keyframes, long timeMs) {
        for (TimeKeyframe keyframe : keyframes) {
            if (keyframe.timeMs == timeMs) {
                return true;
            }
        }
        return false;
    }

    private static List<Object> timeKeyframeArray(List<TimeKeyframe> keyframes) {
        List<Object> array = new ArrayList<Object>();
        for (TimeKeyframe keyframe : keyframes) {
            array.add(TimeKeyframeJson.toJson(keyframe));
        }
        return array;
    }

    private static Map<String, Object> playbackJson(PlaybackStatus status) {
        return Json.obj(
                "playing", Boolean.valueOf(status.playing),
                "path_time_ms", Long.valueOf(status.pathTimeMs),
                "replay_timestamp_ms", Integer.valueOf(status.replayTimestampMs),
                "paused", Boolean.valueOf(status.paused),
                "message", status.message
        );
    }

    private static Map<String, Object> renderJson(RenderStatus status) {
        return Json.obj(
                "state", status.state,
                "frames_done", Integer.valueOf(status.framesDone),
                "total_frames", Integer.valueOf(status.totalFrames),
                "percent", Double.valueOf(status.percent),
                "output_path", status.outputPath,
                "error", status.error,
                "width", Integer.valueOf(status.width),
                "height", Integer.valueOf(status.height),
                "fps", Integer.valueOf(status.fps),
                "bitrate", Integer.valueOf(status.bitrate)
        );
    }

    private static StoryboardRequest storyboardFrom(Map<String, Object> arguments) {
        StoryboardRequest request = new StoryboardRequest();
        List<Object> times = Json.asArray(arguments.get("time_ms"));
        if (times != null) {
            for (Object item : times) {
                Long value = Json.asLong(item);
                if (value != null) {
                    request.timeMs.add(value);
                }
            }
        }
        List<Object> indices = Json.asArray(arguments.get("indices"));
        if (indices != null) {
            for (Object item : indices) {
                Long value = Json.asLong(item);
                if (value != null) {
                    request.indices.add(Integer.valueOf(value.intValue()));
                }
            }
        }
        Long maxFrames = Json.asLong(arguments.get("max_frames"));
        if (maxFrames != null) {
            request.maxFrames = maxFrames.intValue();
        }
        Long tileWidth = Json.asLong(arguments.get("tile_width"));
        if (tileWidth != null) {
            request.tileWidth = tileWidth.intValue();
        }
        Long tileHeight = Json.asLong(arguments.get("tile_height"));
        if (tileHeight != null) {
            request.tileHeight = tileHeight.intValue();
        }
        return request;
    }

    private static RenderRequest renderFrom(Map<String, Object> arguments) {
        RenderRequest request = new RenderRequest();
        Long width = Json.asLong(arguments.get("width"));
        if (width != null) {
            request.width = width.intValue();
        }
        Long height = Json.asLong(arguments.get("height"));
        if (height != null) {
            request.height = height.intValue();
        }
        Long fps = Json.asLong(arguments.get("fps"));
        if (fps != null) {
            request.fps = fps.intValue();
        }
        Long bitrate = Json.asLong(arguments.get("bitrate"));
        if (bitrate != null) {
            request.bitrate = bitrate.intValue();
        }
        String filename = Json.asString(arguments.get("output_filename"));
        if (filename != null) {
            request.outputFilename = filename;
        }
        return request;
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
