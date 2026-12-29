package com.replaymodmcp.model;

import java.util.ArrayList;
import java.util.List;

public final class RenderRequest {
    public int width = 1920;
    public int height = 1080;
    public int fps = 60;
    public int bitrate = 20971520;
    public String outputFilename = "";

    public List<String> validate() {
        List<String> errors = new ArrayList<String>();
        if (width < 16 || width > 7680 || width % 2 != 0) {
            errors.add("width must be an even integer from 16 to 7680");
        }
        if (height < 16 || height > 4320 || height % 2 != 0) {
            errors.add("height must be an even integer from 16 to 4320");
        }
        if (fps < 1 || fps > 240) {
            errors.add("fps must be from 1 to 240");
        }
        if (bitrate < 100000 || bitrate > 200000000) {
            errors.add("bitrate must be from 100000 to 200000000");
        }
        if (outputFilename != null && outputFilename.length() > 0) {
            if (outputFilename.contains("/") || outputFilename.contains("\\") || outputFilename.contains("..")) {
                errors.add("output_filename must be a file name, not a path");
            }
        }
        return errors;
    }
}
