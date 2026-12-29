package com.replaymodmcp.detect;

/**
 * Forge generations do not share one loader class, so the entry constructor can tell them apart
 * without touching a second annotation type.
 *
 * <ul>
 *   <li>1.7.10: {@code cpw.mods.fml.common.Loader}</li>
 *   <li>1.8–1.12.2: {@code net.minecraftforge.fml.common.Loader}</li>
 *   <li>1.13+: {@code net.minecraftforge.fml.loading.FMLLoader}</li>
 * </ul>
 */
public final class ForgeEra {
    public static final String FML7_LOADER = "cpw.mods.fml.common.Loader";
    public static final String LEGACY_LOADER = "net.minecraftforge.fml.common.Loader";
    public static final String MODERN_LOADER = "net.minecraftforge.fml.loading.FMLLoader";

    public enum Kind {
        FML7,
        LEGACY,
        MODERN,
        ABSENT
    }

    public interface Probe {
        boolean hasClass(String binaryName);
    }

    private ForgeEra() {
    }

    public static Kind detect(Probe probe) {
        boolean fml7 = probe.hasClass(FML7_LOADER);
        boolean legacy = probe.hasClass(LEGACY_LOADER);
        boolean modern = probe.hasClass(MODERN_LOADER);
        if (modern) {
            return Kind.MODERN;
        }
        if (legacy) {
            return Kind.LEGACY;
        }
        if (fml7) {
            return Kind.FML7;
        }
        return Kind.ABSENT;
    }

    public static Kind detect(ClassLoader loader) {
        final ClassLoader target = loader == null ? ForgeEra.class.getClassLoader() : loader;
        return detect(new Probe() {
            @Override
            public boolean hasClass(String binaryName) {
                try {
                    Class.forName(binaryName, false, target);
                    return true;
                } catch (Throwable ignored) {
                    return false;
                }
            }
        });
    }
}
