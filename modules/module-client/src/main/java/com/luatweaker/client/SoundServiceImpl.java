package com.luatweaker.client;

import com.luatweaker.api.client.ISoundService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.pal.Platform;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Implementation of {@link ISoundService} delegating to the active client PAL.
 */
public class SoundServiceImpl implements ISoundService {

    @Override
    public long playSoundDelayed(String soundId, int delayTicks,
                                 double volume, double pitch, String source, boolean loop) {
        IPlatformClient client = Platform.getClientOrNull();
        if (client == null) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "Sound:PlaySoundDelayed ignored on a dedicated server ('" + soundId + "')");
            return 0L;
        }
        return client.playSoundDelayed(soundId, delayTicks, volume, pitch, source, loop);
    }

    @Override
    public boolean isSoundPlaying(long handle) {
        IPlatformClient client = Platform.getClientOrNull();
        return client != null && client.isSoundPlaying(handle);
    }

    @Override
    @NotNull
    public Map<String, Object> getSoundInfo(long handle) {
        IPlatformClient client = Platform.getClientOrNull();
        return client == null ? Map.of() : client.getSoundInfo(handle);
    }

    @Override
    public boolean updateSoundVolume(long handle, double volume) {
        IPlatformClient client = Platform.getClientOrNull();
        return client != null && client.updateSoundVolume(handle, volume);
    }

    @Override
    public boolean updateSoundPitch(long handle, double pitch) {
        IPlatformClient client = Platform.getClientOrNull();
        return client != null && client.updateSoundPitch(handle, pitch);
    }

    @Override
    public boolean updateSoundPosition(long handle, double x, double y, double z) {
        IPlatformClient client = Platform.getClientOrNull();
        return client != null && client.updateSoundPosition(handle, x, y, z);
    }

    @Override
    public void pauseAllSounds() {
        IPlatformClient client = Platform.getClientOrNull();
        if (client != null) {
            client.pauseAllSounds();
        }
    }

    @Override
    public void resumeAllSounds() {
        IPlatformClient client = Platform.getClientOrNull();
        if (client != null) {
            client.resumeAllSounds();
        }
    }

    @Override
    public double getSoundCategoryVolume(String source) {
        IPlatformClient client = Platform.getClientOrNull();
        return client == null ? 0.0 : client.getSoundCategoryVolume(source);
    }

    @Override
    public boolean updateSoundCategoryVolume(String source, double volume) {
        IPlatformClient client = Platform.getClientOrNull();
        return client != null && client.updateSoundCategoryVolume(source, volume);
    }
}
