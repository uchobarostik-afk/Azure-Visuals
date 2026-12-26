package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;

/** Free look: while the key is held the camera turns around the player and the player keeps looking forward. */
public final class Freelook {
    private static boolean active;
    private static float yaw, pitch;

    private Freelook() {
    }

    public static boolean active() {
        return active;
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    /** Mouse movement while free look is on (same step as the game uses for the player). */
    public static void turn(double dx, double dy) {
        yaw += (float) dx * 0.15f;
        pitch = Math.max(-90f, Math.min(90f, pitch + (float) dy * 0.15f));
    }

    static void tick(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        boolean want = c != null && c.freelook && mc.player != null && mc.currentScreen == null
                && AzureVisuals.freelookKeyBinding != null && AzureVisuals.freelookKeyBinding.isPressed();
        if (want && !active) {
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
        }
        active = want;
    }
}
