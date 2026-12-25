package dev.azure.visuals;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;

/** Public bridge for the renderer mixins (the other classes of the mod are package-private). */
public final class PetSkinHook {
    private static Object customState;

    private PetSkinHook() {
    }

    private static Object playerState;

    /** Remembers the render state of the own player (accessories are drawn only on it). */
    public static void markPlayer(Entity entity, Object state) {
        if (entity == MinecraftClient.getInstance().player) playerState = state;
        else if (playerState == state) playerState = null;
    }

    /** Draws the accessory after the player. */
    public static void afterRender(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        if (state == null || state != playerState || AzureVisuals.config == null || !AzureVisuals.config.accOn) return;
        try {
            CustomPets.renderAccessory(state, matrices, queue);
        } catch (Throwable ignored) {
        }
    }

    public static Identifier skinFor(Entity entity) {
        return Pets.isPet(entity) ? PetSkins.current() : null;
    }

    /** Remembers which render state belongs to the pet that is drawn from an own model. */
    public static void mark(Entity entity, Object state) {
        if (Pets.isCustomPet(entity)) customState = state;
        else if (customState == state) customState = null;
    }

    /** Draws the own model instead of the wolf. Returns true when it did. */
    public static boolean renderCustom(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        if (state == null || state != customState) return false;
        try {
            CustomPets.render(state, matrices, queue);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
