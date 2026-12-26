package com.luatweaker.client;

import com.luatweaker.api.client.ISoundRegistryService;
import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.pal.Platform;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Implementation of {@link ISoundRegistryService} delegating to the active client PAL.
 */
public class SoundRegistryServiceImpl implements ISoundRegistryService {

    @Override
    public boolean hasSound(String soundId) {
        IPlatformClient client = Platform.getClientOrNull();
        return client != null && client.hasSound(soundId);
    }

    @Override
    @NotNull
    public List<String> getAvailableSounds() {
        IPlatformClient client = Platform.getClientOrNull();
        return client == null ? List.of() : client.getAvailableSounds();
    }
}
