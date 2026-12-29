package com.replaymodmcp.bridge;

import com.replaymodmcp.image.RgbImage;
import com.replaymodmcp.model.CameraPose;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class MinecraftAccess {
    private static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> DEFERRED =
            new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();
    private static final java.util.concurrent.atomic.AtomicBoolean FLUSH_SCHEDULED =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private final ClassLoader loader;
    private Class<?> minecraftClass;
    private Object minecraft;

    MinecraftAccess(ClassLoader loader) {
        this.loader = loader;
    }

    synchronized Object minecraft() {
        if (minecraft != null) {
            return minecraft;
        }
        minecraftClass = Reflect.findClass(loader,
                "net.minecraft.client.Minecraft",
                "net.minecraft.class_310");
        if (minecraftClass == null) {
            return null;
        }
        Object instance = Reflect.invokeStatic(minecraftClass,
                new String[] {"getMinecraft", "getInstance", "func_71410_x", "method_1551", "get"},
                new Class<?>[0]);
        if (instance == null) {
            instance = Reflect.getStaticField(minecraftClass, "theMinecraft", "instance", "field_71432_P", "field_1700");
        }
        minecraft = instance;
        return minecraft;
    }

    String minecraftVersion() {
        Object mc = minecraft();
        if (mc == null) {
            return "";
        }
        Object version = Reflect.invokeOptional(mc, new String[] {"getVersion", "getLaunchedVersion", "method_1515"});
        if (version != null) {
            return String.valueOf(version);
        }
        Class<?> shared = Reflect.findClass(loader, "net.minecraft.SharedConstants", "net.minecraft.class_155");
        if (shared != null) {
            Object current = Reflect.invokeStatic(shared, new String[] {"getCurrentVersion", "method_16673"}, new Class<?>[0]);
            if (current != null) {
                Object name = Reflect.invokeOptional(current, new String[] {"getName", "getId", "method_48019", "method_48018"});
                if (name != null) {
                    return String.valueOf(name);
                }
                return String.valueOf(current);
            }
        }
        return "";
    }

    File gameDir() {
        Object mc = minecraft();
        if (mc != null) {
            Object dir = Reflect.invokeOptional(mc, new String[] {"getGameDirectory", "getRunDirectory", "method_1478", "method_1507"});
            // method_1507 is setScreen on some versions; ignore non-File
            if (dir instanceof File) {
                return (File) dir;
            }
            Object field = Reflect.getField(mc, "gameDir", "runDirectory", "field_71412_D", "field_1697");
            if (field instanceof File) {
                return (File) field;
            }
            Object mcDataDir = Reflect.getField(mc, "mcDataDir", "field_71412_D");
            if (mcDataDir instanceof File) {
                return (File) mcDataDir;
            }
        }
        return new File(".");
    }

    void runOnClient(final Runnable runnable) {
        Object mc = minecraft();
        if (mc == null) {
            runnable.run();
            return;
        }
        if (isClientThread(mc) && !taskQueueLocked()) {
            runnable.run();
            return;
        }
        // Minecraft 1.8-1.12 runs scheduled tasks while holding the queue lock.
        // ReplayMod packet seeks call executeTaskQueue, which throws or stalls in that state.
        // Queue the work and run it later from a tick, or from ReplayMod's lock-free scheduler.
        defer(runnable);
        requestLockFreeFlush();
    }

    void flushDeferred() {
        if (taskQueueLocked()) {
            return;
        }
        Runnable next;
        while ((next = DEFERRED.poll()) != null) {
            if (taskQueueLocked()) {
                DEFERRED.add(next);
                return;
            }
            next.run();
        }
    }

    private void requestLockFreeFlush() {
        if (!FLUSH_SCHEDULED.compareAndSet(false, true)) {
            return;
        }
        Runnable flush = new Runnable() {
            @Override
            public void run() {
                FLUSH_SCHEDULED.set(false);
                if (taskQueueLocked()) {
                    // Still inside Minecraft's scheduled-task lock. Leave the work queued;
                    // the next client tick or render frame runs it after the lock is released.
                    return;
                }
                flushDeferred();
            }
        };
        if (runLaterWithoutLock(flush)) {
            return;
        }
        Object mc = minecraft();
        Method execute = mc == null ? null : Reflect.findMethodByArity(mc.getClass(),
                new String[] {"execute", "addScheduledTask", "tell", "func_152344_a", "method_18859", "method_20493"}, 1);
        if (execute != null) {
            try {
                execute.setAccessible(true);
                execute.invoke(mc, flush);
                return;
            } catch (Throwable ignored) {
            }
        }
        FLUSH_SCHEDULED.set(false);
    }

    boolean taskQueueLocked() {
        Object queue = scheduledTasks();
        return queue != null && Thread.holdsLock(queue);
    }

    private boolean isClientThread(Object mc) {
        Object value = Reflect.invokeOptional(mc, new String[] {"isCallingFromMinecraftThread", "isSameThread", "method_18854", "func_152345_ab"});
        return value instanceof Boolean && ((Boolean) value).booleanValue();
    }

    private boolean runLaterWithoutLock(Runnable runnable) {
        try {
            Class<?> type = Class.forName("com.replaymod.core.ReplayMod", false, loader);
            Object instance = Reflect.getStaticField(type, "instance");
            if (instance == null) {
                return false;
            }
            Method method = Reflect.findMethodByArity(instance.getClass(), new String[] {"runLaterWithoutLock"}, 1);
            if (method == null) {
                return false;
            }
            method.setAccessible(true);
            method.invoke(instance, runnable);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private Object scheduledTasks() {
        Object mc = minecraft();
        if (mc == null) {
            return null;
        }
        Object queue = Reflect.invokeOptional(mc, new String[] {"getScheduledTasks"});
        if (queue != null) {
            return queue;
        }
        return Reflect.getField(mc, "scheduledTasks", "field_152351_aB", "pendingTasks", "field_17404");
    }

    private void defer(Runnable runnable) {
        DEFERRED.add(runnable);
    }

    CameraPose readCameraPose(Object cameraEntity) {
        CameraPose pose = new CameraPose();
        pose.x = readDouble(cameraEntity, "getX", "getPosX", "method_23317", "func_174811_aO", "posX", "field_70165_t", "field_5976");
        pose.y = readDouble(cameraEntity, "getY", "getPosY", "method_23318", "posY", "field_70163_u", "field_5975");
        pose.z = readDouble(cameraEntity, "getZ", "getPosZ", "method_23321", "posZ", "field_70161_v", "field_5974");
        pose.yaw = (float) readDouble(cameraEntity, "getYaw", "getYRot", "method_36454", "rotationYaw", "field_70177_z", "field_6031");
        pose.pitch = (float) readDouble(cameraEntity, "getPitch", "getXRot", "method_36455", "rotationPitch", "field_70125_A", "field_5965");
        Object roll = Reflect.getField(cameraEntity, "roll");
        pose.roll = roll instanceof Number ? ((Number) roll).floatValue() : 0f;
        pose.fov = readFov();
        return pose;
    }

    void setCamera(Object cameraEntity, CameraPose pose) {
        Reflect.invoke(cameraEntity, new String[] {"setCameraPosition"},
                Double.valueOf(pose.x), Double.valueOf(pose.y), Double.valueOf(pose.z));
        Reflect.invoke(cameraEntity, new String[] {"setCameraRotation"},
                Float.valueOf(pose.yaw), Float.valueOf(pose.pitch), Float.valueOf(pose.roll));
        if (pose.fov > 0f) {
            writeFov(pose.fov);
        }
    }

    float readFov() {
        Object mc = minecraft();
        if (mc == null) {
            return 70f;
        }
        Object options = Reflect.invokeOptional(mc, new String[] {"getOptions", "method_1690"});
        if (options == null) {
            options = Reflect.getField(mc, "options", "gameSettings", "field_71474_y", "field_1690");
        }
        if (options == null) {
            return 70f;
        }
        Object fov = Reflect.getField(options, "fov", "fovSetting", "field_74334_X", "field_1826");
        if (fov instanceof Number) {
            return ((Number) fov).floatValue();
        }
        Object option = Reflect.invokeOptional(options, new String[] {"getFov", "fov"});
        if (option instanceof Number) {
            return ((Number) option).floatValue();
        }
        Object value = Reflect.invokeOptional(option, new String[] {"get", "getValue", "method_41753"});
        if (value instanceof Number) {
            return ((Number) value).floatValue();
        }
        return 70f;
    }

    void writeFov(float fov) {
        Object mc = minecraft();
        if (mc == null) {
            return;
        }
        Object options = Reflect.invokeOptional(mc, new String[] {"getOptions", "method_1690"});
        if (options == null) {
            options = Reflect.getField(mc, "options", "gameSettings", "field_71474_y", "field_1690");
        }
        if (options == null) {
            return;
        }
        try {
            if (Reflect.findField(options.getClass(), "fovSetting", "field_74334_X") != null) {
                Reflect.setField(options, Float.valueOf(fov), "fovSetting", "field_74334_X");
                return;
            }
        } catch (Throwable ignored) {
        }
        Object option = Reflect.invokeOptional(options, new String[] {"getFov", "fov"});
        if (option != null) {
            try {
                Reflect.invoke(option, new String[] {"set", "setValue", "method_41748"}, Integer.valueOf(Math.round(fov)));
            } catch (Throwable ignored) {
                try {
                    Reflect.invoke(option, new String[] {"set", "setValue", "method_41748"}, Double.valueOf(fov));
                } catch (Throwable ignored2) {
                }
            }
        }
    }

    RgbImage captureFramebuffer() {
        Object mc = minecraft();
        if (mc == null) {
            throw new IllegalStateException("Minecraft client is not available");
        }
        Object framebuffer = Reflect.invokeOptional(mc, new String[] {"getFramebuffer", "getMainRenderTarget", "method_1522", "func_147110_a"});
        if (framebuffer == null) {
            framebuffer = Reflect.getField(mc, "framebuffer", "mainRenderTarget", "field_147124_at", "field_1689");
        }
        int width = 0;
        int height = 0;
        if (framebuffer != null) {
            width = readInt(framebuffer, "framebufferWidth", "width", "viewWidth", "field_147622_a", "field_1482", "field_147621_c");
            height = readInt(framebuffer, "framebufferHeight", "height", "viewHeight", "field_147620_b", "field_1481", "field_147618_d");
            bindFramebuffer(framebuffer);
        }
        if (width <= 0 || height <= 0) {
            width = readInt(mc, "displayWidth", "field_71443_c");
            height = readInt(mc, "displayHeight", "field_71440_d");
        }
        if (width <= 0 || height <= 0) {
            Object window = Reflect.invokeOptional(mc, new String[] {"getWindow", "method_22683"});
            if (window != null) {
                width = readInt(window, "getWidth", "getFramebufferWidth", "method_4480", "method_4489");
                height = readInt(window, "getHeight", "getFramebufferHeight", "method_4507", "method_4506");
            }
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalStateException("Unable to determine framebuffer size");
        }
        ByteBuffer buffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder());
        glReadPixels(width, height, buffer);
        RgbImage image = new RgbImage(width, height);
        for (int y = 0; y < height; y++) {
            int srcY = height - 1 - y;
            for (int x = 0; x < width; x++) {
                int i = (srcY * width + x) * 4;
                int r = buffer.get(i) & 0xFF;
                int g = buffer.get(i + 1) & 0xFF;
                int b = buffer.get(i + 2) & 0xFF;
                image.set(x, y, (r << 16) | (g << 8) | b);
            }
        }
        return image;
    }

    private void bindFramebuffer(Object framebuffer) {
        try {
            Reflect.invokeOptional(framebuffer, new String[] {"bindFramebuffer", "bindWrite", "method_1235", "func_147610_a"}, Boolean.TRUE);
        } catch (Throwable ignored) {
        }
        try {
            Method bind = Reflect.findMethodByArity(framebuffer.getClass(), new String[] {"bindFramebuffer", "func_147610_a", "method_1235"}, 1);
            if (bind != null) {
                bind.setAccessible(true);
                Class<?> param = bind.getParameterTypes()[0];
                if (param == boolean.class || param == Boolean.class) {
                    bind.invoke(framebuffer, Boolean.TRUE);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void glReadPixels(int width, int height, ByteBuffer buffer) {
        Class<?> gl11 = Reflect.findClass(loader, "org.lwjgl.opengl.GL11");
        if (gl11 == null) {
            throw new IllegalStateException("LWJGL GL11 is not available");
        }
        Integer glRgba = staticInt(gl11, "GL_RGBA", 0x1908);
        Integer glUnsignedByte = staticInt(gl11, "GL_UNSIGNED_BYTE", 0x1401);
        try {
            Method method = gl11.getMethod("glReadPixels", int.class, int.class, int.class, int.class, int.class, int.class, ByteBuffer.class);
            method.invoke(null, Integer.valueOf(0), Integer.valueOf(0), Integer.valueOf(width), Integer.valueOf(height), glRgba, glUnsignedByte, buffer);
        } catch (Throwable t) {
            throw Reflect.wrap(t);
        }
    }

    private static Integer staticInt(Class<?> type, String name, int fallback) {
        try {
            java.lang.reflect.Field field = type.getField(name);
            return Integer.valueOf(field.getInt(null));
        } catch (Throwable ignored) {
            return Integer.valueOf(fallback);
        }
    }

    private double readDouble(Object target, String... names) {
        for (String name : names) {
            Object value = Reflect.invokeOptional(target, new String[] {name});
            if (value instanceof Number) {
                return ((Number) value).doubleValue();
            }
            Object field = Reflect.getField(target, name);
            if (field instanceof Number) {
                return ((Number) field).doubleValue();
            }
        }
        return 0d;
    }

    private int readInt(Object target, String... names) {
        if (target == null) {
            return 0;
        }
        for (String name : names) {
            Object value = Reflect.invokeOptional(target, new String[] {name});
            if (value instanceof Number) {
                return ((Number) value).intValue();
            }
            Object field = Reflect.getField(target, name);
            if (field instanceof Number) {
                return ((Number) field).intValue();
            }
        }
        return 0;
    }
}
