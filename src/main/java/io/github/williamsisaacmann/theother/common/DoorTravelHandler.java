package io.github.williamsisaacmann.theother.common;

import io.github.williamsisaacmann.theother.TheOther;
import io.github.williamsisaacmann.theother.TheOtherDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Server side passage: detects a player crossing an open, marked doorway and moves
 * them between the overworld door and its paired door in The Other.
 *
 * <p>The first crossing creates the return door and a small dark platform in the void
 * at a deterministic anchor, then links both doors in {@link DoorRegistryData}.</p>
 */
@Mod.EventBusSubscriber(modid = TheOther.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DoorTravelHandler {
    // Door lower-half Y: the flat world's surface (SURFACE_Y) is the top of its grass layer.
    private static final int PLATFORM_Y = (int) TheOtherDimensions.SURFACE_Y;
    private static final int PLATFORM_SPACING = 8;
    private static final int COOLDOWN_TICKS = 60;

    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    private static final Map<UUID, ResourceKey<Level>> LAST_DIM = new HashMap<>();
    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();
    private static final Map<UUID, GlobalPos> LAST_ENTRY = new HashMap<>();

    private DoorTravelHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        UUID id = player.getUUID();
        int cooldown = COOLDOWN.getOrDefault(id, 0);
        if (cooldown > 0) {
            COOLDOWN.put(id, cooldown - 1);
        }

        ServerLevel level = player.serverLevel();
        Vec3 current = player.position();
        Vec3 previous = LAST_POS.put(id, current);
        boolean sameDimension = level.dimension().equals(LAST_DIM.put(id, level.dimension()));

        rescueFromVoid(player, level);
        if (previous == null || !sameDimension || cooldown > 0 || player.isPassenger() || !player.isAlive()) {
            return;
        }
        // A teleport (ender pearl, command, another mod) is not a walk-through.
        if (previous.distanceToSqr(current) > 100.0D) {
            return;
        }

        DoorRegistryData data = DoorRegistryData.get(level.getServer());
        for (BlockPos lower : data.doorsIn(level.dimension())) {
            if (lower.distSqr(player.blockPosition()) > 64.0D) {
                continue;
            }
            BlockState state = level.getBlockState(lower);
            if (!state.is(Blocks.DARK_OAK_DOOR) || !state.getValue(DoorBlock.OPEN)) {
                continue;
            }
            if (!crossedDoorway(previous, current, lower, state)) {
                continue;
            }
            travel(player, GlobalPos.of(level.dimension(), lower));
            return;
        }

        preloadNearbyTargets(player, level, data);
    }

    /** True when the movement segment crosses the doorway plane inside the 1x2 opening. */
    private static boolean crossedDoorway(Vec3 previous, Vec3 current, BlockPos lower, BlockState state) {
        Direction facing = state.getValue(DoorBlock.FACING);
        Vec3 center = new Vec3(lower.getX() + 0.5D, lower.getY() + 1.0D, lower.getZ() + 0.5D);
        Vec3 normal = new Vec3(facing.getStepX(), 0.0D, facing.getStepZ());
        double before = previous.subtract(center).dot(normal);
        double after = current.subtract(center).dot(normal);
        // Strict sign change only: leaving from, or arriving exactly on, the plane is not a crossing.
        if (!((before < 0.0D && after > 0.0D) || (before > 0.0D && after < 0.0D))) {
            return false;
        }
        double t = before / (before - after);
        Vec3 hit = previous.lerp(current, t).subtract(new Vec3(lower.getX(), lower.getY(), lower.getZ()));
        if (hit.y < 0.0D || hit.y > 2.0D) {
            return false;
        }
        // Local coordinate along the doorway width: x for a z-facing door, z for an x-facing door.
        double along = Math.abs(normal.x) > 0.0D ? hit.z : hit.x;
        return along >= 0.0D && along <= 1.0D;
    }

    private static void travel(ServerPlayer player, GlobalPos door) {
        MinecraftServer server = player.serverLevel().getServer();
        GlobalPos target = resolveTarget(server, door);
        if (target == null) {
            return;
        }
        ServerLevel destination = server.getLevel(target.dimension());
        if (destination == null) {
            return;
        }

        UUID id = player.getUUID();
        LAST_ENTRY.put(id, door);
        LAST_POS.remove(id);
        COOLDOWN.put(id, COOLDOWN_TICKS);

        player.changeDimension(destination, new ITeleporter() {
            @Override
            public Entity placeEntity(Entity entity, ServerLevel currentWorld, ServerLevel destWorld,
                                      float yaw, Function<Boolean, Entity> repositionEntity) {
                Entity placed = repositionEntity.apply(false);
                Vec3 landing = findLanding(destWorld, target.pos(), placed);
                if (landing == null) {
                    landing = emergencyLanding(destWorld, target.pos());
                }
                placed.moveTo(landing.x, landing.y, landing.z, faceYaw(destWorld, target.pos(), landing), 0.0F);
                return placed;
            }

            @Override
            public boolean playTeleportSound(ServerPlayer teleported, ServerLevel sourceWorld, ServerLevel destWorld) {
                return false;
            }
        });
    }

    /** Returns the paired door, creating the void platform and return door if needed. */
    private static GlobalPos resolveTarget(MinecraftServer server, GlobalPos door) {
        DoorRegistryData data = DoorRegistryData.get(server);
        GlobalPos target = data.targetOf(door);
        if (target != null) {
            ServerLevel targetLevel = server.getLevel(target.dimension());
            if (targetLevel != null && targetLevel.getBlockState(target.pos()).is(Blocks.DARK_OAK_DOOR)) {
                return target;
            }
            data.unmark(target);
            data.unlink(door);
        }
        return createPair(server, door, data);
    }

    private static GlobalPos createPair(MinecraftServer server, GlobalPos source, DoorRegistryData data) {
        ServerLevel voidLevel = server.getLevel(TheOtherDimensions.THE_OTHER);
        if (voidLevel == null) {
            return null;
        }
        int index = data.allocatePlatformIndex();
        BlockPos anchor = new BlockPos(index * PLATFORM_SPACING, PLATFORM_Y, 0);
        buildArrivalPlatform(voidLevel, anchor);

        GlobalPos destination = GlobalPos.of(TheOtherDimensions.THE_OTHER, anchor);
        data.mark(destination);
        data.link(source, destination);

        DoorEvents.syncChunk(voidLevel, anchor);
        ServerLevel sourceLevel = server.getLevel(source.dimension());
        if (sourceLevel != null) {
            DoorEvents.syncChunk(sourceLevel, source.pos());
        }
        return destination;
    }

    private static void buildArrivalPlatform(ServerLevel level, BlockPos anchor) {
        level.getChunk(anchor.getX() >> 4, anchor.getZ() >> 4);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(anchor.offset(dx, -1, dz), Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 3);
            }
        }
        BlockState lower = Blocks.DARK_OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.NORTH)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)
                .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT)
                .setValue(DoorBlock.OPEN, false)
                .setValue(DoorBlock.POWERED, false);
        level.setBlock(anchor, lower, 3);
        level.setBlock(anchor.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
    }

    /**
     * Finds standing room on the window side of a door using the entity's full bounding
     * box, then tries the other side. Returns null when no candidate is safe.
     */
    @Nullable
    private static Vec3 findLanding(ServerLevel level, BlockPos doorLower, Entity entity) {
        BlockState state = level.getBlockState(doorLower);
        Direction facing = state.hasProperty(DoorBlock.FACING) ? state.getValue(DoorBlock.FACING) : Direction.NORTH;
        Vec3 front = new Vec3(-facing.getStepX(), 0.0D, -facing.getStepZ());
        Vec3 base = new Vec3(doorLower.getX() + 0.5D, doorLower.getY(), doorLower.getZ() + 0.5D);
        for (double distance : new double[]{1.2D, 0.8D, 1.6D, 2.0D}) {
            Vec3 candidate = base.add(front.scale(distance));
            if (isSafe(level, candidate, entity)) {
                return candidate;
            }
        }
        Vec3 behind = base.subtract(front.scale(1.2D));
        return isSafe(level, behind, entity) ? behind : null;
    }

    private static boolean isSafe(ServerLevel level, Vec3 feet, Entity entity) {
        EntityDimensions dimensions = entity.getDimensions(entity.getPose());
        double halfWidth = dimensions.width / 2.0D;
        AABB box = new AABB(
                feet.x - halfWidth, feet.y, feet.z - halfWidth,
                feet.x + halfWidth, feet.y + dimensions.height, feet.z + halfWidth
        );
        if (!level.noCollision(entity, box)) {
            return false;
        }
        BlockPos floor = BlockPos.containing(feet.x, feet.y - 0.1D, feet.z);
        return level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP);
    }

    /** Last resort when every landing candidate is obstructed. */
    private static Vec3 emergencyLanding(ServerLevel level, BlockPos doorLower) {
        if (level.dimension().equals(TheOtherDimensions.THE_OTHER)) {
            return new Vec3(doorLower.getX() + 0.5D, doorLower.getY(), doorLower.getZ() + 0.5D);
        }
        BlockPos spawn = level.getSharedSpawnPos();
        return new Vec3(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
    }

    private static float faceYaw(ServerLevel level, BlockPos doorLower, Vec3 from) {
        double dx = doorLower.getX() + 0.5D - from.x;
        double dz = doorLower.getZ() + 0.5D - from.z;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static void preloadNearbyTargets(ServerPlayer player, ServerLevel level, DoorRegistryData data) {
        if (player.tickCount % 20 != 0) {
            return;
        }
        MinecraftServer server = level.getServer();
        for (BlockPos lower : data.doorsIn(level.dimension())) {
            if (lower.distSqr(player.blockPosition()) > 256.0D) {
                continue;
            }
            GlobalPos target = data.targetOf(GlobalPos.of(level.dimension(), lower));
            if (target == null) {
                continue;
            }
            ServerLevel targetLevel = server.getLevel(target.dimension());
            if (targetLevel != null) {
                targetLevel.getChunk(target.pos().getX() >> 4, target.pos().getZ() >> 4);
            }
        }
    }

    /** A player who walks off the void platform is returned to the door they came through. */
    private static void rescueFromVoid(ServerPlayer player, ServerLevel level) {
        if (!level.dimension().equals(TheOtherDimensions.THE_OTHER) || player.getY() > 0.0D) {
            return;
        }
        MinecraftServer server = level.getServer();
        GlobalPos entry = LAST_ENTRY.get(player.getUUID());
        ServerLevel destination = entry == null ? null : server.getLevel(entry.dimension());
        Vec3 landing;
        if (destination != null && destination.getBlockState(entry.pos()).is(Blocks.DARK_OAK_DOOR)) {
            landing = findLanding(destination, entry.pos(), player);
            if (landing == null) {
                BlockPos spawn = destination.getSharedSpawnPos();
                landing = new Vec3(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
            }
        } else {
            destination = server.overworld();
            BlockPos spawn = destination.getSharedSpawnPos();
            landing = new Vec3(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
        }
        COOLDOWN.put(player.getUUID(), COOLDOWN_TICKS);
        player.teleportTo(destination, landing.x, landing.y, landing.z, player.getYRot(), player.getXRot());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_POS.remove(id);
        LAST_DIM.remove(id);
        COOLDOWN.remove(id);
        LAST_ENTRY.remove(id);
    }
}
