package gg.kritic.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.module.KriticModule;
import gg.kritic.client.module.ModuleRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public class KriticHudOverlay implements HudElement {
    // Exact slate-blue translucent pill palette matching reference HUD
    private static final int PILL_BG = 0xBC45505E;
    private static final int PILL_BORDER = 0x26FFFFFF;
    private static final int KEY_BG = 0xBC3C4654;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int MUTED_COLOR = 0xFFE2E8F0;
    private static final int WARN_COLOR = 0xFFFACC15;
    private static final int DANGER_COLOR = 0xFFF87171;
    private static final int TEAL_COLOR = 0xFF5EEAD4;
    private static final int GOOD_COLOR = 0xFF4ADE80;

    private static final Identifier MINIMAP_TEX =
            Identifier.fromNamespaceAndPath("kritic", "dynamic/minimap");
    private static final Identifier BLUR_TEX =
            Identifier.fromNamespaceAndPath("kritic", "dynamic/motion_blur");

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    private static final int[][] BOX_EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    public static final String ID_FPS = "fps";
    public static final String ID_PING = "ping";
    public static final String ID_CPS = "cps";
    public static final String ID_COORDS = "coords";
    public static final String ID_FACING = "facing";
    public static final String ID_BIOME = "biome";
    public static final String ID_COMPASS = "compass";
    public static final String ID_MINIMAP = "minimap";
    public static final String ID_POTIONS = "potions";
    public static final String ID_HELD_ITEM = "held-item";
    public static final String ID_KEYSTROKES = "keystrokes";
    public static final String ID_ARMOR = "armor";
    public static final String ID_SPRINT = "sprint";
    public static final String ID_COMBO = "combo";
    public static final String ID_CLOCK = "clock";
    public static final String ID_RAM = "ram";
    public static final String ID_SERVER_IP = "server-ip";
    public static final String ID_DAY = "day";
    public static final String ID_TOTEMS = "totems";
    public static final String ID_PEARLS = "pearls";
    public static final String ID_SPEED = "speed";
    public static final String ID_ENTITIES = "entities";
    public static final String ID_FRAMETIME = "frametime";
    public static final String ID_SATURATION = "saturation";
    public static final String ID_LIGHT = "light";
    public static final String ID_TARGET = "target";
    public static final String ID_PLAYERS = "players";
    public static final String ID_GAPPLES = "gapples";

    // Death auto-waypoint & potion duration tracking state
    private boolean wasDead = false;
    private final Map<String, Integer> maxEffectDurations = new HashMap<>();
    private long lastBlurUpdateMs = 0L;

    private static final DateTimeFormatter CLOCK_12H = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);
    private static final DateTimeFormatter CLOCK_24H = DateTimeFormatter.ofPattern("HH:mm", Locale.US);
    private final long sessionStartMs = System.currentTimeMillis();

    // Motion blur state (DynamicTexture smooth feathered velocity/radial lens)
    private boolean hasPrevCam = false;
    private float prevCamYaw = 0f;
    private float prevCamPitch = 0f;
    private float smoothVelYaw = 0f;
    private float smoothVelPitch = 0f;
    private static final int BLUR_W = 128;
    private static final int BLUR_H = 72;
    private NativeImage blurImage = null;
    private DynamicTexture blurTexture = null;
    private boolean blurRegistered = false;

    // Frame time smoothing state
    private long lastFrameNanos = System.nanoTime();
    private double smoothedFrameMs = 4.2;

    // Live Xaero-style high-res minimap cache (64x64 DynamicTexture)
    private static final int MAP_GRID = 64;
    private final int[] rawMapColors = new int[MAP_GRID * MAP_GRID];
    private NativeImage mapImage = null;
    private DynamicTexture mapTexture = null;
    private boolean mapRegistered = false;
    private boolean lastCircleMask = false;
    private long lastMapUpdateMs = 0L;
    private int lastMapCenterX = Integer.MIN_VALUE;
    private int lastMapCenterZ = Integer.MIN_VALUE;
    private int lastMapZoom = -1;
    private final BlockPos.MutableBlockPos mapProbePos = new BlockPos.MutableBlockPos();

    public static class HudBox {
        public final String id;
        public final String label;
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final float baseW;
        public final float baseH;
        public final float scale;

        public HudBox(String id, String label, int x, int y, float baseW, float baseH, float scale) {
            this.id = id;
            this.label = label;
            this.x = x;
            this.y = y;
            this.baseW = baseW;
            this.baseH = baseH;
            this.scale = scale;
            this.width = Math.max(12, Math.round(baseW * scale));
            this.height = Math.max(12, Math.round(baseH * scale));
        }
    }

    private final KriticConfig config;
    private final ModuleRegistry registry;

    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private boolean prevAttackDown = false;
    private boolean prevUseDown = false;

    private int comboCount = 0;
    private double lastReachBlocks = 0.0;
    private long lastHitMs = 0L;

    private final Map<String, HudBox> lastBoxes = new LinkedHashMap<>();

    public KriticHudOverlay(KriticConfig config, ModuleRegistry registry) {
        this.config = config;
        this.registry = registry;
    }

    public List<HudBox> getEditableBoxes() {
        return new ArrayList<>(lastBoxes.values());
    }

    public HudBox getBox(String id) {
        return lastBoxes.get(id);
    }

    public int getMinimapZoom() {
        KriticModule mod = registry.get("minimap");
        return mod != null ? Math.max(1, Math.min(4, mod.getInt("zoom", 2))) : 2;
    }

    public boolean ensureMinimapTexture(Minecraft mc, boolean circleShape, boolean editorMode) {
        if (mc.player == null) return false;
        BlockPos pos = mc.player.blockPosition();
        updateMinimapCache(mc, pos.getX(), pos.getZ(), getMinimapZoom(), circleShape, editorMode);
        return mapRegistered && mapTexture != null;
    }

    /**
     * Renders the live minimap texture inside a custom GUI rectangle (used by the
     * Waypoints tab's clickable pin-dropper map).
     */
    public void renderClickableMinimapPreview(GuiGraphicsExtractor g, Font font, Minecraft mc, int x, int y, int size) {
        if (mc.player == null) return;
        BlockPos pos = mc.player.blockPosition();
        int step = getMinimapZoom();
        updateMinimapCache(mc, pos.getX(), pos.getZ(), step, false, false);

        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFF1F242D);
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF5A6577);

        if (mapRegistered && mapTexture != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, MINIMAP_TEX, x, y, 0f, 0f, size, size, MAP_GRID, MAP_GRID, MAP_GRID, MAP_GRID);
        } else {
            g.fill(x, y, x + size, y + size, 0xFF2B4A23);
        }

        // Draw existing waypoints on the clickable map preview
        String serverKey = KriticConfig.currentServerKey(mc);
        String dim = mc.level != null ? mc.level.dimension().identifier().toString() : "minecraft:overworld";
        double worldRadius = (MAP_GRID / 2.0) * step;
        int cx = x + size / 2;
        int cy = y + size / 2;

        for (KriticConfig.Waypoint wp : config.waypoints) {
            if (!wp.enabled || !wp.matchesServer(serverKey) || !dim.equals(wp.dimension)) continue;
            double dx = (wp.x - pos.getX()) / worldRadius;
            double dz = (wp.z - pos.getZ()) / worldRadius;
            dx = Math.max(-0.92, Math.min(0.92, dx));
            dz = Math.max(-0.92, Math.min(0.92, dz));
            int px = cx + (int) Math.round(dx * (size * 0.5));
            int py = cy + (int) Math.round(dz * (size * 0.5));
            drawDiamondPin(g, px, py, wp.argbColor());
        }

        // Center player dot
        g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFFFFFFF);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFFEF4444);
        g.text(font, "N", cx - font.width("N") / 2, y + 2, 0xFFFFFFFF, true);
    }

    public void tickClicks(Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean attackDown = mc.options.keyAttack.isDown();
        boolean useDown = mc.options.keyUse.isDown();

        if (attackDown && !prevAttackDown) {
            leftClicks.addLast(now);
            if (mc.crosshairPickEntity != null && mc.player != null) {
                comboCount++;
                lastHitMs = now;
                lastReachBlocks = mc.player.getEyePosition(1.0f).distanceTo(mc.crosshairPickEntity.getBoundingBox().getCenter());
            }
        }
        if (useDown && !prevUseDown) {
            rightClicks.addLast(now);
        }

        prevAttackDown = attackDown;
        prevUseDown = useDown;

        long cutoff = now - 1000L;
        while (!leftClicks.isEmpty() && leftClicks.peekFirst() < cutoff) {
            leftClicks.removeFirst();
        }
        while (!rightClicks.isEmpty() && rightClicks.peekFirst() < cutoff) {
            rightClicks.removeFirst();
        }

        KriticModule comboMod = registry.get("combo-counter");
        int resetSec = comboMod != null ? comboMod.getInt("resetSec", 3) : 3;
        if (comboCount > 0 && now - lastHitMs > resetSec * 1000L) {
            comboCount = 0;
        }

        // Automatic per-server Death Point waypoint
        if (mc.player != null && mc.level != null) {
            boolean dead = mc.player.getHealth() <= 0f;
            if (dead && !wasDead && registry.isEnabled("death-waypoint")) {
                KriticModule dp = registry.get("death-waypoint");
                String hex = dp != null ? dp.getString("color", "#EF4444") : "#EF4444";
                BlockPos dPos = mc.player.blockPosition();
                String dim = mc.level.dimension().identifier().toString();
                String serverKey = KriticConfig.currentServerKey(mc);
                config.waypoints.removeIf(w -> w.matchesServer(serverKey) && "Death".equals(w.name));
                config.waypoints.add(new KriticConfig.Waypoint("Death", dim, serverKey, dPos.getX(), dPos.getY(), dPos.getZ(), hex));
                config.save();
            }
            wasDead = dead;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        long nowNanos = System.nanoTime();
        double dtMs = (nowNanos - lastFrameNanos) / 1_000_000.0;
        lastFrameNanos = nowNanos;
        if (dtMs > 0.1 && dtMs < 250.0) {
            smoothedFrameMs = smoothedFrameMs * 0.88 + dtMs * 0.12;
        }

        if (!config.hudEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            hasPrevCam = false;
            return;
        }
        if (mc.gui.screen() instanceof gg.kritic.client.gui.KriticHudEditorScreen) {
            return;
        }

        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(true);

        Vec3 camPos = mc.player.getEyePosition(tickDelta);
        float camYaw = mc.player.getViewYRot(tickDelta);
        float camPitch = mc.player.getViewXRot(tickDelta);
        double fov = mc.options.fov().get();

        // 0) Real 3D custom-colored & custom-thickness Block Outline
        if (registry.isEnabled("block-outline") && mc.gui.screen() == null) {
            renderCustomBlockOutline(graphics, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 1) Smooth feathered DynamicTexture Motion Blur lens (Sodium/Iris safe)
        if (registry.isEnabled("motion-blur") && mc.gui.screen() == null) {
            renderMotionBlur(graphics, mc, screenWidth, screenHeight, camYaw, camPitch);
        } else {
            smoothVelYaw *= 0.65f;
            smoothVelPitch *= 0.65f;
            prevCamYaw = camYaw;
            prevCamPitch = camPitch;
            hasPrevCam = true;
        }

        // 2) Per-server 3D Waypoints (unlimited distance)
        if (config.showWorldWaypoints && registry.isEnabled("waypoints") && !config.waypoints.isEmpty()) {
            renderWorldWaypoints(graphics, mc.font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 3) TNT Fuse Timers
        if (registry.isEnabled("tnt-timer")) {
            renderTntTimers(graphics, mc.font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 4) Draggable / resizable HUD modules
        renderAllModules(graphics, mc, screenWidth, screenHeight, camYaw, false);

        // 4b) Pinned frameless, borderless, cornerless live 9:16 YouTube Shorts HUD
        if (config.shortsHudPinned && !(mc.gui.screen() instanceof gg.kritic.client.gui.KriticDoomscrollScreen)) {
            int[] fitted = gg.kritic.client.shorts.KriticShortsBrowser.fit9x16(config.shortsH, 160, screenWidth, screenHeight);
            int sw = fitted[0];
            int sh = fitted[1];
            int sx = Math.round(config.shortsX * Math.max(1, screenWidth - sw));
            int sy = Math.round(config.shortsY * Math.max(1, screenHeight - sh));
            sx = Math.max(0, Math.min(Math.max(0, screenWidth - sw), sx));
            sy = Math.max(0, Math.min(Math.max(0, screenHeight - sh), sy));
            gg.kritic.client.shorts.KriticShortsBrowser.ensureStarted(sw, sh);
            gg.kritic.client.shorts.KriticShortsBrowser.renderTexture(graphics, sx, sy, sw, sh);
        }

        // 5) Custom Crosshair Editor overlay
        if (registry.isEnabled("crosshair-editor")) {
            renderCustomCrosshair(graphics, screenWidth / 2, screenHeight / 2);
        }
    }

    private static final int[][] BOX_EDGE_FACES = {
            {0, 2}, {0, 5}, {0, 3}, {0, 4},
            {1, 2}, {1, 5}, {1, 3}, {1, 4},
            {2, 4}, {2, 5}, {3, 5}, {3, 4}
    };

    /**
     * Razor-sharp 3D neon Block Outline matching the reference screenshot:
     *  - Fixed right-handed camera basis (up = right x forward, matching WorldProjection)
     *  - Clean front-face edge visibility (no messy X-ray back lines or boxy screen fill)
     *  - Triple-layer glowing edge: dark contrast shadow + vivid neon line + bright inner core
     *  - Gap-free continuous Bresenham span rasterizer (smooth at every distance & angle)
     *  - Vanilla thin black outline is suppressed by LevelRendererMixin
     */
    private void renderCustomBlockOutline(
            GuiGraphicsExtractor g,
            Minecraft mc,
            Vec3 camPos,
            float camYaw,
            float camPitch,
            double fovDeg,
            int screenW,
            int screenH
    ) {
        if (!(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos bp = bhr.getBlockPos();
        BlockState bs = mc.level.getBlockState(bp);
        if (bs.isAir()) return;

        VoxelShape shape = bs.getShape(mc.level, bp);
        AABB box = (shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds()).move(bp).inflate(0.0025);

        KriticModule mod = registry.get("block-outline");
        int thickness = mod != null ? Math.max(1, Math.min(5, mod.getInt("thickness", 2))) : 2;
        int rgb = KriticConfig.parseHexRgb(mod != null ? mod.getString("color", "#6EE7B7") : "#6EE7B7", 0x6EE7B7);

        // Compute outer dark contrast tint, main neon color, and bright glowing inner core
        int dr = Math.round(((rgb >> 16) & 0xFF) * 0.14f);
        int dg = Math.round(((rgb >> 8) & 0xFF) * 0.14f);
        int db = Math.round((rgb & 0xFF) * 0.14f);
        int shadowArgb = 0xB8000000 | (dr << 16) | (dg << 8) | db;

        int mainArgb = 0xFF000000 | rgb;

        int cr = Math.min(255, ((rgb >> 16) & 0xFF) + Math.round((255 - ((rgb >> 16) & 0xFF)) * 0.58f));
        int cg = Math.min(255, ((rgb >> 8) & 0xFF) + Math.round((255 - ((rgb >> 8) & 0xFF)) * 0.58f));
        int cb = Math.min(255, (rgb & 0xFF) + Math.round((255 - (rgb & 0xFF)) * 0.58f));
        int coreArgb = 0xF5000000 | (cr << 16) | (cg << 8) | cb;

        // Exact right-handed camera basis vectors matching WorldProjection.java
        double yawRad = Math.toRadians(camYaw);
        double pitchRad = Math.toRadians(camPitch);
        double cosPitch = Math.cos(pitchRad);
        Vec3 forward = new Vec3(-Math.sin(yawRad) * cosPitch, -Math.sin(pitchRad), Math.cos(yawRad) * cosPitch);
        Vec3 right = new Vec3(-Math.cos(yawRad), 0.0, -Math.sin(yawRad)).normalize();
        Vec3 up = right.cross(forward).normalize();

        double tanHalfFov = Math.tan(Math.toRadians(Math.max(20.0, Math.min(130.0, fovDeg)) * 0.5));
        double halfH = screenH * 0.5;
        double halfW = screenW * 0.5;
        double focal = halfH / tanHalfFov;

        double[][] corners = {
                {box.minX, box.minY, box.minZ},
                {box.maxX, box.minY, box.minZ},
                {box.maxX, box.minY, box.maxZ},
                {box.minX, box.minY, box.maxZ},
                {box.minX, box.maxY, box.minZ},
                {box.maxX, box.maxY, box.minZ},
                {box.maxX, box.maxY, box.maxZ},
                {box.minX, box.maxY, box.maxZ}
        };

        double[] cx = new double[8];
        double[] cy = new double[8];
        double[] cz = new double[8];
        for (int i = 0; i < 8; i++) {
            double rx = corners[i][0] - camPos.x;
            double ry = corners[i][1] - camPos.y;
            double rz = corners[i][2] - camPos.z;
            cx[i] = rx * right.x + ry * right.y + rz * right.z;
            cy[i] = rx * up.x + ry * up.y + rz * up.z;
            cz[i] = rx * forward.x + ry * forward.y + rz * forward.z;
        }

        // Front-facing test for each of the 6 box faces (-Y, +Y, -Z, +Z, -X, +X)
        boolean[] faceVisible = {
                camPos.y < box.minY,
                camPos.y > box.maxY,
                camPos.z < box.minZ,
                camPos.z > box.maxZ,
                camPos.x < box.minX,
                camPos.x > box.maxX
        };
        boolean anyFace = false;
        for (boolean v : faceVisible) if (v) { anyFace = true; break; }

        double near = 0.08;
        int[][] projected = new int[12][];
        int edgeCount = 0;

        for (int ei = 0; ei < BOX_EDGES.length; ei++) {
            if (anyFace) {
                int[] adj = BOX_EDGE_FACES[ei];
                if (!faceVisible[adj[0]] && !faceVisible[adj[1]]) {
                    continue;
                }
            }
            int a = BOX_EDGES[ei][0];
            int b = BOX_EDGES[ei][1];
            double ax = cx[a], ay = cy[a], az = cz[a];
            double bx = cx[b], by = cy[b], bz = cz[b];
            if (az < near && bz < near) continue;

            if (az < near) {
                double t = (near - az) / (bz - az);
                ax += (bx - ax) * t;
                ay += (by - ay) * t;
                az = near;
            } else if (bz < near) {
                double t = (near - bz) / (az - bz);
                bx += (ax - bx) * t;
                by += (ay - by) * t;
                bz = near;
            }

            int x0 = (int) Math.round(halfW + (ax / az) * focal);
            int y0 = (int) Math.round(halfH - (ay / az) * focal);
            int x1 = (int) Math.round(halfW + (bx / bz) * focal);
            int y1 = (int) Math.round(halfH - (by / bz) * focal);

            if ((x0 < -40 && x1 < -40) || (x0 > screenW + 40 && x1 > screenW + 40)
                    || (y0 < -40 && y1 < -40) || (y0 > screenH + 40 && y1 > screenH + 40)) {
                continue;
            }
            projected[edgeCount++] = new int[]{x0, y0, x1, y1};
        }

        boolean lowFx = registry.isEnabled("particle-culler");
        // Layer 1: crisp dark outer contrast shadow (skipped when No Lag FX is active)
        if (!lowFx) {
            for (int i = 0; i < edgeCount; i++) {
                int[] s = projected[i];
                drawCrispLine(g, s[0], s[1], s[2], s[3], thickness + 2, shadowArgb);
            }
        }
        // Layer 2: vivid neon main border
        for (int i = 0; i < edgeCount; i++) {
            int[] s = projected[i];
            drawCrispLine(g, s[0], s[1], s[2], s[3], thickness, mainArgb);
        }
        // Layer 3: razor-sharp bright inner core highlight
        if (!lowFx && thickness >= 2) {
            for (int i = 0; i < edgeCount; i++) {
                int[] s = projected[i];
                drawCrispLine(g, s[0], s[1], s[2], s[3], 1, coreArgb);
            }
        }
    }

    /**
     * Gap-free continuous Bresenham line rasterizer with run-merged spans for fast,
     * razor-sharp lines at every screen size (never dotted or dashed).
     */
    private void drawCrispLine(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int thick, int argb) {
        int half = thick / 2;
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        if (dx + dy > 2800) {
            return;
        }
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;

        int x = x0;
        int y = y0;
        boolean horizMajor = dx >= dy;
        int runStartX = x;
        int runStartY = y;
        int lastX = x;
        int lastY = y;

        while (true) {
            if (x == x1 && y == y1) {
                flushSpan(g, runStartX, runStartY, x, y, half, thick, argb);
                break;
            }
            int e2 = 2 * err;
            int nextX = x;
            int nextY = y;
            if (e2 > -dy) {
                err -= dy;
                nextX += sx;
            }
            if (e2 < dx) {
                err += dx;
                nextY += sy;
            }

            boolean sameRun = horizMajor ? (nextY == runStartY) : (nextX == runStartX);
            if (!sameRun) {
                flushSpan(g, runStartX, runStartY, lastX, lastY, half, thick, argb);
                runStartX = nextX;
                runStartY = nextY;
            }
            x = nextX;
            y = nextY;
            lastX = x;
            lastY = y;
        }
    }

    private void flushSpan(GuiGraphicsExtractor g, int ax, int ay, int bx, int by, int half, int thick, int argb) {
        int minX = Math.min(ax, bx) - half;
        int minY = Math.min(ay, by) - half;
        int maxX = Math.max(ax, bx) - half + thick;
        int maxY = Math.max(ay, by) - half + thick;
        g.fill(minX, minY, maxX, maxY, argb);
    }

    /**
     * Smooth feathered velocity & radial motion blur lens backed by a live DynamicTexture
     * (128x72). Eliminates boxy flat g.fill stripes completely while staying Sodium/Iris safe.
     */
    private void renderMotionBlur(
            GuiGraphicsExtractor g,
            Minecraft mc,
            int screenW,
            int screenH,
            float camYaw,
            float camPitch
    ) {
        if (!hasPrevCam) {
            prevCamYaw = camYaw;
            prevCamPitch = camPitch;
            hasPrevCam = true;
            return;
        }

        float dYaw = wrapDegrees(camYaw - prevCamYaw);
        float dPitch = camPitch - prevCamPitch;
        prevCamYaw = camYaw;
        prevCamPitch = camPitch;

        KriticModule mb = registry.get("motion-blur");
        float strengthPct = mb != null ? Math.max(10f, Math.min(90f, mb.getInt("strength", 45))) : 45f;
        float boostPct = mb != null ? Math.max(0f, Math.min(100f, mb.getInt("directionBoost", 55))) : 55f;
        boolean speedBlur = mb == null || mb.getBool("speedBlur", true);
        boolean radialMode = mb == null || mb.getBool("zoomStyle", true);

        float strength = strengthPct / 90f;
        float trailDecay = 0.72f + (boostPct / 100f) * 0.16f; // 0.72 .. 0.88 buttery trail

        smoothVelYaw = smoothVelYaw * trailDecay + Math.max(-42f, Math.min(42f, dYaw)) * (1f - trailDecay + 0.18f);
        smoothVelPitch = smoothVelPitch * trailDecay + Math.max(-28f, Math.min(28f, dPitch)) * (1f - trailDecay + 0.18f);

        float turnMag = (float) Math.hypot(smoothVelYaw, smoothVelPitch);
        double moveSpeed = mc.player != null ? mc.player.getDeltaMovement().horizontalDistance() * 20.0 : 0.0;
        float speedFactor = speedBlur ? (float) Math.max(0.0, Math.min(1.0, (moveSpeed - 4.0) / 5.5)) : 0f;

        if (turnMag < 0.06f && speedFactor < 0.06f) {
            return;
        }

        if (blurImage == null) {
            blurImage = new NativeImage(BLUR_W, BLUR_H, true);
            blurTexture = new DynamicTexture(() -> "kritic_motion_blur", blurImage);
            mc.getTextureManager().register(BLUR_TEX, blurTexture);
            blurRegistered = true;
        }

        // Turbo Optimizer adaptive throttle: reuse last blur frame briefly during FPS dips
        long nowMs = System.currentTimeMillis();
        long blurInterval = adaptiveIntervalMs(mc, 16L, 52L);
        if (nowMs - lastBlurUpdateMs < blurInterval && blurRegistered) {
            g.blit(RenderPipelines.GUI_TEXTURED, BLUR_TEX, 0, 0, 0f, 0f, screenW, screenH, BLUR_W, BLUR_H, BLUR_W, BLUR_H);
            return;
        }
        lastBlurUpdateMs = nowMs;

        float normYaw = Math.max(-1f, Math.min(1f, smoothVelYaw / 10f));
        float normPitch = Math.max(-1f, Math.min(1f, smoothVelPitch / 8f));
        float turnNorm = Math.min(1f, turnMag / 9f);
        float maxAlpha = (38f + 92f * strength);

        for (int py = 0; py < BLUR_H; py++) {
            float ny = (py / (float) (BLUR_H - 1)) * 2f - 1f; // -1 .. +1
            for (int px = 0; px < BLUR_W; px++) {
                float nx = (px / (float) (BLUR_W - 1)) * 2f - 1f; // -1 .. +1
                float dist = (float) Math.hypot(nx * 0.92f, ny);

                // Smooth radial feather keeps center crosshair crystal-clear
                float radialMask = radialMode
                        ? Math.max(0f, Math.min(1f, (dist - 0.28f) / 0.85f))
                        : Math.max(0f, Math.min(1f, (dist - 0.12f) / 1.0f));
                radialMask = radialMask * radialMask;

                // Directional edge smear aligned against camera turn
                float dirX = normYaw > 0 ? Math.max(0f, -nx * 0.5f + 0.5f) : Math.max(0f, nx * 0.5f + 0.5f);
                float dirY = normPitch > 0 ? Math.max(0f, -ny * 0.5f + 0.5f) : Math.max(0f, ny * 0.5f + 0.5f);
                float dirWeight = (Math.abs(normYaw) * dirX + Math.abs(normPitch) * dirY);

                // Subtle fine motion streak ripple along turn axis
                float streak = 1.0f;
                if (turnNorm > 0.12f) {
                    float wave = (float) Math.sin((ny * 14f + (py & 1) * 0.8f) * (1.0f + Math.abs(normYaw)));
                    streak = 0.82f + 0.28f * (wave * 0.5f + 0.5f);
                }

                float intensity = (radialMask * (turnNorm * 0.72f + speedFactor * 0.42f)
                        + dirWeight * radialMask * 0.65f) * streak;
                int a = Math.min(145, Math.max(0, Math.round(intensity * maxAlpha)));
                if (a <= 1) {
                    blurImage.setPixel(px, py, 0x00000000);
                } else {
                    // Cool silky cinema-blur tint (soft dark-slate outer vignette + crisp mist inner edge)
                    int r = Math.min(255, Math.round(148 + (1f - radialMask) * 65f));
                    int gr = Math.min(255, Math.round(163 + (1f - radialMask) * 58f));
                    int b = Math.min(255, Math.round(184 + (1f - radialMask) * 52f));
                    blurImage.setPixel(px, py, (a << 24) | (r << 16) | (gr << 8) | b);
                }
            }
        }

        blurTexture.upload();
        g.blit(RenderPipelines.GUI_TEXTURED, BLUR_TEX, 0, 0, 0f, 0f, screenW, screenH, BLUR_W, BLUR_H, BLUR_W, BLUR_H);
    }

    public void renderForEditor(GuiGraphicsExtractor graphics, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        renderAllModules(graphics, mc, screenWidth, screenHeight, mc.player.getYRot(), true);
    }

    private void renderAllModules(
            GuiGraphicsExtractor graphics,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            float camYaw,
            boolean editorMode
    ) {
        Font font = mc.font;
        lastBoxes.clear();

        KriticModule hudMod = registry.get("hud-suite");
        boolean hudOn = hudMod != null && hudMod.enabled;
        BlockPos pos = mc.player.blockPosition();

        // === TOP-LEFT EXACT STACK ===
        if (hudOn && hudMod.getBool("showFps", true)) {
            int fpsVal = editorMode ? Math.max(240, mc.getFps()) : mc.getFps();
            drawLabelPill(graphics, font, ID_FPS, "FPS", 0.008f, 0.012f, "FPS: " + fpsVal, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (hudOn && hudMod.getBool("showCps", true)) {
            String txt = editorMode ? "CPS: 12 | 9" : ("CPS: " + leftClicks.size() + " | " + rightClicks.size());
            drawLabelPill(graphics, font, ID_CPS, "CPS", 0.008f, 0.068f, txt, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (hudOn && hudMod.getBool("showCoords", true)) {
            String coords = "XYZ: " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
            drawLabelPill(graphics, font, ID_COORDS, "XYZ", 0.008f, 0.124f, coords, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (hudOn && hudMod.getBool("showFacing", true)) {
            float normYaw = ((camYaw % 360f) + 360f) % 360f;
            String facing = facingLabel(normYaw) + " " + Math.round(normYaw) + "°";
            drawLabelPill(graphics, font, ID_FACING, "Facing", 0.008f, 0.180f, "Facing: " + facing, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (hudOn && hudMod.getBool("showBiome", true)) {
            String biomeName = readBiomeName(mc, pos);
            drawLabelPill(graphics, font, ID_BIOME, "Biome", 0.008f, 0.236f, "Biome: " + biomeName, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("direction-hud")) {
            renderDirectionCompass(graphics, font, camYaw, screenWidth, screenHeight);
        }

        // === TOP-RIGHT CLUSTER ===
        if (registry.isEnabled("minimap")) {
            renderMinimap(graphics, font, mc, pos, camYaw, screenWidth, screenHeight, editorMode);
        }

        if (registry.isEnabled("potion-effects")) {
            renderPotionEffects(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        if (hudOn && hudMod.getBool("showHeldItem", true)) {
            renderHeldItemPill(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        if (hudOn && hudMod.getBool("showKeystrokes", true)) {
            renderKeystrokes(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        if (registry.isEnabled("armor-status")) {
            renderArmorStatus(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // === OPTIONAL EXTRA MODULES ===
        if (hudOn && hudMod.getBool("showPing", false)) {
            String txt = (editorMode ? 18 : resolvePing(mc)) + " ms";
            drawLabelPill(graphics, font, ID_PING, "Ping", 0.008f, 0.355f, txt, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("toggle-sprint")) {
            KriticModule ts = registry.get("toggle-sprint");
            boolean show = ts != null && ts.getBool("showStatus", false) && (editorMode || mc.player.isSprinting());
            if (show) {
                drawLabelPill(graphics, font, ID_SPRINT, "Sprint", 0.008f, 0.41f, "Sprinting (Toggled)", config.accentArgb(), screenWidth, screenHeight);
            }
        }

        if (registry.isEnabled("combo-counter") && (editorMode || comboCount > 0)) {
            String reachStr = editorMode
                    ? "4 Combo · 2.84b"
                    : String.format(Locale.US, "%d Combo · %.2fb", comboCount, lastReachBlocks);
            drawLabelPill(graphics, font, ID_COMBO, "Combo", 0.008f, 0.465f, reachStr, GOOD_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("clock-hud")) {
            KriticModule clockMod = registry.get("clock-hud");
            boolean use24h = clockMod != null && clockMod.getBool("use24Hour", false);
            boolean showSession = clockMod == null || clockMod.getBool("showSession", true);
            String timeStr = LocalTime.now().format(use24h ? CLOCK_24H : CLOCK_12H);
            String display = timeStr;
            if (showSession) {
                long totalSec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
                long mins = totalSec / 60L;
                long secs = totalSec % 60L;
                long hrs = mins / 60L;
                String sessionStr = hrs > 0
                        ? String.format(Locale.US, "%d:%02d:%02d", hrs, mins % 60L, secs)
                        : String.format(Locale.US, "%d:%02d", mins, secs);
                display = timeStr + " · " + sessionStr;
            }
            drawLabelPill(graphics, font, ID_CLOCK, "Clock", 0.008f, 0.92f, display, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("ram-hud")) {
            KriticModule ramMod = registry.get("ram-hud");
            boolean showPct = ramMod == null || ramMod.getBool("showPercent", true);
            Runtime rt = Runtime.getRuntime();
            long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
            long maxMb = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
            int pct = (int) Math.min(100L, Math.round((usedMb * 100.0) / maxMb));
            String txt = showPct
                    ? "RAM: " + usedMb + "/" + maxMb + " MB (" + pct + "%)"
                    : "RAM: " + usedMb + " / " + maxMb + " MB";
            int col = pct >= 85 ? DANGER_COLOR : (pct >= 70 ? WARN_COLOR : TEXT_COLOR);
            drawLabelPill(graphics, font, ID_RAM, "RAM", 0.008f, 0.52f, txt, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("biome-hud")) {
            String biomeName = readBiomeName(mc, pos);
            drawLabelPill(graphics, font, ID_BIOME + "-extra", "Biome2", 0.008f, 0.575f, "Biome: " + biomeName, TEAL_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("server-ip-hud")) {
            ServerData server = mc.getCurrentServer();
            String addr = server != null ? server.ip : "Singleplayer";
            drawLabelPill(graphics, font, ID_SERVER_IP, "Server", 0.008f, 0.63f, addr, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("day-counter")) {
            long day = mc.level != null ? (Math.max(0L, mc.level.getOverworldClockTime()) / 24000L + 1L) : 1L;
            drawLabelPill(graphics, font, ID_DAY, "Day", 0.008f, 0.685f, "Day " + day, WARN_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("totem-counter")) {
            KriticModule tm = registry.get("totem-counter");
            boolean showBg = tm != null && tm.getBool("showBg", false);
            int count = editorMode ? 9 : countInventoryItem(mc, Items.TOTEM_OF_UNDYING);
            if (count > 0 || editorMode) {
                drawBigItemCounter(graphics, font, ID_TOTEMS, "Totems", 0.015f, 0.72f,
                        new ItemStack(Items.TOTEM_OF_UNDYING), count, showBg, 1.55f, screenWidth, screenHeight);
            }
        }

        if (registry.isEnabled("pearl-counter")) {
            KriticModule pm = registry.get("pearl-counter");
            boolean showBg = pm != null && pm.getBool("showBg", false);
            int count = editorMode ? 16 : countInventoryItem(mc, Items.ENDER_PEARL);
            if (count > 0 || editorMode) {
                drawBigItemCounter(graphics, font, ID_PEARLS, "Pearls", 0.068f, 0.72f,
                        new ItemStack(Items.ENDER_PEARL), count, showBg, 1.55f, screenWidth, screenHeight);
            }
        }

        if (registry.isEnabled("speed-hud")) {
            double speed = editorMode ? 5.61 : mc.player.getDeltaMovement().horizontalDistance() * 20.0;
            String txt = String.format(Locale.US, "%.2f b/s", speed);
            drawLabelPill(graphics, font, ID_SPEED, "Speed", 0.008f, 0.85f, txt, GOOD_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("entity-counter")) {
            int count = 0;
            if (mc.level != null) {
                count = mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(64.0)).size();
            }
            if (editorMode && count == 0) count = 24;
            drawLabelPill(graphics, font, ID_ENTITIES, "Entities", 0.16f, 0.012f, "Entities: " + count, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("frame-time-hud")) {
            String txt = String.format(Locale.US, "%.1f ms", editorMode ? 4.2 : smoothedFrameMs);
            int col = smoothedFrameMs > 16.6 ? WARN_COLOR : GOOD_COLOR;
            drawLabelPill(graphics, font, ID_FRAMETIME, "FrameTime", 0.16f, 0.068f, txt, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("saturation-hud")) {
            int food = mc.player.getFoodData().getFoodLevel();
            float sat = mc.player.getFoodData().getSaturationLevel();
            String txt = String.format(Locale.US, "Food: %d · Sat: %.1f", food, sat);
            drawLabelPill(graphics, font, ID_SATURATION, "Food/Sat", 0.16f, 0.124f, txt, WARN_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("light-level-hud")) {
            int light = mc.level != null ? mc.level.getMaxLocalRawBrightness(pos) : 15;
            int col = light == 0 ? DANGER_COLOR : (light < 8 ? WARN_COLOR : GOOD_COLOR);
            String warn = light == 0 ? " (Spawn!)" : "";
            drawLabelPill(graphics, font, ID_LIGHT, "Light", 0.16f, 0.180f, "Light: " + light + warn, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("target-hud")) {
            if (mc.crosshairPickEntity instanceof LivingEntity living) {
                String name = living.getDisplayName().getString();
                int hp = Math.round(Math.max(0f, living.getHealth()));
                int maxHp = Math.max(1, Math.round(living.getMaxHealth()));
                float ratio = Math.max(0f, Math.min(1f, hp / (float) maxHp));
                int col = ratio < 0.3f ? DANGER_COLOR : (ratio < 0.65f ? WARN_COLOR : GOOD_COLOR);
                drawLabelPill(graphics, font, ID_TARGET, "Target", 0.42f, 0.62f, name + " · " + hp + "/" + maxHp + " HP", col, screenWidth, screenHeight);
            } else if (editorMode) {
                drawLabelPill(graphics, font, ID_TARGET, "Target", 0.42f, 0.62f, "Zombie · 14/20 HP", GOOD_COLOR, screenWidth, screenHeight);
            }
        }

        // === PVP & UTILITY ===
        if (registry.isEnabled("player-radar")) {
            renderPlayerRadar(graphics, font, mc, camYaw, screenWidth, screenHeight, editorMode);
        }

        if (registry.isEnabled("gapple-counter")) {
            renderGappleCounter(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }
    }



    private void renderPlayerRadar(
            GuiGraphicsExtractor g, Font font, Minecraft mc, float camYaw, int screenW, int screenH, boolean editorMode
    ) {
        KriticModule mod = registry.get("player-radar");
        int range = mod != null ? Math.max(32, Math.min(160, mod.getInt("range", 96))) : 96;
        List<String> lines = new ArrayList<>();
        if (mc.level != null) {
            AABB scan = mc.player.getBoundingBox().inflate(range);
            for (Entity e : mc.level.getEntities(mc.player, scan, ent -> ent instanceof Player && ent != mc.player)) {
                if (lines.size() >= 5) break;
                double dx = e.getX() - mc.player.getX();
                double dz = e.getZ() - mc.player.getZ();
                int dist = (int) Math.round(Math.hypot(dx, dz));
                double angle = Math.toDegrees(Math.atan2(-dx, dz));
                float rel = wrapDegrees((float) angle - camYaw);
                String arrow = dirArrow(rel);
                lines.add(arrow + " " + e.getDisplayName().getString() + " · " + dist + "m");
            }
        }
        if (lines.isEmpty()) {
            if (!editorMode) return;
            lines.add("↑ Steve · 18m");
            lines.add("↗ Alex · 42m");
        }
        int maxW = 0;
        for (String l : lines) maxW = Math.max(maxW, font.width(l));
        float bw = maxW + 14;
        float bh = lines.size() * 10 + 16;
        HudBox box = placeBox(ID_PLAYERS, "Players", 0.16f, 0.24f, bw, bh, screenW, screenH);
        g.pose().pushMatrix();
        g.pose().translate(box.x, box.y);
        g.pose().scale(box.scale, box.scale);
        drawStyledBox(g, 0, 0, (int) bw, (int) bh, PILL_BG, PILL_BORDER);
        g.text(font, "NEARBY", 6, 3, config.accentArgb(), true);
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), 6, 13 + i * 10, TEXT_COLOR, true);
        }
        g.pose().popMatrix();
    }

    private String dirArrow(float relYaw) {
        if (relYaw >= -22.5f && relYaw < 22.5f) return "↑";
        if (relYaw >= 22.5f && relYaw < 67.5f) return "↗";
        if (relYaw >= 67.5f && relYaw < 112.5f) return "→";
        if (relYaw >= 112.5f && relYaw < 157.5f) return "↘";
        if (relYaw <= -22.5f && relYaw > -67.5f) return "↖";
        if (relYaw <= -67.5f && relYaw > -112.5f) return "←";
        if (relYaw <= -112.5f && relYaw > -157.5f) return "↙";
        return "↓";
    }

    /**
     * Floating big item icon with bold white count overlaid bottom-right
     * matching the user's Golden Apple (64) and Totem (9) screenshots.
     */
    private void drawBigItemCounter(
            GuiGraphicsExtractor g, Font font, String id, String label,
            float defXPct, float defYPct, ItemStack stack, int count,
            boolean showBg, float iconScale, int screenW, int screenH
    ) {
        float pad = showBg ? 4f : 1f;
        float size = 16f * iconScale;
        float bw = size + pad * 2f + 4f;
        float bh = size + pad * 2f;
        HudBox box = placeBox(id, label, defXPct, defYPct, bw, bh, screenW, screenH);
        g.pose().pushMatrix();
        g.pose().translate(box.x, box.y);
        g.pose().scale(box.scale, box.scale);

        if (showBg) {
            drawStyledBox(g, 0, 0, (int) bw, (int) bh, PILL_BG, PILL_BORDER);
        }

        // Scaled crisp Minecraft item sprite
        g.pose().pushMatrix();
        g.pose().translate(pad, pad);
        g.pose().scale(iconScale, iconScale);
        g.item(stack, 0, 0);
        g.pose().popMatrix();

        // Bold crisp white count overlaid at bottom-right with dark drop shadow
        String num = String.valueOf(count);
        int tx = Math.round(bw - font.width(num) - (showBg ? 3 : 0));
        int ty = Math.round(bh - font.lineHeight - (showBg ? 1 : 0));
        g.text(font, num, tx, ty, count == 0 ? DANGER_COLOR : 0xFFFFFFFF, true);

        g.pose().popMatrix();
    }

    private void renderGappleCounter(GuiGraphicsExtractor g, Font font, Minecraft mc, int screenW, int screenH, boolean editorMode) {
        KriticModule mod = registry.get("gapple-counter");
        boolean showGod = mod == null || mod.getBool("showEnchanted", true);
        boolean showBg = mod != null && mod.getBool("showBg", false);
        int regular = editorMode ? 64 : countInventoryItem(mc, Items.GOLDEN_APPLE);
        int god = editorMode ? 2 : countInventoryItem(mc, Items.ENCHANTED_GOLDEN_APPLE);

        boolean dual = showGod && god > 0;
        float iconScale = 1.6f;
        float iconPx = 16f * iconScale;
        float pad = showBg ? 4f : 1f;
        float gap = 5f;
        float bw = pad * 2f + iconPx + (dual ? gap + iconPx : 0f) + 4f;
        float bh = pad * 2f + iconPx;

        HudBox box = placeBox(ID_GAPPLES, "Gapples", 0.12f, 0.72f, bw, bh, screenW, screenH);
        g.pose().pushMatrix();
        g.pose().translate(box.x, box.y);
        g.pose().scale(box.scale, box.scale);

        if (showBg) {
            drawStyledBox(g, 0, 0, (int) bw, (int) bh, PILL_BG, PILL_BORDER);
        }

        // Golden Apple icon + bold count
        g.pose().pushMatrix();
        g.pose().translate(pad, pad);
        g.pose().scale(iconScale, iconScale);
        g.item(new ItemStack(Items.GOLDEN_APPLE), 0, 0);
        g.pose().popMatrix();
        String regStr = String.valueOf(regular);
        g.text(font, regStr, Math.round(pad + iconPx + 3 - font.width(regStr)), Math.round(bh - font.lineHeight), regular == 0 ? DANGER_COLOR : 0xFFFFFFFF, true);

        // Optional Enchanted Golden Apple icon beside it
        if (dual) {
            float gx = pad + iconPx + gap;
            g.pose().pushMatrix();
            g.pose().translate(gx, pad);
            g.pose().scale(iconScale, iconScale);
            g.item(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), 0, 0);
            g.pose().popMatrix();
            String godStr = String.valueOf(god);
            g.text(font, godStr, Math.round(gx + iconPx + 3 - font.width(godStr)), Math.round(bh - font.lineHeight), 0xFFFDE047, true);
        }

        g.pose().popMatrix();
    }

    private long adaptiveIntervalMs(Minecraft mc, long fastMs, long slowMs) {
        KriticModule opt = registry.get("fast-math-hud");
        if (opt == null || !opt.enabled || !opt.getBool("smartMapTick", true)) {
            return fastMs;
        }
        int fps = mc.getFps();
        if (fps > 0 && fps < 45) return slowMs * 2L;
        if (fps > 0 && fps < 90) return slowMs;
        return fastMs;
    }

    private String readBiomeName(Minecraft mc, BlockPos pos) {
        if (mc.level == null) return "Plains";
        Holder<Biome> holder = mc.level.getBiome(pos);
        Optional<ResourceKey<Biome>> key = holder.unwrapKey();
        if (key.isPresent()) {
            return formatIdentifierName(key.get().identifier().getPath());
        }
        return "Plains";
    }

    private String facingLabel(float normYaw) {
        int sector = Math.round(normYaw / 45f) % 8;
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        return dirs[sector];
    }

    /**
     * High-detail Xaero-style Minimap backed by a 64x64 DynamicTexture.
     * Supports Square or Circle shape, N/E/S/W border markers, live entity dots,
     * waypoint pins, and full X, Y, Z coordinates below.
     */
    private void renderMinimap(
            GuiGraphicsExtractor g,
            Font font,
            Minecraft mc,
            BlockPos playerPos,
            float camYaw,
            int screenW,
            int screenH,
            boolean editorMode
    ) {
        KriticModule mod = registry.get("minimap");
        boolean circle = mod != null && mod.getBool("circleShape", false);
        boolean showCoords = mod == null || mod.getBool("showCoords", true);
        boolean showNorth = mod == null || mod.getBool("showNorth", true);
        boolean showEntities = mod == null || mod.getBool("showEntities", true);
        boolean showWaypoints = mod == null || mod.getBool("showWaypoints", true);
        int mapPx = mod != null ? Math.max(68, Math.min(132, mod.getInt("mapSize", 92))) : 92;
        int zoom = mod != null ? Math.max(1, Math.min(4, mod.getInt("zoom", 2))) : 2;

        float totalH = mapPx + (showCoords ? 12 : 0) + 4;
        float defX = Math.max(0.5f, (screenW - mapPx - 8) / (float) Math.max(1, screenW));
        HudBox box = placeBox(ID_MINIMAP, "Minimap", defX, 0.014f, mapPx + 4, totalH, screenW, screenH);

        updateMinimapCache(mc, playerPos.getX(), playerPos.getZ(), zoom, circle, editorMode);

        g.pose().pushMatrix();
        g.pose().translate(box.x + 2, box.y + 2);
        g.pose().scale(box.scale, box.scale);

        int half = mapPx / 2;
        if (!circle) {
            // Crisp Xaero-style metallic double border frame
            g.fill(-2, -2, mapPx + 2, mapPx + 2, 0xEE181B20);
            g.fill(-1, -1, mapPx + 1, mapPx + 1, 0xFF8C96A5);
            g.fill(0, 0, mapPx, mapPx, 0xFF21262D);
        }

        // Blit crisp 64x64 surface terrain texture (alpha-masked cleanly when circle == true!)
        if (mapRegistered && mapTexture != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, MINIMAP_TEX, 0, 0, 0f, 0f, mapPx, mapPx, MAP_GRID, MAP_GRID, MAP_GRID, MAP_GRID);
        }

        double worldRadius = (MAP_GRID / 2.0) * zoom;

        // Live nearby entity dots (red = hostile, cyan = player, yellow = passive)
        if (showEntities && mc.level != null) {
            AABB range = new AABB(
                    playerPos.getX() - worldRadius, playerPos.getY() - 32, playerPos.getZ() - worldRadius,
                    playerPos.getX() + worldRadius, playerPos.getY() + 32, playerPos.getZ() + worldRadius
            );
            for (Entity e : mc.level.getEntities(mc.player, range)) {
                if (!(e instanceof LivingEntity)) continue;
                double dx = (e.getX() - playerPos.getX()) / worldRadius;
                double dz = (e.getZ() - playerPos.getZ()) / worldRadius;
                if (circle) {
                    if (dx * dx + dz * dz > 0.88 * 0.88) continue;
                } else {
                    if (Math.abs(dx) > 0.94 || Math.abs(dz) > 0.94) continue;
                }
                int ex = half + (int) Math.round(dx * half);
                int ey = half + (int) Math.round(dz * half);
                int dotCol;
                if (e instanceof Player) {
                    dotCol = 0xFF38BDF8; // Bright cyan player dot
                } else if (e.getType().getCategory() == MobCategory.MONSTER) {
                    dotCol = 0xFFEF4444; // Red hostile mob dot
                } else {
                    dotCol = 0xFFFACC15; // Gold passive mob dot
                }
                g.fill(ex - 2, ey - 2, ex + 2, ey + 2, 0xCC0A0D12);
                g.fill(ex - 1, ey - 1, ex + 1, ey + 1, dotCol);
            }
        }

        // Marked Waypoint pins on the minimap (clamped to rim when outside zoom range!)
        if (showWaypoints && mc.level != null) {
            String serverKey = KriticConfig.currentServerKey(mc);
            String dim = mc.level.dimension().identifier().toString();
            for (KriticConfig.Waypoint wp : config.waypoints) {
                if (!wp.enabled || !wp.matchesServer(serverKey) || !dim.equals(wp.dimension)) continue;
                double dx = (wp.x - playerPos.getX()) / worldRadius;
                double dz = (wp.z - playerPos.getZ()) / worldRadius;
                if (circle) {
                    double d = Math.hypot(dx, dz);
                    if (d > 0.88) {
                        dx = dx / d * 0.88;
                        dz = dz / d * 0.88;
                    }
                } else {
                    dx = Math.max(-0.92, Math.min(0.92, dx));
                    dz = Math.max(-0.92, Math.min(0.92, dz));
                }
                int px = half + (int) Math.round(dx * half);
                int py = half + (int) Math.round(dz * half);
                drawDiamondPin(g, px, py, wp.argbColor());
            }
        }

        // Crisp red directional player arrow at center (matching Xaero's circle icon!)
        double rad = Math.toRadians(camYaw);
        double fx = -Math.sin(rad);
        double fz = Math.cos(rad);
        double rx = -fz;
        double rz = fx;
        int tipX = half + (int) Math.round(fx * 5.0);
        int tipY = half + (int) Math.round(fz * 5.0);
        int leftX = half + (int) Math.round(-fx * 3.0 + rx * 3.0);
        int leftY = half + (int) Math.round(-fz * 3.0 + rz * 3.0);
        int rightX = half + (int) Math.round(-fx * 3.0 - rx * 3.0);
        int rightY = half + (int) Math.round(-fz * 3.0 - rz * 3.0);
        g.fill(half - 2, half - 2, half + 2, half + 2, 0xCC0A0D12);
        g.fill(half - 1, half - 1, half + 2, half + 2, 0xFFEF4444);
        g.fill(tipX - 1, tipY - 1, tipX + 2, tipY + 2, 0xFFDC2626);
        g.fill(leftX - 1, leftY - 1, leftX + 1, leftY + 1, 0xFFFFFFFF);
        g.fill(rightX - 1, rightY - 1, rightX + 1, rightY + 1, 0xFFFFFFFF);

        // N / E / S / W border markers (matching Xaero's!)
        if (showNorth) {
            g.text(font, "N", half - font.width("N") / 2, -4, 0xFFFFFFFF, true);
            g.text(font, "S", half - font.width("S") / 2, mapPx - 5, 0xFFE2E8F0, true);
            g.text(font, "W", -3, half - 4, 0xFFE2E8F0, true);
            g.text(font, "E", mapPx - 2, half - 4, 0xFFE2E8F0, true);
        }

        // Full X, Y, Z coordinates directly below map
        if (showCoords) {
            String coordStr = playerPos.getX() + ", " + playerPos.getY() + ", " + playerPos.getZ();
            g.text(font, coordStr, half - font.width(coordStr) / 2, mapPx + 4, 0xFFFFFFFF, true);
        }

        g.pose().popMatrix();
    }

    private void updateMinimapCache(Minecraft mc, int centerX, int centerZ, int step, boolean circleMask, boolean editorMode) {
        long now = System.currentTimeMillis();
        long mapInterval = adaptiveIntervalMs(mc, 160L, 420L);
        boolean terrainDirty = (now - lastMapUpdateMs >= mapInterval)
                || centerX != lastMapCenterX
                || centerZ != lastMapCenterZ
                || step != lastMapZoom;

        if (!terrainDirty && circleMask == lastCircleMask && mapRegistered) {
            return;
        }

        if (mapImage == null) {
            mapImage = new NativeImage(MAP_GRID, MAP_GRID, true);
            mapTexture = new DynamicTexture(() -> "kritic_minimap", mapImage);
            mc.getTextureManager().register(MINIMAP_TEX, mapTexture);
            mapRegistered = true;
        }

        if (terrainDirty) {
            lastMapUpdateMs = now;
            lastMapCenterX = centerX;
            lastMapCenterZ = centerZ;
            lastMapZoom = step;

            if (mc.level == null) {
                for (int i = 0; i < rawMapColors.length; i++) {
                    rawMapColors[i] = 0xFF4F8232;
                }
            } else {
                int half = MAP_GRID / 2;
                int[] heights = new int[MAP_GRID * MAP_GRID];

                for (int gz = 0; gz < MAP_GRID; gz++) {
                    int wz = centerZ + (gz - half) * step;
                    for (int gx = 0; gx < MAP_GRID; gx++) {
                        int wx = centerX + (gx - half) * step;
                        int idx = gz * MAP_GRID + gx;

                        if (!mc.level.hasChunk(wx >> 4, wz >> 4)) {
                            rawMapColors[idx] = editorMode ? ((gx + gz) % 4 == 0 ? 0xFF69A443 : 0xFF538633) : 0xFF2B3440;
                            heights[idx] = 64;
                            continue;
                        }

                        int topY = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz);
                        int sampleY = Math.max(-64, topY - 1);
                        heights[idx] = sampleY;

                        mapProbePos.set(wx, sampleY, wz);
                        BlockState state = mc.level.getBlockState(mapProbePos);
                        MapColor mcCol = state.getMapColor(mc.level, mapProbePos);
                        int rgb = (mcCol != null && mcCol.col != 0) ? mcCol.col : 0x5C9638;

                        // Vivid brightness + stronger topographic shading for instant readability!
                        float shade = 1.14f;
                        if (gz > 0) {
                            int diff = sampleY - heights[(gz - 1) * MAP_GRID + gx];
                            if (diff >= 2) shade = 1.32f;
                            else if (diff == 1) shade = 1.24f;
                            else if (diff == -1) shade = 0.96f;
                            else if (diff <= -2) shade = 0.80f;
                        }

                        int r = Math.min(255, Math.max(0, Math.round(((rgb >> 16) & 0xFF) * shade)));
                        int g = Math.min(255, Math.max(0, Math.round(((rgb >> 8) & 0xFF) * shade)));
                        int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * shade)));
                        rawMapColors[idx] = 0xFF000000 | (r << 16) | (g << 8) | b;
                    }
                }
            }
        }

        // Apply Square or true Circle alpha-mask + crisp sleek border ring into NativeImage
        lastCircleMask = circleMask;
        float center = (MAP_GRID - 1) * 0.5f;
        float maxR = MAP_GRID * 0.5f;

        for (int gz = 0; gz < MAP_GRID; gz++) {
            for (int gx = 0; gx < MAP_GRID; gx++) {
                int argb = rawMapColors[gz * MAP_GRID + gx];
                if (circleMask) {
                    float dx = gx - center;
                    float dy = gz - center;
                    float d = (float) Math.hypot(dx, dy);
                    if (d > maxR) {
                        argb = 0x00000000; // Transparent outside circle
                    } else if (d > maxR - 1.3f) {
                        argb = 0xFF181B20; // Outer dark outline
                    } else if (d > maxR - 2.4f) {
                        argb = 0xFF8C96A5; // Sleek metallic ring
                    }
                }
                mapImage.setPixel(gx, gz, argb);
            }
        }
        mapTexture.upload();
    }

    private void renderDirectionCompass(GuiGraphicsExtractor graphics, Font font, float yawDeg, int screenWidth, int screenHeight) {
        KriticModule mod = registry.get("direction-hud");
        boolean showDeg = mod != null && mod.getBool("showDegrees", false);

        float barW = 136f;
        float barH = showDeg ? 24f : 14f;
        HudBox box = placeBox(ID_COMPASS, "Compass", 0.008f, 0.292f, barW, barH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int iw = (int) barW;
        drawStyledBox(graphics, 0, 0, iw, 13, PILL_BG, PILL_BORDER);

        float normalized = ((yawDeg % 360f) + 360f) % 360f;
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int i = 0; i < dirs.length; i++) {
            float dirYaw = i * 45f;
            float diff = wrapDegrees(dirYaw - normalized);
            if (Math.abs(diff) <= 95f) {
                int x = iw / 2 + Math.round((diff / 95f) * (iw / 2f - 10));
                String lbl = dirs[i];
                int col = lbl.equals("N") ? 0xFFFCA5A5 : TEXT_COLOR;
                graphics.text(font, lbl, x - font.width(lbl) / 2, 3, col, true);
            }
        }

        graphics.fill(iw / 2, 0, iw / 2 + 1, 2, TEXT_COLOR);

        if (showDeg) {
            String degText = Math.round(normalized) + "°";
            graphics.text(font, degText, iw / 2 - font.width(degText) / 2, 15, MUTED_COLOR, true);
        }
        graphics.pose().popMatrix();
    }

    private void renderPotionEffects(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
        KriticModule mod = registry.get("potion-effects");
        boolean showNames = mod != null && mod.getBool("showNames", false);
        boolean showBar = mod == null || mod.getBool("showBar", true);
        boolean compact = mod != null && mod.getBool("compact", false);
        KriticModule mapMod = registry.get("minimap");
        int mapSize = registry.isEnabled("minimap") && mapMod != null ? mapMod.getInt("mapSize", 92) : 0;

        record EffRow(String spritePath, String label, String time, float ratio, boolean harmful, boolean low) {}
        List<EffRow> rows = new ArrayList<>();

        if (effects.isEmpty()) {
            if (!editorMode) {
                maxEffectDurations.clear();
                return;
            }
            rows.add(new EffRow("speed", compact ? "Speed" : "Speed II", "1:04", 0.72f, false, false));
            rows.add(new EffRow("strength", "Strength", "5:21", 0.65f, false, false));
            rows.add(new EffRow("fire_resistance", compact ? "FireRes" : "Fire Resistance", "1:47", 0.58f, false, false));
            rows.add(new EffRow("poison", "Poison", "7s", 0.16f, true, true));
        } else {
            for (MobEffectInstance effect : effects) {
                Optional<ResourceKey<MobEffect>> key = effect.getEffect().unwrapKey();
                String effPath = key.map(k -> k.identifier().getPath()).orElse("speed");
                int durTicks = effect.isInfiniteDuration() ? -1 : Math.max(0, effect.getDuration());
                int totalSec = durTicks < 0 ? 0 : durTicks / 20;

                float ratio = 1.0f;
                if (durTicks >= 0) {
                    int prevMax = maxEffectDurations.getOrDefault(effPath, durTicks);
                    if (durTicks > prevMax) {
                        prevMax = durTicks;
                    }
                    maxEffectDurations.put(effPath, Math.max(1, prevMax));
                    ratio = Math.max(0f, Math.min(1f, durTicks / (float) Math.max(1, prevMax)));
                }

                String time = effect.isInfiniteDuration()
                        ? "∞"
                        : (totalSec < 60 ? totalSec + "s" : String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60));
                String base = effect.getEffect().value().getDisplayName().getString();
                int amp = effect.getAmplifier();
                String nm = compact
                        ? (base.length() > 8 ? base.substring(0, 8) : base)
                        : base + (amp > 0 ? " " + roman(amp + 1) : "");
                boolean harmful = !effect.getEffect().value().isBeneficial();
                boolean low = durTicks >= 0 && totalSec <= 10;
                rows.add(new EffRow(effPath, nm, time, ratio, harmful, low));
            }
        }

        int barW = showNames ? 78 : 34;
        int rowH = showNames ? (showBar ? 24 : 20) : (showBar ? 22 : 18);
        int textMaxW = barW;
        for (EffRow r : rows) {
            int w = showNames ? Math.max(font.width(r.label), font.width(r.time)) : font.width(r.time);
            if (w > textMaxW) textMaxW = w;
        }
        float boxW = 20 + textMaxW + 6;
        float boxH = rows.size() * rowH + 2;
        float defX = Math.max(0.45f, (screenWidth - mapSize - 18 - boxW) / Math.max(1f, screenWidth));
        HudBox box = placeBox(ID_POTIONS, "Potions", defX, 0.014f, boxW, boxH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int ry = 2;
        for (EffRow r : rows) {
            // Real Minecraft mob effect sprite icon from the GUI atlas
            Identifier spriteId = Identifier.withDefaultNamespace("mob_effect/" + r.spritePath);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, spriteId, 0, ry, 16, 16);

            int textX = 20;
            int timeCol = (r.low || r.harmful) ? DANGER_COLOR : 0xFFE2E8F0;
            int barCol = (r.low || r.harmful) ? 0xFFEF4444 : 0xFF4ADE80;

            if (showNames) {
                graphics.text(font, r.label, textX, ry - 1, TEXT_COLOR, true);
                graphics.text(font, r.time, textX, ry + 8, timeCol, true);
                if (showBar) {
                    int by = ry + 18;
                    graphics.fill(textX, by, textX + textMaxW, by + 3, 0xCC1B1E24);
                    graphics.fill(textX, by, textX + Math.round(textMaxW * r.ratio), by + 3, barCol);
                }
            } else {
                // Clean icon-only mode matching user's Speed II / Poison reference
                graphics.text(font, r.time, textX, ry + 3, timeCol, true);
                if (showBar) {
                    int by = ry + 14;
                    graphics.fill(textX, by, textX + textMaxW, by + 3, 0xCC1B1E24);
                    graphics.fill(textX, by, textX + Math.round(textMaxW * r.ratio), by + 3, barCol);
                }
            }
            ry += rowH;
        }
        graphics.pose().popMatrix();
    }

    private void renderHeldItemPill(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        ItemStack stack = mc.player.getMainHandItem();
        if (stack.isEmpty() && !editorMode) {
            return;
        }
        ItemStack drawStack = stack.isEmpty() ? new ItemStack(Items.DIAMOND_SWORD) : stack;
        int count = stack.isEmpty() ? 1 : stack.getCount();
        drawBigItemCounter(graphics, font, ID_HELD_ITEM, "HeldItem", 0.62f, 0.145f,
                drawStack, count, false, 1.55f, screenWidth, screenHeight);
    }

    private void renderKeystrokes(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        int keyS = 18;
        int gap = 2;
        float bw = keyS * 3 + gap * 2;
        float bh = (keyS + gap) * 2 + 19;
        float defX = Math.max(0.75f, (screenWidth - bw - 8) / Math.max(1f, screenWidth));
        HudBox box = placeBox(ID_KEYSTROKES, "Keystrokes", defX, 0.34f, bw, bh, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int accent = config.accentArgb();
        drawKeyCap(graphics, font, "W", keyS + gap, 0, keyS, keyS, mc.options.keyUp.isDown(), accent);
        drawKeyCap(graphics, font, "A", 0, keyS + gap, keyS, keyS, mc.options.keyLeft.isDown(), accent);
        drawKeyCap(graphics, font, "S", keyS + gap, keyS + gap, keyS, keyS, mc.options.keyDown.isDown(), accent);
        drawKeyCap(graphics, font, "D", (keyS + gap) * 2, keyS + gap, keyS, keyS, mc.options.keyRight.isDown(), accent);

        int mouseY = (keyS + gap) * 2;
        int mouseW = ((int) bw - gap) / 2;
        int lCps = editorMode ? 12 : leftClicks.size();
        int rCps = editorMode ? 8 : rightClicks.size();
        drawMouseCap(graphics, font, "LMB", lCps + " CPS", 0, mouseY, mouseW, 19, mc.options.keyAttack.isDown(), accent);
        drawMouseCap(graphics, font, "RMB", rCps + " CPS", mouseW + gap, mouseY, (int) bw - mouseW - gap, 19, mc.options.keyUse.isDown(), accent);

        graphics.pose().popMatrix();
    }

    private void renderArmorStatus(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        KriticModule mod = registry.get("armor-status");
        boolean showPct = mod != null && mod.getBool("showPercent", false);
        boolean showHeld = mod == null || mod.getBool("showHeld", true);
        boolean numbersLeft = mod != null && mod.getBool("numbersLeft", false);
        boolean showBg = mod == null || mod.getBool("showBg", true);
        boolean showBar = mod != null && mod.getBool("showBar", false);
        int slotGap = mod != null ? Math.max(0, Math.min(10, mod.getInt("gap", 2))) : 2;

        List<ItemStack> stacks = new ArrayList<>();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                stacks.add(stack);
            }
        }
        if (showHeld) {
            ItemStack hand = mc.player.getMainHandItem();
            if (!hand.isEmpty() && hand.isDamageableItem()) {
                stacks.add(hand);
            }
        }

        if (stacks.isEmpty() && !editorMode) {
            return;
        }

        boolean usePreview = stacks.isEmpty();
        int count = usePreview ? 5 : stacks.size();

        List<String> labels = new ArrayList<>();
        List<Float> ratios = new ArrayList<>();
        if (usePreview) {
            int[] cur = {363, 528, 495, 429, 1561};
            int[] max = {407, 592, 555, 481, 1561};
            for (int i = 0; i < 5; i++) {
                float r = cur[i] / (float) max[i];
                ratios.add(r);
                labels.add(showPct ? Math.round(r * 100f) + "%" : String.valueOf(cur[i]));
            }
            stacks.add(new ItemStack(Items.DIAMOND_HELMET));
            stacks.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
            stacks.add(new ItemStack(Items.DIAMOND_LEGGINGS));
            stacks.add(new ItemStack(Items.DIAMOND_BOOTS));
            stacks.add(new ItemStack(Items.DIAMOND_SWORD));
        } else {
            for (ItemStack stack : stacks) {
                if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
                    int max = stack.getMaxDamage();
                    int rem = Math.max(0, max - stack.getDamageValue());
                    float r = Math.max(0f, Math.min(1f, rem / (float) max));
                    ratios.add(r);
                    labels.add(showPct ? Math.round(r * 100f) + "%" : String.valueOf(rem));
                } else {
                    ratios.add(1.0f);
                    labels.add(stack.getCount() > 1 ? String.valueOf(stack.getCount()) : "");
                }
            }
        }

        int maxTextW = 24;
        for (String s : labels) {
            maxTextW = Math.max(maxTextW, font.width(s));
        }

        int rowH = showBar ? 20 : 17;
        int padX = showBg ? 5 : 2;
        int padY = showBg ? 4 : 1;
        float panelW = padX * 2 + 18 + 4 + maxTextW;
        float panelH = padY * 2 + count * rowH + Math.max(0, count - 1) * slotGap;

        float defX = Math.max(0.75f, (screenWidth - panelW - 8) / Math.max(1f, screenWidth));
        HudBox box = placeBox(ID_ARMOR, "Armor", defX, 0.62f, panelW, panelH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        if (showBg) {
            drawStyledBox(graphics, 0, 0, (int) panelW, (int) panelH, PILL_BG, PILL_BORDER);
        }

        int y = padY;
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            String txt = labels.get(i);
            float ratio = ratios.get(i);
            int valColor = ratio < 0.18f ? DANGER_COLOR : (ratio < 0.40f ? WARN_COLOR : TEXT_COLOR);

            if (numbersLeft) {
                int tx = padX + maxTextW - font.width(txt);
                graphics.text(font, txt, tx, y + 4, valColor, true);
                graphics.item(stack, padX + maxTextW + 5, y);
            } else {
                graphics.item(stack, padX, y);
                graphics.text(font, txt, padX + 20, y + 4, valColor, true);
            }

            if (showBar && stack.isDamageableItem()) {
                int bx = numbersLeft ? padX : padX + 20;
                int bw = maxTextW;
                int barCol = ratio < 0.2f ? DANGER_COLOR : (ratio < 0.5f ? WARN_COLOR : GOOD_COLOR);
                graphics.fill(bx, y + 15, bx + bw, y + 17, 0x44000000);
                graphics.fill(bx, y + 15, bx + Math.round(bw * ratio), y + 17, barCol);
            }
            y += rowH + slotGap;
        }

        graphics.pose().popMatrix();
    }

    private void renderWorldWaypoints(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            Vec3 camPos,
            float camYaw,
            float camPitch,
            double fov,
            int screenWidth,
            int screenHeight
    ) {
        KriticModule wpMod = registry.get("waypoints");
        boolean clamp = wpMod == null || wpMod.getBool("showOffscreen", true);
        boolean useKm = wpMod != null && wpMod.getBool("useKm", false);
        boolean showPin = wpMod == null || wpMod.getBool("showPin", true);

        String currentDim = mc.level.dimension().identifier().toString();
        String serverKey = KriticConfig.currentServerKey(mc);

        for (KriticConfig.Waypoint wp : config.waypoints) {
            if (!wp.enabled || !currentDim.equals(wp.dimension) || !wp.matchesServer(serverKey)) {
                continue;
            }

            WorldProjection.ProjectedPoint proj = WorldProjection.project(
                    camPos.x, camPos.y, camPos.z,
                    camYaw, camPitch,
                    fov,
                    screenWidth, screenHeight,
                    wp.x + 0.5, wp.y + 1.2, wp.z + 0.5,
                    clamp,
                    48, 28
            );

            if (!proj.onScreen && !clamp) {
                continue;
            }

            int accentArgb = wp.argbColor();
            int borderArgb = (accentArgb & 0x00FFFFFF) | 0xAA000000;
            String distText = WorldProjection.formatDistance(proj.distance, useKm);
            String sep = " · ";
            String nameText = wp.name == null || wp.name.isBlank() ? "Waypoint" : wp.name;

            int textW = font.width(nameText) + font.width(sep) + font.width(distText);
            int padX = 7;
            int boxW = textW + padX * 2;
            int boxH = 16;

            int drawX = Math.round(proj.screenX - boxW / 2f);
            int drawY = Math.round(proj.screenY - boxH - (showPin ? 8 : 0));

            drawX = Math.max(4, Math.min(screenWidth - boxW - 4, drawX));
            drawY = Math.max(4, Math.min(screenHeight - boxH - 12, drawY));

            drawStyledBox(graphics, drawX, drawY, boxW, boxH, 0xCC11161F, borderArgb);

            int tx = drawX + padX;
            int ty = drawY + 4;
            graphics.text(font, nameText, tx, ty, accentArgb, true);
            tx += font.width(nameText);
            graphics.text(font, sep, tx, ty, 0xFFCBD5E1, true);
            tx += font.width(sep);
            graphics.text(font, distText, tx, ty, TEXT_COLOR, true);

            if (showPin) {
                drawDiamondPin(graphics, drawX + boxW / 2, drawY + boxH + 5, accentArgb);
            }
        }
    }

    private void renderTntTimers(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            Vec3 camPos,
            float camYaw,
            float camPitch,
            double fov,
            int screenWidth,
            int screenHeight
    ) {
        KriticModule tntMod = registry.get("tnt-timer");
        boolean decimals = tntMod == null || tntMod.getBool("decimals", true);
        AABB box = mc.player.getBoundingBox().inflate(48.0);

        for (Entity entity : mc.level.getEntities(mc.player, box, e -> e instanceof PrimedTnt)) {
            PrimedTnt tnt = (PrimedTnt) entity;
            int fuse = tnt.getFuse();
            if (fuse <= 0) continue;

            WorldProjection.ProjectedPoint proj = WorldProjection.project(
                    camPos.x, camPos.y, camPos.z,
                    camYaw, camPitch,
                    fov,
                    screenWidth, screenHeight,
                    tnt.getX(), tnt.getY() + 1.35, tnt.getZ(),
                    false, 20, 20
            );
            if (!proj.onScreen) continue;

            double seconds = fuse / 20.0;
            String label = decimals
                    ? String.format(Locale.US, "%.2fs", seconds)
                    : String.format(Locale.US, "%ds", (int) Math.ceil(seconds));
            int color = seconds < 1.2 ? DANGER_COLOR : seconds < 2.5 ? WARN_COLOR : GOOD_COLOR;
            int w = font.width(label) + 8;
            int x = Math.round(proj.screenX - w / 2f);
            int y = Math.round(proj.screenY - 14);
            drawStyledBox(graphics, x, y, w, 13, 0xCC11161F, (color & 0x00FFFFFF) | 0x99000000);
            graphics.text(font, label, x + 4, y + 3, color, true);
        }
    }

    private void renderCustomCrosshair(GuiGraphicsExtractor graphics, int cx, int cy) {
        KriticModule mod = registry.get("crosshair-editor");
        int gap = mod != null ? mod.getInt("gap", 2) : 2;
        int len = mod != null ? mod.getInt("length", 4) : 4;
        boolean dot = mod != null && mod.getBool("centerDot", false);
        int rgb = KriticConfig.parseHexRgb(mod != null ? mod.getString("color", "#FFFFFF") : "#FFFFFF", 0xFFFFFF);
        int argb = 0xDD000000 | rgb;

        graphics.fill(cx, cy - gap - len, cx + 1, cy - gap, argb);
        graphics.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, argb);
        graphics.fill(cx - gap - len, cy, cx - gap, cy + 1, argb);
        graphics.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, argb);
        if (dot) {
            graphics.fill(cx, cy, cx + 1, cy + 1, argb);
        }
    }

    private void drawLabelPill(
            GuiGraphicsExtractor graphics,
            Font font,
            String id,
            String label,
            float defXPct,
            float defYPct,
            String text,
            int color,
            int screenW,
            int screenH
    ) {
        float bw = font.width(text) + 10;
        float bh = 14;
        HudBox box = placeBox(id, label, defXPct, defYPct, bw, bh, screenW, screenH);
        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);
        drawStyledBox(graphics, 0, 0, (int) bw, (int) bh, PILL_BG, PILL_BORDER);
        graphics.text(font, text, 5, 3, color, true);
        graphics.pose().popMatrix();
    }

    private void drawKeyCap(GuiGraphicsExtractor graphics, Font font, String label, int x, int y, int w, int h, boolean pressed, int accent) {
        int bg = pressed ? accent : KEY_BG;
        drawStyledBox(graphics, x, y, w, h, bg, PILL_BORDER);
        int textX = x + (w - font.width(label)) / 2;
        int textY = y + (h - font.lineHeight) / 2 + 1;
        graphics.text(font, label, textX, textY, 0xFFFFFFFF, !pressed);
    }

    private void drawMouseCap(GuiGraphicsExtractor graphics, Font font, String label, String sub, int x, int y, int w, int h, boolean pressed, int accent) {
        int bg = pressed ? accent : KEY_BG;
        drawStyledBox(graphics, x, y, w, h, bg, PILL_BORDER);
        graphics.text(font, label, x + (w - font.width(label)) / 2, y + 3, 0xFFFFFFFF, !pressed);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + w / 2f, y + 12f);
        graphics.pose().scale(0.66f, 0.66f);
        graphics.text(font, sub, -font.width(sub) / 2, 0, 0xFFE2E8F0, !pressed);
        graphics.pose().popMatrix();
    }

    private void drawStyledBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        String style = config.boxStyle == null ? "rounded" : config.boxStyle;
        if ("square".equals(style)) {
            g.fill(x, y, x + w, y + h, bg);
            if ((border >>> 24) > 0) {
                g.fill(x, y, x + w, y + 1, border);
                g.fill(x, y + h - 1, x + w, y + h, border);
                g.fill(x, y, x + 1, y + h, border);
                g.fill(x + w - 1, y, x + w, y + h, border);
            }
        } else if ("rounded-square".equals(style)) {
            g.fill(x + 1, y, x + w - 1, y + h, bg);
            g.fill(x, y + 1, x + 1, y + h - 1, bg);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
            if ((border >>> 24) > 0) {
                g.fill(x + 1, y, x + w - 1, y + 1, border);
                g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
                g.fill(x, y + 1, x + 1, y + h - 1, border);
                g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
            }
        } else {
            if (w >= 6 && h >= 6) {
                g.fill(x + 2, y, x + w - 2, y + h, bg);
                g.fill(x + 1, y + 1, x + 2, y + h - 1, bg);
                g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, bg);
                g.fill(x, y + 2, x + 1, y + h - 2, bg);
                g.fill(x + w - 1, y + 2, x + w, y + h - 2, bg);
                if ((border >>> 24) > 0) {
                    g.fill(x + 2, y, x + w - 2, y + 1, border);
                    g.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
                    g.fill(x, y + 2, x + 1, y + h - 2, border);
                    g.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
                }
            } else {
                g.fill(x, y, x + w, y + h, bg);
            }
        }
    }

    private HudBox placeBox(
            String id,
            String label,
            float defXPct,
            float defYPct,
            float baseW,
            float baseH,
            int screenW,
            int screenH
    ) {
        KriticConfig.HudPosition pos = config.getHudPos(id, defXPct, defYPct, 1.0f);
        float scale = Math.max(0.5f, Math.min(2.5f, pos.scale));
        int scaledW = Math.round(baseW * scale);
        int scaledH = Math.round(baseH * scale);
        int x = Math.round(pos.xPct * screenW);
        int y = Math.round(pos.yPct * screenH);
        x = Math.max(0, Math.min(Math.max(0, screenW - scaledW), x));
        y = Math.max(0, Math.min(Math.max(0, screenH - scaledH), y));
        HudBox box = new HudBox(id, label, x, y, baseW, baseH, scale);
        lastBoxes.put(id, box);
        return box;
    }

    private int countInventoryItem(Minecraft mc, Item item) {
        if (mc.player == null) return 0;
        int total = 0;
        int size = mc.player.getInventory().getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private String formatIdentifierName(String path) {
        if (path == null || path.isEmpty()) return "Unknown";
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.isEmpty() ? "Unknown" : sb.toString();
    }

    private String roman(int n) {
        return switch (n) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    private void drawDiamondPin(GuiGraphicsExtractor g, int cx, int cy, int color) {
        g.fill(cx, cy - 3, cx + 1, cy + 4, 0xCC0A0D12);
        g.fill(cx - 1, cy - 2, cx + 2, cy + 3, color);
        g.fill(cx - 2, cy - 1, cx + 3, cy + 2, color);
        g.fill(cx - 3, cy, cx + 4, cy + 1, color);
    }

    private int resolvePing(Minecraft mc) {
        if (mc.getConnection() == null || mc.player == null) return 0;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info != null ? info.getLatency() : 0;
    }

    private float wrapDegrees(float deg) {
        float value = deg % 360f;
        if (value >= 180f) value -= 360f;
        if (value < -180f) value += 360f;
        return value;
    }
}
