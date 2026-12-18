package io.github.williamsisaacmann.theother;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Dimension keys used by the mod. */
public final class TheOtherDimensions {
    /** The world behind the door. Defined by datapack JSON. */
    public static final ResourceKey<Level> THE_OTHER = ResourceKey.create(
            Registries.DIMENSION,
            new ResourceLocation(TheOther.MODID, "the_other")
    );

    /** Y of the walkable surface of The Other: flat layers start at min_y (-64) with 4 layers. */
    public static final double SURFACE_Y = -60.0D;

    private TheOtherDimensions() {
    }
}
