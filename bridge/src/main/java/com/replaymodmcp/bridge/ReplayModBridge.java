package com.replaymodmcp.bridge;

import com.replaymodmcp.image.Direction;
import com.replaymodmcp.image.PanoramaComposer;
import com.replaymodmcp.image.PngWriter;
import com.replaymodmcp.image.RgbImage;
import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.CameraPose;
import com.replaymodmcp.model.KeyframeValidator;
import com.replaymodmcp.model.ReplayStatus;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;

public final class ReplayModBridge implements GameBridge {
    public static final String LAYOUT =
            "1024x846 default: header; atlas UP/NORTH/DOWN/CURRENT over WEST/SOUTH/EAST/legend; bottom equirectangular panorama. Cubemap faces captured at FOV 90.";

    private final String loader;
    private final String minecraftHint;
    private final MinecraftAccess minecraft;
    private final FovSidecar fovSidecar;
    private volatile int mcpPort = 18765;

    public ReplayModBridge(String loader, String minecraftHint) {
        this.loader = loader == null ? "" : loader;
        this.minecraftHint = minecraftHint == null ? "" : minecraftHint;
        this.minecraft = new MinecraftAccess(ReplayModBridge.class.getClassLoader());
        this.fovSidecar = new FovSidecar(minecraft.gameDir());
        ClientRuntime.setScheduler(new ClientRuntime.FlushableScheduler() {
            @Override
            public void execute(Runnable runnable) {
                minecraft.runOnClient(runnable);
            }

            @Override
            public void flushDeferred() {
                minecraft.flushDeferred();
            }

            @Override
            public boolean isClientThread() {
                Object mc = minecraft.minecraft();
                if (mc == null) {
                    return false;
                }
                Object value = Reflect.invokeOptional(mc, new String[] {"isCallingFromMinecraftThread", "isSameThread", "method_18854", "func_152345_ab"});
                return value instanceof Boolean && ((Boolean) value).booleanValue();
            }

            @Override
            public boolean taskQueueLocked() {
                return minecraft.taskQueueLocked();
            }
        });
        ClientRuntime.start();
    }

    public void setMcpPort(int mcpPort) {
        this.mcpPort = mcpPort;
    }

    @Override
    public ReplayStatus status() {
        try {
            return ClientRuntime.call(new Callable<ReplayStatus>() {
                @Override
                public ReplayStatus call() {
                    return statusOnClient();
                }
            }, 10000L);
        } catch (Exception e) {
            ReplayStatus status = new ReplayStatus();
            status.replayModPresent = replayModPresent();
            status.loader = loader;
            status.minecraftVersion = firstNonEmpty(minecraft.minecraftVersion(), minecraftHint);
            status.message = e.getMessage();
            status.mcpPort = mcpPort;
            status.mcpUrl = "http://127.0.0.1:" + mcpPort + "/mcp";
            return status;
        }
    }

    @Override
    public CaptureResult captureAllDirections(final int faceSize) throws Exception {
        return captureOffClient(faceSize <= 0 ? PanoramaComposer.DEFAULT_FACE : faceSize);
    }

