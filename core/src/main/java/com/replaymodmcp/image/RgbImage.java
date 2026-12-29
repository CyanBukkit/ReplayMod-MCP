package com.replaymodmcp.image;

import java.awt.image.BufferedImage;

public final class RgbImage {
    public final int width;
    public final int height;
    public final int[] pixels;

    public RgbImage(int width, int height) {
        this.width = width;
        this.height = height;
        this.pixels = new int[width * height];
    }

    public RgbImage(int width, int height, int[] pixels) {
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    public int get(int x, int y) {
        return pixels[y * width + x];
    }

    public void set(int x, int y, int rgb) {
        pixels[y * width + x] = rgb;
    }

    public BufferedImage toBufferedImage() {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }

    public static RgbImage fromBufferedImage(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = new int[width * height];
        image.getRGB(0, 0, width, height, pixels, 0, width);
        return new RgbImage(width, height, pixels);
    }

    public RgbImage scale(int newWidth, int newHeight) {
        RgbImage out = new RgbImage(newWidth, newHeight);
        for (int y = 0; y < newHeight; y++) {
            int sy = Math.min(height - 1, y * height / newHeight);
            for (int x = 0; x < newWidth; x++) {
                int sx = Math.min(width - 1, x * width / newWidth);
                out.set(x, y, get(sx, sy));
            }
        }
        return out;
    }
}
