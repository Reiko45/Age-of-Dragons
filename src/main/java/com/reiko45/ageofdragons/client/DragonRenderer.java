package com.reiko45.ageofdragons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.reiko45.ageofdragons.entity.DragonEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * GeckoLib renderer. GeckoLib already applies the entity's scale attribute, so tier sizes come for free; only the
 * shadow needs scaling here.
 */
public class DragonRenderer extends GeoEntityRenderer<DragonEntity> {
    private static final float BASE_SHADOW = 0.9F;

    public DragonRenderer(EntityRendererProvider.Context context) {
        super(context, new DragonModel());
        this.shadowRadius = BASE_SHADOW;
    }

    @Override
    public void render(DragonEntity dragon, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        this.shadowRadius = BASE_SHADOW * dragon.getScale();
        super.render(dragon, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}
