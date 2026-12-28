package gg.kritic.client;

import com.mojang.blaze3d.platform.InputConstants;
import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.gui.KriticClickGuiScreen;
import gg.kritic.client.gui.KriticPauseScreen;
import gg.kritic.client.gui.KriticTitleScreen;
import gg.kritic.client.hud.KriticHudOverlay;
import gg.kritic.client.module.KriticModule;
import gg.kritic.client.module.ModuleRegistry;
import gg.kritic.client.social.KriticSocialClient;
import gg.kritic.client.update.KriticAutoUpdater;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class KriticClient implements ClientModInitializer {
    public static final String MOD_ID = "kritic";

    private static final KeyMapping.Category KRITIC_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

    private static KriticConfig config;
    private static ModuleRegistry registry;
    private static KriticHudOverlay hudOverlay;

    private static KeyMapping openMenuKey;
    private static KeyMapping openWaypointsKey;
    private static KeyMapping toggleSprintKey;
    private static KeyMapping toggleFullbrightKey;
    private static KeyMapping zoomKey;
    private static KeyMapping addWaypointKey;
    private static KeyMapping toggleWaypointsKey;

    private static Integer savedFovBeforeZoom = null;
    private static Integer savedFpsBeforeUnfocus = null;

    @Override
    public void onInitializeClient() {
        config = KriticConfig.load();
        registry = new ModuleRegistry();
        registry.loadFromConfig(config);
        hudOverlay = new KriticHudOverlay(config, registry);
        KriticAutoUpdater.checkAsync(config, false);

        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.kritic.open_menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KRITIC_CATEGORY));
        openWaypointsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.kritic.open_waypoints", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, KRITIC_CATEGORY));
        toggleSprintKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.kritic.toggle_sprint", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, KRITIC_CATEGORY));
        toggleFullbrightKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.kritic.toggle_fullbright", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, KRITIC_CATEGORY));
        zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.kritic.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, KRITIC_CATEGORY));
        addWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.kritic.add_waypoint", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, KRITIC_CATEGORY));
        toggleWaypointsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.kritic.toggle_waypoints", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, KRITIC_CATEGORY));

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                hudOverlay
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Keep global Kritic Chat presence live across servers AND Home Screen
            if (registry.isEnabled("kritic-chat")) {
                KriticSocialClient.tickHeartbeat(config);
            }

            // Smart FPS Saver: cap background FPS while window is unfocused
            KriticModule fpsMod = registry.get("fps-limiter");
            boolean unfocused = !client.isWindowActive();
            if (fpsMod != null && fpsMod.enabled && unfocused) {
                if (savedFpsBeforeUnfocus == null) {
                    savedFpsBeforeUnfocus = client.options.framerateLimit().get();
                }
                int cap = Math.max(10, Math.min(60, fpsMod.getInt("unfocusedFps", 30)));
                if (client.options.framerateLimit().get() != cap) {
                    client.options.framerateLimit().set(cap);
                }
            } else if (savedFpsBeforeUnfocus != null) {
                client.options.framerateLimit().set(savedFpsBeforeUnfocus);
                savedFpsBeforeUnfocus = null;
            }

            // Custom Kritic Opening / Home Screen (must run before player == null check)
            if (config.customTitleScreen && client.gui.screen() instanceof TitleScreen) {
                client.gui.setScreen(new KriticTitleScreen(config, registry, hudOverlay));
                return;
            }

            if (client.player == null || client.level == null) {
                return;
            }

            // Custom Kritic Pause Menu (no Store button)
            if (config.customPauseMenu && client.gui.screen() instanceof PauseScreen pauseScreen) {
                client.gui.setScreen(new KriticPauseScreen(config, registry, hudOverlay, pauseScreen));
                return;
            }

            // Notify player once when an auto-update finishes downloading
            if (KriticAutoUpdater.consumeUpdateReadyNotification()) {
                client.player.sendOverlayMessage(
                        Component.literal("Kritic Client updated (" + KriticAutoUpdater.getPendingVersionLabel() + ") — restart Minecraft to apply!"));
            }

            // Track live CPS + combo/reach while playing
            if (client.gui.screen() == null) {
                hudOverlay.tickClicks(client);
            }

            // Open Kritic Mod Menu (ClickGUI)
            while (openMenuKey.consumeClick()) {
                client.gui.setScreen(new KriticClickGuiScreen(config, registry, hudOverlay, KriticClickGuiScreen.Tab.MODULES));
            }

            // Open Waypoint Manager tab directly
            while (openWaypointsKey.consumeClick()) {
                client.gui.setScreen(new KriticClickGuiScreen(config, registry, hudOverlay, KriticClickGuiScreen.Tab.WAYPOINTS));
            }

            // Toggle Sprint
            while (toggleSprintKey.consumeClick()) {
                KriticModule ts = registry.get("toggle-sprint");
                if (ts != null) {
                    ts.enabled = !ts.enabled;
                    registry.saveToConfig(config);
                    client.player.sendOverlayMessage(
                            Component.literal("Toggle Sprint: " + (ts.enabled ? "ON" : "OFF")));
                }
            }

            // Toggle Fullbright
            while (toggleFullbrightKey.consumeClick()) {
                KriticModule fb = registry.get("fullbright");
                if (fb != null) {
                    fb.enabled = !fb.enabled;
                    int boost = fb.getInt("gamma", 12);
                    client.options.gamma().set(fb.enabled ? (double) boost : 1.0);
                    registry.saveToConfig(config);
                    client.player.sendOverlayMessage(
                            Component.literal("Fullbright: " + (fb.enabled ? "ON" : "OFF")));
                }
            }

            // Quick-add per-server Waypoint at current coordinates
            while (addWaypointKey.consumeClick()) {
                BlockPos pos = client.player.blockPosition();
                String dim = client.level.dimension().identifier().toString();
                String serverKey = KriticConfig.currentServerKey(client);
                long serverCount = config.waypoints.stream().filter(w -> w.matchesServer(serverKey)).count();
                String name = "Point " + (serverCount + 1);
                config.waypoints.add(new KriticConfig.Waypoint(name, dim, serverKey, pos.getX(), pos.getY(), pos.getZ(), config.themeColorHex));
                config.save();
                client.player.sendOverlayMessage(
                        Component.literal("Saved waypoint " + name + " (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")"));
            }

            // Toggle global Waypoints visibility
            while (toggleWaypointsKey.consumeClick()) {
                config.showWorldWaypoints = !config.showWorldWaypoints;
                config.save();
                client.player.sendOverlayMessage(
                        Component.literal("Waypoints: " + (config.showWorldWaypoints ? "SHOWN" : "HIDDEN")));
            }

            // Apply persistent Toggle Sprint
            if (registry.isEnabled("toggle-sprint")
                    && client.gui.screen() == null
                    && client.options.keyUp.isDown()
                    && !client.player.isShiftKeyDown()) {
                client.player.setSprinting(true);
            }

            // Keep Fullbright gamma applied if toggled on inside ClickGUI
            KriticModule fbMod = registry.get("fullbright");
            if (fbMod != null && fbMod.enabled) {
                double target = fbMod.getInt("gamma", 12);
                if (Math.abs(client.options.gamma().get() - target) > 0.1) {
                    client.options.gamma().set(target);
                }
            }

            // Precision Zoom (hold C)
            KriticModule zoomMod = registry.get("smooth-zoom");
            boolean zoomActive = zoomMod != null && zoomMod.enabled && zoomKey.isDown() && client.gui.screen() == null;
            if (zoomActive) {
                if (savedFovBeforeZoom == null) {
                    savedFovBeforeZoom = client.options.fov().get();
                }
                int targetFov = zoomMod.getInt("zoomFov", 24);
                if (client.options.fov().get() != targetFov) {
                    client.options.fov().set(targetFov);
                }
            } else if (savedFovBeforeZoom != null) {
                client.options.fov().set(savedFovBeforeZoom);
                savedFovBeforeZoom = null;
            }
        });
    }

    public static KriticConfig getConfig() {
        return config;
    }

    public static ModuleRegistry getRegistry() {
        return registry;
    }
}
