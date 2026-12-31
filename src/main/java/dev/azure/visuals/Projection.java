package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

/** World position to screen position, approximated from the player's view. */
final class Projection {
    /** Returns {screenX, screenY, pixels per block} or null when behind the camera. */
    static float[] project(MinecraftClient mc, double x, double y, double z, int sw, int sh) {
        if (mc.options.getPerspective().isFrontView()) return null;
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
        Vec3d eye = mc.player.getEyePos();
        double back = mc.options.getPerspective().isFirstPerson() ? 0 : 4;
        double ox = x - (eye.x - fx * back);
        double oy = y - (eye.y - fy * back);
        double oz = z - (eye.z - fz * back);
        double depth = ox * fx + oy * fy + oz * fz;
        if (depth <= 0.3) return null;
        double fov = mc.options.getFov().getValue() * Extras.zoomTarget();
        double focal = sh / 2.0 / Math.tan(Math.toRadians(fov) / 2.0);
        float px = (float) (sw / 2.0 + (ox * rx + oz * rz) / depth * focal);
        float py = (float) (sh / 2.0 - (ox * ux + oy * uy + oz * uz) / depth * focal);
        return new float[]{px, py, (float) (focal / depth)};
    }
}
