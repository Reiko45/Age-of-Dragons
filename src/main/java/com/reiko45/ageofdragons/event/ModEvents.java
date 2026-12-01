package com.reiko45.ageofdragons.event;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.registry.ModEntities;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

@EventBusSubscriber(modid = AgeOfDragons.MODID)
public final class ModEvents {
    private ModEvents() {
    }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.DRAGON.get(), DragonEntity.createAttributes().build());
    }

    /**
     * Dragons spawn on the ground in any light level (they aren't afraid of the sun), where a tier 1 dragon fits.
     * Where: see the biome modifiers.
     */
    @SubscribeEvent
    public static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(ModEntities.DRAGON.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                DragonEntity::checkDragonSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
