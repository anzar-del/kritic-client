package gg.kritic.client.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.kritic.client.config.KriticConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Checks GitHub Releases ("latest") in the background, verifies SHA-256 and host allowlist,
 * downloads the newest Kritic Client .jar, and swaps it cleanly when Minecraft closes.
 */
public final class KriticAutoUpdater {
    private static final String REPO_OWNER = "anzar-del";
    private static final String REPO_NAME = "kritic-client";
    private static final String MANIFEST_URL =
            "https://github.com/" + REPO_OWNER + "/" + REPO_NAME + "/releases/download/latest-1.21.11/version.json";
    private static final String JAR_BASE_URL =
            "https://github.com/" + REPO_OWNER + "/" + REPO_NAME + "/releases/download/latest-1.21.11/";

    private static final Pattern SAFE_JAR_NAME = Pattern.compile("^kritic-client-[a-zA-Z0-9._+-]+\\.jar$");
    private static final Pattern SAFE_SHA256 = Pattern.compile("^[a-fA-F0-9]{64}$");
    private static final long MAX_JAR_BYTES = 20L * 1024L * 1024L;

    private static final AtomicBoolean CHECKING = new AtomicBoolean(false);
    private static final AtomicBoolean HOOK_REGISTERED = new AtomicBoolean(false);

    private static volatile String status = "Idle";
    private static volatile boolean updateReadyToNotify = false;
    private static volatile String pendingVersionLabel = "";

    private KriticAutoUpdater() {}

    public static String getStatus() {
        return status;
    }

    public static boolean consumeUpdateReadyNotification() {
        if (updateReadyToNotify) {
            updateReadyToNotify = false;
            return true;
        }
        return false;
    }

    public static String getPendingVersionLabel() {
        return pendingVersionLabel;
    }

    public static void checkAsync(KriticConfig config, boolean force) {
        if (!force && !config.autoUpdate) {
            status = "Auto-update off";
            return;
        }
        if (!CHECKING.compareAndSet(false, true)) {
            return;
        }
        status = "Checking...";

        Thread worker = new Thread(() -> {
            try {
                runCheck();
            } catch (Exception ex) {
                status = "Offline / check skipped";
            } finally {
                CHECKING.set(false);
            }
        }, "kritic-auto-updater");
        worker.setDaemon(true);
        worker.start();
    }

    private static void runCheck() throws Exception {
        Path currentJar = resolveCurrentModJar();
        if (currentJar == null || !Files.isRegularFile(currentJar)) {
            status = "Dev mode (no JAR)";
            return;
        }

        String localSha = sha256File(currentJar);

        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(8))
                .build();

