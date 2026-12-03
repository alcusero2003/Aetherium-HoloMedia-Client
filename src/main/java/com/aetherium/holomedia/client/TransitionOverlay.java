package com.aetherium.holomedia.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Sakura-inspired AETHERIUM travel overlay.
 *
 * This is a world-transition effect, not the initial Minecraft loading screen.
 * The bar represents the transition animation timeline, never chunk progress.
 */
public final class TransitionOverlay {
    private static final long DURATION_MS = 3600L;
    private static long startedAt;
    private static boolean active;
    private static String message = "ATRAVESANDO EL VELO";

    private TransitionOverlay() {}

    public static void register() {
        HudRenderCallback.EVENT.register(TransitionOverlay::render);
    }

    public static void tick(MinecraftClient client) {
        // Real loading progress will only be shown when an authoritative source exists.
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
        int panelW = Math.min(460, sw - 28);
        int panelH = 116;
        int left = centerX - panelW / 2;
        int top = centerY - panelH / 2;
        int right = left + panelW;
        int bottom = top + panelH;
        int alpha = elapsed < 350 ? Math.min(238, (int) (elapsed * 0.68)) : 238;

        context.fill(0, 0, sw, sh, (Math.min(142, alpha / 2) << 24) | 0x080511);

        // Sakura petals move across the whole scene at different depths.
        drawPetals(context, sw, sh, elapsed, alpha);
        drawLantern(context, Math.max(24, sw / 9), Math.max(34, sh / 5), elapsed, alpha);
        drawLantern(context, Math.min(sw - 24, sw * 8 / 9), Math.max(34, sh / 5 + 18), elapsed + 900, alpha);
        drawGear(context, right - 34, top + 25, 12, elapsed, alpha);
        drawGear(context, left + 24, bottom - 23, 8, (long) (-elapsed * 0.8), alpha);
        drawLocomotive(context, sw, sh, elapsed, alpha);

        // Imperial AETHERIUM panel with layered gold and vermilion trim.
        context.fill(left, top, right, bottom, (alpha << 24) | 0x100B20);
        context.fill(left, top, right, top + 3, (alpha << 24) | 0xD2A64E);
        context.fill(left, bottom - 3, right, bottom, (alpha << 24) | 0x8E6A32);
        context.fill(left, top, left + 3, bottom, (alpha << 24) | 0x8E6A32);
        context.fill(right - 3, top, right, bottom, (alpha << 24) | 0x8E6A32);
        context.fill(left + 8, top + 8, right - 8, top + 9, (alpha << 24) | 0x762638);

        int pulse = (int) (Math.sin(elapsed / 180.0) * 3.0);
        int sealX = left + 43;
        int sealY = centerY;
        context.fill(sealX - 16, sealY - 16, sealX + 16, sealY + 16, 0xFF39244F);
        context.fill(sealX - 11, sealY - 11, sealX + 11, sealY + 11, 0xFFD2A64E);
        context.fill(sealX - 6 - pulse / 2, sealY - 6 - pulse / 2,
                sealX + 6 + pulse / 2, sealY + 6 + pulse / 2, 0xFFEEE0B8);

        int textX = left + 76;
        context.drawTextWithShadow(client.textRenderer, Text.literal("A E T H E R I U M"),
                textX, top + 19, 0xFFFFD98B);
        context.drawTextWithShadow(client.textRenderer, Text.literal(message),
                textX, top + 39, 0xFFF0EAF8);

        // Ornate imperial progress rail: this is animation time, not server load percentage.
        int barLeft = textX;
        int barRight = right - 22;
        int barTop = top + 70;
        context.fill(barLeft - 3, barTop - 3, barRight + 3, barTop + 11, 0xFF8E6A32);
        context.fill(barLeft, barTop, barRight, barTop + 8, 0xFF302344);
        context.fill(barLeft, barTop, barRight, barTop + 1, 0xFFB83C48);
        int filled = Math.max(1, Math.round((barRight - barLeft) * progress));
        context.fill(barLeft, barTop + 1, barLeft + filled, barTop + 7, 0xFF8C315B);
        context.fill(barLeft, barTop + 1, barLeft + filled, barTop + 3, 0xFFD5AD5A);
        context.drawTextWithShadow(client.textRenderer, Text.literal("TRANSICIÓN"),
                barRight - client.textRenderer.getWidth("TRANSICIÓN"), top + 19, 0xFFE9C9A0);
        context.drawTextWithShadow(client.textRenderer, Text.literal("EL MUNDO TE ESPERA"),
                textX, top + 89, 0xFFB8A9D0);
    }

