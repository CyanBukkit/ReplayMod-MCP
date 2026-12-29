package com.replaymodmcp.tools;

import com.replaymodmcp.json.Json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ToolSchemas {
    private ToolSchemas() {}

    public static List<Object> list() {
        List<Object> tools = new ArrayList<Object>();
        tools.add(tool("replay_status",
                "Return whether a ReplayMod replay is open, the current timeline time, duration, camera pose, loader, and MCP URL.",
                emptySchema()));
        tools.add(tool("capture_all_directions",
                "While a replay is open, capture the live view plus cubemap faces (up/north/down/west/south/east), compose one labeled all-direction image, save a PNG, and return the image to the vision model.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "face_size", Json.obj("type", "integer", "description", "Cubemap face size in pixels. Default 256.", "minimum", Integer.valueOf(64), "maximum", Integer.valueOf(512))
                        )
                )));
        tools.add(tool("seek_timeline",
                "Jump the open replay to a timeline time in milliseconds and switch to the ReplayMod camera.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "time_ms", Json.obj("type", "integer", "description", "Replay timeline time in milliseconds.")
                        ),
                        "required", Json.arr("time_ms")
                )));
        tools.add(tool("set_camera",
                "Move the ReplayMod camera to a world pose. Optional time_ms seeks first. Does not write a keyframe.",
                poseSchema(false)));
        tools.add(tool("list_keyframes",
                "List camera-path position keyframes currently stored in ReplayMod.",
                emptySchema()));
        tools.add(tool("add_keyframe",
                "Add a camera-path keyframe to ReplayMod at time_ms with position and yaw/pitch/roll.",
                poseSchema(true)));
        tools.add(tool("update_keyframe",
                "Update an existing camera-path keyframe at time_ms.",
                poseSchema(true)));
        tools.add(tool("remove_keyframe",
                "Remove the camera-path keyframe at time_ms.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "time_ms", Json.obj("type", "integer")
                        ),
                        "required", Json.arr("time_ms")
                )));
        tools.add(tool("apply_camera_path",
                "Replace the ReplayMod camera path. keyframes are position keyframes. By default this also writes matching time keyframes so the path can play and render. time_ms is the path timeline position. timestamp_ms is the recording timestamp. If time_keyframes is omitted, each position keyframe gets a time keyframe with timestamp_ms equal to time_ms.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "keyframes", Json.obj(
                                        "type", "array",
                                        "items", keyframeSchema()
                                ),
                                "time_keyframes", Json.obj(
                                        "type", "array",
                                        "description", "Optional explicit time keyframes. Each item needs time_ms (path timeline) and timestamp_ms (recording timestamp).",
                                        "items", timeKeyframeSchema()
                                ),
                                "write_time_keyframes", Json.obj(
                                        "type", "boolean",
                                        "description", "Default true. When true, write time keyframes together with the position path."
                                )
                        ),
                        "required", Json.arr("keyframes")
                )));
        tools.add(tool("list_time_keyframes",
                "List ReplayMod time keyframes. time_ms is the path timeline position. timestamp_ms is the recording timestamp.",
                emptySchema()));
        tools.add(tool("add_time_keyframe",
                "Add a time keyframe. time_ms is where it sits on the camera-path timeline. timestamp_ms is the replay recording time shown there.",
                timeKeyframeSchema()));
        tools.add(tool("update_time_keyframe",
                "Update the recording timestamp of the time keyframe at time_ms.",
                timeKeyframeSchema()));
        tools.add(tool("remove_time_keyframe",
                "Remove the time keyframe at path timeline time_ms.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "time_ms", Json.obj("type", "integer", "description", "Path timeline position in milliseconds, not the recording timestamp.")
                        ),
                        "required", Json.arr("time_ms")
                )));
        tools.add(tool("set_replay_paused",
                "Pause or resume replay playback without clicking the Minecraft window.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "paused", Json.obj("type", "boolean", "description", "true pauses the replay. false resumes at normal speed.")
                        ),
                        "required", Json.arr("paused")
                )));
        tools.add(tool("play_path",
                "Start ReplayMod camera-path playback. Needs at least two position keyframes and two time keyframes.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "from_ms", Json.obj("type", "integer", "description", "Optional path timeline time to start from. Default 0.")
                        )
                )));
        tools.add(tool("stop_path",
                "Stop camera-path playback and pause the replay.",
                emptySchema()));
        tools.add(tool("playback_status",
                "Return whether path playback is running, the path time, the replay timestamp, and whether the replay is paused.",
                emptySchema()));
        tools.add(tool("preview_keyframes",
                "Seek, pose, and capture selected camera-path keyframes, then return one labeled storyboard PNG. Use this once after writing a path instead of capturing each frame separately.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "time_ms", Json.obj("type", "array", "items", Json.obj("type", "integer"), "description", "Optional path timeline times of position keyframes to include."),
                                "indices", Json.obj("type", "array", "items", Json.obj("type", "integer"), "description", "Optional zero-based indices into the position keyframes sorted by time_ms."),
                                "max_frames", Json.obj("type", "integer", "description", "When no list is passed, sample this many keyframes evenly. Default 6, maximum 9."),
                                "tile_width", Json.obj("type", "integer", "description", "Tile width in pixels. Default 320."),
                                "tile_height", Json.obj("type", "integer", "description", "Tile height in pixels. Default 180.")
                        )
                )));
        tools.add(tool("start_render",
                "Start ReplayMod video rendering without blocking. Defaults to MP4, 1920x1080, 60 fps, in the ReplayMod video folder. Poll render_status until finished or failed.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "width", Json.obj("type", "integer", "description", "Output width. Default 1920."),
                                "height", Json.obj("type", "integer", "description", "Output height. Default 1080."),
                                "fps", Json.obj("type", "integer", "description", "Frames per second. Default 60."),
                                "bitrate", Json.obj("type", "integer", "description", "Video bitrate in bits per second. Default 20971520."),
                                "output_filename", Json.obj("type", "string", "description", "Optional file name only, for example shot.mp4. Saved in ReplayMod's replay_videos folder.")
                        )
                )));
        tools.add(tool("render_status",
                "Return render state idle, rendering, finished, or failed, plus frames, percent, error, and output_path.",
                emptySchema()));
        tools.add(tool("cancel_render",
                "Cancel the render started by start_render.",
                emptySchema()));
        return tools;
    }

    public static Map<String, Object> timeKeyframeSchema() {
        return Json.obj(
                "type", "object",
                "properties", Json.obj(
                        "time_ms", Json.obj("type", "integer", "description", "Camera-path / video timeline position in milliseconds. This is not the recording timestamp."),
                        "timestamp_ms", Json.obj("type", "integer", "description", "Replay recording timestamp in milliseconds shown at time_ms.")
                ),
                "required", Json.arr("time_ms", "timestamp_ms")
        );
    }

    public static Map<String, Object> keyframeSchema() {
        return Json.obj(
                "type", "object",
                "properties", Json.obj(
                        "time_ms", Json.obj("type", "integer", "description", "Camera-path timeline position in milliseconds. For a real-time path this matches the recording timestamp."),
                        "timestamp_ms", Json.obj("type", "integer", "description", "Optional recording timestamp used when apply_camera_path writes a matching time keyframe. Defaults to time_ms."),
                        "x", Json.obj("type", "number"),
                        "y", Json.obj("type", "number"),
                        "z", Json.obj("type", "number"),
                        "yaw", Json.obj("type", "number", "description", "Minecraft yaw. 0 looks south/+Z."),
                        "pitch", Json.obj("type", "number", "description", "Minecraft pitch. -90 looks up, +90 looks down."),
                        "roll", Json.obj("type", "number"),
                        "fov", Json.obj("type", "number", "description", "Optional. Stored as an addon sidecar because ReplayMod camera paths do not persist FOV.")
                ),
                "required", Json.arr("time_ms", "x", "y", "z", "yaw", "pitch")
        );
    }

    private static Map<String, Object> poseSchema(boolean requireTime) {
        Map<String, Object> schema = keyframeSchema();
        if (!requireTime) {
            schema.put("required", Json.arr("x", "y", "z", "yaw", "pitch"));
            @SuppressWarnings("unchecked")
            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");
            properties.put("time_ms", Json.obj("type", "integer", "description", "Optional seek before moving the camera."));
        }
        return schema;
    }

    private static Map<String, Object> emptySchema() {
        return Json.obj("type", "object", "properties", Json.obj());
    }

    private static Map<String, Object> tool(String name, String description, Map<String, Object> schema) {
        return Json.obj(
                "name", name,
                "description", description,
                "inputSchema", schema
        );
    }
}
