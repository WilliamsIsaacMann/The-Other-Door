package io.github.williamsisaacmann.theother.common;

import io.github.williamsisaacmann.theother.TheOther;
import io.github.williamsisaacmann.theother.TheOtherNetworking;
import io.github.williamsisaacmann.theother.network.DoorMarksPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Server side door lifecycle: mark a dark oak door when it is placed, unmark it when
 * it is broken, play the end portal sound when a marked door is opened, and keep
 * watching clients in sync.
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
        GlobalPos door = GlobalPos.of(level.dimension(), lower);
        if (!data.isMarked(door)) {
            data.mark(door);
            syncChunk(level, lower);
        }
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
        DoorRegistryData data = DoorRegistryData.get(level.getServer());
        GlobalPos door = GlobalPos.of(level.dimension(), lower);
        if (data.isMarked(door)) {
            data.unmark(door);
            syncChunk(level, lower);
        }
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getSide() != LogicalSide.SERVER) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.DARK_OAK_DOOR) || state.getValue(DoorBlock.OPEN)) {
            return;
        }
        BlockPos lower = lowerHalf(pos, state);
        DoorRegistryData data = DoorRegistryData.get(level.getServer());
        if (data.isMarked(GlobalPos.of(level.dimension(), lower))) {
            level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.8F, 1.0F);
            // Re-send marks on interaction in case an earlier sync was missed.
            if (level instanceof ServerLevel serverLevel) {
                syncChunk(serverLevel, lower);
            }
        }
    }

    @SubscribeEvent
    public static void onChunkWatch(ChunkWatchEvent.Watch event) {
        ServerLevel level = event.getLevel();
        ServerPlayer player = event.getPlayer();
        ChunkPos chunk = event.getPos();
        DoorRegistryData data = DoorRegistryData.get(level.getServer());

        List<BlockPos> valid = new ArrayList<>();
        for (BlockPos pos : data.inChunk(level.dimension(), chunk)) {
            if (level.getBlockState(pos).is(Blocks.DARK_OAK_DOOR)) {
                valid.add(pos);
            } else {
                data.unmark(GlobalPos.of(level.dimension(), pos));
            }
        }
        if (!valid.isEmpty()) {
            TheOtherNetworking.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new DoorMarksPacket(level.dimension().location(), chunk, valid)
            );
        }
    }

    /** Pushes the full marked-door list of a chunk to everyone tracking it. */
    public static void syncChunk(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos);
        DoorRegistryData data = DoorRegistryData.get(level.getServer());

        List<BlockPos> valid = new ArrayList<>();
        for (BlockPos marked : data.inChunk(level.dimension(), chunk)) {
            if (level.getBlockState(marked).is(Blocks.DARK_OAK_DOOR)) {
                valid.add(marked);
            } else {
                data.unmark(GlobalPos.of(level.dimension(), marked));
            }
        }
        TheOtherNetworking.CHANNEL.send(
                PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)),
                new DoorMarksPacket(level.dimension().location(), chunk, valid)
        );
    }

    /** Normalizes either door half to the lower half position. */
    public static BlockPos lowerHalf(BlockPos pos, BlockState state) {
        return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
    }
}
