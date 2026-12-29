package com.replaymodmcp;

import com.replaymodmcp.detect.ForgeEra;
import com.replaymodmcp.detect.VersionDiscovery;
import com.replaymodmcp.image.Direction;
import com.replaymodmcp.image.PanoramaComposer;
import com.replaymodmcp.image.PngWriter;
import com.replaymodmcp.image.RgbImage;
import com.replaymodmcp.json.Json;
import com.replaymodmcp.mcp.McpHttpServer;
import com.replaymodmcp.mcp.McpProtocol;
import com.replaymodmcp.model.CameraKeyframe;
import com.replaymodmcp.model.KeyframeJson;
import com.replaymodmcp.model.KeyframeValidator;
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
        check("tool-count", tools.size() == 9);
        String json = Json.stringify(tools);
        String[] names = new String[] {
                "replay_status", "capture_all_directions", "seek_timeline", "set_camera",
                "list_keyframes", "add_keyframe", "update_keyframe", "remove_keyframe", "apply_camera_path"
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
