package com.replaymodmcp.bridge;

import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.CameraPose;
import com.replaymodmcp.model.PlaybackStatus;
import com.replaymodmcp.model.RenderRequest;
import com.replaymodmcp.model.RenderStatus;
import com.replaymodmcp.model.ReplayStatus;
import com.replaymodmcp.model.StoryboardRequest;
import com.replaymodmcp.model.TimeKeyframe;

import java.util.List;

/**
 * Game-facing operations used by MCP tools. The Minecraft implementation lives
 * in the reflection bridge; tests use an in-memory fake.
 */
public interface GameBridge {
    ReplayStatus status();

    CaptureResult captureAllDirections(int faceSize) throws Exception;

    CameraPose getCamera();

    void setCamera(CameraPose pose, Long timeMs) throws Exception;

    void seekTimeline(long timeMs) throws Exception;

    List<CameraKeyframe> listKeyframes() throws Exception;

    void addKeyframe(CameraKeyframe keyframe) throws Exception;

    void updateKeyframe(CameraKeyframe keyframe) throws Exception;

    void removeKeyframe(long timeMs) throws Exception;

    void applyCameraPath(List<CameraKeyframe> keyframes) throws Exception;

    void applyCameraPath(List<CameraKeyframe> keyframes, List<TimeKeyframe> timeKeyframes, boolean writeTimeKeyframes) throws Exception;

    List<TimeKeyframe> listTimeKeyframes() throws Exception;

    void addTimeKeyframe(TimeKeyframe keyframe) throws Exception;

    void updateTimeKeyframe(TimeKeyframe keyframe) throws Exception;

    void removeTimeKeyframe(long timeMs) throws Exception;

    void setReplayPaused(boolean paused) throws Exception;

    PlaybackStatus playPath(Long fromMs) throws Exception;

    PlaybackStatus stopPath() throws Exception;

    PlaybackStatus playbackStatus() throws Exception;

    CaptureResult previewKeyframes(StoryboardRequest request) throws Exception;

    RenderStatus startRender(RenderRequest request) throws Exception;

    RenderStatus renderStatus() throws Exception;

    RenderStatus cancelRender() throws Exception;

    final class CaptureResult {
        public final byte[] png;
        public final String savedPath;
        public final int width;
        public final int height;
        public final long timeMs;
        public final CameraPose camera;
        public final String layout;

        public CaptureResult(byte[] png, String savedPath, int width, int height, long timeMs, CameraPose camera, String layout) {
            this.png = png;
            this.savedPath = savedPath;
            this.width = width;
            this.height = height;
            this.timeMs = timeMs;
            this.camera = camera;
            this.layout = layout;
        }
    }

    final class BridgeException extends Exception {
        public BridgeException(String message) {
            super(message);
        }

        public BridgeException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
