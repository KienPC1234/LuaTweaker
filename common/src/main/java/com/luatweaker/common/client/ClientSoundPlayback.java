package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.sound.SoundHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Starts, stops, and dispatches Lua-driven sound playback while tracking looping handles.
 */
final class ClientSoundPlayback {

    private static final long NO_SOUND_HANDLE = 0L;

    private final ClientSoundState state;

    ClientSoundPlayback(ClientSoundState state) {
        this.state = state;
    }

    long playSound(String soundId, double volume, double pitch, String source, boolean loop) {
        return startSound(soundId, null, 0, volume, pitch, source, loop, SoundSource.MASTER);
    }

    long playSoundAt(String soundId, double x, double y, double z,
                     double volume, double pitch, String source, boolean loop) {
        return startSound(soundId, new double[] {x, y, z}, 0, volume, pitch, source, loop, SoundSource.NEUTRAL);
    }

    long playSoundDelayed(String soundId, int delayTicks,
                          double volume, double pitch, String source, boolean loop) {
        return startSound(soundId, null, SoundHelper.delayTicks(delayTicks),
                volume, pitch, source, loop, SoundSource.MASTER);
    }

    boolean stopSound(long handle) {
        LuaSoundInstance instance = state.unregister(handle);
        if (instance == null) {
            return false;
        }
        instance.requestStop();
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().stop(instance));
        return true;
    }

    void stopSounds(String soundId, String source) {
        ResourceLocation location = SoundHelper.parseId(soundId);
        if (location == null) {
            return;
        }
        SoundSource category = SoundHelper.parseSource(source, SoundSource.MASTER);
        state.unregisterMatching(location, category);
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().stop(location, category));
    }

    int stopAllSounds() {
        int dropped = state.unregisterAll();
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().stop());
        return dropped;
    }

    int getActiveSoundCount() {
        return state.size();
    }

    private long startSound(String soundId, @Nullable double[] position, int delayTicks,
                            double volume, double pitch, String source, boolean loop,
                            SoundSource fallbackSource) {
        if (position != null && !isFiniteCoord(position[0], position[1], position[2])) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Sound] ignored non-finite coordinates for '" + soundId + "'");
            return NO_SOUND_HANDLE;
        }
        ResourceLocation location = SoundHelper.parseId(soundId);
        if (location == null) {
            return NO_SOUND_HANDLE;
        }
        SoundSource category = SoundHelper.parseSource(source, fallbackSource);
        float safeVolume = SoundHelper.volume(volume);
        float safePitch = SoundHelper.pitch(pitch);
        LuaSoundInstance instance = position == null
                ? LuaSoundInstance.uiSound(location, category, safeVolume, safePitch, loop)
                : LuaSoundInstance.world(location, category, safeVolume, safePitch, loop,
                        position[0], position[1], position[2]);

        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread() && mc.getSoundManager().getSoundEvent(location) == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Sound] no sounds.json entry for '" + soundId + "'");
            return NO_SOUND_HANDLE;
        }

        long handle = loop ? state.register(instance) : NO_SOUND_HANDLE;
        mc.execute(() -> dispatchPlay(mc, location, soundId, instance, handle, delayTicks));
        return handle;
    }

    private void dispatchPlay(Minecraft mc, ResourceLocation location, String soundId,
                              LuaSoundInstance instance, long handle, int delayTicks) {
        if (handle != NO_SOUND_HANDLE && !Objects.equals(state.get(handle), instance)) {
            return;
        }
        if (mc.getSoundManager().getSoundEvent(location) == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Sound] no sounds.json entry for '" + soundId + "'");
            if (handle != NO_SOUND_HANDLE) {
                state.unregister(handle);
            }
            return;
        }
        if (delayTicks > 0) {
            mc.getSoundManager().playDelayed(instance, delayTicks);
        } else {
            mc.getSoundManager().play(instance);
        }
    }

    private static boolean isFiniteCoord(double a, double b, double c) {
        return Double.isFinite(a) && Double.isFinite(b) && Double.isFinite(c);
    }
}
