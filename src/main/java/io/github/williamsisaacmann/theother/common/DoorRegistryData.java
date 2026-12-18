package io.github.williamsisaacmann.theother.common;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Persistent registry of every special dark oak door, stored in the overworld's
 * {@code DimensionDataStorage} so one authoritative record covers all dimensions.
 *
 * <p>Doors are keyed by the <em>lower half</em> position. A door may be marked
 * without a target yet; the target (the paired return door) is created on first use.</p>
 */
public final class DoorRegistryData extends SavedData {
    public static final String KEY = "the_other_doors";

    private final Set<GlobalPos> doors = new HashSet<>();
    private final Map<GlobalPos, GlobalPos> links = new HashMap<>();
    private int nextPlatform;

    public static DoorRegistryData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(DoorRegistryData::load, DoorRegistryData::new, KEY);
    }

    public static DoorRegistryData load(CompoundTag tag) {
        DoorRegistryData data = new DoorRegistryData();
        ListTag doorsTag = tag.getList("doors", CompoundTag.TAG_COMPOUND);
        for (int i = 0; i < doorsTag.size(); i++) {
            data.doors.add(readPos(doorsTag.getCompound(i)));
        }
        ListTag linksTag = tag.getList("links", CompoundTag.TAG_COMPOUND);
        for (int i = 0; i < linksTag.size(); i++) {
            CompoundTag link = linksTag.getCompound(i);
            data.links.put(readPos(link.getCompound("from")), readPos(link.getCompound("to")));
        }
        data.nextPlatform = tag.getInt("nextPlatform");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag doorsTag = new ListTag();
        for (GlobalPos door : this.doors) {
            doorsTag.add(writePos(door));
        }
        tag.put("doors", doorsTag);

        ListTag linksTag = new ListTag();
        for (Map.Entry<GlobalPos, GlobalPos> link : this.links.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.put("from", writePos(link.getKey()));
            entry.put("to", writePos(link.getValue()));
            linksTag.add(entry);
        }
        tag.put("links", linksTag);
        tag.putInt("nextPlatform", this.nextPlatform);
        return tag;
    }

    private static CompoundTag writePos(GlobalPos pos) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", pos.dimension().location().toString());
        tag.putLong("pos", pos.pos().asLong());
        return tag;
    }

    private static GlobalPos readPos(CompoundTag tag) {
        ResourceKey<Level> dimension = ResourceKey.create(
                Registries.DIMENSION,
                new ResourceLocation(tag.getString("dim"))
        );
        return GlobalPos.of(dimension, BlockPos.of(tag.getLong("pos")));
    }

    public boolean isMarked(GlobalPos door) {
        return this.doors.contains(door);
    }

    @Nullable
    public GlobalPos targetOf(GlobalPos door) {
        return this.links.get(door);
    }

    public void mark(GlobalPos door) {
        if (this.doors.add(door)) {
            this.setDirty();
        }
    }

    public void link(GlobalPos from, GlobalPos to) {
        this.doors.add(from);
        this.doors.add(to);
        this.links.put(from, to);
        this.links.put(to, from);
        this.setDirty();
    }

    /** Removes the door and any link to or from it. The counterpart stays marked. */
    public void unmark(GlobalPos door) {
        boolean changed = this.doors.remove(door);
        changed |= this.links.remove(door) != null;
        changed |= this.links.values().removeIf(door::equals);
        if (changed) {
            this.setDirty();
        }
    }

    /** Removes just the pairing, keeping both doors marked. */
    public void unlink(GlobalPos door) {
        GlobalPos target = this.links.get(door);
        boolean changed = this.links.remove(door) != null;
        if (target != null) {
            changed |= this.links.remove(target) != null;
        }
        if (changed) {
            this.setDirty();
        }
    }

    public int allocatePlatformIndex() {
        int index = this.nextPlatform++;
        this.setDirty();
        return index;
    }

    public List<BlockPos> inChunk(ResourceKey<Level> dimension, ChunkPos chunk) {
        List<BlockPos> found = new ArrayList<>();
        for (GlobalPos door : this.doors) {
            if (door.dimension().equals(dimension) && new ChunkPos(door.pos()).equals(chunk)) {
                found.add(door.pos());
            }
        }
        return found;
    }

    public List<BlockPos> doorsIn(ResourceKey<Level> dimension) {
        List<BlockPos> found = new ArrayList<>();
        for (GlobalPos door : this.doors) {
            if (door.dimension().equals(dimension)) {
                found.add(door.pos());
            }
        }
        return found;
    }
}
