package com.reiko45.ageofdragons.registry;

import com.reiko45.ageofdragons.AgeOfDragons;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;

/** Damage types are data-driven: see {@code data/age_of_dragons/damage_type/}. */
public final class ModDamageTypes {
    public static final ResourceKey<DamageType> DRAGON_FIRE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "dragon_fire"));

    private ModDamageTypes() {
    }
}
