package com.replaymodmcp.forge;

import com.replaymodmcp.bridge.ClientRuntime;
import com.replaymodmcp.bridge.ReplayModBridge;
import com.replaymodmcp.core.ReplayModMcpClient;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
        modid = ReplayModMcpForge1710.MODID,
        name = "ReplayMod MCP",
        version = "1.0.0",
        clientSideOnly = true,
        acceptableRemoteVersions = "*",
        acceptedMinecraftVersions = "[1.7.10]"
)
public class ReplayModMcpForge1710 {
    public static final String MODID = "replaymodmcp";

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ReplayModBridge bridge = new ReplayModBridge("forge", "1.7.10");
        ReplayModMcpClient.start(bridge);
        FMLCommonHandler.instance().bus();
        try {
            Object bus = FMLCommonHandler.instance().getClass().getMethod("bus").invoke(FMLCommonHandler.instance());
            bus.getClass().getMethod("register", Object.class).invoke(bus, new TickHandler());
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    public static final class TickHandler {
        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                ClientRuntime.onClientTick();
            }
        }

        @SubscribeEvent
        public void onRenderTick(TickEvent.RenderTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                ClientRuntime.onRenderFrame();
            }
        }
    }
}
