package com.goodcontent.excavation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/** Loaded Feed owners only. Selection stays horizontal and preserves insertion order for ties. */
final class NearbyFeedIndex<T> {
    static final int RADIUS = 64;
    private record Entry<T>(BlockPos pos, T owner, long order) {}
    private final Map<Long, Map<BlockPos, Entry<T>>> chunks = new HashMap<>();
    private long order;

    void add(BlockPos position, T owner) {
        var pos = position.immutable();
        chunks.computeIfAbsent(ChunkPos.asLong(pos), key -> new HashMap<>()).compute(pos,
            (key, old) -> new Entry<>(key, owner, old == null ? order++ : old.order));
    }

    void remove(BlockPos pos, T owner) {
        long chunk = ChunkPos.asLong(pos);
        var entries = chunks.get(chunk);
        if (entries == null) return;
        var existing = entries.get(pos);
        if (existing != null && existing.owner == owner) entries.remove(pos);
        if (entries.isEmpty()) chunks.remove(chunk);
    }

    boolean isEmpty() { return chunks.isEmpty(); }

    T nearest(BlockPos target, Predicate<T> usable) {
        Entry<T> nearest = null;
        long distance = (long) RADIUS * RADIUS;
        int minX = (int) (((long) target.getX() - RADIUS) >> 4), maxX = (int) (((long) target.getX() + RADIUS) >> 4);
        int minZ = (int) (((long) target.getZ() - RADIUS) >> 4), maxZ = (int) (((long) target.getZ() + RADIUS) >> 4);
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            var entries = chunks.get(ChunkPos.asLong(x, z));
            if (entries == null) continue;
            for (var entry : entries.values()) {
                long dx = (long) entry.pos.getX() - target.getX(), dz = (long) entry.pos.getZ() - target.getZ();
                long squared = dx * dx + dz * dz;
                if (squared > distance || (nearest != null && squared == distance && entry.order >= nearest.order)) continue;
                if (!usable.test(entry.owner)) continue;
                nearest = entry;
                distance = squared;
            }
        }
        return nearest == null ? null : nearest.owner;
    }
}
