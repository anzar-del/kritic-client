# Kritic Client (Fabric 26.2)

Complete Fabric client mod featuring:
- **ClickGUI Mod Menu (`Right Shift`)** — Dark obsidian 4-column card grid inspired by Lunar/Badlion, category filter tabs (`All`, `Render`, `Memory`, `Combat`, `HUD`), live search, Favorites (`★`), inline per-module settings drawer, integrated Waypoints manager, HUD quick toggles, and Keybind settings.
- **Preserved Clean HUD** — FPS counter, Server Ping, Left/Right CPS, Coordinates, `WASD` + `Space` Keystrokes, and real equipped **Armor Status** item icons with durability bars.
- **Global Unlimited-Range Waypoints (`B` add, `N` toggle, `M` manager)** — Pure 3D-to-2D math projection displays your waypoints on screen from **anywhere in the dimension (even 10,000+ or 100,000+ blocks away)** regardless of chunk render distance, styled as a dark rounded badge with colored name, `·`, white distance, and diamond pin underneath. Off-screen pins clamp gently to the viewport edge so you can always turn toward them.
- **All 30 Kritic Modules Registered** — Built-in implementations for HUD, Waypoints, Armor Status, Keystrokes, Toggle Sprint (`I`), Fullbright (`G`), Precision Zoom (`C`), Potion Effects, Direction Compass, Crosshair Editor, TNT Fuse Timer, and Combo & Reach Display, plus configuration entries for companion engine optimization mods (Sodium, Lithium, FerriteCore, EntityCulling, ImmediatelyFast, Iris).
- **Persistent JSON Config** — Saved automatically to `.minecraft/config/kritic-client.json`.

## Keybinds
| Key | Action |
|---|---|
| `Right Shift` | Open Kritic Mod Menu (ClickGUI) |
| `B` | Quick-add Waypoint at current coordinates |
| `N` | Toggle Waypoints visibility |
| `M` | Open Waypoint Manager |
| `I` | Toggle Sprint |
| `G` | Toggle Fullbright |
| `C` | Hold Precision Zoom |

## Build the `.jar`
### Option 1: Local build
Requires **Java 25** and **Gradle 9.5+**:
```bash
gradle build
```
Output: `build/libs/kritic-client-1.0.0+26.2.jar`

### Option 2: GitHub Actions (no local Java needed)
Push this folder to GitHub → open **Actions** → run **Build Kritic Client JAR** → download the `.jar` artifact.

## Install in Minecraft
1. Install **Fabric Loader 0.20.1+** for Minecraft **26.2**.
2. Drop **Fabric API (`0.154.1+26.2`)** and `kritic-client-1.0.0+26.2.jar` into `.minecraft/mods/`.
3. For full FPS optimizations, also add **Sodium**, **Lithium**, **FerriteCore**, **EntityCulling**, and **ImmediatelyFast** from Modrinth.

> Note: Since this project was generated in an environment without JDK 25 / Gradle, verify with `gradle build` and adjust any minor 26.2 Fabric API method signatures if flagged.
