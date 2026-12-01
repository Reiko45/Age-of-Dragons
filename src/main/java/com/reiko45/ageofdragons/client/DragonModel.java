package com.reiko45.ageofdragons.client;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonTier;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Loads {@code geo/entity/dragon.geo.json} and {@code animations/entity/dragon.animation.json}; picks the texture by
 * tier ({@code textures/entity/dragon/tier_N.png}). The {@code head} bone follows where the dragon looks.
 */
public class DragonModel extends DefaultedEntityGeoModel<DragonEntity> {
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[DragonTier.MAX];

    static {
        for (int i = 0; i < DragonTier.MAX; i++) {
            TEXTURES[i] = ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "textures/entity/dragon/tier_" + (i + 1) + ".png");
        }
    }

    public DragonModel() {
        super(ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "dragon"), true);
    }

    @Override
    public ResourceLocation getTextureResource(DragonEntity dragon) {
        return TEXTURES[dragon.getTier() - 1];
    }
}
