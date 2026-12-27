package com.luatweaker.common.storage;

import com.luatweaker.api.pal.IPlatformStorage;
import com.luatweaker.common.CommonServerHolder;
import dev.architectury.platform.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;

public class MinecraftStoragePlatform implements IPlatformStorage {
    @Override
    public File getStorageDirectory() {
        MinecraftServer server = CommonServerHolder.get();
        if (server != null) {
            File worldDir = server.getWorldPath(LevelResource.ROOT).toFile();
            return new File(worldDir, "luatweaker/storage");
        }
        File gameDir = Platform.getGameFolder().toFile();
        return new File(gameDir, "luatweaker/storage");
    }
}
