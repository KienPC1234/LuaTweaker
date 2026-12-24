package com.luatweaker.api.pal;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

/**
 * Read-only snapshots of Minecraft content registries used to generate
 * authoring-time EmmyLua enums.
 *
 * <p>Keys are EmmyLua alias names (for example {@code ItemId}); values are
 * registry ids in {@code namespace:path} form. Dynamic registries that are
 * unavailable before a server starts are still reported with an empty list so
 * the stub generator can emit a plain {@code string} fallback alias.</p>
 */
@FunctionalInterface
public interface IPlatformRegistries {

    /**
     * Returns every registry exposed to Lua scripts, keyed by EmmyLua alias name.
     *
     * @return an insertion-ordered map of alias name to registry ids
     */
    @NotNull Map<String, List<String>> snapshotRegistryIds();
}
