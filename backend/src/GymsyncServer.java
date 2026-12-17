import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * GymSync local HTTP server and REST API.
 * Serves the frontend from frontend/dist (or bundled /dist resources)
 * backed by DataRepository.
 */
public final class GymsyncServer {
    private static final int PORT = Integer.parseInt(System.getProperty("gymsync.port", "8080"));
    private static final Path DIST_DIR = resolveDistDir();

    private static Path resolveDistDir() {
        String custom = System.getProperty("gymsync.dist", "").trim();
        if (custom.isEmpty()) {
            String envCustom = System.getenv("GYMSYNC_DIST");
            if (envCustom != null) custom = envCustom.trim();
        }
        if (!custom.isEmpty()) {
            return Paths.get(custom).toAbsolutePath().normalize();
        }

        List<Path> candidates = new ArrayList<>();
        candidates.add(Paths.get("frontend", "dist"));
        candidates.add(Paths.get("Gymsync", "frontend", "dist"));

        try {
            URL loc = GymsyncServer.class.getProtectionDomain().getCodeSource().getLocation();
            if (loc != null) {
                Path codePath = Paths.get(loc.toURI()).toAbsolutePath().normalize();
                Path base = Files.isRegularFile(codePath) ? codePath.getParent() : codePath;
                for (int i = 0; i < 4 && base != null; i++) {
                    candidates.add(base.resolve("frontend").resolve("dist"));
                    base = base.getParent();
                }
            }
        } catch (Exception ignored) {}

        Path cwd = Paths.get("").toAbsolutePath().normalize();
        for (int i = 0; i < 2 && cwd != null; i++) {
            cwd = cwd.getParent();
            if (cwd != null) {
                candidates.add(cwd.resolve("frontend").resolve("dist"));
            }
        }

        for (Path dir : candidates) {
            Path normalized = dir.toAbsolutePath().normalize();
            if (Files.isDirectory(normalized) && Files.isRegularFile(normalized.resolve("index.html"))) {
                return normalized;
            }
        }
        return Paths.get("frontend", "dist").toAbsolutePath().normalize();
    }

    private static boolean isHeadlessMode(String[] args) {
        if (Boolean.getBoolean("gymsync.headless")) return true;
        String env = System.getenv("GYMSYNC_HEADLESS");
        if (env != null && ("true".equalsIgnoreCase(env.trim()) || "1".equals(env.trim()))) {
            return true;
        }
        if (args != null) {
            for (String arg : args) {
                if ("--headless".equalsIgnoreCase(arg)) return true;
            }
        }
        return false;
    }

    private static final String SESSION_COOKIE_NAME = "gymsync_session";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private final DataRepository repo;
    private final ApiResponses responses;
    private final DeskRoutes routes;
    private final Map<String, SessionRecord> activeSessions = new ConcurrentHashMap<>();
    private final Map<String, LoginAttemptBucket> loginFailures = new ConcurrentHashMap<>();

    private static final class SessionRecord {
        final int userId;
        final long createdAtMs;
        volatile long lastAccessedAtMs;

        SessionRecord(int userId, long nowMs) {
            this.userId = userId;
            this.createdAtMs = nowMs;
            this.lastAccessedAtMs = nowMs;
        }
    }

    private static final class LoginAttemptBucket {
        long windowStartMs;
        int failures;

        LoginAttemptBucket(long windowStartMs) {
            this.windowStartMs = windowStartMs;
            this.failures = 0;
        }
    }

    private String setupToken;

    public GymsyncServer() {
        this(new DataRepository(), System.getenv("GYMSYNC_INITIAL_ADMIN_PASSWORD") == null
                && !Boolean.getBoolean("gymsync.headless"));
    }

    GymsyncServer(DataRepository repo, boolean interactive) {
        this.repo = repo;
        this.responses = new ApiResponses(repo);
        this.routes = new DeskRoutes(repo, responses, (id, exceptToken) ->
                activeSessions.entrySet().removeIf(entry ->
                        entry.getValue().userId == id && !entry.getKey().equals(exceptToken)));
        if (interactive) {
            repo.openForSetup();
            if (repo.needsSetup()) setupToken = generateSessionToken();
        } else {
            repo.initializeDatabase();
        }
    }

