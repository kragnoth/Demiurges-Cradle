package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.matrix.BlockEntityDemiurgicMatrix;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws a wireframe tesseract (a cube inside a cube, their matching corners joined) inside the glass block, with the
 * archetype floating at its heart. The inner cube turns in three axes while the outer one counter-turns slowly, which is
 * the usual flat picture of a cube rotating through the fourth dimension. Dormant it is dim and still, forming it wakes
 * up gradually like the Infusion Matrix, and the speed follows what the Matrix is doing (see the block entity's
 * animation state).
 */
public final class DemiurgicMatrixRenderer implements BlockEntityRenderer<BlockEntityDemiurgicMatrix> {
    private static final float OUTER = 0.43F;
    private static final float INNER = 0.19F;

    public DemiurgicMatrixRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(
            BlockEntityDemiurgicMatrix matrix,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay) {
        float wake = matrix.wake();
        float spin = matrix.spin(partialTick);
        float time = matrix.getLevel() == null ? 0.0F : matrix.getLevel().getGameTime() + partialTick;

        float brightness = 0.25F + 0.75F * wake;
        if (matrix.isActive() && matrix.status() == BlockEntityDemiurgicMatrix.Status.STARVED) {
            brightness *= 0.55F + 0.45F * Math.abs(Mth.sin(time * 0.25F)); // flicker when starved of essentia
        }
        int alpha = (int) (255.0F * Mth.clamp(brightness, 0.0F, 1.0F));

        Quaternionf outerTurn = new Quaternionf().rotateY(rad(-spin * 0.3F)).rotateX(rad(20.0F));
        Quaternionf innerTurn =
                new Quaternionf().rotateY(rad(spin)).rotateX(rad(spin * 0.7F)).rotateZ(rad(spin * 0.4F));
        Vector3f[] outer = corners(OUTER, outerTurn);
        Vector3f[] inner = corners(INNER, innerTurn);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        edges(lines, pose, outer, 0xB3, 0x8C, 0xFF, alpha);
        edges(lines, pose, inner, 0xE9, 0xDD, 0xFF, alpha);
        for (int i = 0; i < 8; i++) {
            line(lines, pose, outer[i], inner[i], 0x7F, 0x5F, 0xD0, alpha);
        }
        poseStack.popPose();

        ItemStack archetype = matrix.archetype();
        if (matrix.isActive() && !archetype.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.5, 0.5 + 0.03 * Mth.sin(time * 0.1F), 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin * 0.5F));
            poseStack.scale(0.3F, 0.3F, 0.3F);
            Minecraft.getInstance()
                    .getItemRenderer()
                    .renderStatic(
                            archetype,
                            ItemDisplayContext.FIXED,
                            packedLight,
                            packedOverlay,
                            poseStack,
                            buffers,
                            matrix.getLevel(),
                            0);
            poseStack.popPose();
        }
    }

    private static float rad(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    /** The eight corners of a cube, bit 0/1/2 of the index choosing the x/y/z side, after turning it. */
    private static Vector3f[] corners(float half, Quaternionf turn) {
        Vector3f[] out = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            out[i] = new Vector3f((i & 1) == 0 ? -half : half, (i & 2) == 0 ? -half : half, (i & 4) == 0 ? -half : half)
                    .rotate(turn);
        }
        return out;
    }

    /** The twelve edges: every pair of corners whose indices differ in exactly one bit. */
    private static void edges(VertexConsumer lines, PoseStack.Pose pose, Vector3f[] c, int r, int g, int b, int a) {
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                int j = i ^ bit;
                if (j > i) {
                    line(lines, pose, c[i], c[j], r, g, b, a);
                }
            }
        }
    }

    private static void line(
            VertexConsumer lines, PoseStack.Pose pose, Vector3f from, Vector3f to, int r, int g, int b, int a) {
        Vector3f n = new Vector3f(to).sub(from).normalize();
        lines.addVertex(pose, from.x(), from.y(), from.z()).setColor(r, g, b, a).setNormal(pose, n.x(), n.y(), n.z());
        lines.addVertex(pose, to.x(), to.y(), to.z()).setColor(r, g, b, a).setNormal(pose, n.x(), n.y(), n.z());
    }
}
