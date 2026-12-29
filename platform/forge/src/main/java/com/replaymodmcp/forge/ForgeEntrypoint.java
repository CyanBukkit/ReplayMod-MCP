package com.replaymodmcp.forge;

import com.replaymodmcp.core.AddonBootstrap;
import com.replaymodmcp.detect.ForgeEra;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;

/**
 * One Forge entry for 1.8 through 1.13.2, and later Forge if a ReplayMod build appears.
 *
 * <p>The annotation carries {@code modid} (read by Forge 1.8–1.12) and {@code value}
 * (read by Forge 1.13+). SharedShaderPacks uses the same dual annotation: a class with
 * only {@code modid} makes the 1.13+ language provider pass a null key into
 * {@code Collectors.toMap}; a class with only {@code value} is treated by 1.12 as a
 * 1.13 mod and rejected.
 *
 * <p>On 1.8–1.12 the constructor sees the legacy loader and returns. Startup is
 * {@code @Mod.EventHandler}. Forge 1.7.10 does not construct this class; it uses
 * {@link ReplayModMcpForge1710} and the {@code cpw.mods.fml} annotation.
 */
@Mod(
        value = "replaymodmcp",
        modid = "replaymodmcp",
        name = "ReplayMod MCP",
        version = "1.2.0",
        clientSideOnly = true,
        acceptableRemoteVersions = "*",
        acceptedMinecraftVersions = "[1.8,)"
)
public final class ForgeEntrypoint {
    public ForgeEntrypoint() {
        if (ForgeEra.detect(getClass().getClassLoader()) != ForgeEra.Kind.MODERN) {
            return;
        }
        AddonBootstrap.start("forge");
        TickRegistration.registerModern();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (ForgeEra.detect(getClass().getClassLoader()) != ForgeEra.Kind.LEGACY) {
            return;
        }
        AddonBootstrap.start("forge");
        TickRegistration.registerLegacy();
    }
}
