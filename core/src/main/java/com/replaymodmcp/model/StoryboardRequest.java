package com.replaymodmcp.model;

import java.util.ArrayList;
import java.util.List;

public final class StoryboardRequest {
    public List<Long> timeMs = new ArrayList<Long>();
    public List<Integer> indices = new ArrayList<Integer>();
    public int maxFrames = 6;
    public int tileWidth = 320;
    public int tileHeight = 180;

    public List<String> validate() {
        List<String> errors = new ArrayList<String>();
        if (maxFrames < 1 || maxFrames > 9) {
            errors.add("max_frames must be from 1 to 9");
        }
        if (tileWidth < 160 || tileWidth > 640) {
            errors.add("tile_width must be from 160 to 640");
        }
        if (tileHeight < 90 || tileHeight > 360) {
            errors.add("tile_height must be from 90 to 360");
        }
        if (!timeMs.isEmpty() && !indices.isEmpty()) {
            errors.add("pass either time_ms or indices, not both");
        }
        return errors;
    }
}
