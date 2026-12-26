package com.luatweaker.neoforge.event;

import com.luatweaker.common.entity.EntityDataCopier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Preserves LuaTweaker persistent {@code customData} across player respawn and End-portal cloning.
 */
public final class NeoForgePlayerDataCloneHandler {

    private NeoForgePlayerDataCloneHandler() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayerEvent.Clone.class,
                event -> EntityDataCopier.copyPersistentData(event.getOriginal(), event.getEntity()));
    }
}
