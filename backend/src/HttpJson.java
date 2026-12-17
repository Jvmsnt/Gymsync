import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;

final class HttpJson {
    private HttpJson() {}

    private static final int MAX_BODY_BYTES = 1024 * 1024;

    static Map<String, String> fields(HttpExchange ex) throws IOException {
        return GymsyncCodec.parseFlatJson(readBody(ex));
    }

    static void applySecurityHeaders(HttpExchange ex, boolean isApi) {
        var headers = ex.getResponseHeaders();
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
        if (isApi) {
            headers.set("Cache-Control", "no-store");
        }
    }

    static String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            byte[] buf = is.readNBytes(MAX_BODY_BYTES + 1);
            if (buf.length > MAX_BODY_BYTES) {
                throw new IllegalArgumentException("Request body exceeds 1 MB limit.");
            }
            return new String(buf, StandardCharsets.UTF_8);
        }
    }

    static void sendError(HttpExchange ex, int status, String msg) throws IOException {
        sendJson(ex, status, GymsyncCodec.obj("error", msg));
    }

    static void sendJson(HttpExchange ex, int status, GymsyncCodec.RawJson payload) throws IOException {
        sendJson(ex, status, payload != null ? payload.json : "{}");
    }

    static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        applySecurityHeaders(ex, true);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        if (status == 204) {
            ex.sendResponseHeaders(204, -1);
            return;
        }
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}
