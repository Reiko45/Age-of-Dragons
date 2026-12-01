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

    /** How far away players can hear a roar, in blocks (matches attenuation_distance in sounds.json). */
    public static final float ROAR_RANGE = 80.0F;

    /**
     * "Epic Dragon Roar" by Dragon Studio (Pixabay #364481). Fixed range: a variable-range event played quieter than
     * volume 1 would only reach players within 16 blocks.
     */
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_ROAR = SOUNDS.register("dragon.roar",
            () -> SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(AgeOfDragons.MODID, "dragon.roar"), ROAR_RANGE));

    private ModSounds() {
    }
}
