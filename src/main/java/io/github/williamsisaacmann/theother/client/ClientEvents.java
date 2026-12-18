package io.github.williamsisaacmann.theother.client;

import io.github.williamsisaacmann.theother.TheOther;
import io.github.williamsisaacmann.theother.TheOtherDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Seamless transition. On a dimension change 1.20.1 first shows a
 * {@link ProgressScreen} with "Joining world..." (from {@code Minecraft#setLevel})
 * and then opens a {@link ReceivingLevelScreen} ("Loading terrain...").
 *
 * <p>When the trip involves The Other we replace the receiving screen with
 * nothing, which also closes the interim progress screen, and a short tick
 * watchdog clears any leftover loading screen.</p>
 */
@Mod.EventBusSubscriber(modid = TheOther.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEvents {
    private static final int WATCHDOG_TICKS = 5;

    private static ResourceKey<Level> lastDimension;
    private static int watchdog;

    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof ReceivingLevelScreen)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ResourceKey<Level> current = minecraft.level == null ? null : minecraft.level.dimension();
        if (involvesTheOther(current) || involvesTheOther(lastDimension)) {
            // Replace with no screen at all: this also closes the "Joining world" progress screen.
            event.setNewScreen(null);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ResourceKey<Level> current = minecraft.level == null ? null : minecraft.level.dimension();
        if (current != null && lastDimension != null && !current.equals(lastDimension)
                && (involvesTheOther(current) || involvesTheOther(lastDimension))) {
            watchdog = WATCHDOG_TICKS;
        }
        lastDimension = current;

        if (watchdog > 0) {
            watchdog--;
            Screen screen = minecraft.screen;
            if (screen instanceof ReceivingLevelScreen || screen instanceof ProgressScreen) {
                minecraft.setScreen(null);
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientDoorMarks.clear();
        lastDimension = null;
        watchdog = 0;
    }

    private static boolean involvesTheOther(ResourceKey<Level> dimension) {
        return TheOtherDimensions.THE_OTHER.equals(dimension);
    }
}
