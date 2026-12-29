package com.replaymodmcp.forge;

/**
 * Loads only the tick handler that matches the running Forge generation.
 * The other handler class references a SubscribeEvent type that does not exist on that generation.
 */
final class TickRegistration {
    private TickRegistration() {
    }

    static void registerLegacy() {
        register("com.replaymodmcp.forge.LegacyTickHandler", true);
    }

    static void registerModern() {
        register("com.replaymodmcp.forge.ModernTickHandler", false);
    }

    private static void register(String className, boolean legacyBus) {
        try {
            Object handler = Class.forName(className).newInstance();
            try {
                Object bus = Class.forName("net.minecraftforge.common.MinecraftForge").getField("EVENT_BUS").get(null);
                bus.getClass().getMethod("register", Object.class).invoke(bus, handler);
            } catch (Throwable ignored) {
            }
            if (legacyBus) {
                Object fml = Class.forName("net.minecraftforge.fml.common.FMLCommonHandler").getMethod("instance").invoke(null);
                Object bus = fml.getClass().getMethod("bus").invoke(fml);
                bus.getClass().getMethod("register", Object.class).invoke(bus, handler);
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
