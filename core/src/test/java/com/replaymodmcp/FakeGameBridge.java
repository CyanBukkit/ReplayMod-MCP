package com.replaymodmcp;

import com.replaymodmcp.bridge.GameBridge;
import com.replaymodmcp.image.Direction;
import com.replaymodmcp.image.PanoramaComposer;
import com.replaymodmcp.image.PngWriter;
import com.replaymodmcp.image.RgbImage;
import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.CameraPose;
import com.replaymodmcp.model.KeyframeValidator;
import com.replaymodmcp.model.ReplayStatus;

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
    public boolean stickSeek;
    public boolean silentWrites;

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
        status.paused = true;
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
        List<String> errors = KeyframeValidator.validatePath(path, Integer.valueOf(durationMs));
        if (!errors.isEmpty()) {
            throw new BridgeException(errors.toString());
        }
        keyframes.clear();
        for (CameraKeyframe keyframe : path) {
            keyframes.add(keyframe.copy());
        }
    }

    private void failIfInvalid(CameraKeyframe keyframe) throws BridgeException {
        List<String> errors = KeyframeValidator.validate(keyframe, Integer.valueOf(durationMs));
        if (!errors.isEmpty()) {
            throw new BridgeException(errors.toString());
        }
    }

    private static RgbImage solid(int size, int rgb) {
        RgbImage image = new RgbImage(size, size);
        for (int i = 0; i < image.pixels.length; i++) {
            image.pixels[i] = rgb;
        }
        return image;
    }

    public static final class ReplayStatusLayout {
        public static final String LAYOUT = "test-layout";
    }
}
