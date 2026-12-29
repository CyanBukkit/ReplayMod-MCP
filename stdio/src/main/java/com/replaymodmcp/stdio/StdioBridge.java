package com.replaymodmcp.stdio;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;

/**
 * MCP stdio proxy. Reads newline-delimited JSON-RPC from stdin and forwards it
 * to the in-game HTTP server at http://127.0.0.1:18765/mcp.
 */
public final class StdioBridge {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    public static void main(String[] args) throws Exception {
        String endpoint = "http://127.0.0.1:18765/mcp";
        if (args.length > 0) {
            endpoint = args[0];
        }
        String env = System.getenv("REPLAYMOD_MCP_URL");
        if (env != null && env.length() > 0) {
            endpoint = env;
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, UTF8));
        OutputStreamWriter writer = new OutputStreamWriter(System.out, UTF8);
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.length() == 0) {
                continue;
            }
            String response = post(endpoint, line);
            if (response != null && response.length() > 0) {
                writer.write(response);
                writer.write('\n');
                writer.flush();
            }
        }
    }

    private static String post(String endpoint, String body) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Accept", "application/json, text/event-stream");
        byte[] bytes = body.getBytes(UTF8);
        connection.setFixedLengthStreamingMode(bytes.length);
        OutputStream out = connection.getOutputStream();
        out.write(bytes);
        out.close();
        int code = connection.getResponseCode();
        if (code == 202) {
            return null;
        }
        java.io.InputStream in = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
        if (in == null) {
            return "{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32000,\"message\":\"HTTP " + code + "\"}}";
        }
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        byte[] tmp = new byte[4096];
        int n;
        while ((n = in.read(tmp)) >= 0) {
            buf.write(tmp, 0, n);
        }
        return new String(buf.toByteArray(), UTF8);
    }
}
