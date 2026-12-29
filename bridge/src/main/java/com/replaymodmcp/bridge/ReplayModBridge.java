package com.replaymodmcp.bridge;

import com.replaymodmcp.image.Direction;
import com.replaymodmcp.image.PanoramaComposer;
import com.replaymodmcp.image.PngWriter;
import com.replaymodmcp.image.RgbImage;
import com.replaymodmcp.image.StoryboardComposer;
import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.CameraPose;
import com.replaymodmcp.model.KeyframeValidator;
import com.replaymodmcp.model.PlaybackStatus;
import com.replaymodmcp.model.RenderRequest;
import com.replaymodmcp.model.RenderStatus;
import com.replaymodmcp.model.ReplayStatus;
import com.replaymodmcp.model.StoryboardPlan;
import com.replaymodmcp.model.StoryboardRequest;
import com.replaymodmcp.model.TimeKeyframe;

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
    private Object pathPlayer;
    private Object activeRenderer;
    private final RenderStatus renderStatus = new RenderStatus();
    private volatile boolean renderRunning;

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
    public void applyCameraPath(List<CameraKeyframe> keyframes) throws Exception {
        applyCameraPath(keyframes, null, true);
    }

    @Override
    public void applyCameraPath(final List<CameraKeyframe> keyframes, final List<TimeKeyframe> timeKeyframes, final boolean writeTimeKeyframes) throws Exception {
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
                if (writeTimeKeyframes) {
                    List<TimeKeyframe> existingTimes = listTimeOnClient();
                    for (TimeKeyframe keyframe : existingTimes) {
                        invoke(timeline, "removeTimeKeyframe", Long.valueOf(keyframe.timeMs));
                    }
                    List<TimeKeyframe> toWrite = timeKeyframes;
                    if (toWrite == null || toWrite.isEmpty()) {
                        toWrite = new ArrayList<TimeKeyframe>();
                        for (CameraKeyframe keyframe : keyframes) {
                            int timestamp = keyframe.timestampMs == null ? (int) keyframe.timeMs : keyframe.timestampMs.intValue();
                            toWrite.add(new TimeKeyframe(keyframe.timeMs, timestamp));
                        }
                    }
                    int lastTimestamp = Integer.MIN_VALUE;
                    for (TimeKeyframe keyframe : toWrite) {
                        validateTimeKeyframe(keyframe);
                        if (keyframe.timestampMs < lastTimestamp) {
                            throw new BridgeException("Time keyframe timestamps must not go backwards.");
                        }
                        lastTimestamp = keyframe.timestampMs;
                        invoke(timeline, "addTimeKeyframe", Long.valueOf(keyframe.timeMs), Integer.valueOf(keyframe.timestampMs));
                    }
                    for (TimeKeyframe keyframe : toWrite) {
                        requireTimeWritten(keyframe.timeMs);
                    }
                }
                refreshPathingUi();
                for (CameraKeyframe keyframe : keyframes) {
                    requireWritten(keyframe.timeMs);
                }
                return null;
            }
        }, 20000L);
    }

    @Override
    public List<TimeKeyframe> listTimeKeyframes() throws Exception {
        return ClientRuntime.call(new Callable<List<TimeKeyframe>>() {
            @Override
            public List<TimeKeyframe> call() throws Exception {
                return listTimeOnClient();
            }
        }, 10000L);
    }

    @Override
    public void addTimeKeyframe(final TimeKeyframe keyframe) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                validateTimeKeyframe(keyframe);
                Object timeline = requireTimeline();
                if (Boolean.TRUE.equals(invoke(timeline, "isTimeKeyframe", Long.valueOf(keyframe.timeMs)))) {
                    throw new BridgeException("A time keyframe already exists at time_ms " + keyframe.timeMs);
                }
                invoke(timeline, "addTimeKeyframe", Long.valueOf(keyframe.timeMs), Integer.valueOf(keyframe.timestampMs));
                refreshPathingUi();
                requireTimeWritten(keyframe.timeMs);
                return null;
            }
        }, 10000L);
    }

    @Override
    public void updateTimeKeyframe(final TimeKeyframe keyframe) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                validateTimeKeyframe(keyframe);
                Object timeline = requireTimeline();
                if (!Boolean.TRUE.equals(invoke(timeline, "isTimeKeyframe", Long.valueOf(keyframe.timeMs)))) {
                    throw new BridgeException("No time keyframe at time_ms " + keyframe.timeMs);
                }
                Object change = invoke(timeline, "updateTimeKeyframe", Long.valueOf(keyframe.timeMs), Integer.valueOf(keyframe.timestampMs));
                Object rawTimeline = invoke(timeline, "getTimeline");
                if (change != null && rawTimeline != null) {
                    invoke(rawTimeline, "pushChange", change);
                }
                refreshPathingUi();
                requireTimeWritten(keyframe.timeMs);
                return null;
            }
        }, 10000L);
    }

    @Override
    public void removeTimeKeyframe(final long timeMs) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                Object timeline = requireTimeline();
                if (!Boolean.TRUE.equals(invoke(timeline, "isTimeKeyframe", Long.valueOf(timeMs)))) {
                    throw new BridgeException("No time keyframe at time_ms " + timeMs);
                }
                invoke(timeline, "removeTimeKeyframe", Long.valueOf(timeMs));
                refreshPathingUi();
                return null;
            }
        }, 10000L);
    }

    @Override
    public void setReplayPaused(final boolean paused) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                Object sender = invoke(requireHandler(), "getReplaySender");
                Reflect.invoke(sender, new String[] {"setReplaySpeed"}, Double.valueOf(paused ? 0d : 1d));
                return null;
            }
        }, 8000L);
    }

    @Override
    public PlaybackStatus playPath(final Long fromMs) throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                stopPathOnClient();
                Object timeline = requireTimeline();
                List<CameraKeyframe> positions = listOnClient();
                List<TimeKeyframe> times = listTimeOnClient();
                int positionCount = 0;
                for (CameraKeyframe keyframe : positions) {
                    if (!keyframe.spectator) {
                        positionCount++;
                    }
                }
                if (positionCount < 2 || times.size() < 2) {
                    throw new BridgeException("Path playback needs at least two position keyframes and two time keyframes.");
                }
                int last = Integer.MIN_VALUE;
                for (TimeKeyframe keyframe : times) {
                    if (keyframe.timestampMs < last) {
                        throw new BridgeException("Time keyframe timestamps must not go backwards.");
                    }
                    last = keyframe.timestampMs;
                }
                Object cloned = cloneTimeline(timeline);
                Object timePath = invoke(newTimeline(cloned), "getTimePath");
                Reflect.invokeOptional(timePath, new String[] {"setActive"}, Boolean.TRUE);
                Object handler = requireHandler();
                Class<?> playerType = Class.forName("com.replaymod.pathing.player.RealtimeTimelinePlayer", true, loader());
                Class<?> handlerType = Class.forName("com.replaymod.replay.ReplayHandler", true, loader());
                Class<?> timelineType = Class.forName("com.replaymod.replaystudio.pathing.path.Timeline", true, loader());
                pathPlayer = playerType.getConstructor(handlerType).newInstance(handler);
                long start = fromMs == null ? 0L : fromMs.longValue();
                java.lang.reflect.Method startMethod = pathPlayer.getClass().getMethod("start", timelineType, Long.TYPE);
                startMethod.invoke(pathPlayer, cloned, Long.valueOf(start));
                return null;
            }
        }, 15000L);
        return playbackStatus();
    }

    @Override
    public PlaybackStatus stopPath() throws Exception {
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                stopPathOnClient();
                return null;
            }
        }, 8000L);
        return playbackStatus();
    }

    @Override
    public PlaybackStatus playbackStatus() throws Exception {
        return ClientRuntime.call(new Callable<PlaybackStatus>() {
            @Override
            public PlaybackStatus call() {
                PlaybackStatus status = new PlaybackStatus();
                status.playing = pathPlayer != null && Boolean.TRUE.equals(Reflect.invokeOptional(pathPlayer, new String[] {"isActive"}));
                Object passed = pathPlayer == null ? null : Reflect.invokeOptional(pathPlayer, new String[] {"getTimePassed"});
                status.pathTimeMs = passed instanceof Number ? ((Number) passed).longValue() : 0L;
                status.replayTimestampMs = currentTimeMs();
                status.paused = paused();
                status.message = status.playing ? "Path playback is running." : "Path playback is stopped.";
                return status;
            }
        }, 8000L);
    }

    @Override
    public CaptureResult previewKeyframes(final StoryboardRequest request) throws Exception {
        stopPath();
        final CameraPose original = getCamera();
        final int originalTime = status().currentTimeMs;
        final boolean originalPaused = status().paused;
        setReplayPaused(true);
        List<StoryboardPlan.Frame> frames = StoryboardPlan.select(listKeyframes(), listTimeKeyframes(), request);
        List<StoryboardComposer.Tile> tiles = new ArrayList<StoryboardComposer.Tile>();
        try {
            for (StoryboardPlan.Frame frame : frames) {
                seekTimeline(frame.timestampMs);
                final CameraPose pose = new CameraPose(frame.pose.x, frame.pose.y, frame.pose.z,
                        frame.pose.yaw, frame.pose.pitch, frame.pose.roll,
                        frame.pose.fov == null ? original.fov : frame.pose.fov.floatValue());
                setCamera(pose, null);
                waitForRender();
                final int tileWidth = request.tileWidth;
                final int tileHeight = request.tileHeight;
                RgbImage view = ClientRuntime.call(new Callable<RgbImage>() {
                    @Override
                    public RgbImage call() {
                        return minecraft.captureFramebuffer().scale(tileWidth, tileHeight);
                    }
                }, 10000L);
                StoryboardComposer.Tile tile = new StoryboardComposer.Tile();
                tile.frame = frame;
                tile.view = view;
                tiles.add(tile);
            }
        } finally {
            try {
                seekTimeline(originalTime);
                setCamera(original, null);
                setReplayPaused(originalPaused);
            } catch (Exception ignored) {
            }
        }
        RgbImage sheet = StoryboardComposer.compose(tiles, request.tileWidth, request.tileHeight);
        byte[] png = PngWriter.toPng(sheet);
        File dir = new File(minecraft.gameDir(), "replaymod-mcp/captures");
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date());
        File file = new File(dir, "storyboard-" + stamp + ".png");
        PngWriter.write(sheet, file);
        return new CaptureResult(png, file.getAbsolutePath(), sheet.width, sheet.height, originalTime, original,
                "storyboard tiles=" + tiles.size());
    }

    @Override
    public RenderStatus startRender(final RenderRequest request) throws Exception {
        List<String> errors = request.validate();
        if (!errors.isEmpty()) {
            throw new BridgeException(join(errors));
        }
        if (renderRunning) {
            throw new BridgeException("A render is already running.");
        }
        ClientRuntime.call(new Callable<Void>() {
            @Override
            public Void call() throws Exception {
                stopPathOnClient();
                Object spTimeline = requireTimeline();
                List<TimeKeyframe> times = listTimeOnClient();
                int positions = 0;
                for (CameraKeyframe keyframe : listOnClient()) {
                    if (!keyframe.spectator) {
                        positions++;
                    }
                }
                if (positions < 2 || times.size() < 2) {
                    throw new BridgeException("Rendering needs at least two position keyframes and two time keyframes.");
                }
                Object cloned = cloneTimeline(spTimeline);
                Object settings = createRenderSettings(request);
                Object handler = requireHandler();
                Class<?> rendererType = Class.forName("com.replaymod.render.rendering.VideoRenderer", true, loader());
                try {
                    Class<?> settingsType = Class.forName("com.replaymod.render.RenderSettings", true, loader());
                    Class<?> handlerType = Class.forName("com.replaymod.replay.ReplayHandler", true, loader());
                    Class<?> timelineType = Class.forName("com.replaymod.replaystudio.pathing.path.Timeline", true, loader());
                    activeRenderer = rendererType.getConstructor(settingsType, handlerType, timelineType)
                            .newInstance(settings, handler, cloned);
                } catch (Throwable t) {
                    throw new BridgeException(renderFailureMessage(t), t);
                }
                Object output = Reflect.invokeOptional(settings, new String[] {"getOutputFile"});
                renderStatus.state = "rendering";
                renderStatus.framesDone = 0;
                renderStatus.totalFrames = 0;
                renderStatus.percent = 0;
                renderStatus.error = "";
                renderStatus.outputPath = output instanceof File ? ((File) output).getAbsolutePath() : "";
                renderStatus.width = request.width;
                renderStatus.height = request.height;
                renderStatus.fps = request.fps;
                renderStatus.bitrate = request.bitrate;
                renderRunning = true;
                return null;
            }
        }, 20000L);
        ClientRuntime.runLater(new Runnable() {
            @Override
            public void run() {
                Object renderer = activeRenderer;
                try {
                    if (renderer == null) {
                        throw new BridgeException("Video renderer was not created.");
                    }
                    Object finished = invoke(renderer, "renderVideo");
                    refreshRenderProgress();
                    if (Boolean.FALSE.equals(finished) || Boolean.TRUE.equals(Reflect.invokeOptional(renderer, new String[] {"hasFailed"}))) {
                        renderStatus.state = "failed";
                        if (renderStatus.error.length() == 0) {
                            renderStatus.error = "ReplayMod render did not finish.";
                        }
                    } else {
                        renderStatus.state = "finished";
                        renderStatus.percent = 100;
                    }
                } catch (Throwable t) {
                    renderStatus.state = "failed";
                    renderStatus.error = renderFailureMessage(t);
                } finally {
                    renderRunning = false;
                }
            }
        });
        return renderStatus();
    }

    @Override
    public RenderStatus renderStatus() {
        refreshRenderProgress();
        RenderStatus copy = new RenderStatus();
        copy.state = renderStatus.state;
        copy.framesDone = renderStatus.framesDone;
        copy.totalFrames = renderStatus.totalFrames;
        copy.percent = renderStatus.percent;
        copy.outputPath = renderStatus.outputPath;
        copy.error = renderStatus.error;
        copy.width = renderStatus.width;
        copy.height = renderStatus.height;
        copy.fps = renderStatus.fps;
        copy.bitrate = renderStatus.bitrate;
        return copy;
    }

    @Override
    public RenderStatus cancelRender() throws Exception {
        Object renderer = activeRenderer;
        if (renderer != null && renderRunning) {
            Reflect.invokeOptional(renderer, new String[] {"cancel"});
            renderStatus.state = "failed";
            renderStatus.error = "Render cancelled.";
        }
        return renderStatus();
    }

    private void refreshRenderProgress() {
        Object renderer = activeRenderer;
        if (renderer == null) {
            return;
        }
        Object done = Reflect.invokeOptional(renderer, new String[] {"getFramesDone"});
        Object total = Reflect.invokeOptional(renderer, new String[] {"getTotalFrames"});
        if (done instanceof Number) {
            renderStatus.framesDone = ((Number) done).intValue();
        }
        if (total instanceof Number) {
            renderStatus.totalFrames = ((Number) total).intValue();
        }
        if (renderStatus.totalFrames > 0) {
            renderStatus.percent = renderStatus.framesDone * 100.0 / renderStatus.totalFrames;
        }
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
        pauseSender(handler);
        ensureJumpable(handler);
        invoke(handler, "doJump", Integer.valueOf((int) timeMs), Boolean.TRUE);
        pauseSender(handler);
        invoke(handler, "spectateCamera");
    }

    private void pauseSender(Object handler) {
        Object sender = invoke(handler, "getReplaySender");
        if (sender != null) {
            Reflect.invokeOptional(sender, new String[] {"setReplaySpeed"}, Double.valueOf(0d));
        }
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
                ClientRuntime.call(new Callable<Void>() {
                    @Override
                    public Void call() {
                        Object handler = replayHandler();
                        if (handler != null) {
                            pauseSender(handler);
                        }
                        return null;
                    }
                }, 2000L);
                return;
            }
            Thread.sleep(20L);
        }
        if (!com.replaymodmcp.model.SeekCheck.reached(timeMs, actual)) {
            throw new BridgeException(com.replaymodmcp.model.SeekCheck.mismatchMessage(timeMs, actual));
        }
    }

    private List<TimeKeyframe> listTimeOnClient() throws Exception {
        Object timeline = requireTimeline();
        Object path = invoke(timeline, "getTimePath");
        Collection<?> keyframes = (Collection<?>) invoke(path, "getKeyframes");
        Class<?> props = Class.forName("com.replaymod.pathing.properties.TimestampProperty", true, loader());
        Object timestampProp = Reflect.getStaticField(props, "PROPERTY");
        List<TimeKeyframe> result = new ArrayList<TimeKeyframe>();
        for (Object keyframe : keyframes) {
            TimeKeyframe item = new TimeKeyframe();
            item.timeMs = ((Number) invoke(keyframe, "getTime")).longValue();
            Object timestamp = unwrapOptional(invoke(keyframe, "getValue", timestampProp));
            item.timestampMs = timestamp instanceof Number ? ((Number) timestamp).intValue() : 0;
            result.add(item);
        }
        return result;
    }

    private void validateTimeKeyframe(TimeKeyframe keyframe) throws BridgeException {
        if (keyframe == null) {
            throw new BridgeException("time keyframe is required");
        }
        if (keyframe.timeMs < 0) {
            throw new BridgeException("time_ms must be >= 0");
        }
        if (keyframe.timestampMs < 0) {
            throw new BridgeException("timestamp_ms must be >= 0");
        }
        int duration = durationMs();
        if (duration > 0 && keyframe.timestampMs > duration) {
            throw new BridgeException("timestamp_ms " + keyframe.timestampMs + " is past replay duration " + duration);
        }
    }

    private void requireTimeWritten(long timeMs) throws Exception {
        for (TimeKeyframe keyframe : listTimeOnClient()) {
            if (keyframe.timeMs == timeMs) {
                return;
            }
        }
        throw new BridgeException("Time keyframe at time_ms " + timeMs + " was not stored on the ReplayMod time timeline.");
    }

    private void stopPathOnClient() {
        if (pathPlayer == null) {
            return;
        }
        Object active = Reflect.invokeOptional(pathPlayer, new String[] {"isActive"});
        if (Boolean.TRUE.equals(active)) {
            Object future = Reflect.invokeOptional(pathPlayer, new String[] {"getFuture"});
            if (future != null) {
                Reflect.invokeOptional(future, new String[] {"cancel"}, Boolean.FALSE);
            }
            Reflect.invokeOptional(pathPlayer, new String[] {"onTick"});
        }
        Reflect.invokeOptional(pathPlayer, new String[] {"unregister"});
        pathPlayer = null;
        Object handler = replayHandler();
        if (handler != null) {
            pauseSender(handler);
        }
    }

    private Object cloneTimeline(Object spTimeline) throws Exception {
        Class<?> serializationType = Class.forName("com.replaymod.replaystudio.pathing.serialize.TimelineSerialization", true, loader());
        Object serialization = serializationType.getConstructor(
                Class.forName("com.replaymod.replaystudio.pathing.PathingRegistry", true, loader()),
                Class.forName("com.replaymod.replaystudio.replay.ReplayFile", true, loader())
        ).newInstance(spTimeline, null);
        Map<String, Object> source = new java.util.LinkedHashMap<String, Object>();
        source.put("", invoke(spTimeline, "getTimeline"));
        String json = String.valueOf(invoke(serialization, "serialize", source));
        Object loaded = invoke(serialization, "deserialize", json);
        Object timeline = loaded instanceof Map ? ((Map<?, ?>) loaded).get("") : null;
        if (timeline == null) {
            throw new BridgeException("Could not clone the ReplayMod timeline for playback or rendering.");
        }
        Object paths = invoke(timeline, "getPaths");
        if (paths instanceof Collection) {
            for (Object path : (Collection<?>) paths) {
                Reflect.invokeOptional(path, new String[] {"updateAll"});
            }
        }
        return timeline;
    }

    private Object newTimeline(Object timeline) throws Exception {
        Class<?> type = Class.forName("com.replaymod.simplepathing.SPTimeline", true, loader());
        Class<?> timelineType = Class.forName("com.replaymod.replaystudio.pathing.path.Timeline", true, loader());
        return type.getConstructor(timelineType).newInstance(timeline);
    }

    private Object createRenderSettings(RenderRequest request) throws Exception {
        Class<?> renderMod = Class.forName("com.replaymod.render.ReplayModRender", true, loader());
        Object instance = Reflect.getStaticField(renderMod, "instance");
        if (instance == null) {
            throw new BridgeException("ReplayMod render module is not available.");
        }
        Object folderObj = invoke(instance, "getVideoFolder");
        if (!(folderObj instanceof File)) {
            throw new BridgeException("ReplayMod video folder is not available.");
        }
        File folder = (File) folderObj;
        String filename = request.outputFilename == null || request.outputFilename.length() == 0
                ? "replaymod-mcp-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".mp4"
                : request.outputFilename;
        if (!filename.toLowerCase().endsWith(".mp4")) {
            filename = filename + ".mp4";
        }
        File output = new File(folder, filename);
        Class<?> settingsType = Class.forName("com.replaymod.render.RenderSettings", true, loader());
        Object method = enumValue(settingsType, "RenderMethod", "DEFAULT");
        Object preset = enumValue(settingsType, "EncodingPreset", "MP4_CUSTOM");
        Object antiAlias = enumValue(settingsType, "AntiAliasing", "NONE");
        String exportArgs = String.valueOf(invoke(preset, "getValue"));
        java.lang.reflect.Constructor<?> chosen = null;
        for (java.lang.reflect.Constructor<?> constructor : settingsType.getConstructors()) {
            int arity = constructor.getParameterTypes().length;
            if (arity >= 19 && (chosen == null || arity > chosen.getParameterTypes().length)) {
                chosen = constructor;
            }
        }
        if (chosen == null) {
            throw new BridgeException("This ReplayMod version has no usable RenderSettings constructor.");
        }
        Class<?>[] types = chosen.getParameterTypes();
        Object[] args = new Object[types.length];
        int ints = 0;
        int bools = 0;
        int strings = 0;
        for (int i = 0; i < types.length; i++) {
            Class<?> type = types[i];
            if (type.getName().endsWith("RenderMethod")) {
                args[i] = method;
            } else if (type.getName().endsWith("EncodingPreset")) {
                args[i] = preset;
            } else if (type.getName().endsWith("AntiAliasing")) {
                args[i] = antiAlias;
            } else if (type == Integer.TYPE) {
                ints++;
                if (ints == 1) {
                    args[i] = Integer.valueOf(request.width);
                } else if (ints == 2) {
                    args[i] = Integer.valueOf(request.height);
                } else if (ints == 3) {
                    args[i] = Integer.valueOf(request.fps);
                } else if (ints == 4) {
                    args[i] = Integer.valueOf(request.bitrate);
                } else if (ints == 5) {
                    args[i] = Integer.valueOf(360);
                } else {
                    args[i] = Integer.valueOf(180);
                }
            } else if (File.class.isAssignableFrom(type)) {
                args[i] = output;
            } else if (type == Boolean.TYPE) {
                bools++;
                args[i] = Boolean.valueOf(bools == 1);
            } else if (type == String.class) {
                strings++;
                args[i] = strings == 1 ? "" : exportArgs;
            } else {
                args[i] = null;
            }
        }
        return chosen.newInstance(args);
    }

    private Object enumValue(Class<?> owner, String nested, String name) throws Exception {
        Class<?> type = Class.forName(owner.getName() + "$" + nested, true, loader());
        return Enum.valueOf(type.asSubclass(Enum.class), name);
    }

    private static String renderFailureMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String name = current.getClass().getName();
        String message = current.getMessage() == null ? current.toString() : current.getMessage();
        if (name.contains("NoFFmpeg") || message.toLowerCase().contains("ffmpeg")) {
            return "ReplayMod could not start FFmpeg: " + message;
        }
        return "ReplayMod render failed: " + message;
    }

    private ClassLoader loader() {
        return ReplayModBridge.class.getClassLoader();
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
