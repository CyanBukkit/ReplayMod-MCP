package com.replaymodmcp.mcp;

import com.replaymodmcp.json.Json;
import com.replaymodmcp.tools.ToolDispatcher;
import com.replaymodmcp.tools.ToolSchemas;

import java.util.Map;

public final class McpProtocol {
    public static final String PROTOCOL_VERSION = "2024-11-05";

    private final ToolDispatcher dispatcher;

    public McpProtocol(ToolDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    public String handle(String body) {
        Object parsed;
        try {
            parsed = Json.parse(body);
        } catch (RuntimeException e) {
            return Json.stringify(error(null, -32700, "Parse error: " + e.getMessage()));
        }
        Map<String, Object> request = Json.asObject(parsed);
        if (request == null) {
            return Json.stringify(error(null, -32600, "Invalid Request"));
        }
        Object id = request.get("id");
        String method = Json.asString(request.get("method"));
        if (method == null) {
            return Json.stringify(error(id, -32600, "Missing method"));
        }
        if (method.startsWith("notifications/")) {
            return null;
        }
        if ("initialize".equals(method)) {
            return Json.stringify(result(id, Json.obj(
                    "protocolVersion", PROTOCOL_VERSION,
                    "capabilities", Json.obj("tools", Json.obj("listChanged", Boolean.FALSE)),
                    "serverInfo", Json.obj("name", "replaymod-mcp", "version", "1.3.0"),
                    "instructions", "Open a ReplayMod replay, then call capture_all_directions. Write both position and time keyframes with apply_camera_path. Verify the path once with preview_keyframes. Play with play_path, and render with start_render plus render_status. If seek_timeline or set_camera fails, or current_time_ms does not reach the requested time, stop and report the error."
            )));
        }
        if ("ping".equals(method)) {
            return Json.stringify(result(id, Json.obj()));
        }
        if ("tools/list".equals(method)) {
            return Json.stringify(result(id, Json.obj("tools", ToolSchemas.list())));
        }
        if ("tools/call".equals(method)) {
            Map<String, Object> params = Json.asObject(request.get("params"));
            if (params == null) {
                return Json.stringify(error(id, -32602, "params required"));
            }
            String name = Json.asString(params.get("name"));
            Map<String, Object> arguments = Json.asObject(params.get("arguments"));
            Map<String, Object> toolResult = dispatcher.call(name, arguments);
            return Json.stringify(result(id, toolResult));
        }
        if ("resources/list".equals(method)) {
            return Json.stringify(result(id, Json.obj("resources", Json.arr())));
        }
        if ("prompts/list".equals(method)) {
            return Json.stringify(result(id, Json.obj("prompts", Json.arr())));
        }
        return Json.stringify(error(id, -32601, "Method not found: " + method));
    }

    private static Map<String, Object> result(Object id, Object result) {
        return Json.obj("jsonrpc", "2.0", "id", id, "result", result);
    }

    private static Map<String, Object> error(Object id, int code, String message) {
        return Json.obj(
                "jsonrpc", "2.0",
                "id", id,
                "error", Json.obj("code", Integer.valueOf(code), "message", message)
        );
    }
}