    public static final class RunningServer implements AutoCloseable {
        private final GymsyncServer app;
        private final HttpServer server;
        private final ExecutorService httpPool;
        private final int port;

        private RunningServer(GymsyncServer app, HttpServer server, ExecutorService httpPool) {
            this.app = app;
            this.server = server;
            this.httpPool = httpPool;
            this.port = server.getAddress().getPort();
        }

        public int port() {
            return port;
        }

        public String baseUrl() {
            return "http://127.0.0.1:" + port;
        }

        String launchUrl() {
            return app.setupToken == null ? baseUrl() : baseUrl() + "/#setup=" + app.setupToken;
        }

        @Override
        public void close() {
            server.stop(0);
            httpPool.shutdownNow();
            app.repo.close();
        }
    }

    public static RunningServer startServer(int preferredPort, boolean fallbackOnBusy) throws IOException {
        return startServer(preferredPort, fallbackOnBusy, GymsyncServer::new);
    }

    static RunningServer startServer(int preferredPort, boolean fallbackOnBusy,
                                     java.util.function.Supplier<GymsyncServer> createApp) throws IOException {
        HttpServer boundServer;
        try {
            boundServer = HttpServer.create(new InetSocketAddress("127.0.0.1", preferredPort), 0);
        } catch (java.net.BindException busy) {
            if (!fallbackOnBusy) throw busy;
            boundServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        }
        GymsyncServer app;
        try {
            app = createApp.get();
        } catch (RuntimeException failure) {
            boundServer.stop(0);
            throw failure;
        }
        boundServer.createContext("/api/", app::handleApi);
        boundServer.createContext("/", app::handleStatic);
        ExecutorService httpPool = Executors.newFixedThreadPool(8);
        boundServer.setExecutor(httpPool);
        boundServer.start();
        return new RunningServer(app, boundServer, httpPool);
    }

    public static void main(String[] args) throws Exception {
        if (isHeadlessMode(args)) System.setProperty("gymsync.headless", "true");
        RunningServer running;
        try {
            running = startServer(PORT, true);
        } catch (RuntimeException failure) {
            if (!isHeadlessMode(args) && !java.awt.GraphicsEnvironment.isHeadless()) {
                javax.swing.JOptionPane.showMessageDialog(null, failure.getMessage(),
                        "GymSync startup failed", javax.swing.JOptionPane.ERROR_MESSAGE);
            }
            throw failure;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(running::close, "gymsync-shutdown"));

        String url = running.baseUrl();
        System.out.println("====================================================");
        System.out.println(" GymSync Desktop App running (" + url + ")");
        System.out.println(" Database: " + running.app.repo.getStorageModeLabel());
        System.out.println("====================================================");

        if (isHeadlessMode(args)) {
            return;
        }

        long startedAt = System.nanoTime();
        Process appWindow = DesktopLauncher.launchDesktopAppWindow(running.launchUrl());
        if (appWindow != null) {
            int exitCode = appWindow.waitFor();
            long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L;
            if (exitCode == 0 && elapsedMs >= 2000) {
                running.close();
                System.exit(0);
            } else if (exitCode != 0) {
                DesktopLauncher.openDefaultBrowser(running.launchUrl());
                System.out.println(" GymSync running at " + url + " (Press Ctrl+C to stop)");
            } else {
                System.out.println(" GymSync opened in your active browser session. Press Ctrl+C to stop.");
            }
        } else {
            DesktopLauncher.openDefaultBrowser(running.launchUrl());
            System.out.println(" GymSync running at " + url + " (Press Ctrl+C to stop)");
        }
    }

