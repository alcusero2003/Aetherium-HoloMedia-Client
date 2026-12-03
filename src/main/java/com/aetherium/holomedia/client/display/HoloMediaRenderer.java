package com.aetherium.holomedia.client.display;

import com.aetherium.holomedia.client.HoloMediaClient;
import com.aetherium.holomedia.client.media.MediaCache.Frame;
import com.aetherium.holomedia.client.media.VideoCache.VideoPlayback;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

/** Renders static images, animated GIFs and live-decoded MP4 frames as world-space panels. */
public final class HoloMediaRenderer {
    private record Texture(Path file, Identifier id, int width, int height, long sequence) {}
    private static final Map<String, Texture> TEXTURES = new ConcurrentHashMap<>();
    private static final Map<String, Long> ANIMATION_START = new ConcurrentHashMap<>();
    private static final double MAX_RENDER_DISTANCE_SQUARED = 96.0 * 96.0;

    private HoloMediaRenderer() {}

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(HoloMediaRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        if (context.world() == null || context.consumers() == null || context.matrixStack() == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        String worldKey = context.world().getRegistryKey().getValue().toString();
        double cx = context.camera().getPos().x;
        double cy = context.camera().getPos().y;
        double cz = context.camera().getPos().z;

        for (DisplayRegistry.Display display : DisplayRegistry.snapshot().values()) {
            if (!display.world().equals(worldKey)) continue;
            if (!"image".equals(display.type()) && !"video".equals(display.type())) continue;
            double dx = display.x() - cx, dy = display.y() - cy, dz = display.z() - cz;
            if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DISTANCE_SQUARED) continue;
            try {
                Path frameFile;
                long sequence;
                if ("image".equals(display.type())) {
                    if (display.cachedMedia() == null) continue;
                    long started = ANIMATION_START.computeIfAbsent(display.id(), ignored -> System.currentTimeMillis());
                    Frame frame = display.cachedMedia().frameAt(System.currentTimeMillis() - started);
                    frameFile = frame.file();
                    sequence = frameFile.toString().hashCode();
                } else {
                    VideoPlayback video = display.cachedVideo();
                    if (video == null || video.currentFrame() == null) continue;
                    frameFile = video.currentFrame();
                    sequence = video.frameSequence();
                }

                Texture texture = getTexture(client, display.id(), frameFile, sequence);
                if (texture == null) continue;
                float height = (float) Math.max(0.25, Math.min(16.0, display.height()));
                float width = (float) Math.max(0.25, Math.min(16.0, display.width()));
                MatrixStack matrices = context.matrixStack();
                matrices.push();
                matrices.translate(dx, dy + display.yOffset(), dz);
                if (display.billboard()) {
                    matrices.multiply(context.camera().getRotation());
                } else {
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) display.yaw()));
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) display.pitch()));
                }
                Matrix4f matrix = matrices.peek().getPositionMatrix();
                VertexConsumer vertices = context.consumers().getBuffer(RenderLayer.getEntityTranslucent(texture.id()));
                vertex(vertices, matrix, -width / 2, 0, 0, 0, 1);
                vertex(vertices, matrix, width / 2, 0, 0, 1, 1);
                vertex(vertices, matrix, width / 2, height, 0, 1, 0);
                vertex(vertices, matrix, -width / 2, height, 0, 0, 0);
                matrices.pop();
            } catch (Exception ex) {
                HoloMediaClient.LOGGER.warn("Could not render HoloMedia display '{}': {}", display.id(), ex.getMessage());
            }
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z, float u, float v) {
        out.vertex(matrix, x, y, z).color(255, 255, 255, 255).texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(0, 0, 1);
    }

    private static Texture getTexture(MinecraftClient client, String id, Path file, long sequence) throws IOException {
        Texture existing = TEXTURES.get(id);
        if (existing != null && existing.file().equals(file) && existing.sequence() == sequence) return existing;
        if (!Files.isRegularFile(file)) return null;
        NativeImage image;
        try (InputStream input = Files.newInputStream(file)) {
            image = NativeImage.read(input);
        }
        int width = image.getWidth();
        int height = image.getHeight();
        Identifier textureId = Identifier.of("aetherium", "holomedia/" + safeId(id));
        if (existing != null) client.getTextureManager().destroyTexture(existing.id());
        NativeImageBackedTexture backed = new NativeImageBackedTexture(image);
        client.getTextureManager().registerTexture(textureId, backed);
        Texture created = new Texture(file, textureId, width, height, sequence);
        TEXTURES.put(id, created);
        return created;
    }

    private static String safeId(String value) {
        return value.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
    }
}
