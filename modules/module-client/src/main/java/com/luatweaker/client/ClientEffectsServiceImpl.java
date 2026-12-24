package com.luatweaker.client;

import com.luatweaker.api.client.IClientEffectsService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.pal.Platform;


public class ClientEffectsServiceImpl implements IClientEffectsService {

    @Override
    public void spawnParticle(String particleId, double x, double y, double z, double vx, double vy, double vz) {
        IPlatformClient client = Platform.getClientOrNull();
        if (client == null) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "ClientEffects:SpawnParticle ignored on a dedicated server ('" + particleId + "')");
            return;
        }
        client.spawnParticle(particleId, x, y, z, vx, vy, vz);
    }

    @Override
    public long playSound(String soundId, double volume, double pitch, String source, boolean loop) {
        IPlatformClient client = Platform.getClientOrNull();
        if (client == null) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "ClientEffects:PlaySound ignored on a dedicated server ('" + soundId + "')");
            return 0L;
        }
        return client.playSound(soundId, volume, pitch, source, loop);
    }

    @Override
    public long playSoundAt(String soundId, double x, double y, double z,
                            double volume, double pitch, String source, boolean loop) {
        IPlatformClient client = Platform.getClientOrNull();
        if (client == null) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "ClientEffects:PlaySoundAt ignored on a dedicated server ('" + soundId + "')");
            return 0L;
        }
        return client.playSoundAt(soundId, x, y, z, volume, pitch, source, loop);
    }

    @Override
    public boolean stopSound(long handle) {
        IPlatformClient client = Platform.getClientOrNull();
        return client != null && client.stopSound(handle);
    }

    @Override
    public void stopSounds(String soundId, String source) {
        IPlatformClient client = Platform.getClientOrNull();
        if (client != null) {
            client.stopSounds(soundId, source);
        }
    }

    @Override
    public int stopAllSounds() {
        IPlatformClient client = Platform.getClientOrNull();
        return client == null ? 0 : client.stopAllSounds();
    }

    @Override
    public int getActiveSoundCount() {
        IPlatformClient client = Platform.getClientOrNull();
        return client == null ? 0 : client.getActiveSoundCount();
    }

    @Override
    public void flashScreen(String hexColor, double duration) {
        ClientScreenFlash.start(hexColor, duration);
    }
}
