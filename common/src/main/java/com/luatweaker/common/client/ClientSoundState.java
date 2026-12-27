package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Tracks active looping Lua sound instances by handle and enforces the safety cap.
 */
final class ClientSoundState {

    private static final int MAX_TRACKED_LOOPING_SOUNDS = 256;

    private final AtomicLong nextSoundHandle = new AtomicLong(1L);
    private final Map<Long, LuaSoundInstance> loopingSounds = new ConcurrentHashMap<>();
    private final ReentrantLock registryLock = new ReentrantLock();
    private boolean capWarningLogged;

    long register(LuaSoundInstance instance) {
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

    @Nullable
    LuaSoundInstance get(long handle) {
        return loopingSounds.get(handle);
    }

    @Nullable
    LuaSoundInstance unregister(long handle) {
        return loopingSounds.remove(handle);
    }

    void unregisterMatching(ResourceLocation location, SoundSource category) {
        loopingSounds.values().removeIf(sound -> {
            if (sound.getLocation().equals(location) && sound.getSource() == category) {
                sound.requestStop();
                return true;
            }
            return false;
        });
    }

    int unregisterAll() {
        int dropped = loopingSounds.size();
        for (LuaSoundInstance instance : loopingSounds.values()) {
            instance.requestStop();
        }
        loopingSounds.clear();
        return dropped;
    }

    int size() {
        return loopingSounds.size();
    }
}
