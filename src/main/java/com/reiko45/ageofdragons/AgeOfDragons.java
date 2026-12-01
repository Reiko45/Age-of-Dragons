package com.reiko45.ageofdragons;

import com.mojang.logging.LogUtils;
import com.reiko45.ageofdragons.registry.ModCreativeTabs;
import com.reiko45.ageofdragons.registry.ModEntities;
import com.reiko45.ageofdragons.registry.ModItems;
import com.reiko45.ageofdragons.registry.ModSounds;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(AgeOfDragons.MODID)
public class AgeOfDragons {
    public static final String MODID = "age_of_dragons";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** Vanilla caps max health at 1024; tier 4 and 5 dragons need more. */
    public static final double MAX_HEALTH_CAP = 100_000.0;

    public AgeOfDragons(IEventBus modBus, ModContainer container) {
        raiseMaxHealthCap();
        ModEntities.ENTITY_TYPES.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    /**
     * Lifts the upper bound of the max-health attribute (made writable by our access transformer). This only raises
     * the ceiling; no entity's health changes unless something sets it above 1024.
     */
    private static void raiseMaxHealthCap() {
        if (Attributes.MAX_HEALTH.value() instanceof RangedAttribute ranged && ranged.getMaxValue() < MAX_HEALTH_CAP) {
            LOGGER.info("Raising max health attribute cap from {} to {} for tier 4-5 dragons", ranged.getMaxValue(), MAX_HEALTH_CAP);
            ranged.maxValue = MAX_HEALTH_CAP;
        }
    }
}
