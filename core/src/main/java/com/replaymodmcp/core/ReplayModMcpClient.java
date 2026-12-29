package com.replaymodmcp.core;

import com.replaymodmcp.bridge.GameBridge;
import com.replaymodmcp.mcp.McpHttpServer;
import com.replaymodmcp.tools.ToolDispatcher;

/**
 * Shared startup used by every Forge and Fabric entrypoint.
 */
public final class ReplayModMcpClient {
    public static final int DEFAULT_PORT = 18765;

    private static volatile boolean started;
    private static volatile McpHttpServer server;
    private static volatile GameBridge bridge;

    private ReplayModMcpClient() {}

    public static synchronized void start(GameBridge gameBridge) {
        if (started) {
            return;
        }
        started = true;
        bridge = gameBridge;
        int port = DEFAULT_PORT;
        String configured = System.getProperty("replaymodmcp.port");
        if (configured == null || configured.length() == 0) {
            configured = System.getenv("REPLAYMOD_MCP_PORT");
        }
        if (configured != null && configured.length() > 0) {
            try {
                port = Integer.parseInt(configured.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        try {
            ToolDispatcher dispatcher = new ToolDispatcher(gameBridge);
            server = new McpHttpServer(dispatcher, port);
            server.start();
            System.out.println("[ReplayMod MCP] listening on " + server.url());
        } catch (Throwable t) {
            started = false;
            t.printStackTrace();
        }
    }

    public static GameBridge bridge() {
        return bridge;
    }

    public static McpHttpServer server() {
        return server;
    }
}
