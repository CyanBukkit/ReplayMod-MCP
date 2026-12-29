package com.replaymodmcp.image;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

public final class PngWriter {
    private PngWriter() {}

    public static byte[] toPng(RgbImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image.toBufferedImage(), "png", out)) {
            throw new IOException("PNG writer is unavailable");
        }
        return out.toByteArray();
    }

    public static void write(RgbImage image, File file) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create directory " + parent);
        }
        BufferedImage buffered = image.toBufferedImage();
        if (!ImageIO.write(buffered, "png", file)) {
            throw new IOException("PNG writer is unavailable");
        }
    }
}
