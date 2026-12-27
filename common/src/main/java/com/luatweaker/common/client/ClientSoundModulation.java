package com.luatweaker.common.client;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.common.sound.SoundHelper;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Queries and live-modulates tracked looping sound handles.
 */
final class ClientSoundModulation {

    private final ClientSoundState state;

    ClientSoundModulation(ClientSoundState state) {
        this.state = state;
    }

    boolean isSoundPlaying(long handle) {
        LuaSoundInstance instance = state.get(handle);
        return instance != null && !instance.isStopped();
    }

    @NotNull
    Map<String, Object> getSoundInfo(long handle) {
        LuaSoundInstance instance = state.get(handle);
        return instance == null ? Map.of() : instance.snapshot();
    }

    boolean updateSoundVolume(long handle, double volume) {
        LuaSoundInstance instance = state.get(handle);
        if (instance == null) {
            return false;
        }
        instance.setTargetVolume(SoundHelper.volume(volume));
        return true;
    }

    boolean updateSoundPitch(long handle, double pitch) {
        LuaSoundInstance instance = state.get(handle);
        if (instance == null) {
            return false;
        }
        instance.setTargetPitch(SoundHelper.pitch(pitch));
        return true;
    }

    boolean updateSoundPosition(long handle, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Sound] ignored non-finite position update for handle " + handle);
            return false;
        }
        LuaSoundInstance instance = state.get(handle);
        if (instance == null) {
            return false;
        }
        instance.setTargetPosition(x, y, z);
        return true;
    }
}
