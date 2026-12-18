package io.github.williamsisaacmann.theother.common;

import io.github.williamsisaacmann.theother.TheOther;
import io.github.williamsisaacmann.theother.TheOtherDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.platform_specific.IPRegistry;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalExtension;
import qouteall.imm_ptl.core.portal.PortalManipulation;

import java.util.List;

/**
 * Wires a marked dark oak door into Immersive Portals.
 *
 * <p>The door is not reimplemented: an IP portal entity is created exactly the way IP
 * creates its own nether portals - a bi-way, bi-faced cluster of four {@link Portal}
 * entities ({@code p1}, flipped {@code p2}, reverse {@code t1}, flipped reverse
 * {@code t2}) with {@link PortalExtension#initializeClusterBind}. IP then owns the
 * see-through rendering, the remote chunk streaming and the seamless teleport.</p>
 */
public final class PortalManager {
    private static final int PLATFORM_SPACING = 8;
    private static final int PLATFORM_Y = (int) TheOtherDimensions.SURFACE_Y;
    private static final double PORTAL_SEARCH_RADIUS = 2.0D;
    /** Gap between the portal edge and the open door leaf / door frame. */
    private static final double PORTAL_MARGIN = 0.03D;

    private PortalManager() {
    }

    public static void onDoorOpened(ServerLevel level, BlockPos lower) {
        ensurePortals(level, lower);
    }

    public static void onDoorClosed(ServerLevel level, BlockPos lower) {
        removePortals(level, lower);
    }

    private static void ensurePortals(ServerLevel level, BlockPos lower) {
        MinecraftServer server = level.getServer();
        DoorRegistryData data = DoorRegistryData.get(server);
        GlobalPos source = GlobalPos.of(level.dimension(), lower);
        GlobalPos target = resolveTarget(server, source, data);
        if (target == null) {
            return;
        }
        ServerLevel sourceLevel = server.getLevel(source.dimension());
        ServerLevel targetLevel = server.getLevel(target.dimension());
        if (sourceLevel == null || targetLevel == null) {
            return;
        }
        if (!sourceLevel.getBlockState(source.pos()).is(Blocks.DARK_OAK_DOOR)) {
            return;
        }

        openDoor(targetLevel, target.pos());

        if (!hasPortalNear(sourceLevel, source.pos()) || !hasPortalNear(targetLevel, target.pos())) {
            removePortalNear(sourceLevel, source.pos());
            removePortalNear(targetLevel, target.pos());
            createPortalPair(sourceLevel, targetLevel, source.pos(), target.pos());
        }
    }

    public static void removePortals(ServerLevel level, BlockPos lower) {
        MinecraftServer server = level.getServer();
        DoorRegistryData data = DoorRegistryData.get(server);
        GlobalPos source = GlobalPos.of(level.dimension(), lower);
        GlobalPos target = data.targetOf(source);
        removePortalNear(level, lower);
        if (target != null) {
            ServerLevel targetLevel = server.getLevel(target.dimension());
            if (targetLevel != null) {
                removePortalNear(targetLevel, target.pos());
            }
        }
    }

    /** Creates the IP portal cluster between two doorways, mirroring IP's own portal generation. */
    private static void createPortalPair(ServerLevel fromLevel, ServerLevel toLevel,
                                         BlockPos fromDoor, BlockPos toDoor) {
        BlockState fromState = fromLevel.getBlockState(fromDoor);
        BlockState toState = toLevel.getBlockState(toDoor);
        if (!fromState.is(Blocks.DARK_OAK_DOOR) || !toState.is(Blocks.DARK_OAK_DOOR)) {
            return;
        }
        Direction fromFacing = fromState.getValue(DoorBlock.FACING);
        Direction toFacing = toState.getValue(DoorBlock.FACING);
        Direction fromSide = fromFacing.getOpposite();
        Direction toSide = toFacing.getOpposite();

        double[] fromFree = freeInterval(fromLevel, fromDoor, fromFacing);
        double[] toFree = freeInterval(toLevel, toDoor, toFacing);
        double width = Math.min(fromFree[1] - fromFree[0], toFree[1] - toFree[0]) - 2.0D * PORTAL_MARGIN;
        if (width < 0.2D) {
            width = 0.2D;
        }
        AABB fromArea = portalArea(fromDoor, fromFacing, fromFree, width);
        Vec3 toCenter = surfaceCenter(portalArea(toDoor, toFacing, toFree, width), toSide);

        Portal p1 = PortalManipulation.createOrthodoxPortal(
                IPRegistry.PORTAL.get(), fromLevel, toLevel,
                fromSide, fromArea, toCenter
        );
        Portal p2 = PortalManipulation.createFlippedPortal(p1, IPRegistry.PORTAL.get());
        Portal t1 = PortalManipulation.createReversePortal(p1, IPRegistry.PORTAL.get());
        Portal t2 = PortalManipulation.createFlippedPortal(t1, IPRegistry.PORTAL.get());
        PortalExtension.initializeClusterBind(p1, p2, t1, t2);

        for (Portal portal : List.of(p1, p2, t1, t2)) {
            PortalAPI.spawnServerEntity(portal);
        }
        TheOther.LOGGER.info("The Other: created portal cluster {} <-> {}", fromDoor, toDoor);
    }

