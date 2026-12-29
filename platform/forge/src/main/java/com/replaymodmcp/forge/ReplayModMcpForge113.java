package com.replaymodmcp.forge;

import com.replaymodmcp.bridge.ClientRuntime;
import com.replaymodmcp.bridge.ReplayModBridge;
import com.replaymodmcp.core.ReplayModMcpClient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod("replaymodmcp")
public class ReplayModMcpForge113 {
    public ReplayModMcpForge113() {
        ReplayModBridge bridge = new ReplayModBridge("forge", "1.13.2");
        ReplayModMcpClient.start(bridge);
        try {
            MinecraftForge.EVENT_BUS.register(new TickHandler());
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
