package com.reiko45.ageofdragons.registry;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonTier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AgeOfDragons.MODID);

    public static final DeferredItem<Item> DRAGON_SCALE = ITEMS.registerSimpleItem("dragon_scale");

    /** One spawn egg per tier, in tier order. Each egg carries {@code {Tier:n}} entity data. */
    public static final List<DeferredItem<DeferredSpawnEggItem>> SPAWN_EGGS;

    static {
        List<DeferredItem<DeferredSpawnEggItem>> eggs = new ArrayList<>();
        for (DragonTier tier : DragonTier.values()) {
            eggs.add(ITEMS.register(tier.id + "_spawn_egg", () -> new DeferredSpawnEggItem(ModEntities.DRAGON,
                    tier.eggBackground, tier.eggHighlight,
                    new Item.Properties().component(DataComponents.ENTITY_DATA, tierData(tier.level)))));
        }
        SPAWN_EGGS = Collections.unmodifiableList(eggs);
    }

    private static CustomData tierData(int tier) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", AgeOfDragons.MODID + ":dragon");
        tag.putInt(DragonEntity.TAG_TIER, tier);
        return CustomData.of(tag);
    }

    private ModItems() {
    }
}