    private static GlobalPos resolveTarget(MinecraftServer server, GlobalPos door, DoorRegistryData data) {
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
        ServerLevel otherLevel = server.getLevel(TheOtherDimensions.THE_OTHER);
        if (otherLevel == null) {
            return null;
        }
        int index = data.allocatePlatformIndex();
        BlockPos anchor = new BlockPos(index * PLATFORM_SPACING, PLATFORM_Y, 0);
        buildArrivalPlatform(otherLevel, anchor, facingOf(server, source));

        GlobalPos destination = GlobalPos.of(TheOtherDimensions.THE_OTHER, anchor);
        data.mark(destination);
        data.link(source, destination);
        return destination;
    }

    private static Direction facingOf(MinecraftServer server, GlobalPos door) {
        ServerLevel level = server.getLevel(door.dimension());
        if (level == null) {
            return Direction.NORTH;
        }
        BlockState state = level.getBlockState(door.pos());
        return state.is(Blocks.DARK_OAK_DOOR) ? state.getValue(DoorBlock.FACING) : Direction.NORTH;
    }

    private static void buildArrivalPlatform(ServerLevel level, BlockPos anchor, Direction facing) {
        level.getChunk(anchor.getX() >> 4, anchor.getZ() >> 4);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(anchor.offset(dx, -1, dz), Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 3);
            }
        }
        BlockState lower = Blocks.DARK_OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, facing)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)
                .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT)
                .setValue(DoorBlock.OPEN, true)
                .setValue(DoorBlock.POWERED, false);
        level.setBlock(anchor, lower, 3);
        level.setBlock(anchor.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
    }

    private static void openDoor(ServerLevel level, BlockPos lower) {
        BlockState state = level.getBlockState(lower);
        if (!state.is(Blocks.DARK_OAK_DOOR) || state.getValue(DoorBlock.OPEN)) {
            return;
        }
        level.setBlockAndUpdate(lower, state.setValue(DoorBlock.OPEN, true));
        BlockState upper = level.getBlockState(lower.above());
        if (upper.is(Blocks.DARK_OAK_DOOR)) {
            level.setBlockAndUpdate(lower.above(), upper.setValue(DoorBlock.OPEN, true));
        }
    }

    public static AABB doorArea(BlockPos lower) {
        return new AABB(
                lower.getX(), lower.getY(), lower.getZ(),
                lower.getX() + 1.0D, lower.getY() + 2.0D, lower.getZ() + 1.0D
        );
    }

    /**
     * Free passage of an open door along its width axis, read from the real block shape so
     * it is correct for every facing/hinge combination: the open leaf hugs one side of the
     * doorway and the return value is the larger empty interval on the other side.
     */
    private static double[] freeInterval(ServerLevel level, BlockPos lower, Direction facing) {
        AABB leaf = level.getBlockState(lower).getShape(level, lower).bounds();
        boolean widthIsZ = facing.getAxis() == Direction.Axis.X;
        double min = widthIsZ ? leaf.minZ : leaf.minX;
        double max = widthIsZ ? leaf.maxZ : leaf.maxX;
        if (min <= 0.0D && max >= 1.0D) {
            return new double[]{0.0D, 1.0D};
        }
        return min >= 1.0D - max ? new double[]{0.0D, min} : new double[]{max, 1.0D};
    }

    /** Aperture used by the portal quad: the free passage, full height, flush with the doorway. */
    private static AABB portalArea(BlockPos lower, Direction facing, double[] free, double width) {
        double center = (free[0] + free[1]) / 2.0D;
        double low = center - width / 2.0D;
        double high = center + width / 2.0D;
        boolean widthIsZ = facing.getAxis() == Direction.Axis.X;
        double minX = widthIsZ ? lower.getX() : lower.getX() + low;
        double maxX = widthIsZ ? lower.getX() + 1.0D : lower.getX() + high;
        double minZ = widthIsZ ? lower.getZ() + low : lower.getZ();
        double maxZ = widthIsZ ? lower.getZ() + high : lower.getZ() + 1.0D;
        return new AABB(minX, lower.getY(), minZ, maxX, lower.getY() + 2.0D, maxZ);
    }

    /** Center of one face of a box, matching PortalAPI.setPortalOrthodoxShape's placement. */
    private static Vec3 surfaceCenter(AABB area, Direction side) {
        Vec3 center = area.getCenter();
        return switch (side) {
            case EAST -> new Vec3(area.maxX, center.y, center.z);
            case WEST -> new Vec3(area.minX, center.y, center.z);
            case SOUTH -> new Vec3(center.x, center.y, area.maxZ);
            case NORTH -> new Vec3(center.x, center.y, area.minZ);
            default -> center;
        };
    }

    private static boolean hasPortalNear(ServerLevel level, BlockPos lower) {
        return !findPortals(level, lower).isEmpty();
    }

    private static List<Portal> findPortals(ServerLevel level, BlockPos lower) {
        Vec3 center = new Vec3(lower.getX() + 0.5D, lower.getY() + 1.0D, lower.getZ() + 0.5D);
        double radiusSqr = PORTAL_SEARCH_RADIUS * PORTAL_SEARCH_RADIUS;
        return level.getEntitiesOfClass(
                Portal.class,
                doorArea(lower).inflate(PORTAL_SEARCH_RADIUS),
                portal -> portal.getOriginPos().distanceToSqr(center) <= radiusSqr
        );
    }

    private static void removePortalNear(ServerLevel level, BlockPos lower) {
        for (Portal portal : findPortals(level, lower)) {
            portal.remove(Entity.RemovalReason.KILLED);
        }
    }
}
