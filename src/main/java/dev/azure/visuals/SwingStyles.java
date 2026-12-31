package dev.azure.visuals;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;

public final class SwingStyles {
    public static final String[] NAMES = {"Звичайна", "Широкий замах", "Колючий удар", "Обертання", "Важкий удар", "Рубаючий", "Хвиля", "Ривок"};
    /** True once the game has called the hook, so the menu can tell whether it works. */
    public static volatile boolean seen;

    public static void size(MatrixStack matrices, ItemStack stack, boolean mainHand) {
        Config c = AzureVisuals.config;
        if (c == null) return;
        // the off hand is on the other side, so "aside" is mirrored for it
        matrices.translate((mainHand ? c.handX : -c.handX) / 100f, c.handY / 100f, 0f);
        float scale = c.handScale / 100f * (c.handSmall && !stack.isEmpty() ? 0.85f : 1f);
        matrices.scale(scale, scale, scale);
    }

    public static void apply(MatrixStack matrices, float swing) {
        seen = true;
        if (AzureVisuals.config == null) return;
        int style = Math.floorMod(AzureVisuals.config.swingStyle, NAMES.length);
        if (style == 0 || swing <= 0f) return;
        float s = (float) Math.sin(swing * Math.PI);
        switch (style) {
            case 1 -> matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-60f * s));
            case 2 -> matrices.translate(0f, 0f, -0.7f * s);
            case 3 -> matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(360f * swing));
            case 5 -> {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(70f * s));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-35f * s));
            }
            case 6 -> {
                matrices.translate(0.25f * (float) Math.sin(swing * Math.PI * 2), 0f, 0f);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(30f * (float) Math.sin(swing * Math.PI * 2)));
            }
            case 7 -> {
                matrices.translate(0f, 0.15f * s, -1.1f * s);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(20f * s));
            }
            default -> {
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90f * s));
                matrices.translate(0f, -0.2f * s, 0f);
            }
        }
    }
}
