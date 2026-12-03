package com.aetherium.holomedia.client;

import com.aetherium.holomedia.client.display.DisplayRegistry;
import java.net.URI;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.Vec3d;

/** Opens official or direct media URLs in the user's default browser/player; never extracts media. */
public final class MediaLinkOpener {
    private static final double MAX_DISTANCE = 12.0;
    private static final double MAX_DISTANCE_SQUARED = MAX_DISTANCE * MAX_DISTANCE;
    private static final double MIN_LOOK_DOT = 0.985;
    private static final Set<String> YOUTUBE_HOSTS = Set.of(
            "youtube.com", "www.youtube.com", "m.youtube.com",
            "youtu.be", "youtube-nocookie.com", "www.youtube-nocookie.com");

    private MediaLinkOpener() {}

    public static void openLookedAt(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        Vec3d eye = client.player.getEyePos();
        Vec3d look = client.player.getRotationVec(1.0F).normalize();
        String world = client.world.getRegistryKey().getValue().toString();

        DisplayRegistry.Display target = DisplayRegistry.snapshot().values().stream()
                .filter(d -> d.world().equals(world))
                .filter(d -> "video".equals(d.type()) || "youtube".equals(d.type()) || "audio".equals(d.type()) || "external".equals(d.type()))
                .map(d -> new Candidate(d, new Vec3d(d.x(), d.y() + d.yOffset() + Math.max(0.25, d.height()) / 2.0, d.z())))
                .filter(c -> c.center().squaredDistanceTo(eye) <= MAX_DISTANCE_SQUARED)
                .filter(c -> {
                    Vec3d delta = c.center().subtract(eye);
                    return delta.lengthSquared() > 0.001 && look.dotProduct(delta.normalize()) >= MIN_LOOK_DOT;
                })
                .min(Comparator.comparingDouble(c -> c.center().squaredDistanceTo(eye)))
                .map(Candidate::display).orElse(null);

        if (target == null) {
            client.player.sendMessage(Text.literal("§7[HoloMedia] Mira un panel multimedia externo y pulsa O."), true);
            return;
        }

        try {
            URI uri = URI.create(target.source());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) {
                throw new IllegalArgumentException("Solo se permiten enlaces HTTPS públicos.");
            }
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            if ("youtube".equals(target.type()) && !YOUTUBE_HOSTS.contains(host)) {
                throw new IllegalArgumentException("El panel YouTube debe usar un dominio oficial de YouTube.");
            }
            Util.getOperatingSystem().open(uri.toString());
            client.player.sendMessage(Text.literal("§a[HoloMedia] Abriendo el enlace externo: §f" + target.id()), false);
        } catch (Exception ex) {
            client.player.sendMessage(Text.literal("§c[HoloMedia] No se pudo abrir el enlace: " + ex.getMessage()), false);
        }
    }

    private record Candidate(DisplayRegistry.Display display, Vec3d center) {}
}
