package com.reiko45.ageofdragons.registry;

import com.reiko45.ageofdragons.AgeOfDragons;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AgeOfDragons.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + AgeOfDragons.MODID))
            .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
            .icon(() -> ModItems.SPAWN_EGGS.get(4).get().getDefaultInstance())
            .displayItems((params, output) -> {
                ModItems.SPAWN_EGGS.forEach(egg -> output.accept(egg.get()));
                output.accept(ModItems.DRAGON_SCALE.get());
            })
            .build());

    private ModCreativeTabs() {
    }
}
