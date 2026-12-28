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
import java.nio.charset.StandardCharsets;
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
 * downloads the newest Kritic Client .jar, and swaps it cleanly IN-PLACE when Minecraft closes.
 *
 * Key Windows fixes:
 *  - Uses a detached cmd.exe batch script (%SystemRoot%\System32\cmd.exe /d /c start "" /min)
 *    instead of bare powershell.exe (no ExecutionPolicy blocks, no slow PS cold-start,
 *    no silent failures, survives JVM exit cleanly).
 *  - Overwrites the exact active JAR file in-place so duplicate JARs never accumulate in mods/.
 *  - Tracks last attempted SHA-256 so it never falsely loops "Ready! Restart to apply" on
 *    every launch if a launcher/antivirus blocks the swap.
 *  - Logs every step clearly to config/kritic-update/updater.log.
 */
public final class KriticAutoUpdater {
    private static final String REPO_OWNER = "anzar-del";
    private static final String REPO_NAME = "kritic-client";
    private static final String MANIFEST_URL =
            "https://github.com/" + REPO_OWNER + "/" + REPO_NAME + "/releases/download/latest/version.json";
    private static final String JAR_BASE_URL =
            "https://github.com/" + REPO_OWNER + "/" + REPO_NAME + "/releases/download/latest/";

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
                runCheck(force);
            } catch (Exception ex) {
                status = "Offline / check skipped";
                appendLogSafe("Check error: " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
            } finally {
                CHECKING.set(false);
            }
        }, "kritic-auto-updater");
        worker.setDaemon(true);
        worker.start();
    }

    private static void runCheck(boolean force) throws Exception {
        Path currentJar = resolveCurrentModJar();
        if (currentJar == null || !Files.isRegularFile(currentJar)) {
            status = "Dev mode (no JAR)";
            return;
        }

        Path updateDir = FabricLoader.getInstance().getConfigDir().resolve("kritic-update").toAbsolutePath().normalize();
        Files.createDirectories(updateDir);
        Path pendingJar = updateDir.resolve("pending-update.jar").toAbsolutePath().normalize();
        Path attemptFile = updateDir.resolve("last-attempt.sha").toAbsolutePath().normalize();
        Path logFile = updateDir.resolve("updater.log").toAbsolutePath().normalize();

        String localSha = sha256File(currentJar).toLowerCase(Locale.ROOT);

        // If a previous swap succeeded, clean up leftover staging files
        String lastAttemptSha = readTrimmed(attemptFile).toLowerCase(Locale.ROOT);
        if (!lastAttemptSha.isEmpty() && lastAttemptSha.equals(localSha)) {
            Files.deleteIfExists(pendingJar);
            Files.deleteIfExists(attemptFile);
            appendLog(logFile, "Confirmed active JAR matches updated SHA: " + shortSha(localSha));
        }

        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(8))
                .build();

        HttpRequest manifestReq = HttpRequest.newBuilder()
                .uri(URI.create(MANIFEST_URL))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "KriticClient-Updater")
                .header("Cache-Control", "no-cache")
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

        if (localSha.equals(remoteSha)) {
            Files.deleteIfExists(pendingJar);
            Files.deleteIfExists(attemptFile);
            status = buildNum.isEmpty() ? "Up to date" : "Up to date (#" + buildNum + ")";
            return;
        }

        // Prevent infinite "Ready! Restart to apply" spam if the previous exit swap was blocked
        boolean alreadyAttemptedThisSha = !force && remoteSha.equals(lastAttemptSha);
        boolean reuseStaged = Files.isRegularFile(pendingJar)
                && remoteSha.equalsIgnoreCase(sha256File(pendingJar));

        if (!reuseStaged) {
            String dotName = jarName.replace('+', '.');
            String dashName = jarName.replace('+', '-');
            String[] candidates = dotName.equals(jarName)
                    ? new String[]{jarName, "kritic-client-26.2-latest.jar"}
                    : new String[]{jarName, dotName, dashName, "kritic-client-26.2-latest.jar"};

            status = "Downloading update...";

            HttpResponse<byte[]> jarResp = null;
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
                        .header("Cache-Control", "no-cache")
                        .GET()
                        .build();

                HttpResponse<byte[]> attempt = client.send(jarReq, HttpResponse.BodyHandlers.ofByteArray());
                lastStatus = attempt.statusCode();
                if (lastStatus == 200) {
                    jarResp = attempt;
                    break;
                }
            }

            if (jarResp == null) {
                status = "Download failed (HTTP " + lastStatus + ")";
                appendLog(logFile, "Download failed HTTP " + lastStatus + " for " + jarName);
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
                appendLog(logFile, "Checksum mismatch: got " + shortSha(actualSha) + ", expected " + shortSha(remoteSha));
                return;
            }

            Files.write(pendingJar, jarBytes);
            appendLog(logFile, "Staged update " + shortSha(remoteSha) + " (" + jarBytes.length + " bytes) -> " + currentJar);
        } else {
            appendLog(logFile, "Reusing already-staged update " + shortSha(remoteSha));
        }

        // Verify write target stays strictly inside mods/ and overwrite active JAR in-place
        Path modsDir = currentJar.getParent().toAbsolutePath().normalize();
        Path targetJar = currentJar.toAbsolutePath().normalize();
        if (!targetJar.startsWith(modsDir)) {
            status = "Invalid target path";
            return;
        }

        // Record this SHA before arming the swap hook
        Files.writeString(attemptFile, remoteSha, StandardCharsets.UTF_8);

        registerSwapOnExit(updateDir, pendingJar, targetJar, logFile);

        pendingVersionLabel = buildNum.isEmpty() ? jarName : "build #" + buildNum;
        if (alreadyAttemptedThisSha) {
            status = "Swap blocked — replace jar manually (see updater.log)";
            appendLog(logFile, "Previous restart did not replace JAR (" + shortSha(localSha) + " != " + shortSha(remoteSha) + "). Armed retry.");
            updateReadyToNotify = false;
        } else {
            status = "Ready! Close MC to apply (#" + buildNum + ")";
            updateReadyToNotify = true;
        }
    }

    private static void registerSwapOnExit(Path updateDir, Path pendingJar, Path targetJar, Path logFile) {
        if (!HOOK_REGISTERED.compareAndSet(false, true)) {
            return;
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                try {
                    long pid = ProcessHandle.current().pid();
                    Path batFile = updateDir.resolve("apply-update.bat").toAbsolutePath().normalize();

                    // Pure cmd.exe batch script using inherited environment variables so paths with
                    // spaces, parentheses, or special characters are always safe.
                    String batContent = "@echo off\r\n"
                            + "setlocal\r\n"
                            + "echo [%DATE% %TIME%] Updater waiting for PID %KRITIC_PID% >> \"%KRITIC_LOG%\"\r\n"
                            + "set /a WAIT=0\r\n"
                            + ":waitpid\r\n"
                            + "tasklist /FI \"PID eq %KRITIC_PID%\" /NH 2>nul | find \"%KRITIC_PID%\" >nul\r\n"
                            + "if not errorlevel 1 (\r\n"
                            + "  set /a WAIT+=1\r\n"
                            + "  if %WAIT% GEQ 30 goto do_copy\r\n"
                            + "  ping -n 2 127.0.0.1 >nul\r\n"
                            + "  goto waitpid\r\n"
                            + ")\r\n"
                            + ":do_copy\r\n"
                            + "set /a TRIES=0\r\n"
                            + ":retry\r\n"
                            + "ping -n 2 127.0.0.1 >nul\r\n"
                            + "copy /Y \"%KRITIC_SRC%\" \"%KRITIC_DST%\" >nul 2>&1\r\n"
                            + "if not errorlevel 1 (\r\n"
                            + "  del /F /Q \"%KRITIC_SRC%\" >nul 2>&1\r\n"
                            + "  echo [%DATE% %TIME%] Updated OK -^> %KRITIC_DST% >> \"%KRITIC_LOG%\"\r\n"
                            + "  exit /b 0\r\n"
                            + ")\r\n"
                            + "set /a TRIES+=1\r\n"
                            + "if %TRIES% LSS 30 goto retry\r\n"
                            + "echo [%DATE% %TIME%] FAILED after %TRIES% retries copying to %KRITIC_DST% >> \"%KRITIC_LOG%\"\r\n"
                            + "exit /b 1\r\n";
                    Files.writeString(batFile, batContent, StandardCharsets.UTF_8);

                    String sysRoot = System.getenv("SystemRoot");
                    if (sysRoot == null || sysRoot.isBlank()) sysRoot = "C:\\Windows";
                    String cmdExe = sysRoot + "\\System32\\cmd.exe";
                    if (!Files.isRegularFile(Path.of(cmdExe))) {
                        cmdExe = "cmd.exe";
                    }

                    ProcessBuilder pb = new ProcessBuilder(
                            cmdExe, "/d", "/c", "start", "", "/min", batFile.toString()
                    );
                    pb.directory(updateDir.toFile());
                    pb.environment().put("KRITIC_PID", String.valueOf(pid));
                    pb.environment().put("KRITIC_SRC", pendingJar.toString());
                    pb.environment().put("KRITIC_DST", targetJar.toString());
                    pb.environment().put("KRITIC_LOG", logFile.toString());
                    pb.start();
                    appendLog(logFile, "Launched detached updater script for PID " + pid);
                } catch (Exception ex) {
                    appendLog(logFile, "Failed to launch updater script: " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
                }
            } else {
                try {
                    Files.move(pendingJar, targetJar, StandardCopyOption.REPLACE_EXISTING);
                    appendLog(logFile, "Updated OK -> " + targetJar);
                } catch (IOException ex) {
                    appendLog(logFile, "Swap failed: " + ex.getMessage());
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

    private static String shortSha(String sha) {
        return sha != null && sha.length() >= 10 ? sha.substring(0, 10) : String.valueOf(sha);
    }

    private static String readTrimmed(Path path) {
        try {
            return Files.isRegularFile(path) ? Files.readString(path, StandardCharsets.UTF_8).trim() : "";
        } catch (IOException ignored) {
            return "";
        }
    }

    private static void appendLogSafe(String msg) {
        try {
            Path updateDir = FabricLoader.getInstance().getConfigDir().resolve("kritic-update");
            Files.createDirectories(updateDir);
            appendLog(updateDir.resolve("updater.log"), msg);
        } catch (Exception ignored) {
        }
    }

    private static void appendLog(Path logFile, String msg) {
        try {
            String line = "[" + java.time.LocalDateTime.now().toString() + "] " + msg + System.lineSeparator();
            Files.writeString(
                    logFile,
                    line,
                    StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND
            );
        } catch (Exception ignored) {
        }
    }
}