    private synchronized void handleApi(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        URI uri = ex.getRequestURI();
        String path = uri.getPath();

        if ("OPTIONS".equals(method)) {
            HttpJson.sendJson(ex, 204, "");
            return;
        }

        try {
            if (repo.storageFailed()) {
                HttpJson.sendError(ex, 503, "Storage unavailable. Restore the local store and restart GymSync.");
                return;
            }
            if (!enforceMutatingCsrfAndContentType(ex, method)) {
                return;
            }

            if ("GET".equals(method) && "/api/health".equals(path)) {
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj(
                        "jdbcConnected", repo.isJdbcConnected(),
                        "isMySql", repo.isMySql(),
                        "persistent", repo.isPersistent(),
                        "demo", repo.isDemo(),
                        "setupRequired", repo.needsSetup(),
                        "dbLabel", repo.getStorageModeLabel()
                ));
                return;
            }

            if ("POST".equals(method) && "/api/setup".equals(path)) {
                if (setupToken == null) {
                    HttpJson.sendError(ex, 409, "Setup is already complete. Reload to sign in.");
                    return;
                }
                Map<String, String> body = HttpJson.fields(ex);
                if (!setupToken.equals(body.get("token"))) {
                    HttpJson.sendError(ex, 403, "Use the setup window opened by GymSync.");
                    return;
                }
                User admin = repo.completeSetup(body.get("password"));
                setupToken = null;
                startSession(ex, admin);
                return;
            }
            if (repo.needsSetup()) {
                HttpJson.sendError(ex, 403, "Finish administrator setup first.");
                return;
            }

            if ("POST".equals(method) && "/api/login".equals(path)) {
                handleLogin(ex);
                return;
            }

            if ("POST".equals(method) && "/api/logout".equals(path)) {
                handleLogout(ex);
                return;
            }

            User sessionUser = resolveSessionUser(ex);
            if (sessionUser == null) {
                HttpJson.sendError(ex, 401, "Authentication required. Please sign in.");
                return;
            }
            boolean isAdmin = "Admin".equalsIgnoreCase(sessionUser.role);

            if ("GET".equals(method) && "/api/rates".equals(path)) {
                HttpJson.sendJson(ex, 200, responses.rates());
                return;
            }

            if ("GET".equals(method) && "/api/me".equals(path)) {
                HttpJson.sendJson(ex, 200, GymsyncCodec.obj("user", responses.user(sessionUser)));
                return;
            }

            if (routes.handle(ex, method, path, sessionUser, isAdmin)) return;

            HttpJson.sendError(ex, 404, "Endpoint not found: " + path);
        } catch (ConcurrentModificationException changed) {
            HttpJson.sendError(ex, 409, changed.getMessage());
        } catch (UncheckedIOException failure) {
            System.err.println(failure.getCause());
            HttpJson.sendError(ex, 503, "Save failed. Check disk space and permissions before retrying.");
        } catch (IllegalArgumentException e) {
            HttpJson.sendError(ex, 400, e.getMessage());
        } catch (Exception e) {
            System.err.println("[GymsyncServer] Internal error on " + method + " " + path + ": " + e.getMessage());
            HttpJson.sendError(ex, 500, "An internal server error occurred.");
        }
    }

    private boolean enforceMutatingCsrfAndContentType(HttpExchange ex, String method) throws IOException {
        if (!"POST".equals(method) && !"PUT".equals(method) && !"DELETE".equals(method) && !"PATCH".equals(method)) {
            return true;
        }
        String secFetchSite = ex.getRequestHeaders().getFirst("Sec-Fetch-Site");
        String hostHeader = ex.getRequestHeaders().getFirst("Host");
        String origin = ex.getRequestHeaders().getFirst("Origin");
        String referer = ex.getRequestHeaders().getFirst("Referer");
        if (secFetchSite != null && "cross-site".equalsIgnoreCase(secFetchSite.trim())) {
            HttpJson.sendError(ex, 403, "Cross-origin request blocked.");
            return false;
        }
        if (origin != null && !origin.trim().isEmpty()) {
            if ("null".equalsIgnoreCase(origin.trim()) || !originMatchesHost(origin.trim(), hostHeader)) {
                HttpJson.sendError(ex, 403, "Cross-origin request blocked.");
                return false;
            }
        } else if (referer != null && !referer.trim().isEmpty()) {
            if (!originMatchesHost(referer.trim(), hostHeader)) {
                HttpJson.sendError(ex, 403, "Cross-origin request blocked.");
                return false;
            }
        }
        if ("POST".equals(method) || "PUT".equals(method)) {
            String contentType = ex.getRequestHeaders().getFirst("Content-Type");
            if (contentType != null && !contentType.trim().isEmpty()) {
                String ctLower = contentType.trim().toLowerCase(Locale.ROOT);
                if (ctLower.startsWith("application/x-www-form-urlencoded")
                        || ctLower.startsWith("multipart/form-data")
                        || ctLower.startsWith("text/plain")) {
                    HttpJson.sendError(ex, 415, "Content-Type must be application/json.");
                    return false;
                }
            }
        }
        return true;
    }

    private LoginAttemptBucket recordLoginFailure(String rateKey, LoginAttemptBucket bucket, long now) {
        if (bucket == null) {
            bucket = new LoginAttemptBucket(now);
            loginFailures.put(rateKey, bucket);
        }
        bucket.failures++;
        return bucket;
    }

    private void handleLogin(HttpExchange ex) throws IOException {
        Map<String, String> body = HttpJson.fields(ex);
        String u = body.getOrDefault("username", "").trim();
        String p = body.getOrDefault("password", "");
        if (u.isEmpty() || p.isEmpty()) {
            HttpJson.sendError(ex, 400, "Username and password are required.");
            return;
        }
        String remoteIp = (ex.getRemoteAddress() != null && ex.getRemoteAddress().getAddress() != null)
                ? ex.getRemoteAddress().getAddress().getHostAddress()
                : "local";
        String rateKey = remoteIp + "|" + u.toLowerCase(Locale.ROOT);
        int maxAttempts = Math.max(1, Integer.getInteger("gymsync.login.maxAttempts", 5));
        long windowMs = Math.max(1000L, Long.getLong("gymsync.login.window.ms", 5L * 60 * 1000L));
        long now = System.currentTimeMillis();
        LoginAttemptBucket bucket = loginFailures.get(rateKey);
        if (bucket != null) {
            if (now - bucket.windowStartMs >= windowMs) {
                loginFailures.remove(rateKey);
                bucket = null;
            } else if (bucket.failures >= maxAttempts) {
                long retrySec = Math.max(1L, (windowMs - (now - bucket.windowStartMs) + 999L) / 1000L);
                ex.getResponseHeaders().set("Retry-After", String.valueOf(retrySec));
                HttpJson.sendError(ex, 429, "Too many failed sign-in attempts. Please wait before trying again.");
                return;
            }
        }
        User auth = repo.authenticate(u, p);
        if (auth == null) {
            recordLoginFailure(rateKey, bucket, now);
            HttpJson.sendError(ex, 401, "Invalid username or password.");
            return;
        }
        if (!"Admin".equalsIgnoreCase(auth.role) && !"Staff".equalsIgnoreCase(auth.role)) {
            recordLoginFailure(rateKey, bucket, now);
            HttpJson.sendError(ex, 403, "Desk Management Access Only. Please sign in with an Admin or Staff account.");
            return;
        }
        loginFailures.remove(rateKey);
        startSession(ex, auth);
    }

    private void startSession(HttpExchange ex, User auth) throws IOException {
        String prevToken = extractSessionToken(ex);
        if (prevToken != null) {
            activeSessions.remove(prevToken);
        }
        String sessionToken = generateSessionToken();
        activeSessions.put(sessionToken, new SessionRecord(auth.userId, System.currentTimeMillis()));
        setSessionCookie(ex, sessionToken);
        HttpJson.sendJson(ex, 200, GymsyncCodec.obj("user", responses.user(auth)));
    }

    private void handleLogout(HttpExchange ex) throws IOException {
        String token = extractSessionToken(ex);
        if (token != null) {
            activeSessions.remove(token);
        }
        clearSessionCookie(ex);
        HttpJson.sendJson(ex, 200, GymsyncCodec.obj("ok", true));
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        String reqPath = ex.getRequestURI().getPath();
        if (reqPath == null || "/".equals(reqPath) || reqPath.isEmpty()) reqPath = "/index.html";
        if (reqPath.contains("..")) {
            HttpJson.sendError(ex, 400, "Invalid path.");
            return;
        }
        if (!reqPath.startsWith("/")) reqPath = "/" + reqPath;

        byte[] bytes = null;
        String resolvedName = reqPath;

        if (Files.isDirectory(DIST_DIR)) {
            Path candidate = DIST_DIR.resolve(reqPath.substring(1)).normalize();
            if (!candidate.startsWith(DIST_DIR) || !Files.exists(candidate) || Files.isDirectory(candidate)) {
                candidate = DIST_DIR.resolve("index.html");
            }
            if (Files.exists(candidate) && !Files.isDirectory(candidate)) {
                bytes = Files.readAllBytes(candidate);
                resolvedName = candidate.getFileName().toString();
            }
        }

        if (bytes == null) {
            try (InputStream is = GymsyncServer.class.getResourceAsStream("/dist" + reqPath)) {
                if (is != null) {
                    bytes = is.readAllBytes();
                }
            }
            if (bytes == null) {
                try (InputStream fallback = GymsyncServer.class.getResourceAsStream("/dist/index.html")) {
                    if (fallback != null) {
                        bytes = fallback.readAllBytes();
                        resolvedName = "/index.html";
                    }
                }
            }
        }

        if (bytes == null) {
            byte[] msg = "Frontend not built. Run: npm --prefix frontend run build".getBytes(StandardCharsets.UTF_8);
            HttpJson.applySecurityHeaders(ex, false);
            ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            ex.sendResponseHeaders(404, msg.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(msg); }
            return;
        }

        HttpJson.applySecurityHeaders(ex, false);
        ex.getResponseHeaders().set("Content-Type", guessMime(resolvedName));
        if ("HEAD".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(200, -1);
            return;
        }
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static String guessMime(String path) {
        String name = path.toLowerCase(Locale.ROOT);
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".gif")) return "image/gif";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".ico")) return "image/x-icon";
        if (name.endsWith(".json")) return "application/json; charset=utf-8";
        if (name.endsWith(".woff2")) return "font/woff2";
        if (name.endsWith(".woff")) return "font/woff";
        return "application/octet-stream";
    }

    private static String generateSessionToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String extractSessionToken(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String bearer = auth.substring(7).trim();
            if (!bearer.isEmpty()) return bearer;
        }
        List<String> cookieHeaders = ex.getRequestHeaders().get("Cookie");
        if (cookieHeaders == null) return null;
        for (String header : cookieHeaders) {
            if (header == null || header.isEmpty()) continue;
            for (String part : header.split("[;,]")) {
                int eq = part.indexOf('=');
                if (eq > 0 && SESSION_COOKIE_NAME.equals(part.substring(0, eq).trim())) {
                    String val = part.substring(eq + 1).trim();
                    if (val.length() >= 2 && val.startsWith("\"") && val.endsWith("\"")) {
                        val = val.substring(1, val.length() - 1);
                    }
                    if (!val.isEmpty()) return val;
                }
            }
        }
        return null;
    }

    private static boolean originMatchesHost(String urlStr, String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) return false;
        try {
            URI u = URI.create(urlStr);
            String scheme = u.getScheme();
            String host = u.getHost();
            if (host == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                return false;
            }
            int port = u.getPort();
            String originHostPort = port > 0 ? (host + ":" + port) : host;
            String expectedHost = hostHeader.trim();
            if (originHostPort.equalsIgnoreCase(expectedHost)) {
                return true;
            }
            if (port < 0) {
                int defaultPort = "https".equalsIgnoreCase(scheme) ? 443 : 80;
                return (host + ":" + defaultPort).equalsIgnoreCase(expectedHost);
            }
            return false;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private User resolveSessionUser(HttpExchange ex) {
        String token = extractSessionToken(ex);
        if (token == null) return null;
        SessionRecord rec = activeSessions.get(token);
        if (rec == null) return null;
        long ttlMs = Math.max(1L, Long.getLong("gymsync.session.ttl.ms", 12L * 60 * 60 * 1000L));
        long idleMs = Math.max(1L, Long.getLong("gymsync.session.idle.ms", 2L * 60 * 60 * 1000L));
        long now = System.currentTimeMillis();
        if (now - rec.createdAtMs > ttlMs || now - rec.lastAccessedAtMs > idleMs) {
            activeSessions.remove(token);
            return null;
        }
        User u = repo.findUser(rec.userId);
        if (u == null || (!"Admin".equalsIgnoreCase(u.role) && !"Staff".equalsIgnoreCase(u.role))) {
            activeSessions.remove(token);
            return null;
        }
        rec.lastAccessedAtMs = now;
        return u;
    }

    private static void setSessionCookie(HttpExchange ex, String token) {
        ex.getResponseHeaders().add("Set-Cookie",
                SESSION_COOKIE_NAME + "=" + token + "; Path=/; Max-Age=43200; HttpOnly; SameSite=Strict");
    }

    private static void clearSessionCookie(HttpExchange ex) {
        ex.getResponseHeaders().add("Set-Cookie",
                SESSION_COOKIE_NAME + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict");
    }

}
