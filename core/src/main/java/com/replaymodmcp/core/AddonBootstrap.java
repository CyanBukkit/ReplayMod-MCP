package com.replaymodmcp.core;

import com.replaymodmcp.bridge.ReplayModBridge;
import com.replaymodmcp.detect.VersionDetection;

/**
 * Fabric and every Forge generation can see this jar. The first real entry wins so a
 * compatibility layer that fires two entrypoints does not start the MCP server twice.
 */
public final class AddonBootstrap {
    private static String startedBy;

    private AddonBootstrap() {
    }

    static synchronized void resetForTests() {
        startedBy = null;
    }

    public static synchronized boolean start(String loaderName) {
        if (startedBy != null) {
            System.out.println("[ReplayMod MCP] Already started (" + startedBy + "); ignoring " + loaderName + ".");
            return false;
        }
        startedBy = loaderName;
        String version = VersionDetection.minecraftVersion();
        System.out.println("[ReplayMod MCP] " + loaderName + " minecraft=" + version);
        ReplayModBridge bridge = new ReplayModBridge(loaderName, version);
        ReplayModMcpClient.start(bridge);
        return true;
    }
}