    private static void drawPetals(DrawContext context, int sw, int sh, long time, int alpha) {
        for (int i = 0; i < 34; i++) {
            double speed = 0.055 + (i % 5) * 0.018;
            int x = (int) Math.floorMod((long) (time * speed + i * 97L), sw + 32) - 16;
            int baseY = (i * 47 + (int) (time * (0.012 + (i % 4) * 0.004))) % Math.max(1, sh);
            int y = (int) (baseY + Math.sin((time / 230.0) + i) * 9.0);
            int size = 2 + (i % 3);
            int color = (Math.min(220, alpha) << 24) | (i % 4 == 0 ? 0xF5DCE5 : 0xD95C78);
            context.fill(x, y, x + size, y + size, color);
            if (size > 3) context.fill(x + 1, y - 1, x + size, y, color);
        }
    }

    private static void drawLantern(DrawContext context, int x, int y, long time, int alpha) {
        int flicker = (int) (Math.sin(time / 95.0) * 18.0);
        int glow = Math.max(90, Math.min(220, alpha - 28 + flicker));
        context.fill(x - 8, y - 8, x + 9, y + 11, (glow / 3 << 24) | 0xE83C26);
        context.fill(x - 5, y - 6, x + 6, y + 8, (glow << 24) | 0xA9272E);
        context.fill(x - 3, y - 4, x + 4, y + 6, (glow << 24) | 0xF2B85C);
        context.fill(x - 7, y - 8, x + 8, y - 6, 0xFFD6A84F);
        context.fill(x - 2, y + 8, x + 3, y + 12, 0xFFD6A84F);
        context.fill(x, y - 13, x + 1, y - 8, 0xFFB58A49);
    }

    private static void drawGear(DrawContext context, int cx, int cy, int radius, long time, int alpha) {
        int teeth = 8;
        for (int i = 0; i < teeth; i++) {
            double angle = (Math.PI * 2.0 * i / teeth) + time / 420.0;
            int x = cx + (int) (Math.cos(angle) * radius);
            int y = cy + (int) (Math.sin(angle) * radius);
            context.fill(x - 2, y - 2, x + 3, y + 3, (alpha << 24) | 0xC79B4C);
        }
        context.fill(cx - radius / 2, cy - radius / 2, cx + radius / 2 + 1, cy + radius / 2 + 1,
                (alpha << 24) | 0x35223F);
        context.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFD9B66D);
    }

    private static void drawLocomotive(DrawContext context, int sw, int sh, long time, int alpha) {
        int trainWidth = 104;
        int x = (int) Math.floorMod((long) (time * 0.24), sw + trainWidth) - trainWidth;
        int y = sh - 43;
        int a = Math.min(220, alpha);
        int dark = (a << 24) | 0x241923;
        int red = (a << 24) | 0x9E2938;
        int gold = (a << 24) | 0xD6A64E;

        // Block-built imperial locomotive silhouette and carriage.
        context.fill(x + 8, y + 10, x + 58, y + 27, dark);
        context.fill(x + 17, y + 2, x + 43, y + 13, red);
        context.fill(x + 22, y - 4, x + 38, y + 3, dark);
        context.fill(x + 25, y - 11, x + 35, y - 3, red);
        context.fill(x + 43, y + 5, x + 51, y + 12, gold);
        context.fill(x + 4, y + 19, x + 67, y + 22, gold);
        context.fill(x + 65, y + 11, x + 101, y + 27, dark);
        context.fill(x + 70, y + 5, x + 95, y + 12, red);
        context.fill(x + 75, y + 8, x + 82, y + 13, gold);
        context.fill(x + 86, y + 8, x + 93, y + 13, gold);
        int wheelShift = (int) ((time / 90) % 2);
        context.fill(x + 17 + wheelShift, y + 24, x + 29 + wheelShift, y + 34, 0xFF17131D);
        context.fill(x + 42 - wheelShift, y + 24, x + 54 - wheelShift, y + 34, 0xFF17131D);
        context.fill(x + 74 + wheelShift, y + 24, x + 85 + wheelShift, y + 34, 0xFF17131D);
        context.fill(x + 89 - wheelShift, y + 24, x + 99 - wheelShift, y + 34, 0xFF17131D);
        context.fill(x - 8, y + 14, x + 3, y + 17, (a << 24) | 0xD95C78);
        context.fill(x - 15, y + 9, x - 8, y + 12, (a << 24) | 0xD95C78);
    }
}
