package io.github.williamsisaacmann.theother.network;

import io.github.williamsisaacmann.theother.client.ClientDoorMarks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server to client snapshot of every marked dark oak door (lower half) inside one
 * chunk of one dimension. Clients replace their cached set for that chunk with the
 * list, so an empty list clears stale entries.
 */
public record DoorMarksPacket(ResourceLocation dimension, ChunkPos chunk, List<BlockPos> marked) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(this.dimension);
        buf.writeLong(this.chunk.toLong());
        buf.writeVarInt(this.marked.size());
        for (BlockPos pos : this.marked) {
            buf.writeBlockPos(pos);
        }
    }

    public static DoorMarksPacket decode(FriendlyByteBuf buf) {
        ResourceLocation dimension = buf.readResourceLocation();
        ChunkPos chunk = new ChunkPos(buf.readLong());
        int size = buf.readVarInt();
        List<BlockPos> marked = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            marked.add(buf.readBlockPos());
        }
        return new DoorMarksPacket(dimension, chunk, marked);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        // Registered with consumerMainThread, so this already runs on the client thread.
        ClientDoorMarks.replace(this.dimension, this.chunk, this.marked);
        context.get().setPacketHandled(true);
    }
}
