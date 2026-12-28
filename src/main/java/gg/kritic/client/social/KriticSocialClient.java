package gg.kritic.client.social;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.kritic.client.config.KriticConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lightweight async REST client for Kritic Client's global cross-region chat system.
 * Works inside any multiplayer server, singleplayer world, or directly on the Home Screen.
 */
public final class KriticSocialClient {
    public record ChatUser(String name, String region, String status, boolean online) {}
    public record GroupInfo(String id, String name, String owner, List<String> members) {}
    public record ChatMsg(String id, String scope, String target, String from, String text, long ts) {}

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final AtomicBoolean BUSY = new AtomicBoolean(false);
    private static long lastHeartbeatMs = 0L;
    private static long lastPollMs = 0L;

    private static volatile boolean connected = false;
    private static volatile String connectionStatus = "Connecting...";
    private static volatile List<String> channels = List.of("general", "pvp", "smp");
    private static volatile List<ChatUser> allUsers = Collections.emptyList();
    private static volatile List<ChatUser> friends = Collections.emptyList();
    private static volatile List<String> incomingRequests = Collections.emptyList();
    private static volatile List<String> outgoingRequests = Collections.emptyList();
    private static volatile List<GroupInfo> groups = Collections.emptyList();
    private static volatile List<ChatMsg> activeMessages = Collections.emptyList();

    private KriticSocialClient() {}

    public static boolean isConnected() { return connected; }
    public static String getConnectionStatus() { return connectionStatus; }
    public static List<String> getChannels() { return channels; }
    public static List<ChatUser> getAllUsers() { return allUsers; }
    public static List<ChatUser> getFriends() { return friends; }
    public static List<String> getIncomingRequests() { return incomingRequests; }
    public static List<String> getOutgoingRequests() { return outgoingRequests; }
    public static List<GroupInfo> getGroups() { return groups; }
    public static List<ChatMsg> getActiveMessages() { return activeMessages; }

