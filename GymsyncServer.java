import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.awt.Desktop;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * GymSync local HTTP server and REST API.
 * Serves the frontend from frontend/dist (or bundled /dist resources)
 * backed by gymsyncapp.DataRepository.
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
    private final gymsyncapp.DataRepository repo;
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

    public GymsyncServer() {
        this.repo = new gymsyncapp.DataRepository();
        this.repo.initializeDatabase();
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

        @Override
        public void close() {
            server.stop(0);
            httpPool.shutdownNow();
        }
    }

    public static RunningServer startServer(int preferredPort, boolean fallbackOnBusy) throws IOException {
        GymsyncServer app = new GymsyncServer();
        HttpServer boundServer;
        try {
            boundServer = HttpServer.create(new InetSocketAddress("127.0.0.1", preferredPort), 0);
        } catch (java.net.BindException busy) {
            if (!fallbackOnBusy) throw busy;
            boundServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        }
        boundServer.createContext("/api/", app::handleApi);
        boundServer.createContext("/", app::handleStatic);
        ExecutorService httpPool = Executors.newFixedThreadPool(8);
        boundServer.setExecutor(httpPool);
        boundServer.start();
        return new RunningServer(app, boundServer, httpPool);
    }

    public static void main(String[] args) throws Exception {
        RunningServer running = startServer(PORT, true);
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
        Process appWindow = launchDesktopAppWindow(url);
        if (appWindow != null) {
            int exitCode = appWindow.waitFor();
            long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L;
            if (exitCode == 0 && elapsedMs >= 2000) {
                running.close();
                System.exit(0);
            } else if (exitCode != 0) {
                openDefaultBrowser(url);
                System.out.println(" GymSync running at " + url + " (Press Ctrl+C to stop)");
            } else {
                System.out.println(" GymSync opened in your active browser session. Press Ctrl+C to stop.");
            }
        } else {
            openDefaultBrowser(url);
            System.out.println(" GymSync running at " + url + " (Press Ctrl+C to stop)");
        }
    }

    private static final class BrowserCandidate {
        final String family;
        final List<String> commandPrefix;
        final Path profileDir;

        BrowserCandidate(String family, List<String> commandPrefix, Path profileDir) {
            this.family = family;
            this.commandPrefix = commandPrefix;
            this.profileDir = profileDir;
        }
    }

    private static boolean hasLinuxGuiSession() {
        String wayland = System.getenv("WAYLAND_DISPLAY");
        String display = System.getenv("DISPLAY");
        return (wayland != null && !wayland.isBlank()) || (display != null && !display.isBlank());
    }

    private static String findExecutableOnPath(String name) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null && !pathEnv.isEmpty()) {
            for (String dir : pathEnv.split(File.pathSeparator)) {
                if (dir == null || dir.isEmpty()) continue;
                Path candidate = Paths.get(dir, name);
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return candidate.toAbsolutePath().toString();
                }
            }
        }
        for (String dir : new String[]{"/usr/bin", "/usr/local/bin", "/snap/bin"}) {
            Path candidate = Paths.get(dir, name);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return candidate.toAbsolutePath().toString();
            }
        }
        return null;
    }

    private static String detectLinuxDefaultBrowserFamily() {
        String xdgSettings = findExecutableOnPath("xdg-settings");
        if (xdgSettings == null) return "";
        try {
            Process p = new ProcessBuilder(xdgSettings, "get", "default-web-browser")
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            byte[] out = p.getInputStream().readAllBytes();
            if (!p.waitFor(1500, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly();
                return "";
            }
            if (p.exitValue() != 0) return "";
            String desktop = new String(out, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (desktop.contains("brave")) return "brave";
            if (desktop.contains("chrome")) return "chrome";
            if (desktop.contains("chromium")) return "chromium";
            if (desktop.contains("edge")) return "edge";
            if (desktop.contains("vivaldi")) return "vivaldi";
        } catch (Exception ignored) {}
        return "";
    }

    private static boolean isFlatpakAppInstalled(String appId, String userHome) {
        Path[] paths = new Path[]{
                Paths.get("/var/lib/flatpak/exports/bin", appId),
                Paths.get("/var/lib/flatpak/app", appId),
                Paths.get(userHome, ".local", "share", "flatpak", "exports", "bin", appId),
                Paths.get(userHome, ".local", "share", "flatpak", "app", appId)
        };
        for (Path p : paths) {
            if (Files.exists(p)) return true;
        }
        return false;
    }

    private static Path resolveNativeLinuxProfileDir(String exePath, String family, String userHome) {
        String resolved = exePath;
        try {
            resolved = Paths.get(exePath).toRealPath().toString();
        } catch (Exception ignored) {}
        if (exePath.contains("/snap/") || resolved.contains("/snap/")) {
            String snapName = "chromium".equals(family) ? "chromium" : ("brave".equals(family) ? "brave" : family);
            return Paths.get(userHome, "snap", snapName, "common", "gymsync-desktop-profile-v2");
        }
        return Paths.get(userHome, ".cache", "gymsync-desktop-profile-v2");
    }

    private static Path prepareChromiumProfileDir(Path preferredDir) {
        Path fallbackDir = Paths.get(System.getProperty("java.io.tmpdir"), "gymsync-desktop-profile-v2");
        Path[] targets = preferredDir != null ? new Path[]{preferredDir, fallbackDir} : new Path[]{fallbackDir};
        for (Path profileDir : targets) {
            try {
                Path defaultDir = profileDir.resolve("Default");
                Files.createDirectories(defaultDir);
                Path prefsFile = defaultDir.resolve("Preferences");
                if (!Files.exists(prefsFile)) {
                    Files.writeString(
                            prefsFile,
                            "{\"credentials_enable_service\":false,\"profile\":{\"password_manager_enabled\":false,\"password_manager_leak_detection\":false}}",
                            StandardCharsets.UTF_8
                    );
                }
                return profileDir;
            } catch (IOException ignored) {}
        }
        return fallbackDir;
    }

    private static Process startChromiumAppProcess(List<String> commandPrefix, String url, Path profileDir, boolean isLinux) {
        try {
            Path readyProfile = prepareChromiumProfileDir(profileDir);
            List<String> cmd = new ArrayList<>(commandPrefix);
            cmd.add("--app=" + url);
            cmd.add("--user-data-dir=" + readyProfile.toAbsolutePath());
            cmd.add("--window-size=1400,880");
            cmd.add("--no-first-run");
            cmd.add("--no-default-browser-check");
            cmd.add("--disable-features=PasswordLeakDetection,PasswordManagerOnboarding,AutofillServerCommunication");
            cmd.add("--disable-save-password-bubble");
            cmd.add("--disable-sync");
            if (isLinux) {
                cmd.add("--class=GymSync");
                String wayland = System.getenv("WAYLAND_DISPLAY");
                String display = System.getenv("DISPLAY");
                if (wayland != null && !wayland.isBlank() && (display == null || display.isBlank())) {
                    cmd.add("--ozone-platform=wayland");
                } else {
                    cmd.add("--ozone-platform-hint=auto");
                }
            }
            return new ProcessBuilder(cmd)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException ignored) {
            return null;
        }
    }

    private static Process launchDesktopAppWindow(String url) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        boolean isWindows = os.contains("win");
        boolean isMac = os.contains("mac");
        boolean isLinux = !isWindows && !isMac;

        if (isWindows) {
            String pf = System.getenv("ProgramFiles");
            String pf86 = System.getenv("ProgramFiles(x86)");
            String localApp = System.getenv("LOCALAPPDATA");
            String[] candidates = new String[]{
                    pf86 != null ? pf86 + "\\Microsoft\\Edge\\Application\\msedge.exe" : "",
                    pf != null ? pf + "\\Microsoft\\Edge\\Application\\msedge.exe" : "",
                    pf != null ? pf + "\\Google\\Chrome\\Application\\chrome.exe" : "",
                    pf86 != null ? pf86 + "\\Google\\Chrome\\Application\\chrome.exe" : "",
                    pf != null ? pf + "\\BraveSoftware\\Brave-Browser\\Application\\brave.exe" : "",
                    localApp != null ? localApp + "\\BraveSoftware\\Brave-Browser\\Application\\brave.exe" : ""
            };
            Path profileDir = Paths.get(System.getProperty("java.io.tmpdir"), "gymsync-desktop-profile-v2");
            for (String exe : candidates) {
                if (exe != null && !exe.isEmpty() && Files.exists(Paths.get(exe))) {
                    Process proc = startChromiumAppProcess(List.of(exe), url, profileDir, false);
                    if (proc != null) return proc;
                }
            }
            return null;
        }

        if (isMac) {
            String[] candidates = new String[]{
                    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                    "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser",
                    "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge"
            };
            Path profileDir = Paths.get(System.getProperty("java.io.tmpdir"), "gymsync-desktop-profile-v2");
            for (String exe : candidates) {
                if (Files.exists(Paths.get(exe))) {
                    Process proc = startChromiumAppProcess(List.of(exe), url, profileDir, false);
                    if (proc != null) return proc;
                }
            }
            return null;
        }

        if (!hasLinuxGuiSession()) {
            return null;
        }

        String userHome = System.getProperty("user.home", System.getProperty("java.io.tmpdir"));
        String preferredFamily = detectLinuxDefaultBrowserFamily();
        List<BrowserCandidate> linuxCandidates = new ArrayList<>();

        String[][] nativeSpecs = new String[][]{
                {"brave", "brave-browser"},
                {"brave", "brave-browser-stable"},
                {"brave", "brave"},
                {"chrome", "google-chrome"},
                {"chrome", "google-chrome-stable"},
                {"chromium", "chromium"},
                {"chromium", "chromium-browser"},
                {"edge", "microsoft-edge"},
                {"edge", "microsoft-edge-stable"},
                {"vivaldi", "vivaldi"},
                {"vivaldi", "vivaldi-stable"}
        };
        for (String[] spec : nativeSpecs) {
            String exe = findExecutableOnPath(spec[1]);
            if (exe != null) {
                linuxCandidates.add(new BrowserCandidate(
                        spec[0],
                        List.of(exe),
                        resolveNativeLinuxProfileDir(exe, spec[0], userHome)
                ));
            }
        }

        String flatpakBin = findExecutableOnPath("flatpak");
        if (flatpakBin != null) {
            String[][] flatpakSpecs = new String[][]{
                    {"brave", "com.brave.Browser"},
                    {"chrome", "com.google.Chrome"},
                    {"chromium", "org.chromium.Chromium"},
                    {"edge", "com.microsoft.Edge"},
                    {"chromium", "io.github.ungoogled_software.ungoogled_chromium"},
                    {"vivaldi", "com.vivaldi.Vivaldi"}
            };
            for (String[] spec : flatpakSpecs) {
                if (isFlatpakAppInstalled(spec[1], userHome)) {
                    linuxCandidates.add(new BrowserCandidate(
                            spec[0],
                            List.of(flatpakBin, "run", spec[1]),
                            Paths.get(userHome, ".var", "app", spec[1], "cache", "gymsync-desktop-profile-v2")
                    ));
                }
            }
        }

        if (!preferredFamily.isEmpty()) {
            linuxCandidates.sort((a, b) -> Boolean.compare(
                    !preferredFamily.equals(a.family),
                    !preferredFamily.equals(b.family)
            ));
        }

        for (BrowserCandidate candidate : linuxCandidates) {
            Process proc = startChromiumAppProcess(candidate.commandPrefix, url, candidate.profileDir, true);
            if (proc != null) return proc;
        }
        return null;
    }

    private static void openDefaultBrowser(String url) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        boolean isWindows = os.contains("win");
        boolean isMac = os.contains("mac");
        boolean isLinux = !isWindows && !isMac;

        if (isLinux) {
            if (!hasLinuxGuiSession()) return;
            for (String[] cmd : new String[][]{
                    {"xdg-open", url},
                    {"gio", "open", url},
                    {"sensible-browser", url}
            }) {
                String exe = findExecutableOnPath(cmd[0]);
                if (exe != null) {
                    try {
                        List<String> fullCmd = new ArrayList<>();
                        fullCmd.add(exe);
                        for (int i = 1; i < cmd.length; i++) fullCmd.add(cmd[i]);
                        new ProcessBuilder(fullCmd)
                                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                                .redirectError(ProcessBuilder.Redirect.DISCARD)
                                .start();
                        return;
                    } catch (IOException ignored) {}
                }
            }
        } else if (isMac) {
            try {
                new ProcessBuilder("open", url)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
                return;
            } catch (IOException ignored) {}
        }

        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            try {
                Desktop.getDesktop().browse(new URI(url));
                return;
            } catch (Exception ignored) {}
        }

        if (isWindows) {
            try {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
            } catch (IOException ignored) {}
        }
    }

    private synchronized void handleApi(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        URI uri = ex.getRequestURI();
        String path = uri.getPath();
        String query = uri.getRawQuery();

        if ("OPTIONS".equals(method)) {
            sendJson(ex, 204, "");
            return;
        }

        try {
            if ("POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method) || "PATCH".equals(method)) {
                String secFetchSite = ex.getRequestHeaders().getFirst("Sec-Fetch-Site");
                String hostHeader = ex.getRequestHeaders().getFirst("Host");
                String origin = ex.getRequestHeaders().getFirst("Origin");
                String referer = ex.getRequestHeaders().getFirst("Referer");
                if (secFetchSite != null && "cross-site".equalsIgnoreCase(secFetchSite.trim())) {
                    sendError(ex, 403, "Cross-origin request blocked.");
                    return;
                }
                if (origin != null && !origin.trim().isEmpty()) {
                    if ("null".equalsIgnoreCase(origin.trim()) || !originMatchesHost(origin.trim(), hostHeader)) {
                        sendError(ex, 403, "Cross-origin request blocked.");
                        return;
                    }
                } else if (referer != null && !referer.trim().isEmpty()) {
                    if (!originMatchesHost(referer.trim(), hostHeader)) {
                        sendError(ex, 403, "Cross-origin request blocked.");
                        return;
                    }
                }
                if ("POST".equals(method) || "PUT".equals(method)) {
                    String contentType = ex.getRequestHeaders().getFirst("Content-Type");
                    if (contentType != null && !contentType.trim().isEmpty()) {
                        String ctLower = contentType.trim().toLowerCase(Locale.ROOT);
                        if (ctLower.startsWith("application/x-www-form-urlencoded")
                                || ctLower.startsWith("multipart/form-data")
                                || ctLower.startsWith("text/plain")) {
                            sendError(ex, 415, "Content-Type must be application/json.");
                            return;
                        }
                    }
                }
            }

            if ("GET".equals(method) && "/api/health".equals(path)) {
                sendJson(ex, 200, obj(
                        "jdbcConnected", repo.isJdbcConnected(),
                        "isMySql", repo.isMySql(),
                        "persistent", repo.isPersistent(),
                        "dbLabel", repo.getStorageModeLabel()
                ));
                return;
            }

            if ("POST".equals(method) && "/api/login".equals(path)) {
                Map<String, String> body = parseFlatJson(readBody(ex));
                String u = body.getOrDefault("username", "").trim();
                String p = body.getOrDefault("password", "");
                if (u.isEmpty() || p.isEmpty()) {
                    sendError(ex, 400, "Username and password are required.");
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
                        sendError(ex, 429, "Too many failed sign-in attempts. Please wait before trying again.");
                        return;
                    }
                }
                gymsyncapp.User auth = repo.authenticate(u, p);
                if (auth == null) {
                    if (bucket == null) {
                        bucket = new LoginAttemptBucket(now);
                        loginFailures.put(rateKey, bucket);
                    }
                    bucket.failures++;
                    sendError(ex, 401, "Invalid username or password.");
                    return;
                }
                if (!"Admin".equalsIgnoreCase(auth.role) && !"Staff".equalsIgnoreCase(auth.role)) {
                    if (bucket == null) {
                        bucket = new LoginAttemptBucket(now);
                        loginFailures.put(rateKey, bucket);
                    }
                    bucket.failures++;
                    sendError(ex, 403, "Desk Management Access Only. Please sign in with an Admin or Staff account.");
                    return;
                }
                loginFailures.remove(rateKey);
                String prevToken = extractSessionToken(ex);
                if (prevToken != null) {
                    activeSessions.remove(prevToken);
                }
                String sessionToken = generateSessionToken();
                activeSessions.put(sessionToken, new SessionRecord(auth.userId, now));
                setSessionCookie(ex, sessionToken);
                sendJson(ex, 200, obj("user", userJson(auth)));
                return;
            }

            if ("POST".equals(method) && "/api/logout".equals(path)) {
                String token = extractSessionToken(ex);
                if (token != null) {
                    activeSessions.remove(token);
                }
                clearSessionCookie(ex);
                sendJson(ex, 200, obj("ok", true));
                return;
            }

            gymsyncapp.User sessionUser = resolveSessionUser(ex);
            if (sessionUser == null) {
                sendError(ex, 401, "Authentication required. Please sign in.");
                return;
            }
            boolean isAdmin = "Admin".equalsIgnoreCase(sessionUser.role);

            if ("GET".equals(method) && "/api/me".equals(path)) {
                sendJson(ex, 200, obj("user", userJson(sessionUser)));
                return;
            }

            if ("/api/members".equals(path)) {
                if ("GET".equals(method)) {
                    LocalDate today = LocalDate.now();
                    List<RawJson> items = new ArrayList<>();
                    for (gymsyncapp.User m : repo.getMembers()) {
                        items.add(memberDetailJson(m, today));
                    }
                    sendJson(ex, 200, obj("members", arr(items)));
                    return;
                }
                if ("POST".equals(method)) {
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    String err = validateMember(b, true, 0);
                    if (err != null) { sendError(ex, 400, err); return; }
                    String rawWalkInId = b.getOrDefault("fromWalkInId", "").trim();
                    Integer upgradeWalkInId = null;
                    if (!rawWalkInId.isEmpty()) {
                        int walkInId = parsePositiveInt(rawWalkInId, "walk-in ID");
                        gymsyncapp.WalkInVisit walkIn = repo.getWalkInById(walkInId);
                        if (walkIn == null) { sendError(ex, 404, "Walk-in guest not found."); return; }
                        if (walkIn.isUpgraded()) {
                            sendError(ex, 400, "Walk-in guest has already been upgraded to a monthly member.");
                            return;
                        }
                        upgradeWalkInId = walkInId;
                    }
                    gymsyncapp.User u = applyMemberFields(new gymsyncapp.User(), b);
                    LocalDate start = LocalDate.now();
                    repo.registerMemberWithPass(u, b.getOrDefault("password", "").trim(), start, start.plusMonths(1), upgradeWalkInId);
                    sendJson(ex, 201, obj("member", memberDetailJson(u, start)));
                    return;
                }
            }

            if (path.startsWith("/api/members/")) {
                String rest = path.substring("/api/members/".length());
                if (rest.endsWith("/memberships") && "GET".equals(method)) {
                    int id = parsePositiveInt(rest.substring(0, rest.length() - "/memberships".length()), "member ID");
                    gymsyncapp.User target = findMember(id);
                    if (target == null) { sendError(ex, 404, "Member not found."); return; }
                    LocalDate today = LocalDate.now();
                    List<gymsyncapp.Membership> history = repo.getMembershipsByUser(id);
                    List<RawJson> items = new ArrayList<>();
                    for (int i = 0; i < history.size(); i++) {
                        gymsyncapp.Membership ms = history.get(i);
                        items.add(obj(
                                "membershipId", ms.membershipId,
                                "userId", ms.userId,
                                "discountType", ms.discountType != null ? ms.discountType : "Regular",
                                "discountIdNo", ms.discountIdNo != null ? ms.discountIdNo : "",
                                "feePaid", ms.feePaid,
                                "startDate", ms.startDate.toString(),
                                "endDate", ms.endDate.toString(),
                                "status", ms.getComputedStatus(today),
                                "daysRemaining", ms.getDaysRemaining(today),
                                "isCurrent", i == 0
                        ));
                    }
                    sendJson(ex, 200, obj("memberId", id, "memberships", arr(items)));
                    return;
                }
                if (rest.endsWith("/renew") && "POST".equals(method)) {
                    int id = parsePositiveInt(rest.substring(0, rest.length() - "/renew".length()), "member ID");
                    gymsyncapp.User target = findMember(id);
                    if (target == null) { sendError(ex, 404, "Member not found."); return; }
                    gymsyncapp.Membership latest = repo.getLatestMembership(id);
                    LocalDate[] dates = gymsyncapp.BusinessRules.calculateRenewalDates(
                            latest != null ? latest.endDate : null, LocalDate.now());
                    gymsyncapp.Membership renewed = repo.addMembership(id, dates[0], dates[1]);
                    sendJson(ex, 200, obj(
                            "startDate", dates[0].toString(),
                            "endDate", dates[1].toString(),
                            "discountType", renewed.discountType,
                            "feePaid", renewed.feePaid
                    ));
                    return;
                }
                int id = parsePositiveInt(rest, "member ID");
                gymsyncapp.User existing = findMember(id);
                if (existing == null) { sendError(ex, 404, "Member not found."); return; }
                if ("GET".equals(method)) {
                    sendJson(ex, 200, obj("member", memberDetailJson(existing, LocalDate.now())));
                    return;
                }
                if ("PUT".equals(method)) {
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    String err = validateMember(b, false, id);
                    if (err != null) { sendError(ex, 400, err); return; }
                    gymsyncapp.User updated = applyMemberFields(copyUser(existing), b);
                    repo.saveUser(updated, b.getOrDefault("password", "").trim());
                    sendJson(ex, 200, obj("member", memberDetailJson(updated, LocalDate.now())));
                    return;
                }
                if ("DELETE".equals(method)) {
                    if (!isAdmin) {
                        sendError(ex, 403, "Administrator access required.");
                        return;
                    }
                    repo.deleteUser(id);
                    sendJson(ex, 200, obj("deleted", true));
                    return;
                }
            }

            if ("/api/walkins".equals(path)) {
                if ("GET".equals(method)) {
                    LocalDate today = LocalDate.now();
                    List<RawJson> items = new ArrayList<>();
                    int todayCount = 0;
                    int insideCount = 0;
                    double todayRevenue = 0.0;
                    double totalRevenue = 0.0;
                    for (gymsyncapp.WalkInVisit w : repo.getWalkIns()) {
                        items.add(walkInJson(w));
                        totalRevenue += w.feePaid;
                        if (today.equals(w.visitDate)) {
                            todayCount++;
                            todayRevenue += w.feePaid;
                        }
                        if (w.isCheckedIn()) insideCount++;
                    }
                    sendJson(ex, 200, obj(
                            "walkIns", arr(items),
                            "todayCount", todayCount,
                            "insideCount", insideCount,
                            "todayRevenue", Math.round(todayRevenue * 100.0) / 100.0,
                            "totalRevenue", Math.round(totalRevenue * 100.0) / 100.0
                    ));
                    return;
                }
                if ("POST".equals(method)) {
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    String fullName = b.getOrDefault("fullName", "").trim();
                    if (fullName.isEmpty()) {
                        sendError(ex, 400, "Guest full name is required.");
                        return;
                    }
                    if (fullName.length() > 120) {
                        sendError(ex, 400, "Guest full name must be 120 characters or fewer.");
                        return;
                    }
                    String contactNo = b.getOrDefault("contactNo", "").trim();
                    if (!contactNo.isEmpty() && (!isValidPhone(contactNo) || contactNo.length() > 25)) {
                        sendError(ex, 400, "Contact No. must be a valid phone number (7-15 digits).");
                        return;
                    }
                    String rateType = gymsyncapp.BusinessRules.normalizeRateType(b.getOrDefault("discountType", "Regular"));
                    if (rateType == null) {
                        sendError(ex, 400, "Rate type must be Regular, Student, Senior, or PWD.");
                        return;
                    }
                    String discountIdNo = b.getOrDefault("discountIdNo", "").trim();
                    if (gymsyncapp.BusinessRules.requiresDiscountId(rateType) && discountIdNo.isEmpty()) {
                        sendError(ex, 400, "ID number is required for " + rateType + " rate.");
                        return;
                    }
                    if (discountIdNo.length() > 60) {
                        sendError(ex, 400, "ID number must be 60 characters or fewer.");
                        return;
                    }
                    String notes = b.getOrDefault("notes", "").trim();
                    if (notes.length() > 255) {
                        sendError(ex, 400, "Notes must be 255 characters or fewer.");
                        return;
                    }
                    String feeRaw = b.getOrDefault("feePaid", "").trim();
                    double defaultFee = gymsyncapp.BusinessRules.walkInFeeForRate(rateType);
                    double feePaid;
                    try {
                        feePaid = feeRaw.isEmpty() ? defaultFee : Double.parseDouble(feeRaw);
                        if (Double.isNaN(feePaid) || Double.isInfinite(feePaid) || feePaid < 0 || feePaid > 100000) {
                            throw new IllegalArgumentException();
                        }
                    } catch (Exception badFee) {
                        sendError(ex, 400, "Day pass fee must be a valid number between 0 and 100000.");
                        return;
                    }
                    gymsyncapp.WalkInVisit created = repo.addWalkIn(fullName, contactNo, rateType, discountIdNo, feePaid, notes);
                    sendJson(ex, 201, obj("walkIn", walkInJson(created)));
                    return;
                }
            }

            if (path.startsWith("/api/walkins/")) {
                String rest = path.substring("/api/walkins/".length());
                if (rest.endsWith("/checkout") && "POST".equals(method)) {
                    int id = parsePositiveInt(rest.substring(0, rest.length() - "/checkout".length()), "walk-in ID");
                    gymsyncapp.WalkInVisit target = repo.getWalkInById(id);
                    if (target == null) { sendError(ex, 404, "Walk-in guest not found."); return; }
                    if (!target.isCheckedIn()) {
                        sendError(ex, 400, "Walk-in guest was already checked out at " + target.timeOut + ".");
                        return;
                    }
                    repo.checkOutWalkIn(id);
                    sendJson(ex, 200, obj("walkIn", walkInJson(target)));
                    return;
                }
                if (rest.endsWith("/upgrade") && "POST".equals(method)) {
                    int id = parsePositiveInt(rest.substring(0, rest.length() - "/upgrade".length()), "walk-in ID");
                    gymsyncapp.WalkInVisit target = repo.getWalkInById(id);
                    if (target == null) { sendError(ex, 404, "Walk-in guest not found."); return; }
                    if (target.isUpgraded()) {
                        sendError(ex, 400, "Walk-in guest has already been upgraded to a monthly member.");
                        return;
                    }
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    int userId = parsePositiveInt(b.getOrDefault("userId", ""), "member ID");
                    if (findMember(userId) == null) { sendError(ex, 404, "Member not found."); return; }
                    repo.markWalkInUpgraded(id, userId);
                    sendJson(ex, 200, obj("walkIn", walkInJson(target)));
                    return;
                }
                int id = parsePositiveInt(rest, "walk-in ID");
                gymsyncapp.WalkInVisit existing = repo.getWalkInById(id);
                if (existing == null) { sendError(ex, 404, "Walk-in guest not found."); return; }
                if ("DELETE".equals(method)) {
                    if (!isAdmin) {
                        sendError(ex, 403, "Administrator access required.");
                        return;
                    }
                    repo.deleteWalkIn(id);
                    sendJson(ex, 200, obj("deleted", true));
                    return;
                }
            }

            if ("/api/checkins".equals(path)) {
                if ("GET".equals(method)) {
                    LocalDate today = LocalDate.now();
                    int nowMin = LocalTime.now().getHour() * 60 + LocalTime.now().getMinute();
                    List<RawJson> checkInArr = new ArrayList<>();
                    int activeFloorCount = 0;
                    int todayMemberCheckIns = 0;
                    int completedTodayCount = 0;
                    List<RawJson> activeResArr = new ArrayList<>();
                    List<gymsyncapp.StationReservation> floorResList = new ArrayList<>();
                    for (gymsyncapp.MemberCheckIn ci : repo.getMemberCheckIns()) {
                        checkInArr.add(checkInJson(ci));
                        if (today.equals(ci.visitDate)) {
                            todayMemberCheckIns++;
                            if (ci.isCheckedIn()) {
                                activeFloorCount++;
                                for (gymsyncapp.StationReservation sr : ci.reservations) {
                                    activeResArr.add(stationReservationJson(sr));
                                    floorResList.add(sr);
                                }
                            } else {
                                completedTodayCount++;
                            }
                        }
                    }
                    sendJson(ex, 200, obj(
                            "checkIns", arr(checkInArr),
                            "activeFloorCount", activeFloorCount,
                            "todayMemberCheckIns", todayMemberCheckIns,
                            "completedTodayCount", completedTodayCount,
                            "activeReservations", arr(activeResArr),
                            "stationOccupancy", arr(buildStationOccupancyList(floorResList, nowMin))
                    ));
                    return;
                }
                if ("POST".equals(method)) {
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    gymsyncapp.User target = resolveMemberFromInput(b.getOrDefault("userId", ""), b.getOrDefault("query", ""));
                    if (target == null) {
                        sendError(ex, 404, "No matching member found for Pass #ID or name.");
                        return;
                    }
                    String rawSplitDay = b.getOrDefault("splitDay", "").trim();
                    String preferredDay = null;
                    if (!rawSplitDay.isEmpty() && !"Auto".equalsIgnoreCase(rawSplitDay)) {
                        preferredDay = normalizeDayOfWeek(rawSplitDay);
                        if (preferredDay == null) {
                            sendError(ex, 400, "splitDay must be Auto or a valid weekday (Monday through Sunday).");
                            return;
                        }
                    }
                    LocalDate today = LocalDate.now();
                    boolean already = repo.getMemberCheckIns().stream()
                            .anyMatch(c -> c.userId == target.userId && today.equals(c.visitDate) && c.isCheckedIn());
                    gymsyncapp.MemberCheckIn ci = repo.checkInMemberAndReserveStations(target.userId, preferredDay);
                    sendJson(ex, already ? 200 : 201, obj("checkIn", checkInJson(ci), "alreadyCheckedIn", already));
                    return;
                }
            }

            if (path.startsWith("/api/checkins/") && path.endsWith("/checkout") && "POST".equals(method)) {
                String rawId = path.substring("/api/checkins/".length(), path.length() - "/checkout".length());
                int id = parsePositiveInt(rawId, "check-in ID");
                gymsyncapp.MemberCheckIn existing = repo.getMemberCheckInById(id);
                if (existing == null) { sendError(ex, 404, "Member check-in not found."); return; }
                if (!existing.isCheckedIn()) {
                    sendError(ex, 400, "Member check-in was already checked out at " + existing.timeOut + ".");
                    return;
                }
                repo.checkOutMember(id);
                sendJson(ex, 200, obj("checkIn", checkInJson(existing)));
                return;
            }

            if ("GET".equals(method) && "/api/alerts".equals(path)) {
                LocalDate today = LocalDate.now();
                List<RawJson> items = new ArrayList<>();
                for (gymsyncapp.User m : repo.getMembers()) {
                    gymsyncapp.Membership latest = repo.getLatestMembership(m.userId);
                    String status = latest != null ? latest.getComputedStatus(today) : "Expired";
                    long days = latest != null ? latest.getDaysRemaining(today) : -999;
                    if ("Expired".equalsIgnoreCase(status)) {
                        items.add(obj(
                                "userId", m.userId,
                                "fullName", m.getFullName(),
                                "contactNo", m.contactNo,
                                "emergencyContact", (m.emergencyContactName != null ? m.emergencyContactName : "N/A")
                                        + " (" + (m.emergencyContactNo != null ? m.emergencyContactNo : "N/A") + ")",
                                "endDate", latest != null ? latest.endDate.toString() : "None",
                                "alertStatus", "Expired",
                                "timeline", latest != null ? Math.abs(days) + " days overdue" : "No pass"
                        ));
                    } else if (days >= 0 && days <= 7) {
                        items.add(obj(
                                "userId", m.userId,
                                "fullName", m.getFullName(),
                                "contactNo", m.contactNo,
                                "emergencyContact", (m.emergencyContactName != null ? m.emergencyContactName : "N/A")
                                        + " (" + (m.emergencyContactNo != null ? m.emergencyContactNo : "N/A") + ")",
                                "endDate", latest.endDate.toString(),
                                "alertStatus", "Expiring Soon",
                                "timeline", days + " days remaining"
                        ));
                    }
                }
                sendJson(ex, 200, obj("alerts", arr(items)));
                return;
            }

            if ("/api/staff".equals(path)) {
                if (!isAdmin) {
                    sendError(ex, 403, "Administrator access required.");
                    return;
                }
                if ("GET".equals(method)) {
                    List<RawJson> items = new ArrayList<>();
                    for (gymsyncapp.User u : repo.getAllUsers()) {
                        if ("Member".equalsIgnoreCase(u.role)) continue;
                        items.add(userJson(u));
                    }
                    sendJson(ex, 200, obj("users", arr(items)));
                    return;
                }
                if ("POST".equals(method)) {
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    String err = validateOperator(b, true, 0);
                    if (err != null) { sendError(ex, 400, err); return; }
                    gymsyncapp.User u = applyOperatorFields(new gymsyncapp.User(), b);
                    u.dateRegistered = LocalDate.now();
                    repo.saveUser(u, b.getOrDefault("password", "").trim());
                    sendJson(ex, 201, obj("user", userJson(u)));
                    return;
                }
            }

            if (path.startsWith("/api/staff/")) {
                if (!isAdmin) {
                    sendError(ex, 403, "Administrator access required.");
                    return;
                }
                int id = parsePositiveInt(path.substring("/api/staff/".length()), "user ID");
                gymsyncapp.User target = findUser(id);
                if (target == null || "Member".equalsIgnoreCase(target.role)) {
                    sendError(ex, 404, "Operator account not found.");
                    return;
                }
                if ("PUT".equals(method)) {
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    String err = validateOperator(b, false, id);
                    if (err != null) { sendError(ex, 400, err); return; }
                    String nextRole = normalizeOperatorRole(b.getOrDefault("role", target.role));
                    if ("Admin".equalsIgnoreCase(target.role) && !"Admin".equalsIgnoreCase(nextRole) && countAdmins() <= 1) {
                        sendError(ex, 400, "Cannot demote the last Admin account.");
                        return;
                    }
                    gymsyncapp.User updated = applyOperatorFields(copyUser(target), b);
                    String newPass = b.getOrDefault("password", "").trim();
                    repo.saveUser(updated, newPass);
                    if (!newPass.isEmpty()) {
                        String callerToken = extractSessionToken(ex);
                        activeSessions.entrySet().removeIf(entry ->
                                entry.getValue().userId == id && !entry.getKey().equals(callerToken));
                    }
                    sendJson(ex, 200, obj("user", userJson(updated)));
                    return;
                }
                if ("DELETE".equals(method)) {
                    if (id == sessionUser.userId) {
                        sendError(ex, 400, "Cannot delete your own active Admin account.");
                        return;
                    }
                    if ("Admin".equalsIgnoreCase(target.role) && countAdmins() <= 1) {
                        sendError(ex, 400, "Cannot delete the last Admin account.");
                        return;
                    }
                    repo.deleteUser(id);
                    activeSessions.entrySet().removeIf(entry -> entry.getValue().userId == id);
                    sendJson(ex, 200, obj("deleted", true));
                    return;
                }
            }

            if ("/api/exercises".equals(path)) {
                if ("GET".equals(method)) {
                    List<RawJson> items = new ArrayList<>();
                    for (gymsyncapp.Exercise x : repo.getAllExercises()) items.add(exerciseJson(x));
                    sendJson(ex, 200, obj("exercises", arr(items)));
                    return;
                }
                if ("POST".equals(method)) {
                    if (!isAdmin) {
                        sendError(ex, 403, "Administrator access required.");
                        return;
                    }
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    gymsyncapp.Exercise x = new gymsyncapp.Exercise();
                    String err = validateAndApplyExercise(x, b, 0, true);
                    if (err != null) { sendError(ex, 400, err); return; }
                    repo.saveExercise(x);
                    sendJson(ex, 201, obj("exercise", exerciseJson(x)));
                    return;
                }
            }

            if (path.startsWith("/api/exercises/")) {
                if (!isAdmin) {
                    sendError(ex, 403, "Administrator access required.");
                    return;
                }
                int id = parsePositiveInt(path.substring("/api/exercises/".length()), "exercise ID");
                if ("PUT".equals(method)) {
                    gymsyncapp.Exercise existing = repo.getAllExercises().stream().filter(i -> i.exerciseId == id).findFirst().orElse(null);
                    if (existing == null) { sendError(ex, 404, "Exercise not found."); return; }
                    Map<String, String> b = parseFlatJson(readBody(ex));
                    gymsyncapp.Exercise updated = copyExercise(existing);
                    String err = validateAndApplyExercise(updated, b, id, false);
                    if (err != null) { sendError(ex, 400, err); return; }
                    repo.saveExercise(updated);
                    sendJson(ex, 200, obj("exercise", exerciseJson(updated)));
                    return;
                }
                if ("DELETE".equals(method)) {
                    if (repo.getExerciseById(id) == null) {
                        sendError(ex, 404, "Exercise not found.");
                        return;
                    }
                    if (repo.isExerciseUsedInPlans(id)) {
                        sendError(ex, 400, "Cannot delete exercise because it is used in one or more workout plans.");
                        return;
                    }
                    repo.deleteExercise(id);
                    sendJson(ex, 200, obj("deleted", true));
                    return;
                }
            }

            if ("GET".equals(method) && "/api/workout-plans".equals(path)) {
                String rawUid = extractQueryParam(query, "userId");
                List<gymsyncapp.WorkoutPlan> plans = rawUid.isEmpty()
                        ? repo.getAllWorkoutPlans()
                        : repo.getWorkoutPlansByUser(parsePositiveInt(rawUid, "userId"));
                List<RawJson> items = new ArrayList<>();
                for (gymsyncapp.WorkoutPlan wp : plans) {
                    items.add(workoutPlanJson(wp));
                }
                sendJson(ex, 200, obj("plans", arr(items)));
                return;
            }

            if ("POST".equals(method) && "/api/workout-plans".equals(path)) {
                Map<String, Object> body = parseJsonObject(readBody(ex));
                int userId = parsePositiveInt(jsonAsString(body.get("userId")), "member ID");
                if (findMember(userId) == null) {
                    sendError(ex, 404, "Member not found.");
                    return;
                }
                String goal = jsonAsString(body.get("goal")).trim();
                if (goal.isEmpty()) {
                    sendError(ex, 400, "Custom routine title (goal) is required.");
                    return;
                }
                if (goal.length() > 120) {
                    sendError(ex, 400, "Routine title must be 120 characters or fewer.");
                    return;
                }
                Object rawExercises = body.get("exercises");
                if (!(rawExercises instanceof List)) {
                    sendError(ex, 400, "exercises must be a non-empty array.");
                    return;
                }
                List<?> rawList = (List<?>) rawExercises;
                if (rawList.isEmpty() || rawList.size() > 40) {
                    sendError(ex, 400, "Custom workout plan must include between 1 and 40 exercises.");
                    return;
                }

                Map<Integer, gymsyncapp.Exercise> exerciseById = new HashMap<>();
                for (gymsyncapp.Exercise item : repo.getAllExercises()) {
                    exerciseById.put(item.exerciseId, item);
                }

                gymsyncapp.WorkoutPlan custom = new gymsyncapp.WorkoutPlan();
                custom.userId = userId;
                custom.planType = "custom";
                custom.goal = goal;
                custom.dateCreated = LocalDate.now();

                for (int idx = 0; idx < rawList.size(); idx++) {
                    Object entry = rawList.get(idx);
                    if (!(entry instanceof Map)) {
                        sendError(ex, 400, "Exercise item #" + (idx + 1) + " must be an object.");
                        return;
                    }
                    @SuppressWarnings("unchecked")
                    Map<String, Object> itemMap = (Map<String, Object>) entry;
                    int exerciseId = parsePositiveInt(jsonAsString(itemMap.get("exerciseId")), "exerciseId");
                    gymsyncapp.Exercise matched = exerciseById.get(exerciseId);
                    if (matched == null) {
                        sendError(ex, 400, "Exercise #" + exerciseId + " was not found in the library.");
                        return;
                    }
                    String day = normalizeDayOfWeek(jsonAsString(itemMap.get("dayOfWeek")));
                    if (day == null) {
                        sendError(ex, 400, "dayOfWeek must be a valid weekday (Monday through Sunday).");
                        return;
                    }
                    int sets = parsePositiveInt(jsonAsString(itemMap.get("sets")), "sets");
                    if (sets < 1 || sets > 20) {
                        sendError(ex, 400, "sets must be between 1 and 20.");
                        return;
                    }
                    String reps = jsonAsString(itemMap.get("reps")).trim();
                    if (reps.isEmpty() || reps.length() > 25) {
                        sendError(ex, 400, "reps is required and must be 25 characters or fewer.");
                        return;
                    }

                    gymsyncapp.WorkoutPlanExercise wpe = new gymsyncapp.WorkoutPlanExercise();
                    wpe.exerciseId = matched.exerciseId;
                    wpe.exerciseName = matched.name;
                    wpe.muscleGroup = matched.muscleGroup;
                    wpe.equipment = matched.equipment;
                    wpe.dayOfWeek = day;
                    wpe.sets = sets;
                    wpe.reps = reps;
                    custom.exercises.add(wpe);
                }

                repo.saveWorkoutPlan(custom);
                sendJson(ex, 201, obj("plan", workoutPlanJson(custom)));
                return;
            }

            if ("POST".equals(method) && "/api/workout-plans/generate".equals(path)) {
                Map<String, String> b = parseFlatJson(readBody(ex));
                int userId = parsePositiveInt(b.getOrDefault("userId", ""), "member ID");
                if (findMember(userId) == null) {
                    sendError(ex, 404, "Member not found.");
                    return;
                }
                String goal = b.getOrDefault("goal", "General Fitness").trim();
                String level = normalizeFitnessLevel(b.getOrDefault("fitnessLevel", "Beginner"));
                if (level == null) {
                    sendError(ex, 400, "Fitness level must be Beginner, Intermediate, or Advanced.");
                    return;
                }
                int days = parsePositiveInt(b.getOrDefault("daysPerWeek", "3"), "daysPerWeek");
                if (days < 2 || days > 5) {
                    sendError(ex, 400, "daysPerWeek must be between 2 and 5.");
                    return;
                }
                String equip = b.getOrDefault("equipmentPref", "Full Gym");
                boolean includeMachines = !"false".equalsIgnoreCase(b.getOrDefault("includeMachines", "true"));
                gymsyncapp.WorkoutPlan plan = gymsyncapp.BusinessRules.generateRuleBasedPlan(
                        userId, goal, level, days, equip, includeMachines, repo.getAllExercises());
                repo.saveWorkoutPlan(plan);
                sendJson(ex, 201, obj("plan", workoutPlanJson(plan)));
                return;
            }

            if (path.startsWith("/api/workout-plans/") && "DELETE".equals(method)) {
                int id = parsePositiveInt(path.substring("/api/workout-plans/".length()), "workout plan ID");
                boolean exists = repo.getAllWorkoutPlans().stream().anyMatch(wp -> wp.workoutPlanId == id);
                if (!exists) {
                    sendError(ex, 404, "Workout plan not found.");
                    return;
                }
                repo.deleteWorkoutPlan(id);
                sendJson(ex, 200, obj("deleted", true));
                return;
            }

            if ("GET".equals(method) && "/api/reports".equals(path)) {
                LocalDate today = LocalDate.now();
                int activeCount = 0, expiredCount = 0, expiring7Count = 0;
                List<RawJson> expSoon = new ArrayList<>();
                for (gymsyncapp.User m : repo.getMembers()) {
                    gymsyncapp.Membership latest = repo.getLatestMembership(m.userId);
                    String st = latest != null ? latest.getComputedStatus(today) : "Expired";
                    long days = latest != null ? latest.getDaysRemaining(today) : -999;
                    if ("Active".equalsIgnoreCase(st)) {
                        activeCount++;
                        if (days >= 0 && days <= 7) {
                            expiring7Count++;
                            expSoon.add(obj("name", m.getFullName(), "endDate", latest.endDate.toString(), "days", days));
                        }
                    } else {
                        expiredCount++;
                    }
                }
                int total = activeCount + expiredCount;
                String activeShare = total > 0 ? String.format(Locale.ROOT, "%.1f%%", (activeCount * 100.0) / total) : "0%";
                String expiredShare = total > 0 ? String.format(Locale.ROOT, "%.1f%%", (expiredCount * 100.0) / total) : "0%";
                Map<YearMonth, Integer> monthly = new TreeMap<>(Comparator.reverseOrder());
                for (gymsyncapp.Membership m : repo.getAllMemberships()) {
                    YearMonth ym = YearMonth.from(m.startDate);
                    monthly.put(ym, monthly.getOrDefault(ym, 0) + 1);
                }
                List<RawJson> monthlyArr = new ArrayList<>();
                for (Map.Entry<YearMonth, Integer> e : monthly.entrySet()) {
                    monthlyArr.add(obj("month", e.getKey().toString(), "count", e.getValue()));
                }
                int walkInsToday = 0;
                int walkInsInside = 0;
                double walkInRevenueToday = 0.0;
                double walkInRevenueTotal = 0.0;
                int walkReg = 0, walkStu = 0, walkSen = 0, walkPwd = 0;
                for (gymsyncapp.WalkInVisit w : repo.getWalkIns()) {
                    walkInRevenueTotal += w.feePaid;
                    if (today.equals(w.visitDate)) {
                        walkInsToday++;
                        walkInRevenueToday += w.feePaid;
                    }
                    if (w.isCheckedIn()) walkInsInside++;
                    String rt = w.discountType != null ? w.discountType : "Regular";
                    if ("Student".equalsIgnoreCase(rt)) walkStu++;
                    else if ("Senior".equalsIgnoreCase(rt)) walkSen++;
                    else if ("PWD".equalsIgnoreCase(rt)) walkPwd++;
                    else walkReg++;
                }

                double memberRevTotal = 0.0;
                double memberRevMonth = 0.0;
                YearMonth curYm = YearMonth.from(today);
                for (gymsyncapp.Membership m : repo.getAllMemberships()) {
                    memberRevTotal += m.feePaid;
                    if (m.startDate != null && YearMonth.from(m.startDate).equals(curYm)) {
                        memberRevMonth += m.feePaid;
                    }
                }

                int memReg = 0, memStu = 0, memSen = 0, memPwd = 0;
                for (gymsyncapp.User m : repo.getMembers()) {
                    String rt = m.discountType != null ? m.discountType : "Regular";
                    if ("Student".equalsIgnoreCase(rt)) memStu++;
                    else if ("Senior".equalsIgnoreCase(rt)) memSen++;
                    else if ("PWD".equalsIgnoreCase(rt)) memPwd++;
                    else memReg++;
                }

                int todayMemberCheckIns = 0;
                int activeFloorMembers = 0;
                for (gymsyncapp.MemberCheckIn ci : repo.getMemberCheckIns()) {
                    if (today.equals(ci.visitDate)) {
                        todayMemberCheckIns++;
                        if (ci.isCheckedIn()) activeFloorMembers++;
                    }
                }

                Map<Integer, Integer> exerciseUsage = new HashMap<>();
                for (gymsyncapp.WorkoutPlan wp : repo.getAllWorkoutPlans()) {
                    for (gymsyncapp.WorkoutPlanExercise item : wp.exercises) {
                        exerciseUsage.put(item.exerciseId, exerciseUsage.getOrDefault(item.exerciseId, 0) + 1);
                    }
                }
                List<Map.Entry<Integer, Integer>> sortedUsage = new ArrayList<>(exerciseUsage.entrySet());
                sortedUsage.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
                List<RawJson> topExArr = new ArrayList<>();
                for (int i = 0; i < Math.min(6, sortedUsage.size()); i++) {
                    int eid = sortedUsage.get(i).getKey();
                    gymsyncapp.Exercise exObj = repo.getExerciseById(eid);
                    if (exObj != null) {
                        topExArr.add(obj(
                                "exerciseId", exObj.exerciseId,
                                "name", exObj.name,
                                "muscleGroup", exObj.muscleGroup,
                                "primaryMuscles", exObj.getPrimaryMuscles(),
                                "secondaryMuscles", exObj.getSecondaryMuscles(),
                                "equipment", exObj.equipment,
                                "planCount", sortedUsage.get(i).getValue()
                        ));
                    }
                }

                sendJson(ex, 200, obj(
                        "totalMembers", total,
                        "activeCount", activeCount,
                        "expiredCount", expiredCount,
                        "expiring7Count", expiring7Count,
                        "activeShare", activeShare,
                        "expiredShare", expiredShare,
                        "expiringSoon", arr(expSoon),
                        "monthlyRenewals", arr(monthlyArr),
                        "walkInsToday", walkInsToday,
                        "walkInsInside", walkInsInside,
                        "walkInRevenueToday", Math.round(walkInRevenueToday * 100.0) / 100.0,
                        "walkInRevenueTotal", Math.round(walkInRevenueTotal * 100.0) / 100.0,
                        "monthlyMemberRevenueTotal", Math.round(memberRevTotal * 100.0) / 100.0,
                        "monthlyMemberRevenueThisMonth", Math.round(memberRevMonth * 100.0) / 100.0,
                        "memberRateCounts", obj("regular", memReg, "student", memStu, "senior", memSen, "pwd", memPwd),
                        "walkInRateCounts", obj("regular", walkReg, "student", walkStu, "senior", walkSen, "pwd", walkPwd),
                        "todayMemberCheckIns", todayMemberCheckIns,
                        "activeFloorMembers", activeFloorMembers,
                        "topExercises", arr(topExArr)
                ));
                return;
            }

            if ("GET".equals(method) && "/api/reports/csv".equals(path)) {
                if (!isAdmin) {
                    sendError(ex, 403, "Administrator access required.");
                    return;
                }
                String csv = buildReportsCsv();
                byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
                applySecurityHeaders(ex, true);
                ex.getResponseHeaders().set("Content-Type", "text/csv; charset=utf-8");
                ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"gymsync_reports_" + LocalDate.now() + ".csv\"");
                ex.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
                return;
            }

            sendError(ex, 404, "Endpoint not found: " + path);
        } catch (IllegalArgumentException e) {
            sendError(ex, 400, e.getMessage());
        } catch (Exception e) {
            System.err.println("[GymsyncServer] Internal error on " + method + " " + path + ": " + e.getMessage());
            sendError(ex, 500, "An internal server error occurred.");
        }
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        String reqPath = ex.getRequestURI().getPath();
        if (reqPath == null || "/".equals(reqPath) || reqPath.isEmpty()) reqPath = "/index.html";
        if (reqPath.contains("..")) {
            sendError(ex, 400, "Invalid path.");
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
            applySecurityHeaders(ex, false);
            ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            ex.sendResponseHeaders(404, msg.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(msg); }
            return;
        }

        applySecurityHeaders(ex, false);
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

    private static String extractSessionToken(HttpExchange ex) {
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

    private static void applySecurityHeaders(HttpExchange ex, boolean isApi) {
        var headers = ex.getResponseHeaders();
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
        if (isApi) {
            headers.set("Cache-Control", "no-store");
        }
    }

    private gymsyncapp.User resolveSessionUser(HttpExchange ex) {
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
        gymsyncapp.User u = findUser(rec.userId);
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

    private gymsyncapp.User findUser(int id) {
        return repo.getAllUsers().stream().filter(u -> u.userId == id).findFirst().orElse(null);
    }

    private gymsyncapp.User findMember(int id) {
        gymsyncapp.User u = findUser(id);
        return (u != null && "Member".equalsIgnoreCase(u.role)) ? u : null;
    }

    private gymsyncapp.User resolveMemberFromInput(String rawUserId, String rawQuery) {
        String idTrim = rawUserId != null ? rawUserId.trim() : "";
        if (!idTrim.isEmpty()) {
            return findMember(parsePositiveInt(idTrim, "member ID"));
        }
        String q = rawQuery != null ? rawQuery.trim() : "";
        if (q.isEmpty()) return null;
        String clean = q.startsWith("#") ? q.substring(1).trim() : (q.startsWith("@") ? q.substring(1).trim() : q);
        if (clean.matches("\\d+")) {
            gymsyncapp.User byId = findMember(Integer.parseInt(clean));
            if (byId != null) return byId;
        }
        String lower = clean.toLowerCase(Locale.ROOT);
        for (gymsyncapp.User m : repo.getMembers()) {
            if (m.username != null && m.username.equalsIgnoreCase(lower)) return m;
            if (m.getFullName().equalsIgnoreCase(lower)) return m;
        }
        List<gymsyncapp.User> matches = new ArrayList<>();
        for (gymsyncapp.User m : repo.getMembers()) {
            if (m.getFullName().toLowerCase(Locale.ROOT).contains(lower)
                    || (m.username != null && m.username.toLowerCase(Locale.ROOT).contains(lower))) {
                matches.add(m);
            }
        }
        if (matches.size() == 1) return matches.get(0);
        if (matches.size() > 1) {
            List<String> preview = new ArrayList<>();
            for (int i = 0; i < Math.min(4, matches.size()); i++) {
                gymsyncapp.User m = matches.get(i);
                preview.add(String.format(Locale.ROOT, "#%04d %s", m.userId, m.getFullName()));
            }
            String extra = matches.size() > 4 ? " (+" + (matches.size() - 4) + " more)" : "";
            throw new IllegalArgumentException(
                    "Multiple members match '" + clean + "': " + String.join(", ", preview) + extra
                            + ". Enter Pass #ID or full name.");
        }
        return null;
    }

    private static int parsePositiveInt(String raw, String fieldLabel) {
        try {
            int v = Integer.parseInt(raw == null ? "" : raw.trim());
            if (v <= 0) throw new IllegalArgumentException(fieldLabel + " must be a positive integer.");
            return v;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid " + fieldLabel + ".");
        }
    }

    private static String extractQueryParam(String query, String key) {
        if (query == null || query.isEmpty()) return "";
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(key)) {
                return java.net.URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return "";
    }

    private static String normalizeDayOfWeek(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String val = raw.trim();
        for (String day : new String[]{"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"}) {
            if (day.equalsIgnoreCase(val)) return day;
        }
        return null;
    }

    private static String jsonAsString(Object val) {
        return val == null ? "" : String.valueOf(val);
    }

    private static final int MAX_BODY_BYTES = 1024 * 1024;
    private static final String[] VALID_MUSCLE_GROUPS = {
            "Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Full Body"
    };
    private static final String[] VALID_DIFFICULTIES = {
            "Beginner", "Intermediate", "Advanced"
    };
    private static final String[] VALID_GENDERS = {
            "Male", "Female", "Other", "Prefer not to say"
    };
    private static final String[] VALID_GOALS = {
            "Bulk", "Cutting", "General Fitness", "Strength Foundation", "Muscle Gain", "Weight Loss"
    };

    private static String normalizeFitnessLevel(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Beginner";
        return normalizeFromList(raw, VALID_DIFFICULTIES);
    }

    private static String normalizeFromList(String raw, String[] allowed) {
        if (raw == null) return null;
        String val = raw.trim();
        for (String item : allowed) {
            if (item.equalsIgnoreCase(val)) return item;
        }
        return null;
    }

    private static boolean isValidUsername(String username) {
        if (username == null || username.length() < 3 || username.length() > 50) return false;
        for (int i = 0; i < username.length(); i++) {
            char c = username.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '-';
            if (!ok) return false;
        }
        return true;
    }

    private static boolean isValidPhone(String phone) {
        if (phone == null || phone.isEmpty() || phone.length() > 25) return false;
        int digits = 0;
        for (int i = 0; i < phone.length(); i++) {
            char c = phone.charAt(i);
            if (c >= '0' && c <= '9') {
                digits++;
            } else if (c != '+' && c != '-' && c != '(' && c != ')' && c != ' ') {
                return false;
            }
        }
        return digits >= 7 && digits <= 15;
    }

    private static gymsyncapp.User copyUser(gymsyncapp.User src) {
        gymsyncapp.User u = new gymsyncapp.User();
        u.userId = src.userId;
        u.username = src.username;
        u.passwordHash = src.passwordHash;
        u.role = src.role;
        u.firstName = src.firstName;
        u.lastName = src.lastName;
        u.contactNo = src.contactNo;
        u.birthdate = src.birthdate;
        u.gender = src.gender;
        u.address = src.address;
        u.emergencyContactName = src.emergencyContactName;
        u.emergencyContactNo = src.emergencyContactNo;
        u.fitnessLevel = src.fitnessLevel;
        u.discountType = src.discountType;
        u.discountIdNo = src.discountIdNo;
        u.fitnessGoal = src.fitnessGoal;
        u.dateRegistered = src.dateRegistered;
        return u;
    }

    private static gymsyncapp.Exercise copyExercise(gymsyncapp.Exercise src) {
        gymsyncapp.Exercise x = new gymsyncapp.Exercise();
        x.exerciseId = src.exerciseId;
        x.name = src.name;
        x.muscleGroup = src.muscleGroup;
        x.difficulty = src.difficulty;
        x.equipment = src.equipment;
        x.description = src.description;
        x.customGifOrImagePath = src.customGifOrImagePath;
        return x;
    }

    private String validateAndApplyExercise(gymsyncapp.Exercise target, Map<String, String> b, int excludeId, boolean isNew) {
        String name = b.getOrDefault("name", "").trim();
        String desc = b.getOrDefault("description", "").trim();
        String equip = b.getOrDefault("equipment", isNew ? "Bodyweight" : (target.equipment != null ? target.equipment : "")).trim();
        String rawGroup = b.getOrDefault("muscleGroup", isNew ? "Chest" : target.muscleGroup);
        String rawDiff = b.getOrDefault("difficulty", isNew ? "Beginner" : target.difficulty);
        if (name.isEmpty() || desc.isEmpty()) return "Name and instructions are required.";
        if (name.length() > 100) return "Exercise name must be 100 characters or fewer.";
        if (equip.isEmpty() || equip.length() > 80) return "Equipment is required and must be 80 characters or fewer.";
        String group = normalizeFromList(rawGroup, VALID_MUSCLE_GROUPS);
        if (group == null) return "Muscle group must be one of: Chest, Back, Legs, Shoulders, Arms, Core, Full Body.";
        String diff = normalizeFromList(rawDiff, VALID_DIFFICULTIES);
        if (diff == null) return "Difficulty must be Beginner, Intermediate, or Advanced.";
        if (repo.exerciseNameExists(name, excludeId)) {
            return isNew ? "Exercise already exists." : "Exercise name already exists.";
        }
        target.name = name;
        target.muscleGroup = group;
        target.difficulty = diff;
        target.equipment = equip;
        target.description = desc;
        return null;
    }

    private String validateAccountCore(Map<String, String> b, boolean isNew, int excludeId) {
        String un = b.getOrDefault("username", "").trim();
        String pw = b.getOrDefault("password", "").trim();
        String fn = b.getOrDefault("firstName", "").trim();
        String ln = b.getOrDefault("lastName", "").trim();
        String ct = b.getOrDefault("contactNo", "").trim();
        if (un.isEmpty() || fn.isEmpty() || ln.isEmpty() || ct.isEmpty() || "09".equals(ct)) {
            return "Username, First Name, Last Name, and a valid Contact No. are required.";
        }
        if (!isValidUsername(un)) {
            return "Username must be 3-50 characters using letters, numbers, '_', '.', or '-'.";
        }
        if (fn.length() > 60 || ln.length() > 60) {
            return "First and Last Name must be 60 characters or fewer.";
        }
        if (!isValidPhone(ct)) {
            return "Contact No. must be a valid phone number (7-15 digits).";
        }
        if ((isNew || !pw.isEmpty()) && pw.length() < 4) {
            return "Password must be at least 4 characters.";
        }
        if (repo.usernameExists(un, excludeId)) {
            return "Username '" + un + "' is already taken.";
        }
        return null;
    }

    private String validateMember(Map<String, String> b, boolean isNew, int excludeId) {
        String coreErr = validateAccountCore(b, isNew, excludeId);
        if (coreErr != null) return coreErr;
        String emName = b.getOrDefault("emergencyContactName", "").trim();
        String emPhone = b.getOrDefault("emergencyContactNo", "").trim();
        String bd = b.getOrDefault("birthdate", "").trim();
        String addr = b.getOrDefault("address", "").trim();
        String rawGender = b.getOrDefault("gender", "Male").trim();
        String level = normalizeFitnessLevel(b.getOrDefault("fitnessLevel", "Beginner"));
        String rateType = gymsyncapp.BusinessRules.normalizeRateType(b.getOrDefault("discountType", "Regular"));
        String discountIdNo = b.getOrDefault("discountIdNo", "").trim();
        String goalRaw = b.getOrDefault("fitnessGoal", "Bulk").trim();
        if (emName.isEmpty() || emPhone.isEmpty() || "09".equals(emPhone)) {
            return "Emergency Contact Name and Phone No. are required.";
        }
        if (emName.length() > 100) return "Emergency Contact Name must be 100 characters or fewer.";
        if (!isValidPhone(emPhone)) return "Emergency Contact No. must be a valid phone number (7-15 digits).";
        if (addr.length() > 255) return "Address must be 255 characters or fewer.";
        if (level == null) return "Fitness level must be Beginner, Intermediate, or Advanced.";
        if (rateType == null) return "Rate type must be Regular, Student, Senior, or PWD.";
        if (gymsyncapp.BusinessRules.requiresDiscountId(rateType) && discountIdNo.isEmpty()) {
            return "ID number is required for " + rateType + " rate.";
        }
        if (discountIdNo.length() > 60) return "ID number must be 60 characters or fewer.";
        if (!goalRaw.isEmpty() && normalizeFromList(goalRaw, VALID_GOALS) == null) {
            return "Workout goal must be Bulk, Cutting, or General Fitness.";
        }
        if (!rawGender.isEmpty() && normalizeFromList(rawGender, VALID_GENDERS) == null) {
            return "Gender must be Male, Female, Other, or Prefer not to say.";
        }
        if (!bd.isEmpty()) {
            try {
                LocalDate parsed = LocalDate.parse(bd);
                LocalDate today = LocalDate.now();
                if (parsed.isAfter(today) || parsed.isBefore(today.minusYears(120))) {
                    return "Birthdate must be a valid past date within the last 120 years.";
                }
            } catch (DateTimeParseException ex) {
                return "Birthdate must be in YYYY-MM-DD format.";
            }
        }
        return null;
    }

    private gymsyncapp.User applyMemberFields(gymsyncapp.User u, Map<String, String> b) {
        u.username = b.getOrDefault("username", "").trim();
        u.role = "Member";
        u.firstName = b.getOrDefault("firstName", "").trim();
        u.lastName = b.getOrDefault("lastName", "").trim();
        u.contactNo = b.getOrDefault("contactNo", "").trim();
        String bd = b.getOrDefault("birthdate", "").trim();
        u.birthdate = bd.isEmpty() ? null : LocalDate.parse(bd);
        String gender = normalizeFromList(b.getOrDefault("gender", "Male"), VALID_GENDERS);
        u.gender = gender != null ? gender : "Male";
        u.address = b.getOrDefault("address", "").trim();
        u.emergencyContactName = b.getOrDefault("emergencyContactName", "").trim();
        u.emergencyContactNo = b.getOrDefault("emergencyContactNo", "").trim();
        String level = normalizeFitnessLevel(b.getOrDefault("fitnessLevel", "Beginner"));
        u.fitnessLevel = level != null ? level : "Beginner";
        String rateType = gymsyncapp.BusinessRules.normalizeRateType(b.getOrDefault("discountType", "Regular"));
        u.discountType = rateType != null ? rateType : "Regular";
        u.discountIdNo = gymsyncapp.BusinessRules.requiresDiscountId(u.discountType)
                ? b.getOrDefault("discountIdNo", "").trim()
                : "";
        String goalNorm = normalizeFromList(b.getOrDefault("fitnessGoal", "Bulk"), VALID_GOALS);
        u.fitnessGoal = goalNorm != null ? goalNorm : "Bulk";
        return u;
    }

    private long countAdmins() {
        return repo.getAllUsers().stream()
                .filter(u -> "Admin".equalsIgnoreCase(u.role))
                .count();
    }

    private static String normalizeOperatorRole(String raw) {
        String val = raw == null ? "" : raw.trim();
        if ("Admin".equalsIgnoreCase(val)) return "Admin";
        if ("Staff".equalsIgnoreCase(val)) return "Staff";
        return null;
    }

    private String validateOperator(Map<String, String> b, boolean isNew, int excludeId) {
        String coreErr = validateAccountCore(b, isNew, excludeId);
        if (coreErr != null) return coreErr;
        if (normalizeOperatorRole(b.getOrDefault("role", "Staff")) == null) {
            return "Operator role must be Admin or Staff.";
        }
        return null;
    }

    private gymsyncapp.User applyOperatorFields(gymsyncapp.User u, Map<String, String> b) {
        String normalizedRole = normalizeOperatorRole(b.getOrDefault("role", "Staff"));
        u.username = b.getOrDefault("username", "").trim();
        u.role = normalizedRole != null ? normalizedRole : "Staff";
        u.firstName = b.getOrDefault("firstName", "").trim();
        u.lastName = b.getOrDefault("lastName", "").trim();
        u.contactNo = b.getOrDefault("contactNo", "").trim();
        return u;
    }

    private RawJson memberDetailJson(gymsyncapp.User m, LocalDate today) {
        gymsyncapp.Membership latest = repo.getLatestMembership(m.userId);
        String status = latest != null ? latest.getComputedStatus(today) : "Expired";
        long days = latest != null ? latest.getDaysRemaining(today) : -999;
        String bal = latest != null ? (days >= 0 ? days + "d left" : Math.abs(days) + "d overdue") : "None";
        LocalDate[] nextR = gymsyncapp.BusinessRules.calculateRenewalDates(latest != null ? latest.endDate : null, today);
        String rateType = (m.discountType != null && !m.discountType.isEmpty()) ? m.discountType : "Regular";
        double monthlyFee = gymsyncapp.BusinessRules.monthlyFeeForRate(rateType);
        double lastPaidFee = (latest != null && latest.feePaid > 0) ? latest.feePaid : monthlyFee;
        return obj(
                "userId", m.userId,
                "username", m.username,
                "firstName", m.firstName,
                "lastName", m.lastName,
                "fullName", m.getFullName(),
                "initials", m.getInitials(),
                "contactNo", m.contactNo,
                "birthdate", m.birthdate != null ? m.birthdate.toString() : "",
                "gender", m.gender != null ? m.gender : "",
                "address", m.address != null ? m.address : "",
                "emergencyContactName", m.emergencyContactName != null ? m.emergencyContactName : "",
                "emergencyContactNo", m.emergencyContactNo != null ? m.emergencyContactNo : "",
                "fitnessLevel", m.fitnessLevel != null ? m.fitnessLevel : "Beginner",
                "fitnessGoal", m.fitnessGoal != null ? m.fitnessGoal : "Bulk",
                "discountType", rateType,
                "discountIdNo", m.discountIdNo != null ? m.discountIdNo : "",
                "monthlyFee", monthlyFee,
                "lastPaidFee", lastPaidFee,
                "startDate", latest != null ? latest.startDate.toString() : "N/A",
                "endDate", latest != null ? latest.endDate.toString() : "N/A",
                "status", status,
                "daysRemaining", days,
                "balanceLabel", bal,
                "nextRenewalStart", nextR[0].toString(),
                "nextRenewalEnd", nextR[1].toString()
        );
    }

    private RawJson userJson(gymsyncapp.User u) {
        return obj(
                "userId", u.userId,
                "username", u.username,
                "role", u.role,
                "firstName", u.firstName,
                "lastName", u.lastName,
                "fullName", u.getFullName(),
                "contactNo", u.contactNo
        );
    }

    private RawJson exerciseJson(gymsyncapp.Exercise x) {
        return obj(
                "exerciseId", x.exerciseId,
                "name", x.name,
                "muscleGroup", x.muscleGroup,
                "primaryMuscles", x.getPrimaryMuscles(),
                "secondaryMuscles", x.getSecondaryMuscles(),
                "isMachine", x.requiresMachine(),
                "difficulty", x.difficulty,
                "equipment", x.equipment,
                "description", x.description
        );
    }

    private RawJson workoutPlanJson(gymsyncapp.WorkoutPlan wp) {
        List<RawJson> exArr = new ArrayList<>();
        for (gymsyncapp.WorkoutPlanExercise item : wp.exercises) {
            gymsyncapp.Exercise exObj = repo.getExerciseById(item.exerciseId);
            exArr.add(obj(
                    "exerciseId", item.exerciseId,
                    "exerciseName", item.exerciseName,
                    "muscleGroup", item.muscleGroup,
                    "primaryMuscles", exObj != null ? exObj.getPrimaryMuscles() : item.muscleGroup,
                    "secondaryMuscles", exObj != null ? exObj.getSecondaryMuscles() : "",
                    "isMachine", gymsyncapp.Exercise.isMachineEquipment(item.equipment),
                    "equipment", item.equipment,
                    "dayOfWeek", item.dayOfWeek,
                    "sets", item.sets,
                    "reps", item.reps
            ));
        }
        return obj(
                "workoutPlanId", wp.workoutPlanId,
                "userId", wp.userId,
                "planType", wp.planType != null ? wp.planType : "suggested",
                "goal", wp.goal,
                "dateCreated", wp.dateCreated != null ? wp.dateCreated.toString() : "",
                "exercises", arr(exArr)
        );
    }

    private RawJson stationReservationJson(gymsyncapp.StationReservation sr) {
        return obj(
                "reservationId", sr.reservationId,
                "checkinId", sr.checkinId,
                "userId", sr.userId,
                "memberName", sr.memberName != null ? sr.memberName : "",
                "exerciseId", sr.exerciseId,
                "exerciseName", sr.exerciseName != null ? sr.exerciseName : "",
                "stationName", sr.stationName != null ? sr.stationName : "",
                "muscleGroup", sr.muscleGroup != null ? sr.muscleGroup : "",
                "primaryMuscles", sr.primaryMuscles != null ? sr.primaryMuscles : "",
                "secondaryMuscles", sr.secondaryMuscles != null ? sr.secondaryMuscles : "",
                "sets", sr.sets,
                "reps", sr.reps != null ? sr.reps : "",
                "startMinute", sr.startMinute,
                "endMinute", sr.endMinute,
                "startTime", gymsyncapp.StationReservation.formatMinute(sr.startMinute),
                "endTime", gymsyncapp.StationReservation.formatMinute(sr.endMinute),
                "slotOrder", sr.slotOrder,
                "rotated", sr.rotated
        );
    }

    private RawJson checkInJson(gymsyncapp.MemberCheckIn ci) {
        List<RawJson> resArr = new ArrayList<>();
        for (gymsyncapp.StationReservation sr : ci.reservations) {
            resArr.add(stationReservationJson(sr));
        }
        return obj(
                "checkinId", ci.checkinId,
                "userId", ci.userId,
                "memberName", ci.memberName != null ? ci.memberName : "",
                "visitDate", ci.visitDate != null ? ci.visitDate.toString() : "",
                "timeIn", ci.timeIn != null ? ci.timeIn : "",
                "timeOut", ci.timeOut != null ? ci.timeOut : "",
                "checkedIn", ci.isCheckedIn(),
                "workoutPlanId", ci.workoutPlanId,
                "planGoal", ci.planGoal != null ? ci.planGoal : "",
                "splitDayLabel", ci.splitDayLabel != null ? ci.splitDayLabel : "",
                "reservations", arr(resArr)
        );
    }

    private RawJson walkInJson(gymsyncapp.WalkInVisit w) {
        return obj(
                "walkinId", w.walkinId,
                "fullName", w.fullName != null ? w.fullName : "",
                "contactNo", w.contactNo != null ? w.contactNo : "",
                "discountType", w.discountType != null ? w.discountType : "Regular",
                "discountIdNo", w.discountIdNo != null ? w.discountIdNo : "",
                "feePaid", w.feePaid,
                "visitDate", w.visitDate != null ? w.visitDate.toString() : "",
                "timeIn", w.timeIn != null ? w.timeIn : "",
                "timeOut", w.timeOut != null ? w.timeOut : "",
                "notes", w.notes != null ? w.notes : "",
                "checkedIn", w.isCheckedIn(),
                "upgradedUserId", w.upgradedUserId,
                "upgraded", w.isUpgraded()
        );
    }

    private List<RawJson> buildStationOccupancyList(List<gymsyncapp.StationReservation> floorResList, int nowMin) {
        Map<String, Boolean> stationMachineMap = new LinkedHashMap<>();
        for (gymsyncapp.Exercise exItem : repo.getAllExercises()) {
            String eq = exItem.equipment != null ? exItem.equipment.trim() : "";
            String label = eq.isEmpty() ? "Open Floor" : eq.replace("Machine: ", "").trim();
            boolean isMach = gymsyncapp.Exercise.isMachineEquipment(eq);
            stationMachineMap.merge(label, isMach, (a, b) -> a || b);
        }
        for (gymsyncapp.StationReservation sr : floorResList) {
            if (sr.stationName != null && !sr.stationName.trim().isEmpty()) {
                stationMachineMap.putIfAbsent(sr.stationName.trim(), true);
            }
        }

        List<StationSnapshot> snapshots = new ArrayList<>();
        for (Map.Entry<String, Boolean> entry : stationMachineMap.entrySet()) {
            String station = entry.getKey();
            boolean isMach = entry.getValue();
            int cap = isMach ? 1 : 4;
            List<gymsyncapp.StationReservation> nowHolders = new ArrayList<>();
            List<gymsyncapp.StationReservation> upcoming = new ArrayList<>();
            for (gymsyncapp.StationReservation sr : floorResList) {
                if (sr.stationName != null && sr.stationName.equalsIgnoreCase(station)) {
                    if (sr.startMinute <= nowMin && sr.endMinute > nowMin) {
                        nowHolders.add(sr);
                    } else if (sr.startMinute > nowMin) {
                        upcoming.add(sr);
                    }
                }
            }
            upcoming.sort(Comparator.comparingInt(s -> s.startMinute));

            int activeNow = nowHolders.size();
            int queuedSlots = activeNow + upcoming.size();
            String status = activeNow >= cap ? "Occupied"
                    : (activeNow > 0 ? "In Use" : (queuedSlots > 0 ? "Scheduled" : "Open"));
            String holderLabel = "";
            String nextWindow = "";
            if (!nowHolders.isEmpty()) {
                gymsyncapp.StationReservation primary = nowHolders.get(0);
                holderLabel = primary.memberName + (nowHolders.size() > 1 ? " +" + (nowHolders.size() - 1) : "");
                int earliestEnd = nowHolders.stream().mapToInt(s -> s.endMinute).min().orElse(primary.endMinute);
                nextWindow = gymsyncapp.StationReservation.formatMinute(primary.startMinute)
                        + " - " + gymsyncapp.StationReservation.formatMinute(earliestEnd);
            } else if (!upcoming.isEmpty()) {
                gymsyncapp.StationReservation next = upcoming.get(0);
                holderLabel = "Next: " + next.memberName;
                nextWindow = gymsyncapp.StationReservation.formatMinute(next.startMinute)
                        + " - " + gymsyncapp.StationReservation.formatMinute(next.endMinute);
            }
            int priority = "Occupied".equals(status) ? 0 : ("In Use".equals(status) ? 1 : ("Scheduled".equals(status) ? 2 : 3));
            snapshots.add(new StationSnapshot(station, isMach, cap, activeNow, queuedSlots, status, holderLabel, nextWindow, priority));
        }
        snapshots.sort(Comparator.comparingInt((StationSnapshot s) -> s.priority).thenComparing(s -> s.stationName));

        List<RawJson> out = new ArrayList<>(snapshots.size());
        for (StationSnapshot s : snapshots) {
            out.add(obj(
                    "stationName", s.stationName,
                    "isMachine", s.isMachine,
                    "capacity", s.capacity,
                    "activeNow", s.activeNow,
                    "queuedSlots", s.queuedSlots,
                    "status", s.status,
                    "currentHolder", s.currentHolder,
                    "timeWindow", s.timeWindow
            ));
        }
        return out;
    }

    private static final class StationSnapshot {
        final String stationName;
        final boolean isMachine;
        final int capacity;
        final int activeNow;
        final int queuedSlots;
        final String status;
        final String currentHolder;
        final String timeWindow;
        final int priority;

        StationSnapshot(String stationName, boolean isMachine, int capacity, int activeNow, int queuedSlots,
                        String status, String currentHolder, String timeWindow, int priority) {
            this.stationName = stationName;
            this.isMachine = isMachine;
            this.capacity = capacity;
            this.activeNow = activeNow;
            this.queuedSlots = queuedSlots;
            this.status = status;
            this.currentHolder = currentHolder;
            this.timeWindow = timeWindow;
            this.priority = priority;
        }
    }

    private static String csvCell(String val) {
        String s = val != null ? val : "";
        if (!s.isEmpty()) {
            char first = s.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                s = "'" + s;
            }
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private String buildReportsCsv() {
        LocalDate today = LocalDate.now();
        int active = 0, expired = 0;
        List<String[]> expSoon = new ArrayList<>();
        for (gymsyncapp.User m : repo.getMembers()) {
            gymsyncapp.Membership latest = repo.getLatestMembership(m.userId);
            String st = latest != null ? latest.getComputedStatus(today) : "Expired";
            long days = latest != null ? latest.getDaysRemaining(today) : -999;
            if ("Active".equalsIgnoreCase(st)) {
                active++;
                if (days >= 0 && days <= 7) expSoon.add(new String[]{m.getFullName(), latest.endDate.toString(), String.valueOf(days)});
            } else {
                expired++;
            }
        }
        int total = active + expired;
        StringBuilder sb = new StringBuilder();
        sb.append("Report 1: Active vs Expired\nStatus,Members,Share\n");
        sb.append("Active,").append(active).append(',').append(total > 0 ? String.format(Locale.ROOT, "%.1f%%", (active * 100.0) / total) : "0%").append('\n');
        sb.append("Expired,").append(expired).append(',').append(total > 0 ? String.format(Locale.ROOT, "%.1f%%", (expired * 100.0) / total) : "0%").append('\n');

        sb.append("\nReport 2: Expiring Within 7 Days\nMember,End Date,Days\n");
        for (String[] r : expSoon) sb.append(csvCell(r[0])).append(',').append(r[1]).append(',').append(r[2]).append('\n');

        sb.append("\nReport 3: Walk-In Guest Log\nID,Guest Name,Rate Tier,ID Number,Contact,Visit Date,Time In,Time Out,Fee Paid,Upgraded\n");
        for (gymsyncapp.WalkInVisit w : repo.getWalkIns()) {
            sb.append(w.walkinId).append(',')
                    .append(csvCell(w.fullName)).append(',')
                    .append(csvCell(w.discountType != null ? w.discountType : "Regular")).append(',')
                    .append(csvCell(w.discountIdNo)).append(',')
                    .append(csvCell(w.contactNo)).append(',')
                    .append(w.visitDate != null ? w.visitDate : "").append(',')
                    .append(csvCell(w.timeIn)).append(',')
                    .append(csvCell(w.timeOut)).append(',')
                    .append(String.format(Locale.ROOT, "%.2f", w.feePaid)).append(',')
                    .append(w.isUpgraded() ? "Yes (#" + w.upgradedUserId + ")" : "No").append('\n');
        }

        sb.append("\nReport 4: Monthly Pass Cycles & Revenue\nMonth,Cycles Issued,Revenue (PHP)\n");
        Map<YearMonth, Integer> monthlyCounts = new TreeMap<>(Comparator.reverseOrder());
        Map<YearMonth, Double> monthlyRev = new TreeMap<>(Comparator.reverseOrder());
        for (gymsyncapp.Membership ms : repo.getAllMemberships()) {
            if (ms.startDate == null) continue;
            YearMonth ym = YearMonth.from(ms.startDate);
            monthlyCounts.put(ym, monthlyCounts.getOrDefault(ym, 0) + 1);
            monthlyRev.put(ym, monthlyRev.getOrDefault(ym, 0.0) + ms.feePaid);
        }
        for (YearMonth ym : monthlyCounts.keySet()) {
            sb.append(ym).append(',').append(monthlyCounts.get(ym)).append(',')
                    .append(String.format(Locale.ROOT, "%.2f", monthlyRev.getOrDefault(ym, 0.0))).append('\n');
        }

        sb.append("\nReport 5: Today's Member Check-Ins & Reserved Stations\nCheckIn ID,Pass ID,Member,Split Day,Time In,Time Out,Stations Reserved\n");
        for (gymsyncapp.MemberCheckIn ci : repo.getMemberCheckIns()) {
            if (!today.equals(ci.visitDate)) continue;
            sb.append(ci.checkinId).append(',')
                    .append(String.format(Locale.ROOT, "#%04d", ci.userId)).append(',')
                    .append(csvCell(ci.memberName)).append(',')
                    .append(csvCell(ci.splitDayLabel)).append(',')
                    .append(csvCell(ci.timeIn)).append(',')
                    .append(csvCell(ci.isCheckedIn() ? "Inside" : ci.timeOut)).append(',')
                    .append(ci.reservations != null ? ci.reservations.size() : 0).append('\n');
        }
        return sb.toString();
    }

    // JSON helpers
    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            byte[] buf = is.readNBytes(MAX_BODY_BYTES + 1);
            if (buf.length > MAX_BODY_BYTES) {
                throw new IllegalArgumentException("Request body exceeds 1 MB limit.");
            }
            return new String(buf, StandardCharsets.UTF_8);
        }
    }

    private static Map<String, String> parseFlatJson(String raw) {
        Map<String, Object> parsed = parseJsonObject(raw);
        Map<String, String> flat = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : parsed.entrySet()) {
            Object val = entry.getValue();
            flat.put(entry.getKey(), val == null ? "" : String.valueOf(val));
        }
        return flat;
    }

    private static Map<String, Object> parseJsonObject(String raw) {
        if (raw == null || raw.trim().isEmpty()) return new LinkedHashMap<>();
        Object parsed = new JsonParser(raw).parseValue();
        if (!(parsed instanceof Map)) {
            throw new IllegalArgumentException("Request body must be a JSON object.");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> obj = (Map<String, Object>) parsed;
        return obj;
    }

    private static final class JsonParser {
        private final String s;
        private int pos;

        JsonParser(String raw) {
            this.s = raw;
        }

        Object parseValue() {
            skipWhitespace();
            if (pos >= s.length()) throw new IllegalArgumentException("Unexpected end of JSON.");
            char c = s.charAt(pos);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (c == 't' || c == 'f') return parseBoolean();
            if (c == 'n') return parseNull();
            if (c == '-' || (c >= '0' && c <= '9')) return parseNumber();
            throw new IllegalArgumentException("Unexpected character in JSON at position " + pos + ".");
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // '{'
            skipWhitespace();
            if (pos < s.length() && s.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (pos < s.length()) {
                skipWhitespace();
                if (pos >= s.length() || s.charAt(pos) != '"') {
                    throw new IllegalArgumentException("Expected JSON string key at position " + pos + ".");
                }
                String key = parseString();
                skipWhitespace();
                if (pos >= s.length() || s.charAt(pos) != ':') {
                    throw new IllegalArgumentException("Expected ':' after JSON key at position " + pos + ".");
                }
                pos++;
                map.put(key, parseValue());
                skipWhitespace();
                if (pos < s.length() && s.charAt(pos) == ',') {
                    pos++;
                } else if (pos < s.length() && s.charAt(pos) == '}') {
                    pos++;
                    return map;
                } else {
                    throw new IllegalArgumentException("Expected ',' or '}' in JSON object at position " + pos + ".");
                }
            }
            throw new IllegalArgumentException("Unterminated JSON object.");
        }

        private List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            pos++; // '['
            skipWhitespace();
            if (pos < s.length() && s.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (pos < s.length()) {
                list.add(parseValue());
                skipWhitespace();
                if (pos < s.length() && s.charAt(pos) == ',') {
                    pos++;
                } else if (pos < s.length() && s.charAt(pos) == ']') {
                    pos++;
                    return list;
                } else {
                    throw new IllegalArgumentException("Expected ',' or ']' in JSON array at position " + pos + ".");
                }
            }
            throw new IllegalArgumentException("Unterminated JSON array.");
        }

        private String parseString() {
            StringBuilder sb = new StringBuilder();
            pos++; // opening quote
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '\\') {
                    if (pos >= s.length()) throw new IllegalArgumentException("Unterminated JSON escape.");
                    char esc = s.charAt(pos++);
                    if (esc == 'n') sb.append('\n');
                    else if (esc == 'r') sb.append('\r');
                    else if (esc == 't') sb.append('\t');
                    else if (esc == 'b') sb.append('\b');
                    else if (esc == 'f') sb.append('\f');
                    else if (esc == 'u' && pos + 4 <= s.length()) {
                        sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        pos += 4;
                    } else {
                        sb.append(esc);
                    }
                } else if (c == '"') {
                    return sb.toString();
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string.");
        }

        private Boolean parseBoolean() {
            if (s.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (s.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("Invalid JSON boolean at position " + pos + ".");
        }

        private Object parseNull() {
            if (s.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new IllegalArgumentException("Invalid JSON literal at position " + pos + ".");
        }

        private String parseNumber() {
            int start = pos;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') pos++;
                else break;
            }
            return s.substring(start, pos);
        }

        private void skipWhitespace() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }
    }

    private static final class RawJson {
        final String json;

        RawJson(String json) {
            this.json = json;
        }

        @Override
        public String toString() {
            return json;
        }
    }

    private static RawJson obj(Object... kv) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (i > 0) sb.append(',');
            sb.append('"').append(esc(String.valueOf(kv[i]))).append("\":");
            Object v = kv[i + 1];
            if (v == null) sb.append("null");
            else if (v instanceof Boolean || v instanceof Number || v instanceof RawJson) sb.append(v);
            else sb.append('"').append(esc(String.valueOf(v))).append('"');
        }
        return new RawJson(sb.append('}').toString());
    }

    private static RawJson arr(List<RawJson> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(items.get(i).json);
        }
        return new RawJson(sb.append(']').toString());
    }

    private static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    private static void sendError(HttpExchange ex, int status, String msg) throws IOException {
        sendJson(ex, status, obj("error", msg));
    }

    private static void sendJson(HttpExchange ex, int status, RawJson payload) throws IOException {
        sendJson(ex, status, payload != null ? payload.json : "{}");
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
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
