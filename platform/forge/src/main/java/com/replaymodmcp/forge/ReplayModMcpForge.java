package com.replaymodmcp.forge;

import com.replaymodmcp.bridge.ClientRuntime;
import com.replaymodmcp.bridge.ReplayModBridge;
import com.replaymodmcp.core.ReplayModMcpClient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod(
        modid = ReplayModMcpForge.MODID,
        name = "ReplayMod MCP",
        version = "1.0.0",
        clientSideOnly = true,
        acceptableRemoteVersions = "*",
        acceptedMinecraftVersions = "[1.8,1.13)"
)
public class ReplayModMcpForge {
    public static final String MODID = "replaymodmcp";

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        String mc = System.getProperty("replaymodmcp.mcversion", "");
        ReplayModBridge bridge = new ReplayModBridge("forge", mc);
        ReplayModMcpClient.start(bridge);
        TickHandler handler = new TickHandler();
        try {
            MinecraftForge.EVENT_BUS.register(handler);
        } catch (Throwable ignored) {
        }
        try {
            Object bus = FMLCommonHandler.instance().bus();
            bus.getClass().getMethod("register", Object.class).invoke(bus, handler);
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
