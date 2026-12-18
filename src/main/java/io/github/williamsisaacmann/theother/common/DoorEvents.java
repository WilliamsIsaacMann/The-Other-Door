package io.github.williamsisaacmann.theother.common;

import io.github.williamsisaacmann.theother.TheOther;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

/**
 * Server side door lifecycle: mark a dark oak door when it is placed, unmark it when it
 * is broken, and drive the Immersive Portals cluster when a marked door is opened or closed.
 */
@Mod.EventBusSubscriber(modid = TheOther.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DoorEvents {
    private DoorEvents() {
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockState placed = event.getPlacedBlock();
        if (!placed.is(Blocks.DARK_OAK_DOOR)) {
            return;
        }
        BlockPos lower = lowerHalf(event.getPos(), placed);
        DoorRegistryData data = DoorRegistryData.get(level.getServer());
        data.mark(GlobalPos.of(level.dimension(), lower));
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockState broken = event.getState();
        if (!broken.is(Blocks.DARK_OAK_DOOR)) {
            return;
        }
        BlockPos lower = lowerHalf(event.getPos(), broken);
        GlobalPos door = GlobalPos.of(level.dimension(), lower);
        DoorRegistryData data = DoorRegistryData.get(level.getServer());
        if (data.isMarked(door)) {
            PortalManager.removePortals(level, lower);
            data.unmark(door);
        }
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getSide() != LogicalSide.SERVER) {
            return;
        }
        Level level = event.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.DARK_OAK_DOOR)) {
            return;
        }
        BlockPos lower = lowerHalf(pos, state);
        DoorRegistryData data = DoorRegistryData.get(serverLevel.getServer());
        if (!data.isMarked(GlobalPos.of(serverLevel.dimension(), lower))) {
            return;
        }
        if (state.getValue(DoorBlock.OPEN)) {
            PortalManager.onDoorClosed(serverLevel, lower);
        } else {
            level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.8F, 1.0F);
            PortalManager.onDoorOpened(serverLevel, lower);
        }
    }

    /** Normalizes either door half to the lower half position. */
    public static BlockPos lowerHalf(BlockPos pos, BlockState state) {
        return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
    }
}
