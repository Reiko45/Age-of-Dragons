package com.reiko45.ageofdragons.registry;

import com.reiko45.ageofdragons.AgeOfDragons;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sound events; the files are listed in {@code assets/age_of_dragons/sounds.json}. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, AgeOfDragons.MODID);

    /** "Epic Dragon Roar" by Dragon Studio (Pixabay #364481). */
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_ROAR = SOUNDS.register("dragon.roar",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "dragon.roar")));

    private ModSounds() {
    }
}
