package io.github.williamsisaacmann.theother;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * The Other.
 *
 * <p>A dark oak door becomes a threshold: opening it reveals The Other through
 * Immersive Portals, and walking through moves the player between the two
 * worlds seamlessly.</p>
 */
@Mod(TheOther.MODID)
public final class TheOther {
    public static final String MODID = "the_other";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TheOther() {
        LOGGER.info("The Other is loading");
    }
}
