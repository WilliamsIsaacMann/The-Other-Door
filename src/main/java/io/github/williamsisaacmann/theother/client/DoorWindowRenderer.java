package io.github.williamsisaacmann.theother.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.williamsisaacmann.theother.TheOther;
import io.github.williamsisaacmann.theother.TheOtherDimensions;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Paints the view through a marked, open dark oak door.
 *
 * <p>The destination is a flat world, so its view can be drawn analytically and
 * exactly inside the 1x2 doorway rectangle: the horizon sits at eye height, the
 * ground below it is split into distance bands that fade into haze, and the sky
 * above fades from horizon haze to zenith blue. Every quad is a sub-rectangle of
 * the doorway, so no stencil/clipping is needed.</p>
 *
 * <p>The window is drawn from both sides of the door for now. A full destination
 * scene renderer (second {@code ClientLevel} + framebuffer) can replace
 * {@link #emitView} later without touching the door logic.</p>
 */
@Mod.EventBusSubscriber(modid = TheOther.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class DoorWindowRenderer {
    private static final double MAX_DISTANCE_SQR = 64.0D * 64.0D;
    private static final double[] GROUND_BANDS = {1.0D, 1.5D, 2.0D, 3.0D, 5.0D, 8.0D, 13.0D, 21.0D, 34.0D, 55.0D, 89.0D, 144.0D};
    private static final int SKY_STRIPS = 8;

    private static final float[] GRASS = {0.34F, 0.58F, 0.22F};
    private static final float[] HAZE = {0.72F, 0.82F, 0.95F};
    private static final float[] ZENITH = {0.35F, 0.55F, 0.95F};

    private static boolean loggedWindow; // TEMP diagnostic until the window is confirmed in game

    private DoorWindowRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            return;
        }
        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        Matrix4f matrix = poseStack.last().pose();
        long gameTime = level.getGameTime();

        BufferBuilder buffer = null;
        for (BlockPos pos : ClientDoorMarks.all(level.dimension())) {
            if (pos.distToCenterSqr(cameraPos.x, cameraPos.y, cameraPos.z) > MAX_DISTANCE_SQR) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.DARK_OAK_DOOR)
                    || state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER
                    || !state.getValue(DoorBlock.OPEN)
                    || !level.getBlockState(pos.above()).is(Blocks.DARK_OAK_DOOR)) {
                continue;
            }
            if (buffer == null) {
                buffer = beginWindow();
            }
            emitView(buffer, matrix, pos, state.getValue(DoorBlock.FACING).getStepZ(),
                    state.getValue(DoorBlock.FACING).getStepX(), cameraPos, gameTime);
            if (!loggedWindow) {
                loggedWindow = true;
                TheOther.LOGGER.info("The Other: drawing door window at {}", pos); // TEMP diagnostic
            }
        }

        if (buffer != null) {
            Tesselator.getInstance().end();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static BufferBuilder beginWindow() {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        return buffer;
    }

    /**
     * Emits the flat-world view as horizontal strips of the doorway rectangle.
     *
     * @param axisX door-width axis X component (perpendicular to the door's facing)
     * @param axisZ door-width axis Z component
     */
    private static void emitView(BufferBuilder buffer, Matrix4f matrix, BlockPos lower,
                                 double axisX, double axisZ, Vec3 cameraPos, long gameTime) {
        double bottom = lower.getY();
        double top = lower.getY() + 2.0D;
        double centerX = lower.getX() + 0.5D;
        double centerZ = lower.getZ() + 0.5D;
        double half = 0.5D;

        double eye = cameraPos.y;
        // Deliberate approximation for now: far above the destination ground, band by a
        // nearby plane so the window still reads as a flat world instead of pure haze.
        double ground = Math.max(TheOtherDimensions.SURFACE_Y, eye - 12.0D);
        double horizon = Math.max(bottom, Math.min(top, eye));

        // Ground: from the bottom of the doorway up to the horizon (eye height).
        if (eye > ground + 0.02D) {
            double previousY = bottom;
            double previousT = 0.0D;
            for (double t : GROUND_BANDS) {
                double bandY = eye - (eye - ground) / t;
                double y0 = Math.max(bottom, previousY);
                double y1 = Math.min(horizon, bandY);
                if (y1 > y0 + 1.0E-4D) {
                    float fog = (float) Math.min(1.0D, Math.log(Math.max(1.0D, previousT)) / Math.log(256.0D));
                    float shimmer = 0.97F + 0.03F * (float) Math.sin(gameTime * 0.05D + t);
                    emitStrip(buffer, matrix, cameraPos, centerX, centerZ, axisX, axisZ, half,
                            y0, y1, lerp(GRASS, HAZE, fog), shimmer);
                }
                previousY = bandY;
                previousT = t;
            }
            if (horizon > Math.max(bottom, previousY)) {
                emitStrip(buffer, matrix, cameraPos, centerX, centerZ, axisX, axisZ, half,
                        Math.max(bottom, previousY), horizon, HAZE, 1.0F);
            }
        }

        // Sky: from the horizon to the top of the doorway.
        if (horizon < top - 1.0E-4D) {
            for (int i = 0; i < SKY_STRIPS; i++) {
                double y0 = horizon + (top - horizon) * i / SKY_STRIPS;
                double y1 = horizon + (top - horizon) * (i + 1) / SKY_STRIPS;
                float f = (float) Math.sqrt((double) (i + 1) / SKY_STRIPS);
                emitStrip(buffer, matrix, cameraPos, centerX, centerZ, axisX, axisZ, half,
                        y0, y1, lerp(HAZE, ZENITH, f), 1.0F);
            }
        }
    }

    private static void emitStrip(BufferBuilder buffer, Matrix4f matrix, Vec3 cameraPos,
                                  double centerX, double centerZ, double axisX, double axisZ,
                                  double half, double y0, double y1, float[] color, float brightness) {
        float x0 = (float) (centerX - axisX * half - cameraPos.x);
        float z0 = (float) (centerZ - axisZ * half - cameraPos.z);
        float x1 = (float) (centerX + axisX * half - cameraPos.x);
        float z1 = (float) (centerZ + axisZ * half - cameraPos.z);
        float vy0 = (float) (y0 - cameraPos.y);
        float vy1 = (float) (y1 - cameraPos.y);
        float red = color[0] * brightness;
        float green = color[1] * brightness;
        float blue = color[2] * brightness;
        float alpha = 1.0F;
        // Vertices are camera-relative; the pose matrix holds the camera rotation only.
        buffer.vertex(matrix, x0, vy0, z0).color(red, green, blue, alpha).endVertex();
        buffer.vertex(matrix, x1, vy0, z1).color(red, green, blue, alpha).endVertex();
        buffer.vertex(matrix, x1, vy1, z1).color(red, green, blue, alpha).endVertex();
        buffer.vertex(matrix, x0, vy1, z0).color(red, green, blue, alpha).endVertex();
    }

    private static float[] lerp(float[] from, float[] to, float t) {
        return new float[]{
                from[0] + (to[0] - from[0]) * t,
                from[1] + (to[1] - from[1]) * t,
                from[2] + (to[2] - from[2]) * t
        };
    }
}