        HttpRequest manifestReq = HttpRequest.newBuilder()
                .uri(URI.create(MANIFEST_URL))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "KriticClient-Updater")
                .GET()
                .build();

        HttpResponse<String> manifestResp = client.send(manifestReq, HttpResponse.BodyHandlers.ofString());
        if (manifestResp.statusCode() != 200) {
            status = "No release (HTTP " + manifestResp.statusCode() + ")";
            return;
        }

        JsonObject json = JsonParser.parseString(manifestResp.body()).getAsJsonObject();
        String jarName = json.has("jarName") ? json.get("jarName").getAsString().trim() : "";
        String remoteSha = json.has("sha256") ? json.get("sha256").getAsString().trim().toLowerCase(Locale.ROOT) : "";
        String buildNum = json.has("build") ? json.get("build").getAsString().trim() : "";

        if (!SAFE_JAR_NAME.matcher(jarName).matches() || !SAFE_SHA256.matcher(remoteSha).matches()) {
            status = "Invalid update manifest";
            return;
        }

        if (localSha.equalsIgnoreCase(remoteSha)) {
            status = buildNum.isEmpty() ? "Up to date" : "Up to date (#" + buildNum + ")";
            return;
        }

        // GitHub Releases automatically replaces '+' with '.' in uploaded asset filenames.
        // Try the exact manifest name first, then safe fallback names if GitHub renamed it.
        String dotName = jarName.replace('+', '.');
        String dashName = jarName.replace('+', '-');
        String[] candidates = dotName.equals(jarName)
                ? new String[]{jarName, "kritic-client-1.21.11-latest.jar"}
                : new String[]{jarName, dotName, dashName, "kritic-client-1.21.11-latest.jar"};

        status = "Downloading update...";

        HttpResponse<byte[]> jarResp = null;
        String resolvedJarName = jarName;
        int lastStatus = 0;

        for (String candidate : candidates) {
            URI downloadUri = URI.create(JAR_BASE_URL + candidate);
            if (!isAllowedDownloadUri(downloadUri)) {
                continue;
            }
            HttpRequest jarReq = HttpRequest.newBuilder()
                    .uri(downloadUri)
                    .timeout(Duration.ofSeconds(30))
                    .header("User-Agent", "KriticClient-Updater")
                    .GET()
                    .build();

            HttpResponse<byte[]> attempt = client.send(jarReq, HttpResponse.BodyHandlers.ofByteArray());
            lastStatus = attempt.statusCode();
            if (lastStatus == 200) {
                jarResp = attempt;
                resolvedJarName = candidate;
                break;
            }
        }

        if (jarResp == null) {
            status = "Download failed (HTTP " + lastStatus + ")";
            return;
        }

        byte[] jarBytes = jarResp.body();
        if (jarBytes.length == 0 || jarBytes.length > MAX_JAR_BYTES) {
            status = "Invalid JAR size";
            return;
        }

        String actualSha = sha256Bytes(jarBytes);
        if (!actualSha.equalsIgnoreCase(remoteSha)) {
            status = "Checksum mismatch";
            return;
        }

        Path updateDir = FabricLoader.getInstance().getConfigDir().resolve("kritic-update");
        Files.createDirectories(updateDir);
        Path pendingJar = updateDir.resolve("pending-update.jar").toAbsolutePath().normalize();
        Files.write(pendingJar, jarBytes);

        // Keep destination strictly inside the mods folder
        Path modsDir = currentJar.getParent().toAbsolutePath().normalize();
        Path targetJar = modsDir.resolve(resolvedJarName).toAbsolutePath().normalize();
        if (!targetJar.startsWith(modsDir)) {
            status = "Invalid target path";
            return;
        }

        Path logFile = updateDir.resolve("updater.log").toAbsolutePath().normalize();
        registerSwapOnExit(pendingJar, currentJar.toAbsolutePath().normalize(), targetJar, logFile);

        pendingVersionLabel = buildNum.isEmpty() ? resolvedJarName : "build #" + buildNum;
        status = "Ready! Restart to apply";
        updateReadyToNotify = true;
    }

    private static void registerSwapOnExit(Path pendingJar, Path oldJar, Path targetJar, Path logFile) {
        if (!HOOK_REGISTERED.compareAndSet(false, true)) {
            return;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                try {
                    long pid = ProcessHandle.current().pid();
                    // Pass all paths via environment variables (no untrusted string interpolation).
                    // Retry up to 40 times (20s) so launcher/AV file locks on the old JAR clear reliably.
                    String script =
                            "Wait-Process -Id $env:KRITIC_PID -ErrorAction SilentlyContinue; "
                                    + "$ok = $false; "
                                    + "for ($i = 0; $i -lt 40; $i++) { "
                                    + "  Start-Sleep -Milliseconds 500; "
                                    + "  try { "
                                    + "    Copy-Item -LiteralPath $env:KRITIC_SRC -Destination $env:KRITIC_DST -Force -ErrorAction Stop; "
                                    + "    Remove-Item -LiteralPath $env:KRITIC_SRC -Force -ErrorAction SilentlyContinue; "
                                    + "    if ($env:KRITIC_OLD -ne $env:KRITIC_DST -and (Test-Path -LiteralPath $env:KRITIC_OLD)) { "
                                    + "      Remove-Item -LiteralPath $env:KRITIC_OLD -Force -ErrorAction SilentlyContinue "
                                    + "    } "
                                    + "    'Updated OK -> ' + $env:KRITIC_DST | Out-File -FilePath $env:KRITIC_LOG -Encoding utf8 -Append; "
                                    + "    $ok = $true; break "
                                    + "  } catch { "
                                    + "    ('Retry ' + $i + ': ' + $_.Exception.Message) | Out-File -FilePath $env:KRITIC_LOG -Encoding utf8 -Append "
                                    + "  } "
                                    + "} "
                                    + "if (-not $ok) { 'Update failed after retries' | Out-File -FilePath $env:KRITIC_LOG -Encoding utf8 -Append }";
                    ProcessBuilder pb = new ProcessBuilder(
                            "powershell.exe",
                            "-NoProfile",
                            "-NonInteractive",
                            "-WindowStyle",
                            "Hidden",
                            "-Command",
                            script
                    );
                    pb.environment().put("KRITIC_PID", String.valueOf(pid));
                    pb.environment().put("KRITIC_SRC", pendingJar.toString());
                    pb.environment().put("KRITIC_DST", targetJar.toString());
                    pb.environment().put("KRITIC_OLD", oldJar.toString());
                    pb.environment().put("KRITIC_LOG", logFile.toString());
                    pb.start();
                } catch (IOException ignored) {
                }
            } else {
                try {
                    Files.move(pendingJar, targetJar, StandardCopyOption.REPLACE_EXISTING);
                    if (!oldJar.equals(targetJar)) {
                        Files.deleteIfExists(oldJar);
                    }
                } catch (IOException ignored) {
                }
            }
        }, "kritic-update-swap"));
    }

    private static boolean isAllowedDownloadUri(URI uri) {
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        String host = uri.getHost();
        if (host == null) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        return lower.equals("github.com")
                || lower.endsWith(".github.com")
                || lower.equals("githubusercontent.com")
                || lower.endsWith(".githubusercontent.com");
    }

    private static Path resolveCurrentModJar() {
        Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer("kritic");
        if (mod.isEmpty()) return null;
        List<Path> paths = mod.get().getOrigin().getPaths();
        if (paths.isEmpty()) return null;
        Path p = paths.get(0);
        return p.toString().toLowerCase(Locale.ROOT).endsWith(".jar") ? p : null;
    }

    private static String sha256File(Path path) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(path)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                md.update(buf, 0, n);
            }
        }
        return HexFormat.of().formatHex(md.digest());
    }

    private static String sha256Bytes(byte[] bytes) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(bytes));
    }
}
