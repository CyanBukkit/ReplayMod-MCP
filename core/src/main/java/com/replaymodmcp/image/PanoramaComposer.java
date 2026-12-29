package com.replaymodmcp.image;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;

/**
 * Builds one vision-model image:
 * header with timestamp and camera pose,
 * labeled  cubemap atlas (UP/NORTH/DOWN, WEST/SOUTH/EAST) plus the live view,
 * equirectangular panorama with compass labels.
 */
public final class PanoramaComposer {
    public static final int DEFAULT_FACE = 256;

    private PanoramaComposer() {}

    public static final class Request {
        public int faceSize = DEFAULT_FACE;
        public long timeMs;
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public float roll;
        public float fov;
        public String minecraftVersion = "";
        public String loader = "";
        public Map<Direction, RgbImage> faces = new EnumMap<Direction, RgbImage>(Direction.class);
    }

    public static RgbImage compose(Request request) {
        int face = Math.max(64, request.faceSize);
        int header = 78;
        int atlasW = face * 4;
        int atlasH = face * 2;
        int panoH = face;
        int width = atlasW;
        int height = header + atlasH + panoH;

        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(18, 22, 28));
        g.fillRect(0, 0, width, height);

        drawHeader(g, request, width, header);

        Direction[][] grid = new Direction[][] {
                {Direction.UP, Direction.NORTH, Direction.DOWN, Direction.CURRENT},
                {Direction.WEST, Direction.SOUTH, Direction.EAST, null}
        };
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 4; col++) {
                int x = col * face;
                int y = header + row * face;
                Direction direction = grid[row][col];
                if (direction == null) {
                    drawLegend(g, x, y, face, request);
                    continue;
                }
                RgbImage src = request.faces.get(direction);
                if (src != null) {
                    RgbImage scaled = src.width == face && src.height == face ? src : src.scale(face, face);
                    g.drawImage(scaled.toBufferedImage(), x, y, null);
                } else {
                    g.setColor(new Color(40, 44, 52));
                    g.fillRect(x, y, face, face);
                }
                drawFaceLabel(g, direction.label(), x, y, face);
            }
        }

        RgbImage atlasFaces = cubemapFromFaces(request, face);
        RgbImage pano = toEquirectangular(atlasFaces, width, panoH);
        g.drawImage(pano.toBufferedImage(), 0, header + atlasH, null);
        drawPanoramaLabels(g, 0, header + atlasH, width, panoH);
        g.dispose();
        return RgbImage.fromBufferedImage(canvas);
    }

    private static void drawHeader(Graphics2D g, Request request, int width, int header) {
        g.setColor(new Color(12, 16, 22));
        g.fillRect(0, 0, width, header);
        g.setColor(new Color(232, 236, 240));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString("ReplayMod MCP 全视角压缩图 / all-direction composite", 12, 22);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        String line1 = String.format(
                "time=%d ms (%.2f s)   pos=(%.2f, %.2f, %.2f)   yaw=%.1f pitch=%.1f roll=%.1f fov=%.1f",
                request.timeMs, request.timeMs / 1000.0,
                request.x, request.y, request.z,
                request.yaw, request.pitch, request.roll, request.fov);
        String line2 = "MC " + nullToEmpty(request.minecraftVersion) + "  loader=" + nullToEmpty(request.loader)
                + "   yaw 0=SOUTH/+Z, 90=WEST/-X, 180=NORTH/-Z, -90/270=EAST/+X; pitch -90=UP, +90=DOWN";
        g.drawString(line1, 12, 44);
        g.drawString(line2, 12, 64);
    }

    private static void drawFaceLabel(Graphics2D g, String label, int x, int y, int face) {
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(x, y, face, 22);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        g.drawString(label, x + 6, y + 16);
        g.setColor(new Color(255, 255, 255, 80));
        g.setStroke(new BasicStroke(1f));
        g.drawRect(x, y, face - 1, face - 1);
    }

    private static void drawLegend(Graphics2D g, int x, int y, int face, Request request) {
        g.setColor(new Color(28, 34, 44));
        g.fillRect(x, y, face, face);
        g.setColor(new Color(230, 234, 238));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        g.drawString("读图说明", x + 10, y + 24);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        String[] lines = new String[] {
                "上排: 上 / 北 / 下 / 当前视角",
                "下排: 西 / 南 / 东 / 本说明",
                "底部: 360° 全景, 左南右北",
                "坐标是世界坐标 x y z",
                "时间是回放时间轴毫秒",
                "关键帧写入 ReplayMod",
                "相机路径, 含 yaw/pitch/roll",
                String.format("当前 yaw %.1f", request.yaw)
        };
        for (int i = 0; i < lines.length; i++) {
            g.drawString(lines[i], x + 10, y + 48 + i * 18);
        }
    }

    private static void drawPanoramaLabels(Graphics2D g, int x, int y, int width, int height) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        String[] labels = new String[] {"SOUTH 南", "WEST 西", "NORTH 北", "EAST 东", "SOUTH 南"};
        for (int i = 0; i < labels.length; i++) {
            int lx = x + (int) ((i / 4.0) * width);
            g.setColor(new Color(0, 0, 0, 160));
            g.fillRect(Math.min(lx, x + width - 78), y + 4, 76, 18);
            g.setColor(Color.WHITE);
            g.drawString(labels[i], Math.min(lx, x + width - 74) + 4, y + 18);
        }
        g.setColor(new Color(255, 255, 255, 90));
        g.drawRect(x, y, width - 1, height - 1);
        g.setColor(Color.WHITE);
        g.drawString("EQUIRECTANGULAR 全景", x + 8, y + height - 8);
    }

    static RgbImage cubemapFromFaces(Request request, int face) {
        // Pack faces into a simple lookup image strip used only as source storage:
        // order: SOUTH, EAST, NORTH, WEST, UP, DOWN. Missing faces become dark gray.
        RgbImage strip = new RgbImage(face * 6, face);
        Direction[] order = new Direction[] {
                Direction.SOUTH, Direction.EAST, Direction.NORTH, Direction.WEST, Direction.UP, Direction.DOWN
        };
        for (int i = 0; i < order.length; i++) {
            RgbImage src = request.faces.get(order[i]);
            RgbImage scaled = src == null ? solid(face, 0x2A3038) : (src.width == face && src.height == face ? src : src.scale(face, face));
            for (int y = 0; y < face; y++) {
                for (int x = 0; x < face; x++) {
                    strip.set(i * face + x, y, scaled.get(x, y));
                }
            }
        }
        return strip;
    }

    static RgbImage toEquirectangular(RgbImage strip, int width, int height) {
        int face = strip.height;
        RgbImage out = new RgbImage(width, height);
        for (int y = 0; y < height; y++) {
            double v = (y + 0.5) / height;
            double pitch = (v - 0.5) * Math.PI; // -pi/2 .. pi/2, image top is up
            double cy = Math.sin(-pitch); // world up is +Y; image top looks up
            double horiz = Math.cos(pitch);
            for (int x = 0; x < width; x++) {
                double u = (x + 0.5) / width;
                // u=0 -> south (yaw 0, +Z), u=0.25 -> west, u=0.5 -> north, u=0.75 -> east
                double yaw = u * Math.PI * 2.0;
                double dx = -Math.sin(yaw) * horiz;
                double dz = Math.cos(yaw) * horiz;
                out.set(x, y, sampleCubemap(strip, face, dx, cy, dz));
            }
        }
        return out;
    }

    private static int sampleCubemap(RgbImage strip, int face, double dx, double dy, double dz) {
        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);
        int faceIndex;
        double u;
        double v;
        if (ax >= ay && ax >= az) {
            if (dx > 0) { // east, yaw -90, face index 1
                faceIndex = 1;
                u = -dz / ax;
                v = -dy / ax;
            } else { // west
                faceIndex = 3;
                u = dz / ax;
                v = -dy / ax;
            }
        } else if (ay >= ax && ay >= az) {
            if (dy > 0) { // up
                faceIndex = 4;
                u = dx / ay;
                v = dz / ay;
            } else { // down
                faceIndex = 5;
                u = dx / ay;
                v = -dz / ay;
            }
        } else {
            if (dz > 0) { // south
                faceIndex = 0;
                u = dx / az;
                v = -dy / az;
            } else { // north
                faceIndex = 2;
                u = -dx / az;
                v = -dy / az;
            }
        }
        int px = clamp((int) ((u * 0.5 + 0.5) * face), 0, face - 1);
        int py = clamp((int) ((v * 0.5 + 0.5) * face), 0, face - 1);
        return strip.get(faceIndex * face + px, py);
    }

    private static RgbImage solid(int face, int rgb) {
        RgbImage image = new RgbImage(face, face);
        for (int i = 0; i < image.pixels.length; i++) {
            image.pixels[i] = rgb;
        }
        return image;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
