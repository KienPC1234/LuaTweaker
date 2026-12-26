package com.luatweaker.common.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Copies LuaTweaker persistent entity data ({@link EntityDataHolder}) across
 * player respawn and dimension-change clone events on both NeoForge and Fabric.
 */
public final class EntityDataCopier {

    private EntityDataCopier() {
    }

    public static void copyPersistentData(@Nullable Entity original, @Nullable Entity target) {
        if (!(original instanceof EntityDataHolder source) || !(target instanceof EntityDataHolder dest)) {
            return;
        }
        CompoundTag sourceTag = source.getPersistentData();
        if (sourceTag == null || sourceTag.isEmpty()) {
            return;
        }
        CompoundTag destTag = dest.getPersistentData();
        for (String key : sourceTag.getAllKeys()) {
            var value = sourceTag.get(key);
            if (value != null) {
                destTag.put(key, value.copy());
            }
        }
    }
}