    @Override
    public CameraPose getCamera() {
        try {
            return ClientRuntime.call(new Callable<CameraPose>() {
                @Override
                public CameraPose call() throws Exception {
                    return minecraft.readCameraPose(requireCamera());
                }
            }, 10000L);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void setCamera(final CameraPose pose, final Long timeMs) throws Exception {
        if (timeMs != null) {
            seekTimeline(timeMs.longValue());
        }
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                Object handler = requireHandler();
                invoke(handler, "spectateCamera");
                minecraft.setCamera(requireCamera(), pose);
                return null;
            }
        }, 8000L);
    }

    @Override
    public void seekTimeline(final long timeMs) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                seekOnClient(timeMs);
                return null;
            }
        }, 25000L);
        waitUntilTime(timeMs);
    }

    @Override
    public List<CameraKeyframe> listKeyframes() throws Exception {
        return ClientRuntime.call(new Callable<List<CameraKeyframe>>() {
            @Override
            public List<CameraKeyframe> call() throws Exception {
                return listOnClient();
            }
        }, 10000L);
    }

    @Override
    public void addKeyframe(final CameraKeyframe keyframe) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                validateOne(keyframe);
                Object timeline = requireTimeline();
                if (Boolean.TRUE.equals(invoke(timeline, "isPositionKeyframe", Long.valueOf(keyframe.timeMs)))) {
                    throw new BridgeException("A position keyframe already exists at time_ms " + keyframe.timeMs);
                }
                invoke(timeline, "addPositionKeyframe",
                        Long.valueOf(keyframe.timeMs),
                        Double.valueOf(keyframe.x), Double.valueOf(keyframe.y), Double.valueOf(keyframe.z),
                        Float.valueOf(keyframe.yaw), Float.valueOf(keyframe.pitch), Float.valueOf(keyframe.roll),
                        Integer.valueOf(-1));
                fovSidecar.put(keyframe.timeMs, keyframe.fov);
                refreshPathingUi();
                requireWritten(keyframe.timeMs);
                return null;
            }
        }, 10000L);
    }

    @Override
    public void updateKeyframe(final CameraKeyframe keyframe) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                validateOne(keyframe);
                Object timeline = requireTimeline();
                if (!Boolean.TRUE.equals(invoke(timeline, "isPositionKeyframe", Long.valueOf(keyframe.timeMs)))) {
                    throw new BridgeException("No position keyframe at time_ms " + keyframe.timeMs);
                }
                if (Boolean.TRUE.equals(invoke(timeline, "isSpectatorKeyframe", Long.valueOf(keyframe.timeMs)))) {
                    throw new BridgeException("Spectator keyframes cannot be updated through this addon");
                }
                Object change = invoke(timeline, "updatePositionKeyframe",
                        Long.valueOf(keyframe.timeMs),
                        Double.valueOf(keyframe.x), Double.valueOf(keyframe.y), Double.valueOf(keyframe.z),
                        Float.valueOf(keyframe.yaw), Float.valueOf(keyframe.pitch), Float.valueOf(keyframe.roll));
                Object rawTimeline = invoke(timeline, "getTimeline");
                if (change != null && rawTimeline != null) {
                    invoke(rawTimeline, "pushChange", change);
                }
                fovSidecar.put(keyframe.timeMs, keyframe.fov);
                refreshPathingUi();
                requireWritten(keyframe.timeMs);
                return null;
            }
        }, 10000L);
    }

    @Override
    public void removeKeyframe(final long timeMs) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                Object timeline = requireTimeline();
                if (!Boolean.TRUE.equals(invoke(timeline, "isPositionKeyframe", Long.valueOf(timeMs)))) {
                    throw new BridgeException("No position keyframe at time_ms " + timeMs);
                }
                invoke(timeline, "removePositionKeyframe", Long.valueOf(timeMs));
                fovSidecar.remove(timeMs);
                refreshPathingUi();
                return null;
            }
        }, 10000L);
    }

    @Override
    public void applyCameraPath(final List<CameraKeyframe> keyframes) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                Integer duration = Integer.valueOf(durationMs());
                List<String> errors = KeyframeValidator.validatePath(keyframes, duration);
                if (!errors.isEmpty()) {
                    throw new BridgeException(join(errors));
                }
                Object timeline = requireTimeline();
                List<CameraKeyframe> existing = listOnClient();
                for (CameraKeyframe keyframe : existing) {
                    if (!keyframe.spectator) {
                        invoke(timeline, "removePositionKeyframe", Long.valueOf(keyframe.timeMs));
                    }
                }
                fovSidecar.clear();
                for (CameraKeyframe keyframe : keyframes) {
                    invoke(timeline, "addPositionKeyframe",
                            Long.valueOf(keyframe.timeMs),
                            Double.valueOf(keyframe.x), Double.valueOf(keyframe.y), Double.valueOf(keyframe.z),
                            Float.valueOf(keyframe.yaw), Float.valueOf(keyframe.pitch), Float.valueOf(keyframe.roll),
                            Integer.valueOf(-1));
                    fovSidecar.put(keyframe.timeMs, keyframe.fov);
                }
                refreshPathingUi();
                for (CameraKeyframe keyframe : keyframes) {
                    requireWritten(keyframe.timeMs);
                }
                return null;
            }
        }, 20000L);
    }

    private ReplayStatus statusOnClient() {
        ReplayStatus status = new ReplayStatus();
        status.replayModPresent = replayModPresent();
        status.loader = loader;
        status.minecraftVersion = firstNonEmpty(minecraft.minecraftVersion(), minecraftHint);
        status.replayModVersion = replayModVersion();
        status.mcpPort = mcpPort;
        status.mcpUrl = "http://127.0.0.1:" + mcpPort + "/mcp";
        Object handler = replayHandler();
        status.replayOpen = handler != null;
        if (handler == null) {
            status.message = status.replayModPresent
                    ? "ReplayMod is loaded, but no replay is open."
                    : "ReplayMod classes were not found.";
            return status;
        }
        status.durationMs = durationMs();
        status.currentTimeMs = currentTimeMs();
        status.paused = paused();
        try {
            Object camera = invoke(handler, "getCameraEntity");
            if (camera != null) {
                status.camera = minecraft.readCameraPose(camera);
            }
        } catch (Throwable t) {
            status.message = "Replay is open, but the camera could not be read: " + t.getMessage();
        }
        if (status.message == null) {
            status.message = "Replay is open.";
        }
        return status;
    }

    private CaptureResult captureOffClient(final int faceSize) throws Exception {
        final CameraPose original = ClientRuntime.call(new Callable<CameraPose>() {
            @Override
            public CameraPose call() throws Exception {
                Object handler = requireHandler();
                invoke(handler, "spectateCamera");
                Object camera = requireCamera();
                CameraPose pose = minecraft.readCameraPose(camera);
                minecraft.writeFov(90f);
                return pose;
            }
        }, 10000L);
        final long timeMs = ClientRuntime.call(new Callable<Long>() {
            @Override
            public Long call() {
                return Long.valueOf(currentTimeMs());
            }
        }, 10000L);
        Map<Direction, RgbImage> faces = new EnumMap<Direction, RgbImage>(Direction.class);
        try {
            waitForRender();
            faces.put(Direction.CURRENT, grabFace(faceSize));
            Direction[] capture = new Direction[] {
                    Direction.SOUTH, Direction.EAST, Direction.NORTH, Direction.WEST, Direction.UP, Direction.DOWN
            };
            for (final Direction direction : capture) {
                ClientRuntime.call(new Callable<Void>() {
                    @Override
                    public Void call() throws Exception {
                        Object camera = requireCamera();
                        Reflect.invoke(camera, new String[] {"setCameraRotation"},
                                Float.valueOf(direction.yaw), Float.valueOf(direction.pitch), Float.valueOf(0f));
                        return null;
                    }
                }, 10000L);
                waitForRender();
                faces.put(direction, grabFace(faceSize));
            }
        } finally {
            ClientRuntime.call(new Callable<Void>() {
                @Override
                public Void call() throws Exception {
                    Object camera = requireCamera();
                    minecraft.setCamera(camera, original);
                    minecraft.writeFov(original.fov);
                    return null;
                }
            }, 10000L);
        }

        PanoramaComposer.Request request = new PanoramaComposer.Request();
        request.faceSize = faceSize;
        request.timeMs = timeMs;
        request.x = original.x;
        request.y = original.y;
        request.z = original.z;
        request.yaw = original.yaw;
        request.pitch = original.pitch;
        request.roll = original.roll;
        request.fov = original.fov;
        request.minecraftVersion = firstNonEmpty(minecraft.minecraftVersion(), minecraftHint);
        request.loader = loader;
        request.faces = faces;
        RgbImage composed = PanoramaComposer.compose(request);
        byte[] png = PngWriter.toPng(composed);
        File dir = new File(minecraft.gameDir(), "replaymod-mcp/captures");
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date());
        File file = new File(dir, "capture-" + stamp + "-t" + timeMs + ".png");
        PngWriter.write(composed, file);
        return new CaptureResult(png, file.getAbsolutePath(), composed.width, composed.height, timeMs, original, LAYOUT);
    }

    private RgbImage grabFace(final int faceSize) throws Exception {
        return ClientRuntime.call(new Callable<RgbImage>() {
            @Override
            public RgbImage call() {
                return minecraft.captureFramebuffer().scale(faceSize, faceSize);
            }
        }, 10000L);
    }

    private void waitForRender() {
        try {
            int before = ClientRuntime.tickCount() + ClientRuntime.frameCount();
            long deadline = System.currentTimeMillis() + 500L;
            while (ClientRuntime.tickCount() + ClientRuntime.frameCount() < before + 2
                    && System.currentTimeMillis() < deadline) {
                Thread.sleep(15L);
            }
            Thread.sleep(50L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void seekOnClient(long timeMs) throws Exception {
        Object handler = requireHandler();
        int duration = durationMs();
        if (timeMs < 0 || (duration > 0 && timeMs > duration)) {
            throw new BridgeException("time_ms " + timeMs + " is outside replay duration " + duration);
        }
        ensureJumpable(handler);
        invoke(handler, "doJump", Integer.valueOf((int) timeMs), Boolean.TRUE);
        invoke(handler, "spectateCamera");
    }

    private void ensureJumpable(Object handler) throws BridgeException {
        Object sender = invoke(handler, "getReplaySender");
        if (sender == null) {
            throw new BridgeException("Replay sender is not available.");
        }
        Object async = Reflect.invokeOptional(sender, new String[] {"isAsyncMode"});
        if (Boolean.FALSE.equals(async)) {
            Reflect.invokeOptional(sender, new String[] {"setAsyncMode"}, Boolean.TRUE);
            async = Reflect.invokeOptional(sender, new String[] {"isAsyncMode"});
        }
        if (Boolean.FALSE.equals(async)) {
            throw new BridgeException("Replay is not in a jumpable async mode, so the timeline cannot seek.");
        }
    }

    private void waitUntilTime(long timeMs) throws Exception {
        long deadline = System.currentTimeMillis() + 8000L;
        int actual = -1;
        while (System.currentTimeMillis() < deadline) {
            actual = ClientRuntime.call(new Callable<Integer>() {
                @Override
                public Integer call() {
                    return Integer.valueOf(currentTimeMs());
                }
            }, 2000L).intValue();
            if (com.replaymodmcp.model.SeekCheck.reached(timeMs, actual)) {
                return;
            }
            Thread.sleep(20L);
        }
        if (!com.replaymodmcp.model.SeekCheck.reached(timeMs, actual)) {
            throw new BridgeException(com.replaymodmcp.model.SeekCheck.mismatchMessage(timeMs, actual));
        }
    }

    private void requireWritten(long timeMs) throws Exception {
        List<CameraKeyframe> keyframes = listOnClient();
        for (CameraKeyframe keyframe : keyframes) {
            if (keyframe.timeMs == timeMs) {
                return;
            }
        }
        throw new BridgeException("Keyframe at time_ms " + timeMs + " was not stored on the ReplayMod position timeline.");
    }

    private void refreshPathingUi() {
        try {
            Object simple = simplePathing();
            if (simple == null) {
                return;
            }
            Object gui = Reflect.invokeOptional(simple, new String[] {"getGuiPathing"});
            if (gui == null) {
                return;
            }
            Object timeline = Reflect.getField(gui, "timeline");
            if (timeline != null) {
                Reflect.invokeOptional(timeline, new String[] {"update", "refresh"});
            }
        } catch (Throwable ignored) {
        }
    }

    private List<CameraKeyframe> listOnClient() throws Exception {
        Object timeline = requireTimeline();
        Object path = invoke(timeline, "getPositionPath");
        Collection<?> keyframes = (Collection<?>) invoke(path, "getKeyframes");
        ClassLoader loader = timeline.getClass().getClassLoader();
        Class<?> props = Class.forName("com.replaymod.pathing.properties.CameraProperties", true, loader);
        Object positionProp = Reflect.getStaticField(props, "POSITION");
        Object rotationProp = Reflect.getStaticField(props, "ROTATION");
        List<CameraKeyframe> result = new ArrayList<CameraKeyframe>();
        for (Object keyframe : keyframes) {
            CameraKeyframe item = new CameraKeyframe();
            item.timeMs = ((Number) invoke(keyframe, "getTime")).longValue();
            Object pos = unwrapOptional(invoke(keyframe, "getValue", positionProp));
            Object rot = unwrapOptional(invoke(keyframe, "getValue", rotationProp));
            if (pos != null) {
                item.x = ((Number) invoke(pos, "getLeft")).doubleValue();
                item.y = ((Number) invoke(pos, "getMiddle")).doubleValue();
                item.z = ((Number) invoke(pos, "getRight")).doubleValue();
            }
            if (rot != null) {
                item.yaw = ((Number) invoke(rot, "getLeft")).floatValue();
                item.pitch = ((Number) invoke(rot, "getMiddle")).floatValue();
                item.roll = ((Number) invoke(rot, "getRight")).floatValue();
            }
            item.spectator = Boolean.TRUE.equals(invoke(timeline, "isSpectatorKeyframe", Long.valueOf(item.timeMs)));
            item.fov = fovSidecar.get(item.timeMs);
            result.add(item);
        }
        return result;
    }

    private void validateOne(CameraKeyframe keyframe) throws BridgeException {
        List<String> errors = KeyframeValidator.validate(keyframe, Integer.valueOf(durationMs()));
        if (!errors.isEmpty()) {
            throw new BridgeException(join(errors));
        }
    }

    private Object requireHandler() throws BridgeException {
        Object handler = replayHandler();
        if (handler == null) {
            throw new BridgeException("No replay is open. Open a ReplayMod replay first.");
        }
        return handler;
    }

    private Object requireCamera() throws BridgeException {
        Object camera = invoke(requireHandler(), "getCameraEntity");
        if (camera == null) {
            throw new BridgeException("Replay camera entity is not available.");
        }
        return camera;
    }

    private Object requireTimeline() throws BridgeException {
        requireHandler();
        Object simple = simplePathing();
        if (simple == null) {
            throw new BridgeException("ReplayMod simple pathing is not available.");
        }
        Object timeline = invoke(simple, "getCurrentTimeline");
        if (timeline == null) {
            throw new BridgeException("ReplayMod camera path timeline is not active.");
        }
        return timeline;
    }

    private Object replayHandler() {
        try {
            Class<?> type = Class.forName("com.replaymod.replay.ReplayModReplay", false, ReplayModBridge.class.getClassLoader());
            Object instance = Reflect.getStaticField(type, "instance");
            if (instance == null) {
                return null;
            }
            return invoke(instance, "getReplayHandler");
        } catch (Throwable t) {
            return null;
        }
    }

    private Object simplePathing() {
        try {
            Class<?> type = Class.forName("com.replaymod.simplepathing.ReplayModSimplePathing", false, ReplayModBridge.class.getClassLoader());
            return Reflect.getStaticField(type, "instance");
        } catch (Throwable t) {
            return null;
        }
    }

    private boolean replayModPresent() {
        try {
            Class.forName("com.replaymod.replay.ReplayModReplay", false, ReplayModBridge.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private String replayModVersion() {
        try {
            Class<?> core = Class.forName("com.replaymod.core.ReplayMod", false, ReplayModBridge.class.getClassLoader());
            Object instance = Reflect.getStaticField(core, "instance");
            if (instance != null) {
                Object version = Reflect.invokeOptional(instance, new String[] {"getVersion"});
                if (version != null) {
                    return String.valueOf(version);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private int durationMs() {
        Object handler = replayHandler();
        if (handler == null) {
            return 0;
        }
        Object value = invoke(handler, "getReplayDuration");
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private int currentTimeMs() {
        Object handler = replayHandler();
        if (handler == null) {
            return 0;
        }
        Object sender = invoke(handler, "getReplaySender");
        if (sender == null) {
            return 0;
        }
        Object value = invoke(sender, "currentTimeStamp");
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private boolean paused() {
        Object handler = replayHandler();
        if (handler == null) {
            return false;
        }
        Object sender = invoke(handler, "getReplaySender");
        Object value = Reflect.invokeOptional(sender, new String[] {"paused"});
        if (value instanceof Boolean) {
            return ((Boolean) value).booleanValue();
        }
        Object speed = Reflect.invokeOptional(sender, new String[] {"getReplaySpeed"});
        return speed instanceof Number && ((Number) speed).doubleValue() == 0d;
    }

    private static Object invoke(Object target, String name, Object... args) {
        return Reflect.invoke(target, new String[] {name}, args);
    }

    private static Object unwrapOptional(Object value) {
        if (value instanceof Optional) {
            Optional<?> optional = (Optional<?>) value;
            return optional.isPresent() ? optional.get() : null;
        }
        return value;
    }

    private static String join(List<String> errors) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < errors.size(); i++) {
            if (i > 0) {
                out.append("; ");
            }
            out.append(errors.get(i));
        }
        return out.toString();
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && a.length() > 0) {
            return a;
        }
        return b == null ? "" : b;
    }
}
