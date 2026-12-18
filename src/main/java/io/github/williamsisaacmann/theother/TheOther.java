package io.github.williamsisaacmann.theother;

import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * The Other.
 *
 * <p>A dark oak door becomes a threshold: from one side it is a window into
 * The Other, a dark void dimension; from the other side it is just a doorway.
 * Walking through moves the player between the two worlds without a loading
 * screen.</p>
 */
@Mod(TheOther.MODID)
public final class TheOther {
    public static final String MODID = "the_other";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TheOther() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(TheOtherNetworking::commonSetup);
        LOGGER.info("The Other is loading");
    }
}
