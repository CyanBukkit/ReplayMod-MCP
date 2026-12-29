package com.replaymodmcp.forge;

import com.replaymodmcp.bridge.ClientRuntime;
import com.replaymodmcp.core.AddonBootstrap;
import com.replaymodmcp.detect.ForgeEra;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Forge 1.7.10 entry. That generation looks for {@code cpw.mods.fml.common.Mod}, not the
 * {@code net.minecraftforge} annotation used from 1.8 onward. SharedShaderPacks omitted 1.7.10;
 * ReplayMod still ships a 1.7.10 Forge build, so this class is in the same universal jar.
 */
@Mod(
        modid = ReplayModMcpForge1710.MODID,
        name = "ReplayMod MCP",
        version = "1.1.0",
        clientSideOnly = true,
        acceptableRemoteVersions = "*",
        acceptedMinecraftVersions = "[1.7.10]"
)
public class ReplayModMcpForge1710 {
    public static final String MODID = "replaymodmcp";

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ForgeEra.Kind era = ForgeEra.detect(getClass().getClassLoader());
        if (era == ForgeEra.Kind.LEGACY || era == ForgeEra.Kind.MODERN) {
            return;
        }
        AddonBootstrap.start("forge");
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
