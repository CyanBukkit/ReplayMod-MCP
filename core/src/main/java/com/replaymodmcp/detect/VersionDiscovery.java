package com.replaymodmcp.detect;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns loader strings, {@code version.json}, and instance folder names into a Minecraft version.
 * Same sources SharedShaderPacks uses: Fabric raw version, Forge/NeoForge version info, then fallbacks.
 */
public final class VersionDiscovery {
    private static final Pattern JSON_FIELD = Pattern.compile("\"(id|name)\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern LEADING_VERSION = Pattern.compile("^(\\d+\\.\\d+(?:\\.\\d+)?)");
    private static final Pattern VERSION = Pattern.compile("^\\d+\\.\\d+(?:\\.\\d+)?$");

    private VersionDiscovery() {
    }

    public static String minecraftVersion(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (VERSION.matcher(trimmed).matches()) {
            return trimmed;
        }
        int plus = trimmed.indexOf('+');
        if (plus > 0) {
            String head = trimmed.substring(0, plus);
            if (VERSION.matcher(head).matches()) {
                return head;
            }
        }
        int space = trimmed.indexOf(' ');
        if (space > 0) {
            String head = trimmed.substring(0, space);
            if (VERSION.matcher(head).matches()) {
                return head;
            }
        }
        Matcher leading = LEADING_VERSION.matcher(trimmed);
        if (leading.find()) {
            return leading.group(1);
        }
        return null;
    }

    public static String first(String... values) {
        if (values == null) {
            return null;
        }
        for (int i = 0; i < values.length; i++) {
            String parsed = minecraftVersion(values[i]);
            if (parsed != null) {
                return parsed;
            }
        }
        return null;
    }

    public static String fromVersionJson(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        String name = null;
        String id = null;
        Matcher matcher = JSON_FIELD.matcher(json);
        while (matcher.find()) {
            if ("name".equals(matcher.group(1)) && name == null) {
                name = matcher.group(2);
            } else if ("id".equals(matcher.group(1)) && id == null) {
                id = matcher.group(2);
            }
        }
        return first(name, id);
    }

    /**
     * Last resort for instance folders such as {@code 1.21.11-Fabric_0.19.3}.
     */
    public static String fromGameDirectoryName(String directoryName) {
        if (directoryName == null) {
            return null;
        }
        Matcher matcher = LEADING_VERSION.matcher(directoryName.trim());
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
}
