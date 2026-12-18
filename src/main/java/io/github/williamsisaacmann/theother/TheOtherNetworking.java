package io.github.williamsisaacmann.theother;

import io.github.williamsisaacmann.theother.network.DoorMarksPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** The mod's network channel. */
public final class TheOtherNetworking {
    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TheOther.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private TheOtherNetworking() {
    }

    public static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            int id = 0;
            CHANNEL.messageBuilder(DoorMarksPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(DoorMarksPacket::encode)
                    .decoder(DoorMarksPacket::decode)
                    .consumerMainThread(DoorMarksPacket::handle)
                    .add();
        });
    }
}
