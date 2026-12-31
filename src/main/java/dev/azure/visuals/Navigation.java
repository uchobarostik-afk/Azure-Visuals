package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.Vec3d;

/** Shows the way to the pinned waypoint at any distance. */
public final class Navigation {
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    static void render(DrawContext ctx, MinecraftClient mc) {
        Config c = AzureVisuals.config;
        Config.Waypoint w = Waypoints.pinned(mc);
        if (w == null) {
            for (Config.Waypoint other : c.waypoints) {
                if (!other.pinned || !Waypoints.world(mc).equals(other.world)) continue;
                String text = other.name + " (" + other.x + " " + other.y + " " + other.z + ") в іншому світі: "
                        + other.dimension.substring(other.dimension.indexOf(':') + 1);
                int width = mc.textRenderer.getWidth(text) + 16;
                Theme.round(ctx, (ctx.getScaledWindowWidth() - width) / 2, 6, width, 17, 5, Theme.BG);
                ctx.drawCenteredTextWithShadow(mc.textRenderer, text, ctx.getScaledWindowWidth() / 2, 11, 0xFFFFD84A);
                return;
            }
            return;
        }
        double dx = w.x + 0.5 - mc.player.getX();
        double dz = w.z + 0.5 - mc.player.getZ();
        int distance = (int) Math.sqrt(dx * dx + dz * dz);
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();

        if (c.navigation) {
            double angle = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYaw();
            int arrow = Math.floorMod((int) Math.round(angle / 45.0), 8);
            int height = w.y - mc.player.getBlockY();
            String text = ARROWS[arrow] + "  " + w.name + "  " + distance + " м  "
                    + (height > 2 ? "вище на " + height : height < -2 ? "нижче на " + -height : "");
            int width = mc.textRenderer.getWidth(text) + 16;
            Theme.round(ctx, (sw - width) / 2, 6, width, 17, 5, Theme.BG);
            ctx.drawCenteredTextWithShadow(mc.textRenderer, text, sw / 2, 11, 0xFFFFD84A);
        }
        if (c.screenMarker && mc.options.getPerspective().isFirstPerson()) {
            Vec3d eye = mc.player.getEyePos();
            double ox = w.x + 0.5 - eye.x;
            double oy = w.y + 1.0 - eye.y;
            double oz = w.z + 0.5 - eye.z;
            double yaw = Math.toRadians(mc.player.getYaw());
            double pitch = Math.toRadians(mc.player.getPitch());
            double fx = -Math.sin(yaw) * Math.cos(pitch);
            double fy = -Math.sin(pitch);
            double fz = Math.cos(yaw) * Math.cos(pitch);
            double rx = -Math.cos(yaw);
            double rz = -Math.sin(yaw);
            double ux = -rz * fy;
            double uy = rz * fx - rx * fz;
            double uz = rx * fy;
            double depth = ox * fx + oy * fy + oz * fz;
            if (depth <= 0.1) return;
            double fov = mc.options.getFov().getValue() * Extras.zoomTarget();
            double focal = sh / 2.0 / Math.tan(Math.toRadians(fov) / 2.0);
            int px = sw / 2 + (int) ((ox * rx + oz * rz) / depth * focal);
            int py = sh / 2 - (int) ((ox * ux + oy * uy + oz * uz) / depth * focal);
            if (px < 0 || px > sw || py < 0 || py > sh) return;
            ctx.drawCenteredTextWithShadow(mc.textRenderer, "◆", px, py - 4, 0xFFFFD84A);
            ctx.drawCenteredTextWithShadow(mc.textRenderer, distance + " м", px, py + 6, 0xFFFFFFFF);
        }
    }

    static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || mc.player.getHealth() <= 0) return;
        Config.Waypoint w = Waypoints.pinned(mc);
        // the death point is created where the player stands, so wait until alive again
        if (w == null || mc.player.age < 60) return;
        double dx = w.x + 0.5 - mc.player.getX();
        double dz = w.z + 0.5 - mc.player.getZ();
        double dy = w.y - mc.player.getY();
        if (dx * dx + dz * dz + dy * dy < 9) {
            if (armed == w) {
                w.pinned = false;
                armed = null;
                Extras.notify("Ти на місці: " + w.name);
            }
        } else {
            // only report arrival after having been away from the point
            armed = w;
        }
    }

    private static Config.Waypoint armed;
}
