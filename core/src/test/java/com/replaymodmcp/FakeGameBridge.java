package com.replaymodmcp;

import com.replaymodmcp.bridge.GameBridge;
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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class FakeGameBridge implements GameBridge {
    public boolean replayOpen = true;
    public int durationMs = 60000;
    public int currentTimeMs = 1500;
    public CameraPose camera = new CameraPose(10, 64, -3, 90, 10, 0, 70);
    public final List<CameraKeyframe> keyframes = new ArrayList<CameraKeyframe>();
    public final List<TimeKeyframe> timeKeyframes = new ArrayList<TimeKeyframe>();
    public boolean stickSeek;
    public boolean silentWrites;
    public boolean paused = true;
    public boolean playing;
    public long pathTimeMs;
    public final RenderStatus render = new RenderStatus();
    public boolean renderFails;

    @Override
    public ReplayStatus status() {
        ReplayStatus status = new ReplayStatus();
        status.replayOpen = replayOpen;
        status.replayModPresent = true;
        status.minecraftVersion = "1.12.2";
        status.loader = "forge";
        status.replayModVersion = "2.6.28";
        status.durationMs = durationMs;
        status.currentTimeMs = currentTimeMs;
        status.paused = paused;
        status.camera = camera;
        status.message = replayOpen ? "Replay is open." : "No replay is open.";
        status.mcpPort = 18765;
        status.mcpUrl = "http://127.0.0.1:18765/mcp";
        return status;
    }

    @Override
    public CaptureResult captureAllDirections(int faceSize) throws Exception {
        PanoramaComposer.Request request = new PanoramaComposer.Request();
        request.faceSize = faceSize <= 0 ? 64 : faceSize;
        request.timeMs = currentTimeMs;
        request.x = camera.x;
        request.y = camera.y;
        request.z = camera.z;
        request.yaw = camera.yaw;
        request.pitch = camera.pitch;
        request.roll = camera.roll;
        request.fov = camera.fov;
        request.minecraftVersion = "test";
        request.loader = "fake";
        request.faces = new EnumMap<Direction, RgbImage>(Direction.class);
        request.faces.put(Direction.SOUTH, solid(request.faceSize, 0xCC3333));
        request.faces.put(Direction.EAST, solid(request.faceSize, 0x33CC33));
        request.faces.put(Direction.NORTH, solid(request.faceSize, 0x3333CC));
        request.faces.put(Direction.WEST, solid(request.faceSize, 0xCCCC33));
        request.faces.put(Direction.UP, solid(request.faceSize, 0x33CCCC));
        request.faces.put(Direction.DOWN, solid(request.faceSize, 0xCC33CC));
        request.faces.put(Direction.CURRENT, solid(request.faceSize, 0xFFFFFF));
        RgbImage image = PanoramaComposer.compose(request);
        byte[] png = PngWriter.toPng(image);
        File file = File.createTempFile("replaymod-mcp-test-", ".png");
        PngWriter.write(image, file);
        return new CaptureResult(png, file.getAbsolutePath(), image.width, image.height, currentTimeMs, camera, ReplayStatusLayout.LAYOUT);
    }

    @Override
    public CameraPose getCamera() {
        return camera;
    }

    @Override
    public void setCamera(CameraPose pose, Long timeMs) {
        if (timeMs != null && !stickSeek) {
            currentTimeMs = timeMs.intValue();
        }
        camera = pose;
    }

    @Override
    public void seekTimeline(long timeMs) throws Exception {
        if (timeMs < 0 || timeMs > durationMs) {
            throw new BridgeException("time_ms out of range");
        }
        if (!stickSeek) {
            currentTimeMs = (int) timeMs;
        }
    }

    @Override
    public List<CameraKeyframe> listKeyframes() {
        return new ArrayList<CameraKeyframe>(keyframes);
    }

    @Override
    public void addKeyframe(CameraKeyframe keyframe) throws Exception {
        if (silentWrites) {
            return;
        }
        failIfInvalid(keyframe);
        for (CameraKeyframe existing : keyframes) {
            if (existing.timeMs == keyframe.timeMs) {
                throw new BridgeException("duplicate");
            }
        }
        keyframes.add(keyframe.copy());
    }

    @Override
    public void updateKeyframe(CameraKeyframe keyframe) throws Exception {
        failIfInvalid(keyframe);
        for (int i = 0; i < keyframes.size(); i++) {
            if (keyframes.get(i).timeMs == keyframe.timeMs) {
                keyframes.set(i, keyframe.copy());
                return;
            }
        }
        throw new BridgeException("missing");
    }

    @Override
    public void removeKeyframe(long timeMs) throws Exception {
        Iterator<CameraKeyframe> iterator = keyframes.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().timeMs == timeMs) {
                iterator.remove();
                return;
            }
        }
        throw new BridgeException("missing");
    }

    @Override
    public void applyCameraPath(List<CameraKeyframe> path) throws Exception {
        applyCameraPath(path, null, true);
    }

    @Override
    public void applyCameraPath(List<CameraKeyframe> path, List<TimeKeyframe> times, boolean writeTimeKeyframes) throws Exception {
        List<String> errors = KeyframeValidator.validatePath(path, Integer.valueOf(durationMs));
        if (!errors.isEmpty()) {
            throw new BridgeException(errors.toString());
        }
        keyframes.clear();
        for (CameraKeyframe keyframe : path) {
            keyframes.add(keyframe.copy());
        }
        if (writeTimeKeyframes) {
            timeKeyframes.clear();
            if (times != null && !times.isEmpty()) {
                for (TimeKeyframe keyframe : times) {
                    timeKeyframes.add(keyframe.copy());
                }
            } else {
                for (CameraKeyframe keyframe : path) {
                    int timestamp = keyframe.timestampMs == null ? (int) keyframe.timeMs : keyframe.timestampMs.intValue();
                    timeKeyframes.add(new TimeKeyframe(keyframe.timeMs, timestamp));
                }
            }
        }
    }

    @Override
    public List<TimeKeyframe> listTimeKeyframes() {
        return new ArrayList<TimeKeyframe>(timeKeyframes);
    }

    @Override
    public void addTimeKeyframe(TimeKeyframe keyframe) throws Exception {
        for (TimeKeyframe existing : timeKeyframes) {
            if (existing.timeMs == keyframe.timeMs) {
                throw new BridgeException("duplicate time keyframe");
            }
        }
        timeKeyframes.add(keyframe.copy());
    }

    @Override
    public void updateTimeKeyframe(TimeKeyframe keyframe) throws Exception {
        for (int i = 0; i < timeKeyframes.size(); i++) {
            if (timeKeyframes.get(i).timeMs == keyframe.timeMs) {
                timeKeyframes.set(i, keyframe.copy());
                return;
            }
        }
        throw new BridgeException("missing time keyframe");
    }

    @Override
    public void removeTimeKeyframe(long timeMs) throws Exception {
        Iterator<TimeKeyframe> iterator = timeKeyframes.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().timeMs == timeMs) {
                iterator.remove();
                return;
            }
        }
        throw new BridgeException("missing time keyframe");
    }

    @Override
    public void setReplayPaused(boolean paused) {
        this.paused = paused;
        if (!paused) {
            playing = false;
        }
    }

    @Override
    public PlaybackStatus playPath(Long fromMs) throws Exception {
        if (keyframes.size() < 2 || timeKeyframes.size() < 2) {
            throw new BridgeException("Path playback needs at least two position keyframes and two time keyframes.");
        }
        playing = true;
        paused = false;
        pathTimeMs = fromMs == null ? 0L : fromMs.longValue();
        return playbackStatus();
    }

    @Override
    public PlaybackStatus stopPath() {
        playing = false;
        paused = true;
        return playbackStatus();
    }

    @Override
    public PlaybackStatus playbackStatus() {
        PlaybackStatus status = new PlaybackStatus();
        status.playing = playing;
        status.pathTimeMs = pathTimeMs;
        status.replayTimestampMs = currentTimeMs;
        status.paused = paused;
        status.message = playing ? "Path playback is running." : "Path playback is stopped.";
        return status;
    }

    @Override
    public CaptureResult previewKeyframes(StoryboardRequest request) throws Exception {
        CameraPose original = camera;
        int originalTime = currentTimeMs;
        boolean originalPaused = paused;
        playing = false;
        paused = true;
        List<StoryboardPlan.Frame> frames = StoryboardPlan.select(listKeyframes(), listTimeKeyframes(), request);
        List<StoryboardComposer.Tile> tiles = new ArrayList<StoryboardComposer.Tile>();
        try {
            for (StoryboardPlan.Frame frame : frames) {
                StoryboardComposer.Tile tile = new StoryboardComposer.Tile();
                tile.frame = frame;
                tile.view = solid(request.tileWidth, request.tileHeight, 0x224466 + frame.index * 20);
                tiles.add(tile);
                currentTimeMs = frame.timestampMs;
                camera = new CameraPose(frame.pose.x, frame.pose.y, frame.pose.z, frame.pose.yaw, frame.pose.pitch, frame.pose.roll,
                        frame.pose.fov == null ? 70f : frame.pose.fov.floatValue());
            }
            RgbImage image = StoryboardComposer.compose(tiles, request.tileWidth, request.tileHeight);
            byte[] png = PngWriter.toPng(image);
            File file = File.createTempFile("replaymod-mcp-storyboard-", ".png");
            PngWriter.write(image, file);
            return new CaptureResult(png, file.getAbsolutePath(), image.width, image.height, originalTime, original, "storyboard tiles=" + tiles.size());
        } finally {
            currentTimeMs = originalTime;
            camera = original;
            paused = originalPaused;
        }
    }

    @Override
    public RenderStatus startRender(RenderRequest request) throws Exception {
        List<String> errors = request.validate();
        if (!errors.isEmpty()) {
            throw new BridgeException(errors.toString());
        }
        if ("rendering".equals(render.state)) {
            throw new BridgeException("A render is already running.");
        }
        render.width = request.width;
        render.height = request.height;
        render.fps = request.fps;
        render.bitrate = request.bitrate;
        render.outputPath = "/tmp/replay_videos/" + (request.outputFilename.length() == 0 ? "replay.mp4" : request.outputFilename);
        render.totalFrames = 120;
        if (renderFails) {
            render.state = "failed";
            render.error = "FFmpeg was not found.";
            render.framesDone = 0;
            render.percent = 0;
            return copyRender();
        }
        render.state = "rendering";
        render.framesDone = 0;
        render.percent = 0;
        render.error = "";
        return copyRender();
    }

    @Override
    public RenderStatus renderStatus() {
        if ("rendering".equals(render.state)) {
            render.framesDone = render.totalFrames;
            render.percent = 100;
            render.state = "finished";
        }
        return copyRender();
    }

    @Override
    public RenderStatus cancelRender() {
        if ("rendering".equals(render.state)) {
            render.state = "failed";
            render.error = "Render cancelled.";
        }
        return copyRender();
    }

    private RenderStatus copyRender() {
        RenderStatus copy = new RenderStatus();
        copy.state = render.state;
        copy.framesDone = render.framesDone;
        copy.totalFrames = render.totalFrames;
        copy.percent = render.percent;
        copy.outputPath = render.outputPath;
        copy.error = render.error;
        copy.width = render.width;
        copy.height = render.height;
        copy.fps = render.fps;
        copy.bitrate = render.bitrate;
        return copy;
    }

    private void failIfInvalid(CameraKeyframe keyframe) throws BridgeException {
        List<String> errors = KeyframeValidator.validate(keyframe, Integer.valueOf(durationMs));
        if (!errors.isEmpty()) {
            throw new BridgeException(errors.toString());
        }
    }

    private static RgbImage solid(int size, int rgb) {
        return solid(size, size, rgb);
    }

    private static RgbImage solid(int width, int height, int rgb) {
        RgbImage image = new RgbImage(width, height);
        for (int i = 0; i < image.pixels.length; i++) {
            image.pixels[i] = rgb;
        }
        return image;
    }

    public static final class ReplayStatusLayout {
        public static final String LAYOUT = "test-layout";
    }
}
