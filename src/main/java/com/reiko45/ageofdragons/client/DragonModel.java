package com.reiko45.ageofdragons.client;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonTailMotion;
import com.reiko45.ageofdragons.entity.DragonTier;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Each tier has its own model and texture ({@code geo/entity/dragon_tier_N.geo.json},
 * {@code textures/entity/dragon/tier_N.png}); all tiers share {@code animations/entity/dragon.animation.json}, since
 * they have the same core bones. The {@code head} bone follows where the dragon looks, and the tail is animated
 * procedurally by {@link DragonTailMotion} instead of a looping keyframe animation.
 *
 * <p>While the dragon breathes fire, the head also cancels out the tilt the current pose gives the bones between the
 * body and the snout (the hover pose rears the body up, the breath pose lifts the skull, a bite or roar swings the
 * neck). So the snout, and the fire pouring out of it, points exactly where the dragon looks, which is where the
 * breath does its damage.
 */
public class DragonModel extends DefaultedEntityGeoModel<DragonEntity> {
    private static final ResourceLocation[] MODELS = new ResourceLocation[DragonTier.MAX];
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[DragonTier.MAX];
    private static final String[] TAIL_BONES = {"tail1", "tail2", "tail3", "tail4"};
    /** The way the snout points in the {@code mouth} bone's own space. */
    private static final Vector3f SNOUT = new Vector3f(0.0F, 0.0F, -1.0F);

    static {
        for (int i = 0; i < DragonTier.MAX; i++) {
            MODELS[i] = ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "geo/entity/dragon_tier_" + (i + 1) + ".geo.json");
            TEXTURES[i] = ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "textures/entity/dragon/tier_" + (i + 1) + ".png");
        }
    }

    public DragonModel() {
        super(ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "dragon"), true);
    }

    @Override
    public ResourceLocation getModelResource(DragonEntity dragon) {
        return MODELS[dragon.getTier() - 1];
    }

    @Override
    public ResourceLocation getTextureResource(DragonEntity dragon) {
        return TEXTURES[dragon.getTier() - 1];
    }

    @Override
    public void setCustomAnimations(DragonEntity dragon, long instanceId, AnimationState<DragonEntity> state) {
        super.setCustomAnimations(dragon, instanceId, state);
        float partialTick = state.getPartialTick();
        float aim = dragon.getBreathAim(partialTick);
        if (aim > 0.0F) {
            this.aimSnout(aim);
        }
        DragonTailMotion tail = dragon.getTailMotion();
        for (int i = 0; i < TAIL_BONES.length; i++) {
            int segment = i;
            this.getBone(TAIL_BONES[i]).ifPresent(bone -> {
                BoneSnapshot rest = bone.getInitialSnapshot();
                bone.setRotY(rest.getRotY() + tail.segmentYaw(segment, partialTick) * Mth.DEG_TO_RAD);
                // GeckoLib negates Bedrock X rotations when it bakes a model, so lifting the tail is negative X here.
                bone.setRotX(rest.getRotX() - tail.segmentLift(segment, partialTick) * Mth.DEG_TO_RAD);
            });
        }
    }

    /**
     * Turns the {@code head} bone so the snout points exactly where the dragon looks, whatever rotation the current pose
     * gives the bones above the head (root, body, neck) and below it (skull), blended in by {@code amount} (0..1).
     *
     * <p>GeckoLib has already turned the head as if nothing else were rotated, so that turn gives the look direction (in
     * model space). The snout's direction is above * head * below * (0, 0, -1), and each bone turns Z, then Y, then X,
     * as GeckoLib draws it. The head's own pitch (a, about X) and yaw (b, about Y) are then solved so that
     * Ry(b) * Rx(a) * below * snout = above^-1 * look.
     */
    private void aimSnout(float amount) {
        GeoBone head = this.getAnimationProcessor().getBone("head");
        GeoBone mouth = this.getAnimationProcessor().getBone("mouth");
        if (head == null || mouth == null) {
            return;
        }
        float lookPitch = head.getRotX();
        float lookYaw = head.getRotY();
        Vector3f look = rotation(0.0F, lookYaw, lookPitch).transform(new Vector3f(SNOUT));

        Quaternionf above = new Quaternionf();
        List<GeoBone> parents = new ArrayList<>();
        for (GeoBone bone = head.getParent(); bone != null; bone = bone.getParent()) {
            parents.add(0, bone);
        }
        for (GeoBone bone : parents) {
            above.mul(rotation(bone));
        }
        Quaternionf below = new Quaternionf();
        List<GeoBone> children = new ArrayList<>();
        for (GeoBone bone = mouth; bone != null && bone != head; bone = bone.getParent()) {
            children.add(0, bone);
        }
        for (GeoBone bone : children) {
            below.mul(rotation(bone));
        }

        Vector3f u = below.transform(new Vector3f(SNOUT));
        Vector3f w = above.conjugate(new Quaternionf()).transform(look);
        // pitch: Rx(a) keeps x and must bring u's y to w's y (Ry keeps y); of the two solutions take the nearer one
        float r = Mth.sqrt(u.y * u.y + u.z * u.z);
        if (r < 1.0E-4F) {
            return;
        }
        float phi = (float) Mth.atan2(u.z, u.y);
        float spread = (float) Math.acos(Mth.clamp(w.y / r, -1.0F, 1.0F));
        float a1 = Mth.wrapDegrees((spread - phi) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        float a2 = Mth.wrapDegrees((-spread - phi) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        float pitch = Math.abs(a1 - lookPitch) < Math.abs(a2 - lookPitch) ? a1 : a2;
        // yaw: Ry(b) turns the result around Y onto w
        float vx = u.x;
        float vz = u.y * Mth.sin(pitch) + u.z * Mth.cos(pitch);
        float yaw = (float) (Mth.atan2(w.x, w.z) - Mth.atan2(vx, vz));
        yaw = lookYaw + Mth.wrapDegrees((yaw - lookYaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;

        head.setRotX(Mth.lerp(amount, lookPitch, pitch));
        head.setRotY(Mth.lerp(amount, lookYaw, yaw));
    }

    private static Quaternionf rotation(GeoBone bone) {
        return rotation(bone.getRotZ(), bone.getRotY(), bone.getRotX());
    }

    /** A bone's rotation as GeckoLib applies it: Z, then Y, then X (Rz * Ry * Rx). */
    private static Quaternionf rotation(float z, float y, float x) {
        return new Quaternionf().rotationZYX(z, y, x);
    }
}
