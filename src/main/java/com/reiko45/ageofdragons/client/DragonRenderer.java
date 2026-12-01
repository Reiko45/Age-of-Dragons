package com.reiko45.ageofdragons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.reiko45.ageofdragons.entity.DragonEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib renderer. The models are built at 2x resolution (32 model pixels per block), so they are drawn at half
 * size. GeckoLib also applies the entity's scale attribute, which makes each tier bigger. Eyes, runes and veins glow
 * through {@code tier_N_glowmask.png}. Fire breath is drawn by {@link DragonFlameRenderer}, pouring out of the mouth
 * position recorded by {@link DragonMouthLayer}.
 */
public class DragonRenderer extends GeoEntityRenderer<DragonEntity> {
    /** Model pixels per vanilla pixel in the dragon models (see tools/model/build_dragon.py). */
    public static final float MODEL_RESOLUTION = 2.0F;
    private static final float BASE_SHADOW = 0.9F;

    public DragonRenderer(EntityRendererProvider.Context context) {
        super(context, new DragonModel());
        this.withScale(1.0F / MODEL_RESOLUTION);
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.addRenderLayer(new DragonMouthLayer(this));
        this.shadowRadius = BASE_SHADOW;
    }

    @Override
    public void render(DragonEntity dragon, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        this.shadowRadius = BASE_SHADOW * dragon.getScale();
        super.render(dragon, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        DragonFlameRenderer.render(dragon, partialTick, poseStack, bufferSource);
    }
}
