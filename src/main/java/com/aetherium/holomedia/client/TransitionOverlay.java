package com.aetherium.holomedia.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** AETHERIUM-styled transition bar for world changes and large teleport displacements. */
public final class TransitionOverlay {
    private static final long DURATION_MS = 2200L;
    private static String lastWorld;
    private static double lastX, lastY, lastZ;
    private static long startedAt;
    private static boolean active;

    private TransitionOverlay() {}

    public static void register() {
        HudRenderCallback.EVENT.register(TransitionOverlay::render);
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        String world = client.world.getRegistryKey().getValue().toString();
        double x = client.player.getX(), y = client.player.getY(), z = client.player.getZ();
        if (lastWorld != null && !lastWorld.equals(world)) {
            begin();
        } else if (lastWorld != null) {
            double dx = x - lastX, dy = y - lastY, dz = z - lastZ;
            if (dx * dx + dy * dy + dz * dz > 24.0 * 24.0) begin();
        }
        lastWorld = world;
        lastX = x; lastY = y; lastZ = z;
    }

    /** Can also be called by a future server-authored transition packet. */
    public static void begin() {
        startedAt = System.currentTimeMillis();
        active = true;
    }

    private static void render(DrawContext context, net.minecraft.client.render.RenderTickCounter tickCounter) {
        if (!active) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) { active = false; return; }
        long elapsed = System.currentTimeMillis() - startedAt;
        float progress = Math.min(1.0f, elapsed / (float) DURATION_MS);
        if (progress >= 1.0f) { active = false; return; }

        int width = Math.min(310, client.getWindow().getScaledWidth() - 32);
        int left = (client.getWindow().getScaledWidth() - width) / 2;
        int top = client.getWindow().getScaledHeight() - 54;
        int right = left + width;
        int alpha = elapsed < 250 ? Math.min(220, (int)(elapsed * 0.88)) : 220;

        context.fill(left - 10, top - 22, right + 10, top + 15, (alpha << 24) | 0x100B20);
        context.fill(left - 10, top - 22, right + 10, top - 20, (alpha << 24) | 0xC79A43);
        context.drawTextWithShadow(client.textRenderer, Text.literal("A E T H E R I U M"),
                left, top - 17, 0xFFE6C27A);
        context.drawTextWithShadow(client.textRenderer, Text.literal("ATRAVESANDO EL VELO"),
                left, top - 5, 0xFFE8E0F7);

        int barTop = top + 8;
        context.fill(left, barTop, right, barTop + 5, 0xFF302344);
        int filled = Math.max(1, Math.round(width * progress));
        context.fill(left, barTop, left + filled, barTop + 5, 0xFFD5AD5A);
        context.fill(left, barTop, left + filled, barTop + 2, 0xFFF4DDA5);
        String percent = Math.round(progress * 100) + "%";
        context.drawTextWithShadow(client.textRenderer, Text.literal(percent),
                right - client.textRenderer.getWidth(percent), top - 17, 0xFFFFFFFF);
    }
}
