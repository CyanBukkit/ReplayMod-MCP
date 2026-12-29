package com.replaymodmcp;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.Charset;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Inspects the packaged universal jar without launching Minecraft.
 */
public final class UniversalJarTests {
    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            throw new IllegalArgumentException("usage: UniversalJarTests <jar>");
        }
        String jarPath = args[0];
        testContents(jarPath);
        testForgeAnnotation(jarPath);
        testFml7Annotation(jarPath);
        System.out.println("universal passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testContents(String jarPath) throws Exception {
        JarFile jar = new JarFile(jarPath);
        try {
            Set<String> names = new HashSet<String>();
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                names.add(entries.nextElement().getName());
            }
            check("jar-core", names.contains("com/replaymodmcp/core/AddonBootstrap.class"));
            check("jar-fabric-entry", names.contains("com/replaymodmcp/fabric/ReplayModMcpFabric.class"));
            check("jar-forge1710-entry", names.contains("com/replaymodmcp/forge/ReplayModMcpForge1710.class"));
            check("jar-forge-entry", names.contains("com/replaymodmcp/forge/ForgeEntrypoint.class"));
            check("jar-fabric-meta", names.contains("fabric.mod.json"));
            check("jar-mcmod", names.contains("mcmod.info"));
            check("jar-mods-toml", names.contains("META-INF/mods.toml"));
            check("jar-no-stubs", !names.contains("net/minecraftforge/fml/common/Mod.class")
                    && !names.contains("cpw/mods/fml/common/Mod.class")
                    && !names.contains("net/fabricmc/api/ClientModInitializer.class"));
            check("jar-no-old-forge-entry", !names.contains("com/replaymodmcp/forge/ReplayModMcpForge.class")
                    && !names.contains("com/replaymodmcp/forge/ReplayModMcpForge113.class"));
        } finally {
            jar.close();
        }
    }

    private static void testForgeAnnotation(String jarPath) throws Exception {
        URLClassLoader loader = new URLClassLoader(new URL[] {
                new java.io.File(jarPath).toURI().toURL(),
                UniversalJarTests.class.getProtectionDomain().getCodeSource().getLocation()
        }, UniversalJarTests.class.getClassLoader());
        try {
            Class<?> type = Class.forName("com.replaymodmcp.forge.ForgeEntrypoint", false, loader);
            Annotation annotation = null;
            Annotation[] annotations = type.getDeclaredAnnotations();
            for (int i = 0; i < annotations.length; i++) {
                if ("net.minecraftforge.fml.common.Mod".equals(annotations[i].annotationType().getName())) {
                    annotation = annotations[i];
                }
            }
            check("forge-mod-present", annotation != null);
            if (annotation != null) {
                Method value = annotation.annotationType().getMethod("value");
                Method modid = annotation.annotationType().getMethod("modid");
                check("forge-mod-value", "replaymodmcp".equals(value.invoke(annotation)));
                check("forge-mod-modid", "replaymodmcp".equals(modid.invoke(annotation)));
            }
            boolean hasInit = false;
            Method[] methods = type.getDeclaredMethods();
            for (int i = 0; i < methods.length; i++) {
                Annotation[] methodAnnotations = methods[i].getDeclaredAnnotations();
                for (int j = 0; j < methodAnnotations.length; j++) {
                    if ("net.minecraftforge.fml.common.Mod$EventHandler".equals(methodAnnotations[j].annotationType().getName())) {
                        hasInit = true;
                    }
                }
            }
            check("forge-event-handler", hasInit);
        } finally {
            loader.close();
        }
    }

    private static void testFml7Annotation(String jarPath) throws Exception {
        URLClassLoader loader = new URLClassLoader(new URL[] {
                new java.io.File(jarPath).toURI().toURL(),
                UniversalJarTests.class.getProtectionDomain().getCodeSource().getLocation()
        }, UniversalJarTests.class.getClassLoader());
        try {
            Class<?> type = Class.forName("com.replaymodmcp.forge.ReplayModMcpForge1710", false, loader);
            boolean found = false;
            Annotation[] annotations = type.getDeclaredAnnotations();
            for (int i = 0; i < annotations.length; i++) {
                if ("cpw.mods.fml.common.Mod".equals(annotations[i].annotationType().getName())) {
                    found = true;
                    Method modid = annotations[i].annotationType().getMethod("modid");
                    check("fml7-modid", "replaymodmcp".equals(modid.invoke(annotations[i])));
                }
            }
            check("fml7-mod-present", found);
        } finally {
            loader.close();
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("OK  " + name);
        } else {
            failed++;
            System.out.println("FAIL " + name);
        }
    }

    @SuppressWarnings("unused")
    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), Charset.forName("UTF-8"));
    }
}
