package com.reiko45.ageofdragons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonFireBreath;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Renders the dragon's fire breath as a jet of real fire pouring out of the {@code mouth} bone, using the same
 * animated flame textures as burning blocks (blue soul fire for tier 5).
 *
 * <p>The jet is a stream of "flame puffs" flowing outward from the mouth. Each puff is three crossed planes through
 * the jet's axis, textured with the fire animation with its tongues pointing away from the mouth, growing from the
 * width of the snout to the width of the damage cone ({@link DragonFireBreath#CONE_HALF_ANGLE}) at the breath's
 * range. Because it's drawn in the mouth bone's space, it follows the head, the jaw and the breath animation.
 */
public class DragonFlameLayer extends GeoRenderLayer<DragonEntity> {
    private static final String MOUTH_BONE = "mouth";
    private static final Material SOUL_FIRE_0 = new Material(InventoryMenu.BLOCK_ATLAS, ResourceLocation.withDefaultNamespace("block/soul_fire_0"));
    private static final Material SOUL_FIRE_1 = new Material(InventoryMenu.BLOCK_ATLAS, ResourceLocation.withDefaultNamespace("block/soul_fire_1"));
    /** Number of flame puffs in the jet at any moment. */
    private static final int PUFFS = 16;
    /** How many times per second a puff travels the whole jet. */
    private static final float FLOW_RATE = 2.4F;
    private static final float CONE_TAN = (float) Math.tan(Math.toRadians(DragonFireBreath.CONE_HALF_ANGLE));
    /** Width of the jet at the mouth, in blocks, for a dragon of scale 1. */
    private static final float MOUTH_RADIUS = 0.22F;

    public DragonFlameLayer(GeoRenderer<DragonEntity> renderer) {
        super(renderer);
    }

    @Override
    public void renderForBone(PoseStack poseStack, DragonEntity dragon, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
        if (!MOUTH_BONE.equals(bone.getName())) {
            return;
        }
        float power = dragon.getFlamePower(partialTick);
        if (power <= 0.01F) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F);
        // Undo the model's scaling (half-size drawing x the entity's size) so one unit here is one block.
        float modelScale = dragon.getScale() / DragonRenderer.MODEL_RESOLUTION;
        poseStack.scale(1.0F / modelScale, 1.0F / modelScale, 1.0F / modelScale);

        float length = (float) dragon.stats().breathRange.get().doubleValue() * power;
        float startRadius = MOUTH_RADIUS * dragon.getScale();
        float endRadius = Math.max(startRadius, length * CONE_TAN * 0.9F);
        boolean blue = dragon.getTier() >= 5;
        TextureAtlasSprite fireA = (blue ? SOUL_FIRE_0 : ModelBakery.FIRE_0).sprite();
        TextureAtlasSprite fireB = (blue ? SOUL_FIRE_1 : ModelBakery.FIRE_1).sprite();
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = poseStack.last();

        float flow = (dragon.tickCount + partialTick) / 20.0F * FLOW_RATE;
        for (int i = 0; i < PUFFS; i++) {
            float travel = flow + (float) i / PUFFS;
            int cycle = Mth.floor(travel);
            float age = travel - cycle;                     // 0 at the mouth -> 1 at the end of the jet
            float r1 = random(i, cycle, 1);
            float r2 = random(i, cycle, 2);
            float distance = length * (float) Math.pow(age, 0.85);
            float taper = age > 0.85F ? (1.0F - age) / 0.15F * 0.6F + 0.4F : 1.0F;
            float radius = Mth.lerp(age, startRadius, endRadius) * (0.75F + 0.5F * r1) * taper;
            float halfLength = radius * 1.15F;
            float spin = r2 * Mth.PI + age * 1.5F;
            TextureAtlasSprite sprite = ((i + cycle) & 1) == 0 ? fireA : fireB;
            for (int k = 0; k < 3; k++) {
                float angle = spin + k * (Mth.PI / 3.0F);
                flamePlane(consumer, pose, sprite, Mth.cos(angle) * radius, Mth.sin(angle) * radius,
                        -(distance - halfLength), -(distance + halfLength));
            }
        }
        poseStack.popPose();
    }

    /**
     * One flame quad in the plane through the jet axis (-Z) and the direction (dx, dy). The base of the flames sits at
     * z = zNear and their tips point toward zFar.
     */
    private static void flamePlane(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
                                   float dx, float dy, float zNear, float zFar) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float vTip = sprite.getV0();
        float vBase = sprite.getV1();
        vertex(consumer, pose, -dx, -dy, zNear, u0, vBase);
        vertex(consumer, pose, dx, dy, zNear, u1, vBase);
        vertex(consumer, pose, dx, dy, zFar, u1, vTip);
        vertex(consumer, pose, -dx, -dy, zFar, u0, vTip);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        consumer.addVertex(pose, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** Stable pseudo-random value in [0, 1) for a puff in a given cycle, so each puff keeps its look while it flies. */
    private static float random(int puff, int cycle, int salt) {
        long h = puff * 0x9E3779B97F4A7C15L + cycle * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return (h >>> 40) / (float) (1L << 24);
    }
}
