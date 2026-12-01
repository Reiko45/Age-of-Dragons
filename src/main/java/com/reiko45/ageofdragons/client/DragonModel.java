package com.reiko45.ageofdragons.client;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonTier;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Each tier has its own model and texture ({@code geo/entity/dragon_tier_N.geo.json},
 * {@code textures/entity/dragon/tier_N.png}); all tiers share {@code animations/entity/dragon.animation.json}, since
 * they have the same core bones. The {@code head} bone follows where the dragon looks.
 */
public class DragonModel extends DefaultedEntityGeoModel<DragonEntity> {
    private static final ResourceLocation[] MODELS = new ResourceLocation[DragonTier.MAX];
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[DragonTier.MAX];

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
}
