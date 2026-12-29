package com.replaymodmcp;

import com.replaymodmcp.detect.ForgeEra;
import com.replaymodmcp.detect.VersionDiscovery;
import com.replaymodmcp.bridge.ClientRuntime;
import com.replaymodmcp.image.Direction;
import com.replaymodmcp.image.PanoramaComposer;
import com.replaymodmcp.image.PngWriter;
import com.replaymodmcp.image.RgbImage;
import com.replaymodmcp.image.StoryboardComposer;
import com.replaymodmcp.model.RenderRequest;
import com.replaymodmcp.model.StoryboardPlan;
import com.replaymodmcp.model.StoryboardRequest;
import com.replaymodmcp.model.TimeKeyframe;
import com.replaymodmcp.json.Json;
import com.replaymodmcp.mcp.McpHttpServer;
import com.replaymodmcp.mcp.McpProtocol;
import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.KeyframeJson;
import com.replaymodmcp.model.KeyframeValidator;
import com.replaymodmcp.model.SeekCheck;
import com.replaymodmcp.tools.ToolDispatcher;
import com.replaymodmcp.tools.ToolSchemas;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class AddonTests {
    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        testJsonRoundTrip();
        testValidator();
        testPanoramaLayout();
        testToolSchemas();
        testMcpProtocolAndHttp();
        testVersionDiscovery();
        testForgeEra();
        testSeekCheck();
        testSeekResultChecking();
        testKeyframeWrites();
        testLockSafeScheduling();
        testTimeKeyframesAndPlayback();
        testRenderTools();
        testStoryboard();
        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testJsonRoundTrip() {
        Map<String, Object> parsed = Json.parseObject("{\"a\":1,\"b\":[true,\"x\"],\"c\":null}");
        check("json-parse", parsed.get("a").equals(Integer.valueOf(1)));
        check("json-stringify", Json.stringify(parsed).contains("\"a\":1"));
        CameraKeyframe keyframe = KeyframeJson.parse(Json.parseObject(
                "{\"time_ms\":1200,\"x\":1.5,\"y\":64,\"z\":-2,\"yaw\":90,\"pitch\":-10,\"roll\":1.5,\"fov\":80}"));
        check("keyframe-json", keyframe.timeMs == 1200L && keyframe.fov.floatValue() == 80f);
    }

    private static void testValidator() {
        CameraKeyframe bad = new CameraKeyframe(-1, Double.NaN, 0, 0, 0, 0, 0, Float.valueOf(10f));
        List<String> errors = KeyframeValidator.validate(bad, Integer.valueOf(1000));
        check("validator-rejects", errors.size() >= 3);
        CameraKeyframe good = new CameraKeyframe(500, 1, 2, 3, 4, 5, 6, Float.valueOf(70f));
        check("validator-accepts", KeyframeValidator.validate(good, Integer.valueOf(1000)).isEmpty());
        List<CameraKeyframe> path = new ArrayList<CameraKeyframe>();
        path.add(good);
        path.add(good.copy());
        check("validator-duplicate", !KeyframeValidator.validatePath(path, Integer.valueOf(1000)).isEmpty());
        check("validator-empty-path", !KeyframeValidator.validatePath(new ArrayList<CameraKeyframe>(), Integer.valueOf(1000)).isEmpty());
    }

    private static void testPanoramaLayout() throws Exception {
        PanoramaComposer.Request request = new PanoramaComposer.Request();
        request.faceSize = 64;
        request.timeMs = 2500;
        request.x = 1;
        request.y = 2;
        request.z = 3;
        request.yaw = 45;
        request.pitch = -5;
        request.fov = 70;
        request.minecraftVersion = "1.21.11";
        request.loader = "fabric";
        request.faces = new EnumMap<Direction, RgbImage>(Direction.class);
        request.faces.put(Direction.UP, solid(64, 0x112233));
        request.faces.put(Direction.NORTH, solid(64, 0x223344));
        request.faces.put(Direction.DOWN, solid(64, 0x334455));
        request.faces.put(Direction.WEST, solid(64, 0x445566));
        request.faces.put(Direction.SOUTH, solid(64, 0x556677));
        request.faces.put(Direction.EAST, solid(64, 0x667788));
        request.faces.put(Direction.CURRENT, solid(64, 0x778899));
        RgbImage image = PanoramaComposer.compose(request);
        check("pano-width", image.width == 256);
        check("pano-height", image.height == 78 + 128 + 64);
        byte[] png = PngWriter.toPng(image);
        check("png-signature", png.length > 8 && png[0] == (byte) 0x89 && png[1] == 0x50);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(png));
        check("png-decode", decoded.getWidth() == image.width && decoded.getHeight() == image.height);
        int south = image.get(64 + 10, 78 + 64 + 30);
        check("south-face-color", (south & 0xFFFFFF) == 0x556677);
    }

    private static void testToolSchemas() {
        List<Object> tools = ToolSchemas.list();
        check("tool-count", tools.size() == 21);
        String json = Json.stringify(tools);
        String[] names = new String[] {
                "replay_status", "capture_all_directions", "seek_timeline", "set_camera",
                "list_keyframes", "add_keyframe", "update_keyframe", "remove_keyframe", "apply_camera_path",
                "list_time_keyframes", "add_time_keyframe", "update_time_keyframe", "remove_time_keyframe",
                "set_replay_paused", "play_path", "stop_path", "playback_status", "preview_keyframes",
                "start_render", "render_status", "cancel_render"
        };
        for (String name : names) {
            check("schema-" + name, json.contains("\"name\":\"" + name + "\""));
        }
        check("schema-input", json.contains("\"inputSchema\""));
        check("schema-time", json.contains("time_ms"));
    }

    private static void testMcpProtocolAndHttp() throws Exception {
        FakeGameBridge bridge = new FakeGameBridge();
        ToolDispatcher dispatcher = new ToolDispatcher(bridge);
        McpProtocol protocol = new McpProtocol(dispatcher);
        Map<String, Object> init = Json.parseObject(protocol.handle(
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}"));
        check("mcp-init", Json.asObject(init.get("result")).get("protocolVersion").equals(McpProtocol.PROTOCOL_VERSION));
        Map<String, Object> listed = Json.parseObject(protocol.handle(
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}"));
        check("mcp-list", Json.stringify(listed).contains("capture_all_directions"));
        Map<String, Object> added = Json.parseObject(protocol.handle(
                "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"add_keyframe\",\"arguments\":{\"time_ms\":1000,\"x\":1,\"y\":2,\"z\":3,\"yaw\":10,\"pitch\":20,\"roll\":0}}}"));
        check("mcp-add", Json.stringify(added).contains("ok") && !Json.stringify(added).contains("\"isError\":true") && !Json.stringify(added).contains("\"isError\": true"));
        Map<String, Object> capture = Json.parseObject(protocol.handle(
                "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"capture_all_directions\",\"arguments\":{\"face_size\":64}}}"));
        check("mcp-image", Json.stringify(capture).contains("\"type\":\"image\"") || Json.stringify(capture).contains("\"type\": \"image\""));

        McpHttpServer server = new McpHttpServer(dispatcher, 0);
        server.start();
        try {
            String health = get("http://127.0.0.1:" + server.port() + "/health");
            check("http-health", health.contains("replaymod-mcp"));
            String response = post("http://127.0.0.1:" + server.port() + "/mcp",
                    "{\"jsonrpc\":\"2.0\",\"id\":9,\"method\":\"tools/call\",\"params\":{\"name\":\"replay_status\",\"arguments\":{}}}");
            check("http-status", response.contains("replay_open"));
        } finally {
            server.stop();
        }
    }

    private static void testVersionDiscovery() {
        check("ver-plain", "1.12.2".equals(VersionDiscovery.minecraftVersion("1.12.2")));
        check("ver-26", "26.3".equals(VersionDiscovery.minecraftVersion("26.3")));
        check("ver-plus", "1.21.11".equals(VersionDiscovery.minecraftVersion("1.21.11+build.1")));
        check("ver-json-name", "1.7.10".equals(VersionDiscovery.fromVersionJson("{\"id\":\"1.7.10\",\"name\":\"1.7.10\"}")));
        check("ver-json-id", "1.14.2".equals(VersionDiscovery.fromVersionJson("{\"id\":\"1.14.2\"}")));
        check("ver-dir", "1.21.11".equals(VersionDiscovery.fromGameDirectoryName("1.21.11-Fabric_0.19.3")));
        check("ver-dir-reject", VersionDiscovery.fromGameDirectoryName("fabric-instance") == null);
        check("ver-1710", "1.7.10".equals(VersionDiscovery.minecraftVersion("1.7.10")));
        check("ver-1143", "1.14.3".equals(VersionDiscovery.first("", "1.14.3")));
    }

    private static void testSeekCheck() {
        check("seek-exact", SeekCheck.reached(4150, 4150));
        check("seek-tolerance", SeekCheck.reached(4150, 4200));
        check("seek-miss", !SeekCheck.reached(4150, 2250));
        check("seek-message", SeekCheck.mismatchMessage(4150, 2250).contains("4150")
                && SeekCheck.mismatchMessage(4150, 2250).contains("2250"));
    }

    private static void testSeekResultChecking() {
        FakeGameBridge ok = new FakeGameBridge();
        ToolDispatcher dispatcher = new ToolDispatcher(ok);
        Map<String, Object> moved = dispatcher.call("seek_timeline", Json.obj("time_ms", Integer.valueOf(4150)));
        check("seek-ok", !Boolean.TRUE.equals(moved.get("isError")) && Json.stringify(moved).contains("4150"));
        check("seek-status-time", ok.status().currentTimeMs == 4150);
        try {
            check("seek-capture-time", ok.captureAllDirections(64).timeMs == 4150);
        } catch (Exception e) {
            check("seek-capture-time", false);
        }

        FakeGameBridge stuck = new FakeGameBridge();
        stuck.stickSeek = true;
        ToolDispatcher stuckDispatcher = new ToolDispatcher(stuck);
        Map<String, Object> failed = stuckDispatcher.call("seek_timeline", Json.obj("time_ms", Integer.valueOf(4150)));
        check("seek-stuck-error", Boolean.TRUE.equals(failed.get("isError")));
        check("seek-stuck-message", Json.stringify(failed).contains("current_time_ms"));
        check("seek-stuck-time", stuck.currentTimeMs == 1500);
    }

    private static void testKeyframeWrites() throws Exception {
        FakeGameBridge bridge = new FakeGameBridge();
        ToolDispatcher dispatcher = new ToolDispatcher(bridge);
        Map<String, Object> added = dispatcher.call("add_keyframe", Json.obj(
                "time_ms", Integer.valueOf(1200),
                "x", Double.valueOf(1),
                "y", Double.valueOf(64),
                "z", Double.valueOf(-2),
                "yaw", Double.valueOf(90),
                "pitch", Double.valueOf(-10),
                "roll", Double.valueOf(0)
        ));
        check("write-add-ok", !Boolean.TRUE.equals(added.get("isError")));
        check("write-add-listed", bridge.listKeyframes().size() == 1 && bridge.listKeyframes().get(0).timeMs == 1200L);

        List<Object> path = new ArrayList<Object>();
        path.add(Json.obj(
                "time_ms", Integer.valueOf(800),
                "x", Double.valueOf(2),
                "y", Double.valueOf(65),
                "z", Double.valueOf(3),
                "yaw", Double.valueOf(0),
                "pitch", Double.valueOf(5)
        ));
        path.add(Json.obj(
                "time_ms", Integer.valueOf(1600),
                "x", Double.valueOf(4),
                "y", Double.valueOf(66),
                "z", Double.valueOf(5),
                "yaw", Double.valueOf(180),
                "pitch", Double.valueOf(-5)
        ));
        Map<String, Object> applied = dispatcher.call("apply_camera_path", Json.obj("keyframes", path));
        check("write-path-ok", !Boolean.TRUE.equals(applied.get("isError")));
        check("write-path-count", bridge.listKeyframes().size() == 2);
        Map<String, Object> listed = dispatcher.call("list_keyframes", Json.obj());
        String listedJson = Json.stringify(listed);
        check("write-path-markers", listedJson.contains("800") && listedJson.contains("1600"));

        FakeGameBridge silent = new FakeGameBridge();
        silent.silentWrites = true;
        Map<String, Object> missing = new ToolDispatcher(silent).call("add_keyframe", Json.obj(
                "time_ms", Integer.valueOf(900),
                "x", Double.valueOf(1),
                "y", Double.valueOf(2),
                "z", Double.valueOf(3),
                "yaw", Double.valueOf(0),
                "pitch", Double.valueOf(0)
        ));
        check("write-missing-error", Boolean.TRUE.equals(missing.get("isError")));
    }

    private static void testLockSafeScheduling() throws Exception {
        ClientRuntime.resetForTests();
        final LockScheduler scheduler = new LockScheduler();
        ClientRuntime.setScheduler(scheduler);
        final boolean[] ran = new boolean[] {false};
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ClientRuntime.call(new java.util.concurrent.Callable<Void>() {
                        @Override
                        public Void call() {
                            ran[0] = true;
                            return null;
                        }
                    }, 2000L);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        }, "lock-safe-test");
        worker.start();
        Thread.sleep(80L);
        check("lock-held-not-run", !ran[0]);
        scheduler.locked = false;
        scheduler.client = true;
        ClientRuntime.onClientTick();
        worker.join(2000L);
        check("lock-released-ran", ran[0] && !worker.isAlive());
        ClientRuntime.resetForTests();
    }

    private static final class LockScheduler implements ClientRuntime.Scheduler {
        volatile boolean locked = true;
        volatile boolean client = false;
        final java.util.concurrent.ConcurrentLinkedQueue<Runnable> pending =
                new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();

        @Override
        public void execute(Runnable runnable) {
            if (client && !locked) {
                runnable.run();
            } else {
                pending.add(runnable);
            }
        }

        @Override
        public boolean isClientThread() {
            return client && Thread.currentThread().getName().equals("client-tick");
        }

        @Override
        public boolean taskQueueLocked() {
            return locked;
        }
    }

    private static void testTimeKeyframesAndPlayback() throws Exception {
        FakeGameBridge bridge = new FakeGameBridge();
        ToolDispatcher dispatcher = new ToolDispatcher(bridge);
        Map<String, Object> added = dispatcher.call("add_time_keyframe", Json.obj(
                "time_ms", Integer.valueOf(0),
                "timestamp_ms", Integer.valueOf(200)
        ));
        check("time-add", !Boolean.TRUE.equals(added.get("isError")));
        dispatcher.call("add_time_keyframe", Json.obj(
                "time_ms", Integer.valueOf(1000),
                "timestamp_ms", Integer.valueOf(1400)
        ));
        Map<String, Object> listed = dispatcher.call("list_time_keyframes", Json.obj());
        check("time-list", Json.stringify(listed).contains("1400") && Json.stringify(listed).contains("timestamp_ms"));
        Map<String, Object> updated = dispatcher.call("update_time_keyframe", Json.obj(
                "time_ms", Integer.valueOf(1000),
                "timestamp_ms", Integer.valueOf(1600)
        ));
        check("time-update", !Boolean.TRUE.equals(updated.get("isError")) && bridge.listTimeKeyframes().get(1).timestampMs == 1600);
        dispatcher.call("remove_time_keyframe", Json.obj("time_ms", Integer.valueOf(0)));
        check("time-remove", bridge.listTimeKeyframes().size() == 1);

        List<Object> path = new ArrayList<Object>();
        path.add(Json.obj("time_ms", Integer.valueOf(0), "x", Double.valueOf(1), "y", Double.valueOf(64), "z", Double.valueOf(2), "yaw", Double.valueOf(0), "pitch", Double.valueOf(0)));
        path.add(Json.obj("time_ms", Integer.valueOf(2000), "x", Double.valueOf(3), "y", Double.valueOf(65), "z", Double.valueOf(4), "yaw", Double.valueOf(90), "pitch", Double.valueOf(-5), "timestamp_ms", Integer.valueOf(2500)));
        Map<String, Object> applied = dispatcher.call("apply_camera_path", Json.obj("keyframes", path));
        check("path-writes-times", !Boolean.TRUE.equals(applied.get("isError")) && bridge.listTimeKeyframes().size() == 2);
        check("path-timestamp", bridge.listTimeKeyframes().get(1).timestampMs == 2500);

        Map<String, Object> missing = dispatcher.call("add_time_keyframe", Json.obj("time_ms", Integer.valueOf(10)));
        check("time-missing-timestamp", Boolean.TRUE.equals(missing.get("isError")));

        Map<String, Object> played = dispatcher.call("play_path", Json.obj("from_ms", Integer.valueOf(0)));
        check("play-path", !Boolean.TRUE.equals(played.get("isError")) && Json.stringify(played).contains("playing"));
        Map<String, Object> stopped = dispatcher.call("stop_path", Json.obj());
        check("stop-path", Json.stringify(stopped).contains("stopped") || Json.stringify(stopped).contains("false"));
        Map<String, Object> paused = dispatcher.call("set_replay_paused", Json.obj("paused", Boolean.TRUE));
        check("pause-replay", !Boolean.TRUE.equals(paused.get("isError")) && bridge.paused);
    }

    private static void testRenderTools() {
        FakeGameBridge bridge = new FakeGameBridge();
        ToolDispatcher dispatcher = new ToolDispatcher(bridge);
        Map<String, Object> bad = dispatcher.call("start_render", Json.obj("fps", Integer.valueOf(0)));
        check("render-bad-fps", Boolean.TRUE.equals(bad.get("isError")));
        Map<String, Object> started = dispatcher.call("start_render", Json.obj(
                "width", Integer.valueOf(1280),
                "height", Integer.valueOf(720),
                "fps", Integer.valueOf(30),
                "output_filename", "shot.mp4"
        ));
        check("render-start", !Boolean.TRUE.equals(started.get("isError")) && Json.stringify(started).contains("rendering"));
        Map<String, Object> status = dispatcher.call("render_status", Json.obj());
        String statusJson = Json.stringify(status);
        check("render-finished", statusJson.contains("finished") && statusJson.contains("shot.mp4"));

        FakeGameBridge failing = new FakeGameBridge();
        failing.renderFails = true;
        Map<String, Object> failed = new ToolDispatcher(failing).call("start_render", Json.obj());
        check("render-ffmpeg-error", Boolean.TRUE.equals(failed.get("isError")) && Json.stringify(failed).contains("FFmpeg"));

        RenderRequest request = new RenderRequest();
        request.outputFilename = "../escape.mp4";
        check("render-filename", !request.validate().isEmpty());
    }

    private static void testStoryboard() throws Exception {
        List<CameraKeyframe> positions = new ArrayList<CameraKeyframe>();
        positions.add(new CameraKeyframe(0, 1, 64, 2, 0, 0, 0, null));
        positions.add(new CameraKeyframe(1000, 2, 64, 3, 45, -5, 0, null));
        positions.add(new CameraKeyframe(2000, 3, 65, 4, 90, 0, 0, null));
        List<TimeKeyframe> times = new ArrayList<TimeKeyframe>();
        times.add(new TimeKeyframe(0, 100));
        times.add(new TimeKeyframe(2000, 2100));
        StoryboardRequest request = new StoryboardRequest();
        request.maxFrames = 3;
        List<StoryboardPlan.Frame> frames = StoryboardPlan.select(positions, times, request);
        check("storyboard-count", frames.size() == 3);
        check("storyboard-timestamp", frames.get(1).timestampMs == 1100);

        List<StoryboardComposer.Tile> tiles = new ArrayList<StoryboardComposer.Tile>();
        for (StoryboardPlan.Frame frame : frames) {
            StoryboardComposer.Tile tile = new StoryboardComposer.Tile();
            tile.frame = frame;
            tile.view = new RgbImage(32, 18);
            tiles.add(tile);
        }
        RgbImage sheet = StoryboardComposer.compose(tiles, 320, 180);
        check("storyboard-width", sheet.width == 8 + 2 * (320 + 8));
        check("storyboard-height", sheet.height == 36 + 8 + 2 * (180 + 52 + 8));
        byte[] png = PngWriter.toPng(sheet);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(png));
        check("storyboard-png", decoded.getWidth() == sheet.width && decoded.getHeight() == sheet.height);

        FakeGameBridge bridge = new FakeGameBridge();
        ToolDispatcher dispatcher = new ToolDispatcher(bridge);
        List<Object> path = new ArrayList<Object>();
        path.add(Json.obj("time_ms", Integer.valueOf(0), "x", Double.valueOf(1), "y", Double.valueOf(64), "z", Double.valueOf(2), "yaw", Double.valueOf(0), "pitch", Double.valueOf(0)));
        path.add(Json.obj("time_ms", Integer.valueOf(1500), "x", Double.valueOf(4), "y", Double.valueOf(66), "z", Double.valueOf(5), "yaw", Double.valueOf(20), "pitch", Double.valueOf(1)));
        dispatcher.call("apply_camera_path", Json.obj("keyframes", path));
        Map<String, Object> preview = dispatcher.call("preview_keyframes", Json.obj("max_frames", Integer.valueOf(2), "tile_width", Integer.valueOf(320), "tile_height", Integer.valueOf(180)));
        String previewJson = Json.stringify(preview);
        check("storyboard-tool-image", previewJson.contains("\"type\":\"image\"") || previewJson.contains("\"type\": \"image\""));
        check("storyboard-tool-label", previewJson.contains("storyboard"));
        check("storyboard-restore-time", bridge.currentTimeMs == 1500);
        check("storyboard-restore-pause", bridge.paused);

        Map<String, Object> both = dispatcher.call("preview_keyframes", Json.obj(
                "time_ms", Json.arr(Integer.valueOf(0)),
                "indices", Json.arr(Integer.valueOf(0))
        ));
        check("storyboard-reject-both", Boolean.TRUE.equals(both.get("isError")));
        Map<String, Object> tooMany = dispatcher.call("preview_keyframes", Json.obj("max_frames", Integer.valueOf(10)));
        check("storyboard-max-frames", Boolean.TRUE.equals(tooMany.get("isError")));

        StoryboardRequest byIndex = new StoryboardRequest();
        byIndex.indices.add(Integer.valueOf(2));
        byIndex.indices.add(Integer.valueOf(0));
        List<StoryboardPlan.Frame> indexed = StoryboardPlan.select(positions, times, byIndex);
        check("storyboard-indices", indexed.size() == 2 && indexed.get(0).index == 2 && indexed.get(1).timestampMs == 100);
    }

    private static void testForgeEra() {
        check("era-1710", ForgeEra.detect(probe(true, false, false)) == ForgeEra.Kind.FML7);
        check("era-legacy", ForgeEra.detect(probe(false, true, false)) == ForgeEra.Kind.LEGACY);
        check("era-modern", ForgeEra.detect(probe(false, false, true)) == ForgeEra.Kind.MODERN);
        check("era-modern-wins", ForgeEra.detect(probe(true, true, true)) == ForgeEra.Kind.MODERN);
        check("era-absent", ForgeEra.detect(probe(false, false, false)) == ForgeEra.Kind.ABSENT);
    }

    private static ForgeEra.Probe probe(final boolean fml7, final boolean legacy, final boolean modern) {
        return new ForgeEra.Probe() {
            @Override
            public boolean hasClass(String binaryName) {
                if (ForgeEra.FML7_LOADER.equals(binaryName)) {
                    return fml7;
                }
                if (ForgeEra.LEGACY_LOADER.equals(binaryName)) {
                    return legacy;
                }
                if (ForgeEra.MODERN_LOADER.equals(binaryName)) {
                    return modern;
                }
                return false;
            }
        };
    }

    private static RgbImage solid(int size, int rgb) {
        RgbImage image = new RgbImage(size, size);
        for (int i = 0; i < image.pixels.length; i++) {
            image.pixels[i] = rgb;
        }
        return image;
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

    private static String get(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        return read(connection);
    }

    private static String post(String url, String body) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        byte[] bytes = body.getBytes(Charset.forName("UTF-8"));
        OutputStream out = connection.getOutputStream();
        out.write(bytes);
        out.close();
        return read(connection);
    }

    private static String read(HttpURLConnection connection) throws Exception {
        InputStream in = connection.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), Charset.forName("UTF-8"));
    }
}
