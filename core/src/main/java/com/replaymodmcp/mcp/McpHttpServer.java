package com.replaymodmcp.mcp;

import com.replaymodmcp.tools.ToolDispatcher;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public final class McpHttpServer {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final McpProtocol protocol;
    private final int port;
    private HttpServer server;
    private final ConcurrentHashMap<String, HttpExchange> sseClients = new ConcurrentHashMap<String, HttpExchange>();

    public McpHttpServer(ToolDispatcher dispatcher, int port) {
        this.protocol = new McpProtocol(dispatcher);
        this.port = port;
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/mcp", new McpHandler());
        server.createContext("/sse", new SseHandler());
        server.createContext("/message", new MessageHandler());
        server.createContext("/health", new HealthHandler());
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    public int port() {
        return server == null ? port : server.getAddress().getPort();
    }

    public String url() {
        return "http://127.0.0.1:" + port() + "/mcp";
    }

    public McpProtocol protocol() {
        return protocol;
    }

    private final class McpHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            cors(exchange);
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }
            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                openSse(exchange);
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                write(exchange, 405, "text/plain", "POST JSON-RPC to /mcp");
                return;
            }
            String body = readBody(exchange);
            String response = protocol.handle(body);
            if (response == null) {
                exchange.sendResponseHeaders(202, -1);
                exchange.close();
                return;
            }
            write(exchange, 200, "application/json", response);
        }
    }

    private final class SseHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            cors(exchange);
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }
            openSse(exchange);
        }
    }

    private final class MessageHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            cors(exchange);
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                write(exchange, 405, "text/plain", "POST JSON-RPC to /message");
                return;
            }
            String session = query(exchange, "sessionId");
            String body = readBody(exchange);
            String response = protocol.handle(body);
            if (response != null && session != null && sseClients.containsKey(session)) {
                sendSse(sseClients.get(session), "message", response);
            }
            if (response == null) {
                exchange.sendResponseHeaders(202, -1);
                exchange.close();
                return;
            }
            write(exchange, 200, "application/json", response);
        }
    }

    private final class HealthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            write(exchange, 200, "application/json", "{\"ok\":true,\"name\":\"replaymod-mcp\"}");
        }
    }

    private void openSse(HttpExchange exchange) throws IOException {
        String session = UUID.randomUUID().toString();
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/event-stream");
        headers.set("Cache-Control", "no-cache");
        headers.set("Connection", "keep-alive");
        cors(exchange);
        exchange.sendResponseHeaders(200, 0);
        sseClients.put(session, exchange);
        OutputStream out = exchange.getResponseBody();
        String endpoint = "event: endpoint\ndata: /message?sessionId=" + session + "\n\n";
        out.write(endpoint.getBytes(UTF8));
        out.flush();
    }

    private void sendSse(HttpExchange exchange, String event, String data) {
        try {
            OutputStream out = exchange.getResponseBody();
            String payload = "event: " + event + "\ndata: " + data + "\n\n";
            out.write(payload.getBytes(UTF8));
            out.flush();
        } catch (IOException ignored) {
        }
    }

    private static void cors(HttpExchange exchange) {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Headers", "content-type, mcp-session-id, accept");
        headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        InputStream in = exchange.getRequestBody();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), UTF8);
    }

    private static void write(HttpExchange exchange, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(UTF8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length);
        OutputStream out = exchange.getResponseBody();
        out.write(bytes);
        out.close();
    }

    private static String query(HttpExchange exchange, String key) {
        String raw = exchange.getRequestURI().getQuery();
        if (raw == null) {
            return null;
        }
        String[] parts = raw.split("&");
        for (String part : parts) {
            int eq = part.indexOf('=');
            if (eq > 0 && part.substring(0, eq).equals(key)) {
                return part.substring(eq + 1);
            }
        }
        return null;
    }
}
