package dev.azure.visuals;

import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;

/** Public bridge for the renderer mixin (the other classes of the mod are package-private). */
public final class PetSkinHook {
    private PetSkinHook() {
    }

    public static Identifier skinFor(Entity entity) {
        return Pets.isPet(entity) ? PetSkins.current() : null;
    }
}
