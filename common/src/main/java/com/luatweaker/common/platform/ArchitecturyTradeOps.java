package com.luatweaker.common.platform;

import dev.architectury.registry.level.entity.trade.SimpleTrade;
import dev.architectury.registry.level.entity.trade.TradeRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Architectury {@link TradeRegistry} helpers for wandering and profession villagers.
 */
final class ArchitecturyTradeOps {

    private static final int DEFAULT_COUNT = 1;
    private static final int DEFAULT_MAX_TRADES = 8;
    private static final int DEFAULT_XP = 2;
    private static final float DEFAULT_PRICE_MULTIPLIER = 0.05f;

    private static final Set<String> REGISTERED_WANDERING = ConcurrentHashMap.newKeySet();
    private static final Set<String> REGISTERED_VILLAGER = ConcurrentHashMap.newKeySet();

    private ArchitecturyTradeOps() {
    }

    static boolean addVillagerTrade(@Nullable String professionId, int level,
                                    @Nullable String buyId, @Nullable String sellId,
                                    @Nullable Map<String, Object> options) {
        if (!hasVillagerInputs(professionId, level, buyId, sellId)) {
            return false;
        }
        VillagerProfession profession = resolveProfession(professionId.trim());
        Item buyItem = ArchitecturyPlatformOps.resolveItem(buyId);
        Item sellItem = ArchitecturyPlatformOps.resolveItem(sellId);
        if (profession == null || buyItem == null || sellItem == null) {
            return false;
        }
        TradeSpec spec = readTradeSpec(options);
        String key = "villager|" + professionId.trim() + "|" + level + "|" + spec.key(buyId, sellId);
        if (REGISTERED_VILLAGER.add(key)) {
            TradeRegistry.registerVillagerTrade(profession, level, spec.create(buyItem, sellItem));
        }
        return true;
    }

    private static boolean hasVillagerInputs(@Nullable String professionId, int level,
                                             @Nullable String buyId, @Nullable String sellId) {
        return professionId != null && !professionId.isBlank() && level >= 1
                && buyId != null && sellId != null;
    }

    static boolean addWanderingTrade(@Nullable String buyId, @Nullable String sellId,
                                     @Nullable Map<String, Object> options) {
        if (buyId == null || sellId == null) {
            return false;
        }
        Item buyItem = ArchitecturyPlatformOps.resolveItem(buyId);
        Item sellItem = ArchitecturyPlatformOps.resolveItem(sellId);
        if (buyItem == null || sellItem == null) {
            return false;
        }
        TradeSpec spec = readTradeSpec(options);
        String key = spec.key(buyId, sellId);
        if (REGISTERED_WANDERING.add(key)) {
            TradeRegistry.registerTradeForWanderingTrader(spec.rare(), spec.create(buyItem, sellItem));
        }
        return true;
    }

    @Nullable
    private static VillagerProfession resolveProfession(@Nullable String professionId) {
        if (professionId == null || professionId.isBlank()) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(professionId);
        if (rl == null || !BuiltInRegistries.VILLAGER_PROFESSION.containsKey(rl)) {
            return null;
        }
        return BuiltInRegistries.VILLAGER_PROFESSION.get(rl);
    }

    private static TradeSpec readTradeSpec(@Nullable Map<String, Object> options) {
        Map<String, Object> cfg = options == null ? Map.of() : options;
        int buyCount = Math.max(1, readInt(cfg, "BuyCount", "buyCount", DEFAULT_COUNT));
        int sellCount = Math.max(1, readInt(cfg, "SellCount", "sellCount", DEFAULT_COUNT));
        int maxTrades = Math.max(1, readInt(cfg, "MaxTrades", "maxTrades", DEFAULT_MAX_TRADES));
        int xp = Math.max(0, readInt(cfg, "Xp", "xp", DEFAULT_XP));
        float mult = Math.max(0.0f, (float) readDouble(cfg, "PriceMultiplier", "priceMultiplier",
                DEFAULT_PRICE_MULTIPLIER));
        boolean rare = readBool(cfg, "Rare", "rare");
        Item buy2Item = ArchitecturyPlatformOps.resolveItem(readString(cfg, "Buy2", "buy2"));
        int buy2Count = Math.max(1, readInt(cfg, "Buy2Count", "buy2Count", DEFAULT_COUNT));
        return new TradeSpec(buyCount, sellCount, maxTrades, xp, mult, rare, buy2Item, buy2Count);
    }

    private static int readInt(Map<String, Object> map, String k1, String k2, int fallback) {
        Object val = map.getOrDefault(k1, map.get(k2));
        return val instanceof Number num ? num.intValue() : fallback;
    }

    private static double readDouble(Map<String, Object> map, String k1, String k2, double fallback) {
        Object val = map.getOrDefault(k1, map.get(k2));
        return val instanceof Number num ? num.doubleValue() : fallback;
    }

    private static boolean readBool(Map<String, Object> map, String k1, String k2) {
        Object val = map.getOrDefault(k1, map.get(k2));
        return val instanceof Boolean flag && flag;
    }

    @Nullable
    private static String readString(Map<String, Object> map, String k1, String k2) {
        Object val = map.getOrDefault(k1, map.get(k2));
        return val instanceof String str ? str : null;
    }

    private record TradeSpec(int buyCount, int sellCount, int maxTrades, int xp, float priceMultiplier,
                             boolean rare, @Nullable Item buy2Item, int buy2Count) {
        SimpleTrade create(Item buyItem, Item sellItem) {
            Optional<ItemCost> second = buy2Item != null
                    ? Optional.of(new ItemCost(buy2Item, buy2Count))
                    : Optional.empty();
            return new SimpleTrade(
                    new ItemCost(buyItem, buyCount), second,
                    new ItemStack(sellItem, sellCount), maxTrades, xp, priceMultiplier);
        }

        String key(String buyId, String sellId) {
            return rare + "|" + buyId.trim() + "x" + buyCount + "|" + buy2Item + "x" + buy2Count
                    + "->" + sellId.trim() + "x" + sellCount;
        }
    }
}