    public static String currentUsername() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getUser() != null && mc.getUser().getName() != null
                ? mc.getUser().getName()
                : "Player";
    }

    public static String currentActivity() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return "Home Screen";
        ServerData srv = mc.getCurrentServer();
        if (srv != null && srv.ip != null && !srv.ip.isBlank()) {
            return srv.ip.length() > 28 ? srv.ip.substring(0, 28) : srv.ip;
        }
        return "Singleplayer";
    }

    private static String baseUrl(KriticConfig config) {
        String u = config.chatServerUrl == null ? "" : config.chatServerUrl.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    private static boolean validBase(String url) {
        return url.startsWith("https://") || url.startsWith("http://localhost") || url.startsWith("http://127.0.0.1");
    }

    public static void tickHeartbeat(KriticConfig config) {
        long now = System.currentTimeMillis();
        if (now - lastHeartbeatMs < 35_000L) return;
        lastHeartbeatMs = now;
        sendHeartbeatAsync(config);
    }

    public static void sendHeartbeatAsync(KriticConfig config) {
        String base = baseUrl(config);
        if (!validBase(base)) {
            connected = false;
            connectionStatus = "Chat URL not set";
            return;
        }
        String user = currentUsername();
        String region = config.chatRegion == null || config.chatRegion.isBlank() ? "Global" : config.chatRegion;
        String status = currentActivity();

        runAsync(() -> {
            JsonObject body = new JsonObject();
            body.addProperty("user", user);
            body.addProperty("region", region);
            body.addProperty("status", status);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/api/kritic-chat/heartbeat"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                connected = true;
                connectionStatus = "Online · " + region;
            } else {
                connected = false;
                connectionStatus = "Offline (HTTP " + resp.statusCode() + ")";
            }
        });
    }

    public static void pollAsync(KriticConfig config, String scope, String target, boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastPollMs < 2_500L) return;
        if (!BUSY.compareAndSet(false, true)) return;
        lastPollMs = now;

        String base = baseUrl(config);
        if (!validBase(base)) {
            BUSY.set(false);
            connected = false;
            connectionStatus = "Chat URL not set";
            return;
        }
        String user = currentUsername();
        Thread t = new Thread(() -> {
            try {
                // 1) Sync state (users, friends, requests, groups)
                String stateUrl = base + "/api/kritic-chat/state?user=" + enc(user);
                HttpRequest stateReq = HttpRequest.newBuilder()
                        .uri(URI.create(stateUrl))
                        .timeout(Duration.ofSeconds(8))
                        .GET()
                        .build();
                HttpResponse<String> stateResp = HTTP.send(stateReq, HttpResponse.BodyHandlers.ofString());
                if (stateResp.statusCode() == 200) {
                    parseState(stateResp.body());
                    connected = true;
                    connectionStatus = "Online · " + allUsers.stream().filter(ChatUser::online).count() + " active";
                } else {
                    connected = false;
                    connectionStatus = "Server HTTP " + stateResp.statusCode();
                }

                // 2) Fetch active conversation messages
                if (scope != null && target != null && !target.isBlank()) {
                    String msgUrl = base + "/api/kritic-chat/messages?scope=" + enc(scope)
                            + "&target=" + enc(target) + "&user=" + enc(user);
                    HttpRequest msgReq = HttpRequest.newBuilder()
                            .uri(URI.create(msgUrl))
                            .timeout(Duration.ofSeconds(8))
                            .GET()
                            .build();
                    HttpResponse<String> msgResp = HTTP.send(msgReq, HttpResponse.BodyHandlers.ofString());
                    if (msgResp.statusCode() == 200) {
                        parseMessages(msgResp.body());
                    }
                }
            } catch (Exception ex) {
                connected = false;
                connectionStatus = "Offline (check server URL)";
            } finally {
                BUSY.set(false);
            }
        }, "kritic-chat-poll");
        t.setDaemon(true);
        t.start();
    }

    public static void sendMessageAsync(KriticConfig config, String scope, String target, String text, Runnable onDone) {
        String base = baseUrl(config);
        String trimmed = text == null ? "" : text.trim();
        if (!validBase(base) || trimmed.isEmpty() || target == null || target.isBlank()) return;
        String user = currentUsername();

        runAsync(() -> {
            JsonObject body = new JsonObject();
            body.addProperty("user", user);
            body.addProperty("scope", scope);
            body.addProperty("target", target);
            body.addProperty("text", trimmed);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/api/kritic-chat/messages"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                lastPollMs = 0L;
                pollAsync(config, scope, target, true);
                if (onDone != null) onDone.run();
            }
        });
    }

    public static void sendFriendRequestAsync(KriticConfig config, String toUser) {
        String base = baseUrl(config);
        if (!validBase(base) || toUser == null || toUser.isBlank()) return;
        String me = currentUsername();
        runAsync(() -> {
            JsonObject body = new JsonObject();
            body.addProperty("from", me);
            body.addProperty("to", toUser.trim());
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/api/kritic-chat/friends/request"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                    .build();
            HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            lastPollMs = 0L;
            pollAsync(config, "public", "general", true);
        });
    }

    public static void respondFriendRequestAsync(KriticConfig config, String fromUser, boolean accept) {
        String base = baseUrl(config);
        if (!validBase(base) || fromUser == null || fromUser.isBlank()) return;
        String me = currentUsername();
        runAsync(() -> {
            JsonObject body = new JsonObject();
            body.addProperty("user", me);
            body.addProperty("from", fromUser.trim());
            body.addProperty("accept", accept);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/api/kritic-chat/friends/respond"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                    .build();
            HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            lastPollMs = 0L;
            pollAsync(config, "public", "general", true);
        });
    }

    public static void createGroupAsync(KriticConfig config, String groupName, List<String> members) {
        String base = baseUrl(config);
        if (!validBase(base) || groupName == null || groupName.trim().isEmpty()) return;
        String me = currentUsername();
        runAsync(() -> {
            JsonObject body = new JsonObject();
            body.addProperty("owner", me);
            body.addProperty("name", groupName.trim());
            JsonArray arr = new JsonArray();
            for (String m : members) arr.add(m);
            body.add("members", arr);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/api/kritic-chat/groups"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                    .build();
            HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            lastPollMs = 0L;
            pollAsync(config, "public", "general", true);
        });
    }

    private static void parseState(String body) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();

        List<String> ch = new ArrayList<>();
        if (root.has("channels")) {
            for (JsonElement e : root.getAsJsonArray("channels")) ch.add(e.getAsString());
        }
        if (!ch.isEmpty()) channels = ch;

        allUsers = parseUsers(root, "users");
        friends = parseUsers(root, "friends");

        List<String> inc = new ArrayList<>();
        if (root.has("incomingRequests")) {
            for (JsonElement e : root.getAsJsonArray("incomingRequests")) inc.add(e.getAsString());
        }
        incomingRequests = inc;

        List<String> out = new ArrayList<>();
        if (root.has("outgoingRequests")) {
            for (JsonElement e : root.getAsJsonArray("outgoingRequests")) out.add(e.getAsString());
        }
        outgoingRequests = out;

        List<GroupInfo> grps = new ArrayList<>();
        if (root.has("groups")) {
            for (JsonElement e : root.getAsJsonArray("groups")) {
                JsonObject o = e.getAsJsonObject();
                List<String> mems = new ArrayList<>();
                if (o.has("members")) {
                    for (JsonElement me : o.getAsJsonArray("members")) mems.add(me.getAsString());
                }
                grps.add(new GroupInfo(
                        o.get("id").getAsString(),
                        o.get("name").getAsString(),
                        o.get("owner").getAsString(),
                        mems
                ));
            }
        }
        groups = grps;
    }

    private static List<ChatUser> parseUsers(JsonObject root, String key) {
        List<ChatUser> list = new ArrayList<>();
        if (!root.has(key)) return list;
        for (JsonElement e : root.getAsJsonArray(key)) {
            JsonObject o = e.getAsJsonObject();
            list.add(new ChatUser(
                    o.get("name").getAsString(),
                    o.has("region") ? o.get("region").getAsString() : "Global",
                    o.has("status") ? o.get("status").getAsString() : "Offline",
                    o.has("online") && o.get("online").getAsBoolean()
            ));
        }
        return list;
    }

    private static void parseMessages(String body) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        List<ChatMsg> list = new ArrayList<>();
        if (root.has("messages")) {
            for (JsonElement e : root.getAsJsonArray("messages")) {
                JsonObject o = e.getAsJsonObject();
                list.add(new ChatMsg(
                        o.has("id") ? o.get("id").getAsString() : "",
                        o.get("scope").getAsString(),
                        o.get("target").getAsString(),
                        o.get("from").getAsString(),
                        o.get("text").getAsString(),
                        o.has("ts") ? o.get("ts").getAsLong() : 0L
                ));
            }
        }
        activeMessages = list;
    }

    @FunctionalInterface
    private interface ThrowingTask {
        void run() throws Exception;
    }

    private static void runAsync(ThrowingTask task) {
        Thread t = new Thread(() -> {
            try {
                task.run();
            } catch (Exception ignored) {
                connected = false;
                connectionStatus = "Offline (check server URL)";
            }
        }, "kritic-chat-op");
        t.setDaemon(true);
        t.start();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }
}
