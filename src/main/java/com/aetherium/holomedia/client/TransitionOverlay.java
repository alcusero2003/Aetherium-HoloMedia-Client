package com.aetherium.holomedia.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Sakura-inspired AETHERIUM travel overlay.
 *
 * This is a world-transition effect, not the initial Minecraft loading screen.
 * No progress percentage is shown until an authoritative client/server loading signal exists.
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

        // Build a layered imperial Japanese night scene behind the transition UI.
        drawNightSky(context, sw, sh, elapsed, alpha);
        drawDistantMountains(context, sw, sh, alpha);
        drawImperialBuildings(context, sw, sh, elapsed, alpha);
        drawMoonlitWater(context, sw, sh, elapsed, alpha);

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

        // No fabricated progress bar: the server currently sends a transition cue,
        // not an authoritative percentage for client chunk/world loading.
        // Keep a static imperial divider until a real progress source is available.
        int railLeft = textX;
        int railRight = right - 22;
        int railY = top + 73;
        context.fill(railLeft, railY, railRight, railY + 2, 0xFF302344);
        context.fill(railLeft, railY, railRight, railY + 1, 0xFF8E6A32);
        context.fill(railLeft + 12, railY - 1, railLeft + 18, railY + 3, 0xFFD5AD5A);
        context.fill(railRight - 18, railY - 1, railRight - 12, railY + 3, 0xFFD5AD5A);
        context.drawTextWithShadow(client.textRenderer, Text.literal("VIAJE ENTRE MUNDOS"),
                railRight - client.textRenderer.getWidth("VIAJE ENTRE MUNDOS"), top + 19, 0xFFE9C9A0);
        context.drawTextWithShadow(client.textRenderer, Text.literal("EL MUNDO TE ESPERA"),
                textX, top + 89, 0xFFB8A9D0);
    }


    private static void drawNightSky(DrawContext context, int sw, int sh, long time, int alpha) {
        int skyAlpha = Math.min(220, alpha);
        int horizon = Math.max(1, sh * 3 / 4);
        // Layered indigo-to-midnight sky bands.
        for (int band = 0; band < 8; band++) {
            int y1 = band * horizon / 8;
            int y2 = (band + 1) * horizon / 8 + 1;
            int shade = Math.max(0, 18 - band * 2);
            int color = (skyAlpha << 24) | (0x080B1D + (shade << 16) + (shade << 8) + (shade * 2));
            context.fill(0, y1, sw, y2, color);
        }
        // Moon halo and square-edged moon, deliberately pixel-art to match Minecraft.
        int mx = sw * 3 / 4;
        int my = Math.max(34, sh / 5);
        context.fill(mx - 34, my - 34, mx + 35, my + 35, (Math.min(70, skyAlpha / 3) << 24) | 0xA9B7E8);
        context.fill(mx - 25, my - 25, mx + 26, my + 26, (skyAlpha << 24) | 0xD7DDF2);
        context.fill(mx - 17, my - 21, mx + 20, my + 20, (skyAlpha << 24) | 0xF4EBD4);
        context.fill(mx + 10, my - 18, mx + 24, my - 4, (skyAlpha << 24) | 0xC6CBE0);
        // Stable star field with a gentle shimmer.
        for (int i = 0; i < 48; i++) {
            int x = Math.floorMod(i * 83 + 19, Math.max(1, sw));
            int y = Math.floorMod(i * 37 + 11, Math.max(1, horizon - 12));
            int twinkle = (int) (Math.sin(time / 260.0 + i * 1.7) * 28.0);
            int a = Math.max(45, Math.min(220, skyAlpha - 35 + twinkle));
            int size = i % 7 == 0 ? 3 : 1;
            context.fill(x, y, x + size, y + size, (a << 24) | (i % 5 == 0 ? 0xF4DDA8 : 0xC8D6F5));
        }
    }

    private static void drawDistantMountains(DrawContext context, int sw, int sh, int alpha) {
        int y = sh * 3 / 5;
        int a = Math.min(210, alpha);
        int far = (a << 24) | 0x202541;
        int near = (a << 24) | 0x151A31;
        for (int i = 0; i < 7; i++) {
            int peakX = i * (sw + 90) / 6 - 35;
            int peakY = y - 24 - (i % 3) * 17;
            int half = 78 + (i % 2) * 24;
            for (int step = 0; step < 9; step++) {
                int inset = step * half / 9;
                int top = peakY + step * 8;
                context.fill(peakX - half + inset, top, peakX + half - inset, top + 9,
                        i % 2 == 0 ? far : near);
            }
        }
        context.fill(0, y + 42, sw, sh, near);
    }

    private static void drawImperialBuildings(DrawContext context, int sw, int sh, long time, int alpha) {
        int baseY = sh * 4 / 5;
        int a = Math.min(232, alpha);
        int shadow = (a << 24) | 0x111321;
        int wood = (a << 24) | 0x38202B;
        int roof = (a << 24) | 0x8D293B;
        int gold = (a << 24) | 0xD0A452;
        // Distant castle keep.
        int cx = sw / 2;
        context.fill(cx - 42, baseY - 56, cx + 42, baseY + 12, shadow);
        context.fill(cx - 31, baseY - 78, cx + 31, baseY - 54, wood);
        context.fill(cx - 48, baseY - 83, cx + 48, baseY - 76, roof);
        context.fill(cx - 37, baseY - 91, cx + 37, baseY - 84, gold);
        context.fill(cx - 25, baseY - 105, cx + 25, baseY - 91, shadow);
        context.fill(cx - 31, baseY - 110, cx + 31, baseY - 104, roof);
        context.fill(cx - 17, baseY - 119, cx + 17, baseY - 110, gold);
        context.fill(cx - 4, baseY - 132, cx + 4, baseY - 118, gold);
        // Two layered pagodas at the sides, with imperial roofs and lit windows.
        drawPagoda(context, Math.max(54, sw / 7), baseY + 10, 1, a);
        drawPagoda(context, Math.min(sw - 54, sw * 6 / 7), baseY + 4, 0, a);
        // Torii gate silhouette near the lower-left skyline.
        int tx = sw / 3;
        context.fill(tx - 3, baseY - 39, tx + 3, baseY + 13, roof);
        context.fill(tx + 31, baseY - 39, tx + 37, baseY + 13, roof);
        context.fill(tx - 14, baseY - 48, tx + 49, baseY - 41, gold);
        context.fill(tx - 8, baseY - 54, tx + 43, baseY - 48, roof);
        // Warm windows pulse subtly in the night.
        int glow = Math.max(110, Math.min(230, a - 15 + (int) (Math.sin(time / 170.0) * 18)));
        context.fill(cx - 19, baseY - 70, cx - 10, baseY - 57, (glow << 24) | 0xF0B75D);
        context.fill(cx + 10, baseY - 70, cx + 19, baseY - 57, (glow << 24) | 0xF0B75D);
        context.fill(cx - 5, baseY - 34, cx + 5, baseY - 15, (glow << 24) | 0xF4C66E);
    }

    private static void drawPagoda(DrawContext context, int x, int baseY, int variant, int alpha) {
        int body = (alpha << 24) | 0x211A27;
        int red = (alpha << 24) | 0x8E2638;
        int gold = (alpha << 24) | 0xC99D4D;
        int height = variant == 0 ? 68 : 82;
        context.fill(x - 18, baseY - height + 14, x + 18, baseY + 10, body);
        for (int level = 0; level < 3; level++) {
            int y = baseY - height + 12 + level * 22;
            int half = 31 - level * 4;
            context.fill(x - half, y, x + half, y + 5, red);
            context.fill(x - half - 5, y + 5, x + half + 5, y + 9, gold);
            context.fill(x - 3, y + 9, x + 3, y + 20, body);
        }
        context.fill(x - 3, baseY - height - 7, x + 3, baseY - height + 12, gold);
        context.fill(x - 8, baseY - height + 8, x + 8, baseY - height + 13, red);
        context.fill(x - 4, baseY - 18, x + 4, baseY - 4, (alpha << 24) | 0xE5AC55);
    }

    private static void drawMoonlitWater(DrawContext context, int sw, int sh, long time, int alpha) {
        int y = sh * 5 / 6;
        context.fill(0, y, sw, sh, (Math.min(205, alpha) << 24) | 0x111B35);
        for (int i = 0; i < 22; i++) {
            int width = 12 + (i % 5) * 9;
            int x = Math.floorMod(i * 71 + (int) (time * (0.025 + (i % 3) * 0.01)), Math.max(1, sw));
            int lineY = y + 3 + (i * 7) % Math.max(1, sh - y - 3);
            int color = (Math.min(150, alpha / 2 + 25) << 24) | (i % 3 == 0 ? 0xC49A62 : 0x687BAA);
            context.fill(x, lineY, Math.min(sw, x + width), lineY + 1, color);
        }
        int moonX = sw * 3 / 4;
        for (int i = 0; i < 8; i++) {
            int w = 24 - i * 2;
            int yy = y + 5 + i * 4;
            context.fill(moonX - w, yy, moonX + w, yy + 1,
                    (Math.max(18, 80 - i * 7) << 24) | 0xD8CDAF);
        }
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
