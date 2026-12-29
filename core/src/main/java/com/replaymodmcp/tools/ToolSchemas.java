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
                "Replace the ReplayMod camera path with the given keyframes. Spectator keyframes already on the timeline are kept.",
                Json.obj(
                        "type", "object",
                        "properties", Json.obj(
                                "keyframes", Json.obj(
                                        "type", "array",
                                        "items", keyframeSchema()
                                )
                        ),
                        "required", Json.arr("keyframes")
                )));
        return tools;
    }

    public static Map<String, Object> keyframeSchema() {
        return Json.obj(
                "type", "object",
                "properties", Json.obj(
                        "time_ms", Json.obj("type", "integer", "description", "Replay timeline time in milliseconds."),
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
