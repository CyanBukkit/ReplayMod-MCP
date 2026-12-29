package com.replaymodmcp.image;

import com.replaymodmcp.model.StoryboardPlan;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Packs labeled camera views into one contact-sheet PNG for a vision model.
 */
public final class StoryboardComposer {
    public static final class Tile {
        public StoryboardPlan.Frame frame;
        public RgbImage view;
    }

    private StoryboardComposer() {}

    public static RgbImage compose(List<Tile> tiles, int tileWidth, int tileHeight) {
        if (tiles == null || tiles.isEmpty()) {
            throw new IllegalArgumentException("storyboard needs at least one tile");
        }
        int count = tiles.size();
        int columns = count <= 2 ? count : (count <= 4 ? 2 : 3);
        int rows = (count + columns - 1) / columns;
        int label = 52;
        int gap = 8;
        int header = 36;
        int width = gap + columns * (tileWidth + gap);
        int height = header + gap + rows * (tileHeight + label + gap);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(18, 20, 24));
        g.fillRect(0, 0, width, height);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString("ReplayMod keyframe storyboard  tiles=" + count, 10, 24);
        for (int i = 0; i < count; i++) {
            Tile tile = tiles.get(i);
            int col = i % columns;
            int row = i / columns;
            int x = gap + col * (tileWidth + gap);
            int y = header + gap + row * (tileHeight + label + gap);
            RgbImage view = tile.view;
            if (view != null) {
                RgbImage scaled = view.width == tileWidth && view.height == tileHeight
                        ? view : view.scale(tileWidth, tileHeight);
                g.drawImage(scaled.toBufferedImage(), x, y, null);
            } else {
                g.setColor(new Color(40, 40, 48));
                g.fillRect(x, y, tileWidth, tileHeight);
            }
            g.setColor(new Color(28, 32, 40));
            g.fillRect(x, y + tileHeight, tileWidth, label);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            StoryboardPlan.Frame frame = tile.frame;
            g.drawString("#" + frame.index + "  path " + frame.timeMs + " ms  replay " + frame.timestampMs + " ms",
                    x + 6, y + tileHeight + 18);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            g.drawString(String.format("xyz %.1f %.1f %.1f  yaw %.1f  pitch %.1f  roll %.1f",
                    frame.pose.x, frame.pose.y, frame.pose.z, frame.pose.yaw, frame.pose.pitch, frame.pose.roll),
                    x + 6, y + tileHeight + 38);
        }
        g.dispose();
        return RgbImage.fromBufferedImage(image);
    }
}
