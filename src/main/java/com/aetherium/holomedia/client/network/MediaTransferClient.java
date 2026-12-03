package com.aetherium.holomedia.client.network;

import com.aetherium.holomedia.client.HoloMediaClient;
import com.aetherium.holomedia.client.display.DisplayRegistry;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.BitSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Reassembles authenticated, bounded chunks from the connected Minecraft server. */
public final class MediaTransferClient {
    private static final long MAX_ASSET_BYTES = 128L * 1024 * 1024;
    private static final int CHUNK_BYTES = MediaChunkPayload.MAX_CHUNK_BYTES;
    private static final Path ROOT = FabricLoader.getInstance().getConfigDir()
            .resolve("aetherium").resolve("holomedia").resolve("server-assets");
    private static final Map<String, Transfer> ACTIVE = new ConcurrentHashMap<>();
    private static final java.util.Set<String> REQUESTED = ConcurrentHashMap.newKeySet();
    private static final Queue<String> PENDING = new ConcurrentLinkedQueue<>();
    private static volatile String inFlightAsset;
    private static volatile long nextRequestAt;
    private static volatile long requestStartedAt;

    private MediaTransferClient() {}

    public static void request(String assetId) {
        if (assetId == null || !assetId.matches("[A-Za-z0-9_-]{1,40}") || !REQUESTED.add(assetId)) return;
        PENDING.add(assetId);
        pumpRequests();
    }

    /** Called every client tick; only one asset is requested at a time to match the server's transfer gate. */
    public static void tick() {
        pumpRequests();
        String active = inFlightAsset;
        if (active != null && System.currentTimeMillis() - requestStartedAt > 120_000L) {
            HoloMediaClient.LOGGER.warn("HoloMedia transfer '{}' timed out; it can be requested again after the next snapshot.", active);
            REQUESTED.remove(active);
            inFlightAsset = null;
            requestStartedAt = 0L;
        }
    }

    private static void pumpRequests() {
        if (inFlightAsset != null || System.currentTimeMillis() < nextRequestAt) return;
        String assetId = PENDING.poll();
        if (assetId == null) return;
        if (!ClientPlayNetworking.canSend(MediaRequestPayload.ID)) {
            REQUESTED.remove(assetId);
            HoloMediaClient.LOGGER.warn("The server does not support HoloMedia asset transfers yet.");
            return;
        }
        try {
            ClientPlayNetworking.send(new MediaRequestPayload(assetId));
            inFlightAsset = assetId;
            requestStartedAt = System.currentTimeMillis();
            // Paper plugin limits each player to one transfer per three seconds.
            nextRequestAt = requestStartedAt + 3_100L;
        } catch (RuntimeException ex) {
            REQUESTED.remove(assetId);
            HoloMediaClient.LOGGER.warn("Could not request HoloMedia asset '{}': {}", assetId, ex.getMessage());
        }
    }

    private static void transferFinished(String assetId) {
        if (assetId.equals(inFlightAsset)) {
            inFlightAsset = null;
            requestStartedAt = 0L;
            pumpRequests();
        }
    }

    public static void accept(MediaChunkPayload chunk) {
        String key = null;
        Transfer transfer = null;
        try {
            if (chunk == null || !chunk.assetId().matches("[A-Za-z0-9_-]{1,40}")
                    || !chunk.sha256().matches("[a-fA-F0-9]{64}")
                    || chunk.totalBytes() < 1 || chunk.totalBytes() > MAX_ASSET_BYTES
                    || chunk.total() < 1 || chunk.total() > 6000
                    || chunk.total() != (chunk.totalBytes() + CHUNK_BYTES - 1) / CHUNK_BYTES
                    || chunk.index() < 0 || chunk.index() >= chunk.total()
                    || chunk.data() == null || chunk.data().length < 1 || chunk.data().length > CHUNK_BYTES) {
                throw new IOException("Invalid media chunk metadata");
            }
            if (!REQUESTED.contains(chunk.assetId())) {
                throw new IOException("Unrequested media chunk");
            }
            int expected = (int) Math.min(CHUNK_BYTES, chunk.totalBytes() - (long) chunk.index() * CHUNK_BYTES);
            if (chunk.data().length != expected) throw new IOException("Invalid media chunk length");

            key = chunk.assetId() + ":" + chunk.sha256().toLowerCase();
            transfer = ACTIVE.computeIfAbsent(key, ignored -> {
                try { return new Transfer(chunk.assetId(), chunk.sha256().toLowerCase(), chunk.total(), chunk.totalBytes()); }
                catch (IOException ex) { throw new java.util.concurrent.CompletionException(ex); }
            });
            if (transfer.total != chunk.total() || transfer.size != chunk.totalBytes()) {
                throw new IOException("Inconsistent media transfer metadata");
            }
            synchronized (transfer) {
                if (transfer.received.get(chunk.index())) return;
                transfer.file.seek((long) chunk.index() * CHUNK_BYTES);
                transfer.file.write(chunk.data());
                transfer.received.set(chunk.index());
                transfer.receivedCount++;
                if (transfer.receivedCount == transfer.total) finish(key, transfer);
            }
        } catch (Exception ex) {
            if (transfer != null) {
                if (key != null) ACTIVE.remove(key, transfer);
                transfer.closeQuietly();
                REQUESTED.remove(transfer.assetId);
            } else if (chunk != null && chunk.assetId() != null) {
                REQUESTED.remove(chunk.assetId());
            }
            HoloMediaClient.LOGGER.warn("Rejected HoloMedia transfer chunk: {}", ex.getMessage());
        }
    }

    private static void finish(String key, Transfer transfer) throws Exception {
        transfer.file.getFD().sync();
        transfer.file.close();
        String actual;
        try (var in = Files.newInputStream(transfer.part)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[32 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
            actual = HexFormat.of().formatHex(digest.digest());
        }
        if (!actual.equalsIgnoreCase(transfer.hash)) {
            throw new IOException("Media SHA-256 verification failed");
        }
        Path target = ROOT.resolve(transfer.assetId + "-" + transfer.hash + ".asset");
        try {
            Files.move(transfer.part, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
            Files.move(transfer.part, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        ACTIVE.remove(key, transfer);
        transferFinished(transfer.assetId);
        HoloMediaClient.LOGGER.info("Downloaded official HoloMedia asset '{}'.", transfer.assetId);
        DisplayRegistry.assetReady(transfer.assetId, target);
    }

    public static void clear() {
        ACTIVE.values().forEach(Transfer::closeQuietly);
        ACTIVE.clear();
        REQUESTED.clear();
        PENDING.clear();
        inFlightAsset = null;
        requestStartedAt = 0L;
        nextRequestAt = 0L;
    }

    private static final class Transfer {
        final String assetId, hash;
        final int total;
        final long size;
        final Path part;
        final RandomAccessFile file;
        final BitSet received;
        int receivedCount;

        Transfer(String assetId, String hash, int total, long size) throws IOException {
            this.assetId = assetId;
            this.hash = hash;
            this.total = total;
            this.size = size;
            Files.createDirectories(ROOT);
            this.part = Files.createTempFile(ROOT, "holomedia-", ".part");
            this.file = new RandomAccessFile(part.toFile(), "rw");
            this.file.setLength(size);
            this.received = new BitSet(total);
        }
        void closeQuietly() {
            try { file.close(); } catch (IOException ignored) {}
            try { Files.deleteIfExists(part); } catch (IOException ignored) {}
        }
    }
}
