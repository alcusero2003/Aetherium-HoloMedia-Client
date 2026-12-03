package com.aetherium.holomedia.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * AETHERIUM transition presentation.
 *
 * This HUD overlay is deliberately described as a transition, not as the real
 * chunk-loading percentage: Fabric HUD rendering starts after the world HUD
 * is available. A dedicated loading-screen integration will be needed to
 * cover the earlier vanilla connection/resource-loading phase.
 */
public final class TransitionOverlay {
    private static final long DURATION_MS = 2600L;
    private static String lastWorld;
    private static double lastX, lastY, lastZ;
    private static long startedAt;
    private static boolean active;
    private static String message = "ATRAVESANDO EL VELO";

    private TransitionOverlay() {}

    public static void register() {
        HudRenderCallback.EVENT.register(TransitionOverlay::render);
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) return;

        String world = client.world.getRegistryKey().getValue().toString();
        double x = client.player.getX(), y = client.player.getY(), z = client.player.getZ();

        if (lastWorld != null && !lastWorld.equals(world)) {
            begin("ABRIENDO CAMINO A OTRO MUNDO");
        } else if (lastWorld != null) {
            double dx = x - lastX, dy = y - lastY, dz = z - lastZ;
            if (dx * dx + dy * dy + dz * dz > 24.0 * 24.0) {
                begin("TRASPASANDO EL PORTAL");
            }
        }

        lastWorld = world;
        lastX = x;
        lastY = y;
        lastZ = z;
    }

    public static void begin() {
        begin("ATRAVESANDO EL VELO");
    }

    public static void begin(String status) {
        message = status == null || status.isBlank() ? "ATRAVESANDO EL VELO" : status;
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

        int sw = client.getWindow().getScaledWidth();
        int sh = client.getWindow().getScaledHeight();
        int centerX = sw / 2;
        int centerY = sh / 2;
        int panelW = Math.min(440, sw - 28);
        int panelH = 112;
        int left = centerX - panelW / 2;
        int top = centerY - panelH / 2;
        int right = left + panelW;
        int bottom = top + panelH;
        int alpha = elapsed < 350 ? Math.min(238, (int) (elapsed * 0.68)) : 238;

        // Darken the scene while retaining a view of the arriving world.
        context.fill(0, 0, sw, sh, (Math.min(150, alpha / 2) << 24) | 0x080511);

        // Ornate AETHERIUM panel and double gold edging.
        context.fill(left, top, right, bottom, (alpha << 24) | 0x100B20);
        context.fill(left, top, right, top + 2, (alpha << 24) | 0xD2A64E);
        context.fill(left, bottom - 2, right, bottom, (alpha << 24) | 0x8E6A32);
        context.fill(left, top, left + 2, bottom, (alpha << 24) | 0x8E6A32);
        context.fill(right - 2, top, right, bottom, (alpha << 24) | 0x8E6A32);

        // Celestial seal: layered diamond and a softly pulsing central light.
        int pulse = (int) (Math.sin(elapsed / 180.0) * 3.0);
        int sealX = left + 42;
        int sealY = centerY;
        context.fill(sealX - 15, sealY - 15, sealX + 15, sealY + 15, 0xFF39244F);
        context.fill(sealX - 10, sealY - 10, sealX + 10, sealY + 10, 0xFFD2A64E);
        context.fill(sealX - 6 - pulse / 2, sealY - 6 - pulse / 2,
                sealX + 6 + pulse / 2, sealY + 6 + pulse / 2, 0xFFEEE0B8);

        int textX = left + 72;
        context.drawTextWithShadow(client.textRenderer, Text.literal("A E T H E R I U M"),
                textX, top + 20, 0xFFFFD98B);
        context.drawTextWithShadow(client.textRenderer, Text.literal(message),
                textX, top + 39, 0xFFF0EAF8);

        int barLeft = textX;
        int barRight = right - 22;
        int barTop = top + 69;
        context.fill(barLeft, barTop, barRight, barTop + 8, 0xFF302344);
        context.fill(barLeft, barTop, barRight, barTop + 1, 0xFF70568C);
        int filled = Math.max(1, Math.round((barRight - barLeft) * progress));
        context.fill(barLeft, barTop + 1, barLeft + filled, barTop + 7, 0xFFD5AD5A);
        context.fill(barLeft, barTop + 1, barLeft + filled, barTop + 3, 0xFFF5E0A8);

        String percent = Math.round(progress * 100) + "%";
        context.drawTextWithShadow(client.textRenderer, Text.literal(percent),
                barRight - client.textRenderer.getWidth(percent), top + 20, 0xFFFFFFFF);
        context.drawTextWithShadow(client.textRenderer, Text.literal("EL MUNDO TE ESPERA"),
                textX, top + 86, 0xFFB8A9D0);
    }
}
