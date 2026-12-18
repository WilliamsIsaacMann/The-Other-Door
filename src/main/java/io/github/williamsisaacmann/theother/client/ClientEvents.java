package io.github.williamsisaacmann.theother.client;

import io.github.williamsisaacmann.theother.TheOther;
import io.github.williamsisaacmann.theother.TheOtherDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Seamless transition: vanilla opens {@link ReceivingLevelScreen} ("Loading terrain")
 * when a respawn packet changes dimension. When the trip involves The Other we cancel
 * that screen, so the dark void simply fades in. Chunks keep streaming in the
 * background and the server already force-loads the destination chunk.
 */
@Mod.EventBusSubscriber(modid = TheOther.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEvents {
    private static ResourceKey<Level> lastDimension;

    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof ReceivingLevelScreen)) {
            return;
        }
        // Only suppress when nothing else is on screen; otherwise keep the existing GUI.
        if (event.getCurrentScreen() != null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ResourceKey<Level> current = minecraft.level == null ? null : minecraft.level.dimension();
        if (TheOtherDimensions.THE_OTHER.equals(current) || TheOtherDimensions.THE_OTHER.equals(lastDimension)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        lastDimension = minecraft.level == null ? null : minecraft.level.dimension();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientDoorMarks.clear();
        lastDimension = null;
    }
}
