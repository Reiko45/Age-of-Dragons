package com.reiko45.ageofdragons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reiko45.ageofdragons.entity.DragonEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Records where the dragon's {@code mouth} bone is each frame (world position and the direction the snout points),
 * so the fire stream ({@link com.reiko45.ageofdragons.entity.DragonFlameStream}) pours out of the real, animated
 * mouth. Draws nothing itself.
 */
public class DragonMouthLayer extends GeoRenderLayer<DragonEntity> {
    private static final String MOUTH_BONE = "mouth";

    public DragonMouthLayer(GeoRenderer<DragonEntity> renderer) {
        super(renderer);
    }

    @Override
    public void renderForBone(PoseStack poseStack, DragonEntity dragon, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
        if (!MOUTH_BONE.equals(bone.getName())) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F);
        Matrix4f matrix = poseStack.last().pose();
        // Entity render matrices are relative to the camera (the view rotation is applied elsewhere).
        Vector3f position = matrix.transformPosition(new Vector3f());
        Vector3f forward = matrix.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F)); // the snout points along -Z
        poseStack.popPose();
        if (forward.lengthSquared() < 1.0E-8F) {
            return;
        }
        forward.normalize();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        dragon.getFlameStream().setRenderedMouth(camera.add(position.x(), position.y(), position.z()),
                new Vec3(forward.x(), forward.y(), forward.z()));
    }
}
