package com.replaymodmcp.bridge;

import com.replaymodmcp.json.Json;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.Map;

final class FovSidecar {
    private final File file;
    private final Map<String, Object> values = new LinkedHashMap<String, Object>();

    FovSidecar(File gameDir) {
        File dir = new File(gameDir, "replaymod-mcp");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        this.file = new File(dir, "fov-sidecar.json");
        load();
    }

    synchronized Float get(long timeMs) {
        Object value = values.get(Long.toString(timeMs));
        Double number = Json.asDouble(value);
        return number == null ? null : Float.valueOf(number.floatValue());
    }

    synchronized void put(long timeMs, Float fov) {
        if (fov == null) {
            values.remove(Long.toString(timeMs));
        } else {
            values.put(Long.toString(timeMs), fov);
        }
        save();
    }

    synchronized void remove(long timeMs) {
        values.remove(Long.toString(timeMs));
        save();
    }

    synchronized void clear() {
        values.clear();
        save();
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        try {
            FileInputStream in = new FileInputStream(file);
            try {
                byte[] data = new byte[(int) file.length()];
                int read = in.read(data);
                if (read > 0) {
                    Map<String, Object> parsed = Json.parseObject(new String(data, 0, read, Charset.forName("UTF-8")));
                    values.putAll(parsed);
                }
            } finally {
                in.close();
            }
        } catch (Exception ignored) {
        }
    }

    private void save() {
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                OutputStreamWriter writer = new OutputStreamWriter(out, Charset.forName("UTF-8"));
                writer.write(Json.stringifyPretty(values));
                writer.flush();
            } finally {
                out.close();
            }
        } catch (Exception ignored) {
        }
    }
}
