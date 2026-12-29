package com.replaymodmcp.detect;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Runtime Minecraft version lookup. Each loader is asked first; {@code version.json} and the
 * game-directory name are fallbacks, matching SharedShaderPacks.
 */
public final class VersionDetection {
    private VersionDetection() {
    }

    public static String minecraftVersion() {
        String property = System.getProperty("replaymodmcp.mcversion");
        if (property != null && property.trim().length() > 0) {
            return property.trim();
        }
        String version = fabricVersion();
        if (version == null) {
            version = fmlVersion("net.minecraftforge.fml.loading.FMLLoader");
        }
        if (version == null) {
            version = fmlVersion("net.neoforged.fml.loading.FMLLoader");
        }
        if (version == null) {
            version = forgeVersionField();
        }
        if (version == null) {
            version = sharedConstants();
        }
        if (version == null) {
            version = versionJson();
        }
        if (version == null) {
            version = directoryVersion();
        }
        return version == null ? "" : version;
    }

    private static String fabricVersion() {
        try {
            Class<?> type = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object instance = type.getMethod("getInstance").invoke(null);
            String raw = stringMethod(instance, "getRawGameVersion");
            String parsed = VersionDiscovery.minecraftVersion(raw);
            if (parsed != null) {
                return parsed;
            }
            parsed = VersionDiscovery.minecraftVersion(modContainerVersion(type, instance));
            if (parsed != null) {
                return parsed;
            }
            return VersionDiscovery.minecraftVersion(providerVersion(instance));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String modContainerVersion(Class<?> type, Object instance) throws Exception {
        Object container = type.getMethod("getModContainer", String.class).invoke(instance, "minecraft");
        if (!(container instanceof Optional) || !((Optional<?>) container).isPresent()) {
            return null;
        }
        Object mod = ((Optional<?>) container).get();
        Object metadata = mod.getClass().getMethod("getMetadata").invoke(mod);
        try {
            Object version = metadata.getClass().getMethod("getVersion").invoke(metadata);
            if (version == null) {
                return null;
            }
            try {
                return String.valueOf(version.getClass().getMethod("getFriendlyString").invoke(version));
            } catch (NoSuchMethodException ex) {
                return String.valueOf(version);
            }
        } catch (NoSuchMethodException ex) {
            return String.valueOf(metadata.getClass().getMethod("getVersionString").invoke(metadata));
        }
    }

    private static String providerVersion(Object loader) {
        try {
            Object provider = loader.getClass().getMethod("getGameProvider").invoke(loader);
            if (provider == null) {
                return null;
            }
            String normalized = stringMethod(provider, "getNormalizedGameVersion");
            if (normalized != null && normalized.trim().length() > 0) {
                return normalized;
            }
            return stringMethod(provider, "getRawGameVersion");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String fmlVersion(String className) {
        try {
            Class<?> type = Class.forName(className);
            Object info = type.getMethod("versionInfo").invoke(null);
            try {
                return VersionDiscovery.minecraftVersion(String.valueOf(info.getClass().getMethod("mcVersion").invoke(info)));
            } catch (NoSuchMethodException ex) {
                return VersionDiscovery.minecraftVersion(String.valueOf(info.getClass().getMethod("getMcVersion").invoke(info)));
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String forgeVersionField() {
        try {
            Class<?> type = Class.forName("net.minecraftforge.common.ForgeVersion");
            Field field = type.getField("mcVersion");
            Object value = field.get(null);
            return value == null ? null : VersionDiscovery.minecraftVersion(String.valueOf(value));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String sharedConstants() {
        try {
            Class<?> type = Class.forName("net.minecraft.SharedConstants");
            try {
                Method detect = type.getMethod("tryDetectVersion");
                detect.invoke(null);
            } catch (NoSuchMethodException ignored) {
            }
            Object current = type.getMethod("getCurrentVersion").invoke(null);
            String[] methods = new String[] {"name", "getName", "getId", "id"};
            for (int i = 0; i < methods.length; i++) {
                try {
                    Object value = current.getClass().getMethod(methods[i]).invoke(current);
                    String parsed = value == null ? null : VersionDiscovery.minecraftVersion(String.valueOf(value));
                    if (parsed != null) {
                        return parsed;
                    }
                } catch (NoSuchMethodException ignored) {
                }
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String versionJson() {
        InputStream input = null;
        try {
            ClassLoader context = Thread.currentThread().getContextClassLoader();
            if (context != null) {
                input = context.getResourceAsStream("version.json");
            }
            if (input == null) {
                input = VersionDetection.class.getClassLoader().getResourceAsStream("version.json");
            }
            if (input == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            return VersionDiscovery.fromVersionJson(new String(out.toByteArray(), "UTF-8"));
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String directoryVersion() {
        File dir = gameDir();
        if (dir == null) {
            return null;
        }
        return VersionDiscovery.fromGameDirectoryName(dir.getName());
    }

    static File gameDir() {
        File fabric = fabricGameDir();
        if (fabric != null) {
            return fabric;
        }
        File fml = fmlPath("net.minecraftforge.fml.loading.FMLPaths");
        if (fml != null) {
            return fml;
        }
        File cwd = new File(System.getProperty("user.dir", "."));
        if (new File(cwd, "options.txt").isFile() || new File(cwd, "config").isDirectory()) {
            return cwd;
        }
        return cwd;
    }

    private static File fabricGameDir() {
        try {
            Class<?> type = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object instance = type.getMethod("getInstance").invoke(null);
            Object dir;
            try {
                dir = type.getMethod("getGameDir").invoke(instance);
            } catch (NoSuchMethodException ex) {
                dir = type.getMethod("getGameDirectory").invoke(instance);
            }
            return toFile(dir);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static File fmlPath(String className) {
        try {
            Class<?> type = Class.forName(className);
            Object gamedir = type.getField("GAMEDIR").get(null);
            Object value = gamedir.getClass().getMethod("get").invoke(gamedir);
            return toFile(value);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static File toFile(Object value) {
        if (value instanceof File) {
            return (File) value;
        }
        if (value instanceof java.nio.file.Path) {
            return ((java.nio.file.Path) value).toFile();
        }
        return null;
    }

    private static String stringMethod(Object target, String name) {
        try {
            Object value = target.getClass().getMethod(name).invoke(target);
            return value == null ? null : String.valueOf(value);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
