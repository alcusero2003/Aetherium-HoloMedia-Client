package com.aetherium.holomedia.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces only the vanilla panorama background on the title screen.
 * Vanilla title buttons, logo, accessibility controls and click handling remain intact.
 */
@Mixin(TitleScreen.class)
public abstract class SakuraTitleScreenMixin {
    @Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true)
    private void aetherium$renderSakuraBackground(DrawContext context, float delta, CallbackInfo ci) {
        ci.cancel();
        MinecraftClient client = MinecraftClient.getInstance();
        int width = client.getWindow().getScaledWidth();
        int height = client.getWindow().getScaledHeight();
        long time = System.currentTimeMillis();
        drawScene(context, width, height, time);
    }

    private static void drawScene(DrawContext ctx, int w, int h, long t) {
        // Midnight-indigo sky with a soft horizon.
        int horizon = h * 3 / 4;
        for (int i = 0; i < 12; i++) {
            int y0 = i * horizon / 12;
            int y1 = (i + 1) * horizon / 12 + 1;
            int shade = 12 + i;
            ctx.fill(0, y0, w, y1, 0xFF000000 | (shade << 16) | ((shade + 3) << 8) | (shade + 22));
        }
        ctx.fill(0, horizon, w, h, 0xFF10172B);

        // Moon and restrained star field.
        int mx = w * 3 / 4;
        int my = Math.max(42, h / 5);
        ctx.fill(mx - 45, my - 45, mx + 46, my + 46, 0x267D91D8);
        ctx.fill(mx - 30, my - 30, mx + 31, my + 31, 0xFFE6E4D8);
        ctx.fill(mx - 20, my - 25, mx + 24, my + 22, 0xFFF5EBD4);
        ctx.fill(mx + 12, my - 22, mx + 29, my - 4, 0xFFD0D3E2);
        for (int i = 0; i < 80; i++) {
            int x = Math.floorMod(i * 97 + 23, Math.max(1, w));
            int y = Math.floorMod(i * 53 + 9, Math.max(1, horizon - 12));
            int twinkle = (int)(Math.sin(t / 270.0 + i * 1.31) * 55);
            int a = MathHelper.clamp(170 + twinkle, 70, 235);
            int size = i % 9 == 0 ? 3 : 1;
            ctx.fill(x, y, x + size, y + size, (a << 24) | 0xD8DDF4);
        }

        // Layered mountain silhouettes.
        for (int i = 0; i < 8; i++) {
            int px = i * (w + 100) / 7 - 40;
            int py = h * 3 / 5 - 30 - (i % 3) * 19;
            int half = 95 + (i % 2) * 20;
            for (int step = 0; step < 12; step++) {
                int inset = step * half / 12;
                ctx.fill(px - half + inset, py + step * 7, px + half - inset, py + step * 7 + 8,
                        i % 2 == 0 ? 0xFF20243D : 0xFF171D34);
            }
        }

        // Castle keep and tiered Japanese pagodas.
        int base = h * 4 / 5;
        int cx = w / 2;
        ctx.fill(cx - 52, base - 75, cx + 52, base + 24, 0xFF171522);
        ctx.fill(cx - 39, base - 103, cx + 39, base - 75, 0xFF35212A);
        ctx.fill(cx - 59, base - 110, cx + 59, base - 102, 0xFF9B2C3E);
        ctx.fill(cx - 45, base - 119, cx + 45, base - 111, 0xFFD2A452);
        ctx.fill(cx - 25, base - 137, cx + 25, base - 119, 0xFF241B2B);
        ctx.fill(cx - 32, base - 143, cx + 32, base - 136, 0xFF9B2C3E);
        ctx.fill(cx - 5, base - 158, cx + 5, base - 142, 0xFFD2A452);
        drawPagoda(ctx, Math.max(72, w / 7), base + 12, 88);
        drawPagoda(ctx, Math.min(w - 72, w * 6 / 7), base + 8, 74);

        // Torii gate, warm windows and moonlit lake.
        int tx = w / 3;
        ctx.fill(tx - 4, base - 50, tx + 3, base + 17, 0xFF8F2939);
        ctx.fill(tx + 39, base - 50, tx + 46, base + 17, 0xFF8F2939);
        ctx.fill(tx - 18, base - 59, tx + 60, base - 51, 0xFFD0A451);
        ctx.fill(tx - 11, base - 66, tx + 53, base - 59, 0xFF9B2C3E);
        int glow = 190 + (int)(Math.sin(t / 190.0) * 24);
        ctx.fill(cx - 26, base - 88, cx - 15, base - 69, (glow << 24) | 0xF2B85B);
        ctx.fill(cx + 15, base - 88, cx + 26, base - 69, (glow << 24) | 0xF2B85B);
        int water = h * 5 / 6;
        ctx.fill(0, water, w, h, 0xFF111B35);
        for (int i = 0; i < 28; i++) {
            int x = Math.floorMod(i * 71 + (int)(t * (0.018 + (i % 3) * 0.008)), Math.max(1, w));
            int y = water + 5 + (i * 7) % Math.max(1, h - water - 5);
            ctx.fill(x, y, Math.min(w, x + 16 + (i % 4) * 8), y + 1,
                    i % 3 == 0 ? 0xA8CBAA78 : 0x806F82B5);
        }

        // Lanterns flicker softly at the edges of the composition.
        drawLantern(ctx, Math.max(30, w / 9), Math.max(45, h / 5), t);
        drawLantern(ctx, Math.min(w - 30, w * 8 / 9), Math.max(45, h / 5 + 25), t + 800);

        // Sakura petals travel continuously across the landscape.
        for (int i = 0; i < 52; i++) {
            double speed = 0.035 + (i % 5) * 0.014;
            int x = (int)Math.floorMod((long)(t * speed + i * 113L), w + 36) - 18;
            int y = Math.floorMod(i * 47 + (int)(t * (0.009 + (i % 4) * 0.003)), Math.max(1, h));
            y += (int)(Math.sin(t / 240.0 + i) * 9);
            int size = 2 + i % 3;
            ctx.fill(x, y, x + size, y + size, i % 4 == 0 ? 0xFFEED7E4 : 0xFFD95D7A);
        }

        // Slow block-built steam locomotive crossing the distant foreground.
        int trainW = 116;
        int trainX = (int)Math.floorMod((long)(t * 0.11), w + trainW) - trainW;
        int trainY = h - 48;
        ctx.fill(trainX + 8, trainY + 10, trainX + 67, trainY + 29, 0xFF241923);
        ctx.fill(trainX + 20, trainY + 1, trainX + 47, trainY + 14, 0xFF9E2938);
        ctx.fill(trainX + 26, trainY - 7, trainX + 41, trainY + 2, 0xFF241923);
        ctx.fill(trainX + 47, trainY + 6, trainX + 57, trainY + 13, 0xFFD6A64E);
        ctx.fill(trainX + 70, trainY + 11, trainX + 111, trainY + 29, 0xFF241923);
        ctx.fill(trainX + 75, trainY + 5, trainX + 104, trainY + 12, 0xFF9E2938);
        ctx.fill(trainX + 12, trainY + 25, trainX + 61, trainY + 28, 0xFFD6A64E);
        int wheel = (int)((t / 100) % 2);
        ctx.fill(trainX + 19 + wheel, trainY + 27, trainX + 32 + wheel, trainY + 37, 0xFF100F18);
        ctx.fill(trainX + 46 - wheel, trainY + 27, trainX + 59 - wheel, trainY + 37, 0xFF100F18);

        // Decorative rotating gear silhouettes in upper corners.
        drawGear(ctx, w - 52, h / 3, 15, t);
        drawGear(ctx, 52, h / 2, 10, -t);

        // Beat-inspired energy pulse. This is a visual tempo animation, not audio analysis.
        drawMusicPulse(ctx, w, h, t);

        // AETHERIUM identity plaque, kept in the upper-left safe area.
        drawBrand(ctx, MinecraftClient.getInstance(), t);
    }

    private static void drawBrand(DrawContext ctx, MinecraftClient client, long t) {
        int pulse = (int)(Math.sin(t / 520.0) * 24);
        int gold = 0xFFD2A452;
        int x = 22;
        int y = 18;
        ctx.fill(x, y, x + 174, y + 38, 0x8C090D1B);
        ctx.fill(x, y, x + 174, y + 1, 0xD8D2A452);
        ctx.fill(x, y + 37, x + 174, y + 38, 0xA8D2A452);
        ctx.fill(x, y, x + 1, y + 38, 0xA8D2A452);
        ctx.fill(x + 173, y, x + 174, y + 38, 0xA8D2A452);

        // Small celestial crest with a breathing golden highlight.
        ctx.fill(x + 9, y + 9, x + 25, y + 25, 0xFF241B2B);
        ctx.fill(x + 16, y + 5, x + 18, y + 29, 0xFFD2A452);
        ctx.fill(x + 7, y + 16, x + 27, y + 18, 0xFFD2A452);
        ctx.fill(x + 11, y + 11, x + 23, y + 23, 0xFF9B2C3E);
        ctx.fill(x + 15, y + 13, x + 19, y + 21, (0xA0 + pulse) << 24 | 0xF4D58A);

        ctx.drawTextWithShadow(client.textRenderer, "AETHERIUM", x + 33, y + 8, gold);
        ctx.drawTextWithShadow(client.textRenderer, "MAS ALLA DEL CIELO", x + 34, y + 21, 0xFFB8B2C5);
        int shimmerX = x + 33 + Math.floorMod((int)(t / 24), 132);
        ctx.fill(shimmerX, y + 34, Math.min(x + 169, shimmerX + 9), y + 35, 0xFFDCC078);
    }


    private static void drawMusicPulse(DrawContext ctx, int w, int h, long t) {
        // Two upbeat accents per second with a soft decay, designed to feel musical
        // while remaining subtle behind the vanilla title-screen controls.
        double phase = (t % 1000L) / 1000.0;
        double beat = Math.exp(-phase * 7.0);
        double offBeat = Math.exp(-Math.abs(phase - 0.5) * 10.0);
        double energy = Math.max(beat, offBeat * 0.72);
        int glow = MathHelper.clamp((int)(28 + energy * 105), 28, 133);
        int center = w / 2;
        int y = h - 18;
        int half = Math.max(46, Math.min(150, w / 7));
        int width = (int)(half * (0.82 + energy * 0.18));

        // Imperial red-violet line with a breathing gold core.
        ctx.fill(center - half, y, center + half, y + 3, 0x663C244F);
        ctx.fill(center - width, y, center + width, y + 2, (glow << 24) | 0x9B315D);
        ctx.fill(center - width / 2, y, center + width / 2, y + 2, (glow << 24) | 0xD9A64E);

        // Compact equalizer bars rise and fall in a repeating upbeat rhythm.
        int bars =  twentyBars();
        for (int i = 0; i < bars; i++) {
            double local = (t / 95.0 + i * 1.7);
            int height = 2 + (int)((Math.sin(local) * 0.5 + 0.5) * (4 + energy * 10));
            int x = center - (bars * 5) / 2 + i * 5;
            int alpha = MathHelper.clamp(95 + (int)(energy * 130), 95, 225);
            ctx.fill(x, y - height - 2, x + 3, y - 2, (alpha << 24) | (i % 2 == 0 ? 0xD7A64E : 0xB64A78));
        }
    }

    private static int twentyBars() {
        return 20;
    }

    private static void drawPagoda(DrawContext ctx, int x, int base, int height) {
        ctx.fill(x - 20, base - height + 15, x + 20, base + 10, 0xFF211A27);
        for (int level = 0; level < 3; level++) {
            int y = base - height + 12 + level * 23;
            int half = 34 - level * 5;
            ctx.fill(x - half, y, x + half, y + 6, 0xFF8E2638);
            ctx.fill(x - half - 5, y + 6, x + half + 5, y + 10, 0xFFC99D4D);
        }
        ctx.fill(x - 3, base - height - 8, x + 3, base - height + 13, 0xFFD0A452);
        ctx.fill(x - 5, base - 20, x + 5, base - 4, 0xFFE5AC55);
    }

    private static void drawLantern(DrawContext ctx, int x, int y, long t) {
        int flicker = (int)(Math.sin(t / 90.0) * 22);
        int a = MathHelper.clamp(190 + flicker, 120, 230);
        ctx.fill(x - 8, y - 8, x + 9, y + 11, (a << 24) | 0xA9272E);
        ctx.fill(x - 3, y - 4, x + 4, y + 7, (a << 24) | 0xF2B85C);
        ctx.fill(x - 7, y - 9, x + 8, y - 6, 0xFFD6A84F);
        ctx.fill(x - 2, y + 9, x + 3, y + 14, 0xFFD6A84F);
    }

    private static void drawGear(DrawContext ctx, int cx, int cy, int r, long t) {
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2 * i / 8 + t / 480.0;
            int x = cx + (int)(Math.cos(angle) * r);
            int y = cy + (int)(Math.sin(angle) * r);
            ctx.fill(x - 3, y - 3, x + 4, y + 4, 0xC9C79B4C);
        }
        ctx.fill(cx - 5, cy - 5, cx + 6, cy + 6, 0xD935223F);
    }
}
