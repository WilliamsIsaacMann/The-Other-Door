package io.github.williamsisaacmann.theother.client;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client side cache of marked doors, fed by {@link io.github.williamsisaacmann.theother.network.DoorMarksPacket}.
 * Purely cosmetic: the server always validates interactions.
 */
public final class ClientDoorMarks {
    private static final Map<ResourceLocation, Map<Long, Set<BlockPos>>> MARKS = new HashMap<>();

    private ClientDoorMarks() {
    }

    public static void replace(ResourceLocation dimension, ChunkPos chunk, List<BlockPos> positions) {
        Map<Long, Set<BlockPos>> byChunk = MARKS.computeIfAbsent(dimension, key -> new HashMap<>());
        if (positions.isEmpty()) {
            byChunk.remove(chunk.toLong());
        } else {
            byChunk.put(chunk.toLong(), new HashSet<>(positions));
        }
    }

    public static boolean isMarked(ResourceKey<Level> dimension, BlockPos pos) {
        Map<Long, Set<BlockPos>> byChunk = MARKS.get(dimension.location());
        if (byChunk == null) {
            return false;
        }
        Set<BlockPos> inChunk = byChunk.get(new ChunkPos(pos).toLong());
        return inChunk != null && inChunk.contains(pos);
    }

    public static Collection<BlockPos> all(ResourceKey<Level> dimension) {
        Map<Long, Set<BlockPos>> byChunk = MARKS.get(dimension.location());
        if (byChunk == null || byChunk.isEmpty()) {
            return List.of();
        }
        List<BlockPos> all = new ArrayList<>();
        for (Set<BlockPos> inChunk : byChunk.values()) {
            all.addAll(inChunk);
        }
        return all;
    }

    public static void clear() {
        MARKS.clear();
    }
}
