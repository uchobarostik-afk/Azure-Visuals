package dev.azure.visuals;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Dropped items lie on the ground like real things. Flat items (tools, food, ...) lie face up at a random angle,
 * blocks stay upright. In the air an item tumbles and then settles smoothly. Public because the mixin needs it.
 */
public final class ItemFlatHook {
    private static final Map<Object, float[]> STATE = new WeakHashMap<>();
    /** Per item entity: {was on ground (0/1), age when it landed}. */
    private static final Map<Object, int[]> LAND = new WeakHashMap<>();
    private static final Random RANDOM = Random.create();

    private ItemFlatHook() {
    }

    public static void update(ItemEntity item, ItemEntityRenderState state) {
        Config c = AzureVisuals.config;
        if (c == null || !c.itemsFlat) return;
        boolean ground = item.isOnGround();
        int[] d = LAND.get(item);
        if (d == null) {
            d = new int[]{ground ? 1 : 0, ground ? item.age - 1000 : item.age};
            LAND.put(item, d);
        }
        if (ground && d[0] == 0) d[1] = item.age;
        d[0] = ground ? 1 : 0;
        float settle = ground ? Math.max(0f, Math.min(1f, (item.age - d[1]) / 6f)) : 0f;
        STATE.put(state, new float[]{settle});
    }

    /** Draws the item lying down. Returns true when it did, so the normal drawing is skipped. */
    public static boolean render(ItemEntityRenderState st, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        Config c = AzureVisuals.config;
        if (c == null || !c.itemsFlat || st.itemRenderState.isEmpty()) return false;
        float[] d = STATE.get(st);
        if (d == null) return false;
        try {
            float t = d[0];
            t = t * t * (3f - 2f * t);
            Box box = st.itemRenderState.getModelBoundingBox();
            boolean thick = box.getLengthZ() > 0.2;
            float spin = st.age * 0.35f + st.uniqueOffset;
            Quaternionf air = new Quaternionf().rotateY(spin);
            if (!thick) air.rotateX(st.age * 0.3f);
            Quaternionf flat = new Quaternionf().rotateY(st.uniqueOffset);
            if (!thick) flat.rotateX(-(float) (Math.PI / 2.0));
            Quaternionf pose = air.slerp(flat, t, new Quaternionf());
            float rest = thick ? -(float) box.minY + 0.01f : -(float) box.minZ + 0.01f;
            float lift = 0.2f + (rest - 0.2f) * t;
            matrices.push();
            matrices.translate(0.0f, lift, 0.0f);
            matrices.multiply(pose);
            ItemEntityRenderer.render(matrices, queue, st.light, st, RANDOM, box);
            matrices.pop();
            return true;
        } catch (Throwable e) {
            return false;
        }
    }
}
