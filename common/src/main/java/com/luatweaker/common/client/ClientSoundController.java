package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.sound.SoundHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Client-side controller for Lua-driven audio playback, handle tracking, live modulation,
 * category volume mixing, and sound-event introspection.
 */
final class ClientSoundController {

    private static final long NO_SOUND_HANDLE = 0L;
    private static final int MAX_TRACKED_LOOPING_SOUNDS = 256;

    private final AtomicLong nextSoundHandle = new AtomicLong(1L);
    private final Map<Long, LuaSoundInstance> loopingSounds = new ConcurrentHashMap<>();
    private final ReentrantLock registryLock = new ReentrantLock();
    private boolean capWarningLogged;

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
        LuaSoundInstance instance = loopingSounds.remove(handle);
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
        loopingSounds.values().removeIf(sound -> {
            if (sound.getLocation().equals(location) && sound.getSource() == category) {
                sound.requestStop();
                return true;
            }
            return false;
        });
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().stop(location, category));
    }

    int stopAllSounds() {
        int dropped = loopingSounds.size();
        for (LuaSoundInstance instance : loopingSounds.values()) {
            instance.requestStop();
        }
        loopingSounds.clear();
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().stop());
        return dropped;
    }

    int getActiveSoundCount() {
        return loopingSounds.size();
    }

    boolean isSoundPlaying(long handle) {
        LuaSoundInstance instance = loopingSounds.get(handle);
        return instance != null && !instance.isStopped();
    }

    @NotNull
    Map<String, Object> getSoundInfo(long handle) {
        LuaSoundInstance instance = loopingSounds.get(handle);
        return instance == null ? Map.of() : instance.snapshot();
    }

    boolean updateSoundVolume(long handle, double volume) {
        LuaSoundInstance instance = loopingSounds.get(handle);
        if (instance == null) {
            return false;
        }
        instance.setTargetVolume(SoundHelper.volume(volume));
        return true;
    }

    boolean updateSoundPitch(long handle, double pitch) {
        LuaSoundInstance instance = loopingSounds.get(handle);
        if (instance == null) {
            return false;
        }
        instance.setTargetPitch(SoundHelper.pitch(pitch));
        return true;
    }

    boolean updateSoundPosition(long handle, double x, double y, double z) {
        if (!isFiniteCoord(x, y, z)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Sound] ignored non-finite position update for handle " + handle);
            return false;
        }
        LuaSoundInstance instance = loopingSounds.get(handle);
        if (instance == null) {
            return false;
        }
        instance.setTargetPosition(x, y, z);
        return true;
    }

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

        long handle = loop ? registerLooping(instance) : NO_SOUND_HANDLE;
        mc.execute(() -> dispatchPlay(mc, location, soundId, instance, handle, delayTicks));
        return handle;
    }

    private void dispatchPlay(Minecraft mc, ResourceLocation location, String soundId,
                              LuaSoundInstance instance, long handle, int delayTicks) {
        if (handle != NO_SOUND_HANDLE && !java.util.Objects.equals(loopingSounds.get(handle), instance)) {
            return;
        }
        if (mc.getSoundManager().getSoundEvent(location) == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Sound] no sounds.json entry for '" + soundId + "'");
            if (handle != NO_SOUND_HANDLE) {
                loopingSounds.remove(handle, instance);
            }
            return;
        }
        if (delayTicks > 0) {
            mc.getSoundManager().playDelayed(instance, delayTicks);
        } else {
            mc.getSoundManager().play(instance);
        }
    }

    private long registerLooping(LuaSoundInstance instance) {
        LuaSoundInstance evicted = null;
        boolean warnCap = false;
        long handle;
        registryLock.lock();
        try {
            if (loopingSounds.size() >= MAX_TRACKED_LOOPING_SOUNDS) {
                Long oldest = loopingSounds.keySet().stream().min(Long::compare).orElse(null);
                if (oldest != null) {
                    evicted = loopingSounds.remove(oldest);
                }
                if (!capWarningLogged) {
                    capWarningLogged = true;
                    warnCap = true;
                }
            }
            handle = nextSoundHandle.getAndIncrement();
            loopingSounds.put(handle, instance);
        } finally {
            registryLock.unlock();
        }
        if (evicted != null) {
            LuaSoundInstance toStop = evicted;
            toStop.requestStop();
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager().stop(toStop));
        }
        if (warnCap) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Sound] more than " + MAX_TRACKED_LOOPING_SOUNDS
                            + " looping sounds: stopping the oldest handle (call StopSound when done)");
        }
        return handle;
    }

    private static boolean isFiniteCoord(double a, double b, double c) {
        return Double.isFinite(a) && Double.isFinite(b) && Double.isFinite(c);
    }
}
