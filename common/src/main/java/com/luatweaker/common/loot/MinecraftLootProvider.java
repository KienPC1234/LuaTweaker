package com.luatweaker.common.loot;

import com.luatweaker.api.content.IDatapackService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.loot.LootServiceImpl;
import com.luatweaker.loot.LootTableJsonBuilder;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Materializes explicit block-drop overrides ({@code setBlockDrop}) into virtual datapack
 * loot tables.
 *
 * <p>Additive mob, chest, and fishing entries ({@code addMobDrop}, {@code addChestLoot},
 * {@code addFishingLoot}) are no longer emitted as replacement JSON files because replacing
 * the table wiped vanilla drops. They are injected as separate {@code LootPool}s at runtime
 * through {@link RuntimeLootPoolInjector} on NeoForge ({@code LootTableLoadEvent}) and
 * Fabric ({@code LootTableEvents.MODIFY}).</p>
 */
public class MinecraftLootProvider {

    private final LootServiceImpl lootService;
    private final IDatapackService datapackService;

    public MinecraftLootProvider(@NotNull LootServiceImpl lootService, @NotNull IDatapackService datapackService) {
        this.lootService = lootService;
        this.datapackService = datapackService;
    }

    public void applyAll() {
        lootService.applyRemovalsToPending();
        applyBlockDrops();

        Map<String, Object> summary = lootService.getModifications();
        LuaTweakerLog.get().info(LogStage.SYSTEM,
            "[LootProvider] Applied: " + summary.get("blockDrops") + " block overrides (datapack), "
            + summary.get("mobDrops") + " mob drops / "
            + summary.get("chestLoot") + " chest loot / "
            + summary.get("fishingLoot") + " fishing entries (runtime pool injection), "
            + summary.get("removals") + " removals");
    }

    private static String lootPath(String id, String category) {
        int colon = id.indexOf(':');
        String namespace = colon > 0 ? id.substring(0, colon) : "minecraft";
        String path = colon > 0 ? id.substring(colon + 1) : id;
        return namespace + ":" + category + "/" + path;
    }

    private void applyBlockDrops() {
        for (Map.Entry<String, LootServiceImpl.BlockDropEntry> entry : lootService.getPendingBlockDrops().entrySet()) {
            String blockId = entry.getKey();
            LootServiceImpl.BlockDropEntry drop = entry.getValue();

            String blockPath = lootPath(blockId, "blocks");
            String json = LootTableJsonBuilder.buildBlockLootTableJson(drop);
            datapackService.addLootTable(blockPath, json);
        }
    }
}
