package gg.kritic.client.hud;

/**
 * Pure 3D world-to-2D screen projection for unlimited-distance waypoints and entity badges.
 * Works regardless of chunk render distance (10m, 10,000m, or 100,000m+ away).
 */
public final class WorldProjection {
    private WorldProjection() {
    }

    public static final class ProjectedPoint {
        public final float screenX;
        public final float screenY;
        public final boolean onScreen;
        public final boolean behind;
        public final double distance;

        public ProjectedPoint(float screenX, float screenY, boolean onScreen, boolean behind, double distance) {
            this.screenX = screenX;
            this.screenY = screenY;
            this.onScreen = onScreen;
            this.behind = behind;
            this.distance = distance;
        }
    }

    /**
     * Projects world position (tx, ty, tz) relative to camera position (cx, cy, cz)
     * using Minecraft's yaw (yRot degrees, 0=south, 90=west, -90=east) and pitch (xRot degrees).
     * When off-screen or behind camera, optionally clamps cleanly inside screen margins.
     */
    public static ProjectedPoint project(
            double cx, double cy, double cz,
            float yawDeg, float pitchDeg,
            double verticalFovDeg,
            int guiWidth, int guiHeight,
            double tx, double ty, double tz,
            boolean clampOffscreen,
            int marginX, int marginY
    ) {
        double dx = tx - cx;
        double dy = ty - cy;
        double dz = tz - cz;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (distance < 1e-4) {
            return new ProjectedPoint(guiWidth / 2f, guiHeight / 2f, true, false, 0.0);
        }

        // Minecraft forward basis from yaw/pitch
        double yawRad = Math.toRadians(yawDeg);
        double pitchRad = Math.toRadians(pitchDeg);

        double fx = -Math.sin(yawRad) * Math.cos(pitchRad);
        double fy = -Math.sin(pitchRad);
        double fz = Math.cos(yawRad) * Math.cos(pitchRad);

        // Right basis (cross forward x worldUp(0,1,0))
        double rx = -Math.cos(yawRad);
        double ry = 0.0;
        double rz = -Math.sin(yawRad);

        // Up basis (cross right x forward)
        double ux = ry * fz - rz * fy;
        double uy = rz * fx - rx * fz;
        double uz = rx * fy - ry * fx;

        double localX = dx * rx + dy * ry + dz * rz;
        double localY = dx * ux + dy * uy + dz * uz;
        double localZ = dx * fx + dy * fy + dz * fz;

        double halfH = guiHeight * 0.5;
        double halfW = guiWidth * 0.5;
        double focal = halfH / Math.tan(Math.toRadians(Math.max(20.0, Math.min(130.0, verticalFovDeg))) * 0.5);

        boolean behind = localZ <= 0.05;
        double denom = behind ? -Math.max(0.05, Math.abs(localZ)) : localZ;

        double sx;
        double sy;
        if (!behind) {
            sx = halfW + (localX / localZ) * focal;
            sy = halfH - (localY / localZ) * focal;
        } else {
            // Project direction onto edge of view when behind player
            double len = Math.hypot(localX, localY);
            if (len < 1e-4) {
                sx = halfW;
                sy = guiHeight - marginY;
            } else {
                double nx = localX / len;
                double ny = -localY / len;
                sx = halfW + nx * Math.max(guiWidth, guiHeight);
                sy = halfH + ny * Math.max(guiWidth, guiHeight);
            }
        }

        boolean inside = !behind
                && sx >= marginX && sx <= guiWidth - marginX
                && sy >= marginY && sy <= guiHeight - marginY;

        if (!inside && clampOffscreen) {
            double ox = sx - halfW;
            double oy = sy - halfH;
            double maxX = Math.max(1.0, halfW - marginX);
            double maxY = Math.max(1.0, halfH - marginY);
            double scaleX = Math.abs(ox) > 1e-4 ? maxX / Math.abs(ox) : Double.POSITIVE_INFINITY;
            double scaleY = Math.abs(oy) > 1e-4 ? maxY / Math.abs(oy) : Double.POSITIVE_INFINITY;
            double s = Math.min(scaleX, scaleY);
            if (s < 1.0 || behind) {
                sx = halfW + ox * s;
                sy = halfH + oy * s;
            }
            // Guarantee exact safe viewport bounds
            sx = Math.max(marginX, Math.min(guiWidth - marginX, sx));
            sy = Math.max(marginY, Math.min(guiHeight - marginY, sy));
        }

        // Prevent unused warning on denom while ensuring explicit clarity
        if (Double.isNaN(sx) || Double.isNaN(sy) || Double.isNaN(denom)) {
            return new ProjectedPoint((float) halfW, (float) marginY, false, true, distance);
        }

        return new ProjectedPoint((float) sx, (float) sy, inside, behind, distance);
    }

    public static String formatDistance(double meters, boolean useKm) {
        if (useKm && meters >= 1000.0) {
            return String.format(java.util.Locale.US, "%.1fkm", meters / 1000.0);
        }
        return String.format(java.util.Locale.US, "%,dm", Math.round(meters));
    }
}
