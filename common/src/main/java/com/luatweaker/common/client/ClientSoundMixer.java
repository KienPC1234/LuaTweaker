package com.luatweaker.common.client;

import com.luatweaker.common.sound.SoundHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Global client audio controls and sound-registry introspection primitives.
 */
final class ClientSoundMixer {

    void pauseAllSounds() {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().pause());
    }

    void resumeAllSounds() {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().resume());
    }

    double getSoundCategoryVolume(String source) {
        SoundSource category = SoundHelper.parseSource(source, SoundSource.MASTER);
        return Minecraft.getInstance().options.getSoundSourceVolume(category);
    }

    boolean updateSoundCategoryVolume(String source, double volume) {
        if (source == null || source.isBlank()) {
            return false;
        }
        SoundSource category = SoundHelper.parseSource(source, SoundSource.MASTER);
        float safeVolume = SoundHelper.categoryVolume(volume);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.options.getSoundSourceOptionInstance(category).set((double) safeVolume));
        return true;
    }

    boolean hasSound(String soundId) {
        ResourceLocation location = SoundHelper.parseId(soundId);
        return location != null && Minecraft.getInstance().getSoundManager().getSoundEvent(location) != null;
    }

    @NotNull
    List<String> getAvailableSounds() {
        var available = Minecraft.getInstance().getSoundManager().getAvailableSounds();
        List<String> ids = new ArrayList<>(available.size());
        for (ResourceLocation id : available) {
            ids.add(id.toString());
        }
        ids.sort(String::compareTo);
        return ids;
    }
}
