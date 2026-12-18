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
import net.minecraft.core.Direction;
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
 * Draws the one-sided window inside marked, open dark oak doors.
 *
 * <p>The destination is an empty dark void, so its view is the darkness of the End
 * sky with a slow shimmer. The quad sits on the door's center plane; depth testing
 * makes a closed door hide it for free. Only the side opposite {@code FACING} (the
 * side the closed door leaf hugs, where a player naturally stands) sees it.</p>
 */
@Mod.EventBusSubscriber(modid = TheOther.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class DoorWindowRenderer {
    private static final double MAX_DISTANCE_SQR = 64.0D * 64.0D;

    private DoorWindowRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || level.dimension().equals(TheOtherDimensions.THE_OTHER)) {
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
            Direction facing = state.getValue(DoorBlock.FACING);
            Vec3 center = new Vec3(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D);
            Vec3 visible = new Vec3(-facing.getStepX(), 0.0D, -facing.getStepZ());
            if (cameraPos.subtract(center).dot(visible) <= 0.05D) {
                continue;
            }
            if (buffer == null) {
                buffer = beginWindow();
            }
            emitQuad(buffer, matrix, center, facing, cameraPos, gameTime);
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

    private static void emitQuad(BufferBuilder buffer, Matrix4f matrix, Vec3 center, Direction facing,
                                 Vec3 cameraPos, long gameTime) {
        // Horizontal axis across the doorway, perpendicular to the door's facing.
        double alongX = facing.getStepZ();
        double alongZ = facing.getStepX();
        float half = 0.5F;

        float cx = (float) (center.x - cameraPos.x);
        float cy = (float) (center.y - cameraPos.y);
        float cz = (float) (center.z - cameraPos.z);
        float ax = (float) alongX * half;
        float az = (float) alongZ * half;

        float shimmer = 0.85F + 0.15F * (float) Math.sin((gameTime + center.hashCode()) * 0.07D);
        float red = 0.020F * shimmer;
        float green = 0.016F * shimmer;
        float blue = 0.045F * shimmer;
        float alpha = 1.0F;

        // Dark end-sky gradient: slightly brighter toward the top of the doorway.
        buffer.vertex(matrix, cx - ax, cy - 1.0F, cz - az).color(red, green, blue, alpha).endVertex();
        buffer.vertex(matrix, cx + ax, cy - 1.0F, cz + az).color(red, green, blue, alpha).endVertex();
        buffer.vertex(matrix, cx + ax, cy + 1.0F, cz + az).color(red * 1.4F, green * 1.4F, blue * 1.5F, alpha).endVertex();
        buffer.vertex(matrix, cx - ax, cy + 1.0F, cz - az).color(red * 1.4F, green * 1.4F, blue * 1.5F, alpha).endVertex();
    }
}
