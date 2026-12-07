import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Cross-platform desktop browser / Chromium app-mode launcher for GymSync.
 */
final class DesktopLauncher {
    private DesktopLauncher() {}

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

    static Process launchDesktopAppWindow(String url) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        boolean isWindows = os.contains("win");
        boolean isMac = os.contains("mac");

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

    static void openDefaultBrowser(String url) {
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
}
