package com.replaymodmcp.json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON reader/writer for Java 8. No third-party dependency.
 */
public final class Json {
    private Json() {}

    public static Object parse(String text) {
        if (text == null) {
            throw new JsonException("JSON text is null");
        }
        Parser parser = new Parser(text);
        Object value = parser.readValue();
        parser.skipWs();
        if (!parser.eof()) {
            throw new JsonException("Trailing content at index " + parser.index);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        Object value = parse(text);
        if (!(value instanceof Map)) {
            throw new JsonException("Expected JSON object");
        }
        return (Map<String, Object>) value;
    }

    public static String stringify(Object value) {
        StringBuilder out = new StringBuilder();
        write(out, value);
        return out.toString();
    }

    public static String stringifyPretty(Object value) {
        StringBuilder out = new StringBuilder();
        writePretty(out, value, 0);
        return out.toString();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObject(Object value) {
        if (value instanceof Map) {
            return (Map<String, Object>) value;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asArray(Object value) {
        if (value instanceof List) {
            return (List<Object>) value;
        }
        return null;
    }

    public static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public static Double asDouble(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static Long asLong(Object value) {
        Double d = asDouble(value);
        if (d == null || d.isNaN() || d.isInfinite()) {
            return null;
        }
        return d.longValue();
    }

    public static Boolean asBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof String) {
            if ("true".equalsIgnoreCase((String) value)) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase((String) value)) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    public static Map<String, Object> obj(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    public static List<Object> arr(Object... values) {
        List<Object> list = new ArrayList<Object>();
        for (Object value : values) {
            list.add(value);
        }
        return list;
    }

    private static void write(StringBuilder out, Object value) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String) {
            writeString(out, (String) value);
        } else if (value instanceof Boolean || value instanceof Number) {
            out.append(value.toString());
        } else if (value instanceof Map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                writeString(out, String.valueOf(entry.getKey()));
                out.append(':');
                write(out, entry.getValue());
            }
            out.append('}');
        } else if (value instanceof Iterable) {
            out.append('[');
            boolean first = true;
            for (Object item : (Iterable<?>) value) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                write(out, item);
            }
            out.append(']');
        } else if (value instanceof Object[]) {
            write(out, java.util.Arrays.asList((Object[]) value));
        } else {
            writeString(out, String.valueOf(value));
        }
    }

    private static void writePretty(StringBuilder out, Object value, int indent) {
        if (value instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) value;
            if (map.isEmpty()) {
                out.append("{}");
                return;
            }
            out.append("{\n");
            int i = 0;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                indent(out, indent + 1);
                writeString(out, String.valueOf(entry.getKey()));
                out.append(": ");
                writePretty(out, entry.getValue(), indent + 1);
                if (++i < map.size()) {
                    out.append(',');
                }
                out.append('\n');
            }
            indent(out, indent);
            out.append('}');
        } else if (value instanceof Iterable) {
            List<Object> items = new ArrayList<Object>();
            for (Object item : (Iterable<?>) value) {
                items.add(item);
            }
            if (items.isEmpty()) {
                out.append("[]");
                return;
            }
            out.append("[\n");
            for (int i = 0; i < items.size(); i++) {
                indent(out, indent + 1);
                writePretty(out, items.get(i), indent + 1);
                if (i + 1 < items.size()) {
                    out.append(',');
                }
                out.append('\n');
            }
            indent(out, indent);
            out.append(']');
        } else {
            write(out, value);
        }
    }

    private static void indent(StringBuilder out, int indent) {
        for (int i = 0; i < indent; i++) {
            out.append("  ");
        }
    }

    private static void writeString(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\b':
                    out.append("\\b");
                    break;
                case '\f':
                    out.append("\\f");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }
        out.append('"');
    }

    public static final class JsonException extends RuntimeException {
        public JsonException(String message) {
            super(message);
        }
    }

    private static final class Parser {
        private final String text;
        private int index;

        Parser(String text) {
            this.text = text;
        }

        boolean eof() {
            return index >= text.length();
        }

        void skipWs() {
            while (!eof()) {
                char c = text.charAt(index);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') {
                    index++;
                } else {
                    break;
                }
            }
        }

        Object readValue() {
            skipWs();
            if (eof()) {
                throw new JsonException("Unexpected end of JSON");
            }
            char c = text.charAt(index);
            if (c == '{') {
                return readObject();
            }
            if (c == '[') {
                return readArray();
            }
            if (c == '"') {
                return readString();
            }
            if (c == 't' || c == 'f') {
                return readBoolean();
            }
            if (c == 'n') {
                return readNull();
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                return readNumber();
            }
            throw new JsonException("Unexpected character '" + c + "' at " + index);
        }

        Map<String, Object> readObject() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            skipWs();
            if (peek('}')) {
                index++;
                return map;
            }
            while (true) {
                skipWs();
                String key = readString();
                skipWs();
                expect(':');
                Object value = readValue();
                map.put(key, value);
                skipWs();
                if (peek('}')) {
                    index++;
                    return map;
                }
                expect(',');
            }
        }

        List<Object> readArray() {
            expect('[');
            List<Object> list = new ArrayList<Object>();
            skipWs();
            if (peek(']')) {
                index++;
                return list;
            }
            while (true) {
                list.add(readValue());
                skipWs();
                if (peek(']')) {
                    index++;
                    return list;
                }
                expect(',');
            }
        }

        String readString() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (!eof()) {
                char c = text.charAt(index++);
                if (c == '"') {
                    return out.toString();
                }
                if (c == '\\') {
                    if (eof()) {
                        throw new JsonException("Unterminated escape");
                    }
                    char e = text.charAt(index++);
                    switch (e) {
                        case '"':
                        case '\\':
                        case '/':
                            out.append(e);
                            break;
                        case 'b':
                            out.append('\b');
                            break;
                        case 'f':
                            out.append('\f');
                            break;
                        case 'n':
                            out.append('\n');
                            break;
                        case 'r':
                            out.append('\r');
                            break;
                        case 't':
                            out.append('\t');
                            break;
                        case 'u':
                            if (index + 4 > text.length()) {
                                throw new JsonException("Bad unicode escape");
                            }
                            int code = Integer.parseInt(text.substring(index, index + 4), 16);
                            out.append((char) code);
                            index += 4;
                            break;
                        default:
                            throw new JsonException("Bad escape \\" + e);
                    }
                } else {
                    out.append(c);
                }
            }
            throw new JsonException("Unterminated string");
        }

        Boolean readBoolean() {
            if (text.startsWith("true", index)) {
                index += 4;
                return Boolean.TRUE;
            }
            if (text.startsWith("false", index)) {
                index += 5;
                return Boolean.FALSE;
            }
            throw new JsonException("Invalid boolean at " + index);
        }

        Object readNull() {
            if (text.startsWith("null", index)) {
                index += 4;
                return null;
            }
            throw new JsonException("Invalid null at " + index);
        }

        Number readNumber() {
            int start = index;
            if (peek('-')) {
                index++;
            }
            while (!eof() && text.charAt(index) >= '0' && text.charAt(index) <= '9') {
                index++;
            }
            boolean frac = false;
            if (!eof() && text.charAt(index) == '.') {
                frac = true;
                index++;
                while (!eof() && text.charAt(index) >= '0' && text.charAt(index) <= '9') {
                    index++;
                }
            }
            if (!eof() && (text.charAt(index) == 'e' || text.charAt(index) == 'E')) {
                frac = true;
                index++;
                if (!eof() && (text.charAt(index) == '+' || text.charAt(index) == '-')) {
                    index++;
                }
                while (!eof() && text.charAt(index) >= '0' && text.charAt(index) <= '9') {
                    index++;
                }
            }
            String raw = text.substring(start, index);
            try {
                if (frac) {
                    return Double.valueOf(raw);
                }
                long value = Long.parseLong(raw);
                if (value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
                    return Integer.valueOf((int) value);
                }
                return Long.valueOf(value);
            } catch (NumberFormatException e) {
                throw new JsonException("Invalid number " + raw);
            }
        }

        void expect(char c) {
            skipWs();
            if (eof() || text.charAt(index) != c) {
                throw new JsonException("Expected '" + c + "' at " + index);
            }
            index++;
        }

        boolean peek(char c) {
            return !eof() && text.charAt(index) == c;
        }
    }
}
