package com.reiko45.ageofdragons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonFlameStream;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Draws a dragon's fire stream ({@link DragonFlameStream}) as real fire: vanilla's animated flame textures (blue soul
 * fire for tier 5), full-bright.
 *
 * <p>Core flames are streaks: quads stretched along their direction of travel with the flame tongues pointing forward,
 * turned about that axis to face the camera. Billows are drawn like burning fire, facing the camera with their
 * flames licking upward. When you look almost straight down the stream (a dragon breathing at you), core flames are
 * also drawn facing the camera so the fire fills your view. Flames keep vanilla fire's colours and only dim at the
 * very end.
 */
public final class DragonFlameRenderer {
    private static final Material SOUL_FIRE_0 = new Material(InventoryMenu.BLOCK_ATLAS, ResourceLocation.withDefaultNamespace("block/soul_fire_0"));
    private static final Material SOUL_FIRE_1 = new Material(InventoryMenu.BLOCK_ATLAS, ResourceLocation.withDefaultNamespace("block/soul_fire_1"));
    /** Half a core streak's length, relative to its radius (so a streak is 3x longer than wide). */
    private static final float STREAK = 3.0F;
    private static final Vec3 WORLD_UP = new Vec3(0.0, 1.0, 0.0);

    private DragonFlameRenderer() {
    }

    /** Draws the stream; {@code poseStack} must be at the dragon's interpolated position (camera-relative). */
    public static void render(DragonEntity dragon, float partialTick, PoseStack poseStack, MultiBufferSource buffers) {
        DragonFlameStream stream = dragon.getFlameStream();
        float now = stream.renderTime(partialTick);
        if (!stream.hasLivePuffs(now)) {
            return;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 origin = new Vec3(Mth.lerp(partialTick, dragon.xo, dragon.getX()), Mth.lerp(partialTick, dragon.yo, dragon.getY()),
                Mth.lerp(partialTick, dragon.zo, dragon.getZ()));
        Vec3 cameraPos = camera.getPosition();
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        Vec3 cameraRight = new Vec3(-left.x(), -left.y(), -left.z());
        Vec3 cameraUp = new Vec3(up.x(), up.y(), up.z());

        boolean blue = dragon.getTier() >= 5;
        TextureAtlasSprite fireA = (blue ? SOUL_FIRE_0 : ModelBakery.FIRE_0).sprite();
        TextureAtlasSprite fireB = (blue ? SOUL_FIRE_1 : ModelBakery.FIRE_1).sprite();
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = poseStack.last();

        for (int i = 0; i < stream.capacity(); i++) {
            if (!stream.isAlive(i, now)) {
                continue;
            }
            float radius = stream.radius(i, now);
            if (radius < 0.02F) {
                continue;
            }
            Vec3 world = stream.position(i, now);
            Vec3 center = world.subtract(origin);
            Vec3 dir = stream.velocityDirection(i, now);
            Vec3 toCamera = cameraPos.subtract(world).normalize();
            float t = stream.progress(i, now);
            int[] color = color(t, blue, stream.isBillow(i));
            float seed = stream.seed(i);
            TextureAtlasSprite sprite = seed < 0.5F ? fireA : fireB;
            boolean mirror = (seed * 7.0F) % 1.0F < 0.5F;
            double along = Math.abs(dir.dot(toCamera));

            if (stream.isBillow(i)) {
                // burning-fire sprite: faces the camera, flames pointing up (falls back to plain facing from above)
                Vec3 right = WORLD_UP.cross(toCamera);
                Vec3 upward = WORLD_UP;
                if (right.lengthSqr() < 0.04) {
                    right = cameraRight;
                    upward = cameraUp;
                }
                right = right.normalize().scale(radius);
                Vec3 u = upward.scale(radius * 1.4F);
                Vec3 base = center.subtract(upward.scale(radius * 0.5F));
                quad(consumer, pose, sprite, color, mirror,
                        base.subtract(right), base.add(right), base.add(right).add(u), base.subtract(right).add(u));
                continue;
            }
            if (along < 0.97) {
                // streak along the direction of travel, facing the camera as much as it can
                Vec3 side = dir.cross(toCamera).normalize().scale(radius);
                Vec3 half = dir.scale(radius * STREAK);
                quad(consumer, pose, sprite, color, mirror,
                        center.subtract(half).subtract(side), center.subtract(half).add(side),
                        center.add(half).add(side), center.add(half).subtract(side));
            }
            if (along > 0.6) {
                // looking down the stream: a camera-facing flame
                float size = radius * 1.15F;
                Vec3 r = cameraRight.scale(size);
                Vec3 u = cameraUp.scale(size);
                quad(consumer, pose, sprite, color, mirror,
                        center.subtract(r).subtract(u), center.add(r).subtract(u), center.add(r).add(u), center.subtract(r).add(u));
            }
        }
    }

    /**
     * Vanilla fire's own colours, a touch hotter (paler) in the core near the mouth, dimming only as a flame burns out.
     */
    private static int[] color(float t, boolean blue, boolean billow) {
        float dim = t > 0.7F ? (t - 0.7F) / 0.3F : 0.0F;
        float hot = billow ? 0.0F : Math.max(0.0F, 1.0F - t * 2.5F);
        int r = (int) Mth.lerp(dim, 255, blue ? 150 : 225);
        int g = (int) Mth.lerp(dim, 255, blue ? 190 : 150);
        int b = (int) Mth.lerp(dim, blue ? 255 : 225 + 30 * hot, blue ? 255 : 110);
        return new int[] {r, g, Math.min(255, b)};
    }

    /** One fire quad: a/b at the flames' base, c/d at their tips. */
    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, int[] color, boolean mirror,
                             Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        float u0 = mirror ? sprite.getU1() : sprite.getU0();
        float u1 = mirror ? sprite.getU0() : sprite.getU1();
        float vTip = sprite.getV0();
        float vBase = sprite.getV1();
        vertex(consumer, pose, a, u0, vBase, color);
        vertex(consumer, pose, b, u1, vBase, color);
        vertex(consumer, pose, c, u1, vTip, color);
        vertex(consumer, pose, d, u0, vTip, color);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vec3 p, float u, float v, int[] color) {
        consumer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
                .setColor(color[0], color[1], color[2], 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
