package com.reiko45.ageofdragons.client;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonTailMotion;
import com.reiko45.ageofdragons.entity.DragonTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Each tier has its own model and texture ({@code geo/entity/dragon_tier_N.geo.json},
 * {@code textures/entity/dragon/tier_N.png}); all tiers share {@code animations/entity/dragon.animation.json}, since
 * they have the same core bones. The {@code head} bone follows where the dragon looks, and the tail is animated
 * procedurally by {@link DragonTailMotion} instead of a looping keyframe animation.
 */
public class DragonModel extends DefaultedEntityGeoModel<DragonEntity> {
    private static final ResourceLocation[] MODELS = new ResourceLocation[DragonTier.MAX];
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[DragonTier.MAX];
    private static final String[] TAIL_BONES = {"tail1", "tail2", "tail3", "tail4"};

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
}
