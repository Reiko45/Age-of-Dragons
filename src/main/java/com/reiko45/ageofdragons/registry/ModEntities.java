package com.reiko45.ageofdragons.registry;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.entity.DragonEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, AgeOfDragons.MODID);

    /** One entity type for all tiers. The hitbox here is tier 1's; higher tiers grow it via the scale attribute. */
    public static final DeferredHolder<EntityType<?>, EntityType<DragonEntity>> DRAGON = ENTITY_TYPES.register("dragon",
            () -> EntityType.Builder.of(DragonEntity::new, MobCategory.MONSTER)
                    .sized(DragonEntity.BASE_WIDTH, DragonEntity.BASE_HEIGHT)
                    .eyeHeight(DragonEntity.BASE_HEIGHT * 0.85F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build("dragon"));

    private ModEntities() {
    }
}
