package com.luatweaker.common.entity;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.luatweaker.api.entity.IPlayer;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.text.TextSpec;
import com.luatweaker.api.vm.ILuaValue;
import com.luatweaker.common.sound.SoundHelper;
import com.luatweaker.common.text.TextComponentConverter;
import dev.architectury.hooks.level.entity.PlayerHooks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class MinecraftPlayerWrapper extends MinecraftEntityWrapper implements IPlayer {
    private static final String AIR_ITEM_ID = "minecraft:air";
    private static final String PLAYER_LOG_PREFIX = "[Player.";


    private final Player player;

    public MinecraftPlayerWrapper(Player player) {
        super(player);
        this.player = player;
    }

    @Override
    public void sendMessage(String message) {
        if (player != null && message != null) {
            player.sendSystemMessage(Component.literal(message));
        }
    }

    @Override
    public void sendActionBar(String message) {
        if (player != null && message != null) {
            player.displayClientMessage(Component.literal(message), true);
        }
    }

    @Override
    public void sendText(TextSpec text) {
        if (player != null && text != null) {
            player.sendSystemMessage(TextComponentConverter.toComponent(text));
        }
    }

    @Override
    public void sendActionBarText(TextSpec text) {
        if (player != null && text != null) {
            player.displayClientMessage(TextComponentConverter.toComponent(text), true);
        }
    }

    @Override
    public void sendTitleText(TextSpec title, TextSpec subtitle, int fadeInTicks,
                              int stayTicks, int fadeOutTicks) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetTitlesAnimationPacket(fadeInTicks, stayTicks, fadeOutTicks));
            if (subtitle != null) {
                serverPlayer.connection.send(new ClientboundSetSubtitleTextPacket(TextComponentConverter.toComponent(subtitle)));
            }
            if (title != null) {
                serverPlayer.connection.send(new ClientboundSetTitleTextPacket(TextComponentConverter.toComponent(title)));
            }
        }
    }

    @Override
    public int getPing() {
        return player instanceof ServerPlayer serverPlayer
                ? serverPlayer.connection.latency() : 0;
    }

    @Override
    public boolean kick(String reason) {
        if (player instanceof ServerPlayer serverPlayer) {
            String message = reason == null || reason.isBlank() ? "Disconnected" : reason;
            serverPlayer.connection.disconnect(Component.literal(message));
            return true;
        }
        return false;
    }

    @Override
    public String getName() {
        return player != null ? player.getName().getString() : "Unknown";
    }

    @Override
    public String getUuid() {
        return player != null ? player.getUUID().toString() : "";
    }

    @Override
    public boolean isSneaking() {
        return player != null && player.isShiftKeyDown();
    }

    @Override
    public boolean isCreative() {
        return player != null && player.isCreative();
    }

    @Override
    public boolean hasPermissionLevel(int level) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        MinecraftServer server = serverPlayer.server;
        if (server == null) {
            return false;
        }
        ServerOpListEntry entry =
                server.getPlayerList().getOps().get(serverPlayer.getGameProfile());
        int granted = entry == null ? 0 : entry.getLevel();
        return granted >= level;
    }

    @Override
    public String getGameMode() {
        if (player instanceof ServerPlayer serverPlayer) {
            return serverPlayer.gameMode.getGameModeForPlayer().getName();
        }
        if (player == null) {
            return "SURVIVAL";
        }
        if (player.isSpectator()) {
            return "SPECTATOR";
        }
        return player.isCreative() ? "CREATIVE" : "SURVIVAL";
    }

    private static @Nullable ResourceLocation parseItemLocation(String itemId) {
        if (itemId.contains(":")) {
            return ResourceLocation.tryParse(itemId);
        }
        ResourceLocation mcLoc = ResourceLocation.tryParse("minecraft:" + itemId);
        if (mcLoc != null && BuiltInRegistries.ITEM.containsKey(mcLoc)) {
            return mcLoc;
        }
        return ResourceLocation.tryParse("luatweaker:" + itemId);
    }

    @Override
    public void giveItem(String itemId, int count) {
        if (player == null || itemId == null) {
            return;
        }
        ResourceLocation rl = parseItemLocation(itemId);
        if (rl == null) {
            return;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        if (item == null || item == Items.AIR) {
            return;
        }
        ItemStack stack = new ItemStack(item, Math.max(1, count));
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false);
        }
        player.containerMenu.broadcastChanges();
    }

    @Override
    public void giveExperience(int exp) {
        if (player != null) {
            player.giveExperiencePoints(exp);
        }
    }

    @Override
    public String getMainHandItem() {
        if (player != null) {
            ItemStack stack = player.getMainHandItem();
            return stack.isEmpty() ? AIR_ITEM_ID : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }
        return AIR_ITEM_ID;
    }

    @Override
    public String getDimension() {
        if (player != null && player.level() != null) {
            return player.level().dimension().location().toString();
        }
        return "minecraft:overworld";
    }

    @Override
    public String getOffHandItem() {
        if (player != null) {
            ItemStack stack = player.getOffhandItem();
            return stack.isEmpty() ? AIR_ITEM_ID : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }
        return AIR_ITEM_ID;
    }

    @Override
    public void setMainHandItem(String itemId, int count) {
        if (player != null && itemId != null) {
            ResourceLocation rl = parseItemLocation(itemId);
            if (rl == null) {
                return;
            }
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != null) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, Math.max(1, count)));
            }
        }
    }

    @Override
    public void clearInventory() {
        if (player != null) {
            player.getInventory().clearContent();
        }
    }

    @Override
    public List<Map<String, Object>> getInventory() {
        if (player == null) {
            return List.of();
        }
        Inventory inventory = player.getInventory();
        List<Map<String, Object>> slots = new ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            slots.add(inventoryRow(slot, stack));
        }
        return slots;
    }

    private static Map<String, Object> inventoryRow(int slot, ItemStack stack) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("Slot", slot);
        entry.putAll(describeStack(stack));
        return entry;
    }

    @Override
    public int countItem(String itemId) {
        if (player == null || itemId == null) {
            return 0;
        }
        ResourceLocation rl = parseItemLocation(itemId);
        if (rl == null) {
            return 0;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) {
            return 0;
        }
        int total = 0;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && Objects.equals(stack.getItem(), item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public int removeItem(String itemId, int count) {
        if (player == null || itemId == null || count <= 0) {
            return 0;
        }
        ResourceLocation rl = parseItemLocation(itemId);
        if (rl == null) {
            return 0;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        if (item == Items.AIR) {
            return 0;
        }
        int remaining = count;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || !Objects.equals(stack.getItem(), item)) {
                continue;
            }
            int taken = Math.min(remaining, stack.getCount());
            stack.shrink(taken);
            remaining -= taken;
            if (stack.isEmpty()) {
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
        int removed = count - remaining;
        if (removed > 0) {
            player.containerMenu.broadcastChanges();
        }
        return removed;
    }

    @Override
    public void dropItem(String itemId, int count) {
        if (player != null && itemId != null) {
            ResourceLocation rl = parseItemLocation(itemId);
            if (rl == null) {
                return;
            }
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != null && item != Items.AIR) {
                player.drop(new ItemStack(item, Math.max(1, count)), false);
            }
        }
    }

    @Override
    public int getFoodLevel() {
        return player != null ? player.getFoodData().getFoodLevel() : 20;
    }

    @Override
    public void setFoodLevel(int level) {
        if (player != null) {
            player.getFoodData().setFoodLevel(level);
        }
    }

    @Override
    public void playSound(String soundId, float volume, float pitch) {
        playSoundFrom(soundId, volume, pitch, "PLAYERS");
    }

    @Override
    public void playSoundFrom(String soundId, float volume, float pitch, String source) {
        if (player == null) {
            return;
        }
        ResourceLocation location = SoundHelper.parseId(soundId);
        SoundEvent sound = SoundHelper.registered(location, "player " + getName());
        if (sound == null) {
            return;
        }
        SoundSource category = SoundHelper.parseSource(source, SoundSource.PLAYERS);
        player.level().playSound(
                null,
                player.getX(), player.getY(), player.getZ(),
                sound,
                category,
                SoundHelper.volume(volume),
                SoundHelper.pitch(pitch)
        );
    }

    @Override
    public String getType() {
        return "minecraft:player";
    }

    @Override
    public void sendTitle(String title, String subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetTitlesAnimationPacket(fadeInTicks, stayTicks, fadeOutTicks));
            if (subtitle != null) {
                serverPlayer.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
            }
            if (title != null) {
                serverPlayer.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
            }
        }
    }

    @Override
    public void heal(float amount) {
        if (player != null && amount > 0) {
            player.heal(amount);
        }
    }

    @Override
    public void feed(int foodAmount, float saturation) {
        if (player != null) {
            player.getFoodData().eat(Math.max(1, foodAmount), saturation);
        }
    }

    @Override
    public void teleport(double x, double y, double z) {
        if (player != null) {
            player.teleportTo(x, y, z);
        }
    }

    @Override
    public void syncCustomData(String key, Object value) {
        setCustomData(key, value);
        if (player instanceof ServerPlayer serverPlayer) {
            Object unwrapped = unwrapLuaValue(value);
            String valStr = unwrapped != null ? unwrapped.toString() : "null";
            String type = unwrapped == null ? "null" : unwrapped instanceof Boolean ? "bool" : unwrapped instanceof Number ? "num" : "str";
            // Built with Gson so quotes/newlines in a value cannot produce malformed JSON.
            JsonObject payloadJson = new JsonObject();
            payloadJson.addProperty("key", key);
            payloadJson.addProperty("val", valStr);
            payloadJson.addProperty("type", type);
            Platform.getNetwork().sendPayloadPacket(
                    serverPlayer.getUUID().toString(),
                    "LuaTweaker:SyncData",
                    payloadJson.toString()
            );
        }
    }

    /** Mirrors the NBT storage rules so the client sees the same primitive type. */
    private static Object unwrapLuaValue(Object value) {
        if (!(value instanceof ILuaValue lv)) {
            return value;
        }
        if (lv.isNil()) { return null; }
        if (lv.isBoolean()) { return lv.asBoolean(); }
        if (lv.isNumber()) { return lv.asDouble(); }
        return lv.asString();
    }

    @Override
    public void openScreen(String screenId, String title) {
        if (player instanceof ServerPlayer serverPlayer) {
            // Built with Gson so quotes in the title cannot break the control payload.
            JsonObject json = new JsonObject();
            json.addProperty("id", screenId);
            json.addProperty("title", title != null ? title : "");
            Platform.getNetwork().sendPayloadPacket(
                    serverPlayer.getUUID().toString(),
                    "LuaTweaker:OpenScreen",
                    json.toString()
            );
        }
    }

    @Override
    public void closeScreen() {
        if (player instanceof ServerPlayer serverPlayer) {
            Platform.getNetwork().sendPayloadPacket(
                    serverPlayer.getUUID().toString(),
                    "LuaTweaker:CloseScreen",
                    "{}"
            );
        }
    }

    @Override
    public void setGameMode(@NotNull String gameMode) {
        if (player instanceof ServerPlayer serverPlayer) {
            GameType type = switch (gameMode.toUpperCase(Locale.ROOT)) {
                case "CREATIVE" -> GameType.CREATIVE;
                case "ADVENTURE" -> GameType.ADVENTURE;
                case "SPECTATOR" -> GameType.SPECTATOR;
                default -> GameType.SURVIVAL;
            };
            serverPlayer.setGameMode(type);
        }
    }

    @Override
    public boolean canFly() {
        return player != null && player.getAbilities().mayfly;
    }

    @Override
    public void setCanFly(boolean canFly) {
        if (player != null) {
            player.getAbilities().mayfly = canFly;
            player.onUpdateAbilities();
        }
    }

    @Override
    public void setFlying(boolean flying) {
        if (player != null) {
            player.getAbilities().flying = flying;
            player.onUpdateAbilities();
        }
    }

    @Override
    public int getLevel() {
        return player != null ? player.experienceLevel : 0;
    }

    @Override
    public void setLevel(int level) {
        if (player != null) {
            player.experienceLevel = level;
        }
    }

    @Override
    public float getExperienceProgress() {
        return player != null ? player.experienceProgress : 0.0f;
    }

    @Override
    public void setExperienceProgress(float progress) {
        if (player != null) {
            player.experienceProgress = progress;
        }
    }

    @Override
    public int getTotalExperience() {
        return player != null ? player.totalExperience : 0;
    }

    @Override
    public int getSelectedSlot() {
        return player != null ? player.getInventory().selected : 0;
    }

    @Override
    public void setSelectedSlot(int slot) {
        if (player != null && slot >= 0 && slot < 9) {
            player.getInventory().selected = slot;
        }
    }

    @Override
    public boolean hasItemCooldown(@NotNull String itemId) {
        if (player == null) {
            return false;
        }
        Item item = resolveCooldownItem(itemId, "hasItemCooldown");
        return item != null && player.getCooldowns().isOnCooldown(item);
    }

    @Override
    public void setItemCooldown(@NotNull String itemId, int ticks) {
        if (player == null) {
            return;
        }
        Item item = resolveCooldownItem(itemId, "setItemCooldown");
        if (item != null) {
            player.getCooldowns().addCooldown(item, Math.max(0, ticks));
        }
    }

    private static @Nullable Item resolveCooldownItem(@Nullable String itemId, @NotNull String context) {
        if (itemId == null || itemId.isBlank()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, PLAYER_LOG_PREFIX + context + "] Empty or null item id");
            return null;
        }
        ResourceLocation location = parseItemLocation(itemId.trim());
        if (location == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, PLAYER_LOG_PREFIX + context + "] Invalid item id '" + itemId + "'");
            return null;
        }
        Optional<Item> resolved = BuiltInRegistries.ITEM.getOptional(location);
        if (resolved.isEmpty()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    PLAYER_LOG_PREFIX + context + "] Unknown item id '" + itemId + "' (resolved as '" + location + "')");
            return null;
        }
        return resolved.get();
    }

    @Override
    public @Nullable Map<String, Object> getInventorySlot(int slot) {
        if (player != null && slot >= 0 && slot < player.getInventory().getContainerSize()) {
            ItemStack stack = player.getInventory().getItem(slot);
            return stack.isEmpty() ? null : describeStack(stack);
        }
        return null;
    }

    @Override
    public void setInventorySlot(int slot, @NotNull String itemId, int count) {
        if (player != null && slot >= 0 && slot < player.getInventory().getContainerSize()) {
            if (itemId.isBlank() || AIR_ITEM_ID.equalsIgnoreCase(itemId)) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
                broadcastContainerChanges();
                return;
            }
            ResourceLocation rl = ResourceLocation.tryParse(itemId);
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
                Item item = BuiltInRegistries.ITEM.get(rl);
                ItemStack stack = new ItemStack(item, Math.max(1, count));
                stack.setCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
                player.getInventory().setItem(slot, stack);
                broadcastContainerChanges();
            }
        }
    }

    @Override
    public @Nullable String getInventorySlotNbt(int slot) {
        if (player != null && slot >= 0 && slot < player.getInventory().getContainerSize()) {
            return serializeStackNbt(player.getInventory().getItem(slot));
        }
        return null;
    }

    @Override
    public boolean applyInventorySlotNbt(int slot, @NotNull String nbt) {
        if (player == null || slot < 0 || slot >= player.getInventory().getContainerSize()) {
            return false;
        }
        ItemStack stack = parseStackNbt(nbt, "ApplyInventorySlotNbt");
        if (stack == null) {
            return false;
        }
        player.getInventory().setItem(slot, stack);
        broadcastContainerChanges();
        return true;
    }

    @Override
    public @Nullable String getCarriedItemNbt() {
        if (player == null || player.containerMenu == null) {
            return null;
        }
        return serializeStackNbt(player.containerMenu.getCarried());
    }

    @Override
    public boolean applyCarriedItemNbt(@NotNull String nbt) {
        if (player == null || player.containerMenu == null) {
            return false;
        }
        ItemStack stack = parseStackNbt(nbt, "ApplyCarriedItemNbt");
        if (stack == null) {
            return false;
        }
        player.containerMenu.setCarried(stack);
        broadcastContainerChanges();
        return true;
    }

    @Override
    public @Nullable Map<String, Object> getCarriedItem() {
        if (player == null || player.containerMenu == null) {
            return null;
        }
        ItemStack stack = player.containerMenu.getCarried();
        return stack.isEmpty() ? null : describeStack(stack);
    }

    @Override
    public boolean giveItemStackNbt(@NotNull String nbt) {
        if (player == null) {
            return false;
        }
        ItemStack stack = parseStackNbt(nbt, "GiveItemStack");
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false);
        }
        broadcastContainerChanges();
        return true;
    }

    private @Nullable String serializeStackNbt(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || player == null || player.level() == null) {
            return null;
        }
        return stack.save(player.level().registryAccess()).toString();
    }

    private @Nullable ItemStack parseStackNbt(@Nullable String nbt, @NotNull String context) {
        if (nbt == null || nbt.isBlank() || "{}".equals(nbt.trim())) {
            return ItemStack.EMPTY;
        }
        if (player == null || player.level() == null) {
            return null;
        }
        try {
            CompoundTag tag = TagParser.parseTag(nbt);
            Optional<ItemStack> parsed = ItemStack.parse(player.level().registryAccess(), tag);
            if (parsed.isEmpty()) {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        PLAYER_LOG_PREFIX + context + "] Item NBT did not parse to an item stack");
                return null;
            }
            ItemStack stack = parsed.get();
            return stack.is(Items.AIR) ? ItemStack.EMPTY : stack;
        } catch (CommandSyntaxException e) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    PLAYER_LOG_PREFIX + context + "] Invalid item NBT: " + e.getMessage());
            return null;
        }
    }

    @Override
    public int getContainerSlotCount() {
        if (player == null || player.containerMenu == null) {
            return 0;
        }
        return player.containerMenu.slots.size();
    }

    @Override
    public boolean clickContainerSlot(int slotIndex, int button, @NotNull String clickType) {
        if (player == null || player.containerMenu == null) {
            return false;
        }
        AbstractContainerMenu menu = player.containerMenu;
        if (slotIndex < 0 || slotIndex >= menu.slots.size()) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Player.ClickContainerSlot] Slot " + slotIndex + " out of range 0.." + (menu.slots.size() - 1));
            return false;
        }
        ClickType type = parseClickType(clickType);
        if (type == null) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Player.ClickContainerSlot] Unknown clickType '" + clickType + "'");
            return false;
        }
        menu.clicked(slotIndex, button, type, player);
        broadcastContainerChanges();
        return true;
    }

    private void broadcastContainerChanges() {
        if (player instanceof ServerPlayer && player.containerMenu != null) {
            player.containerMenu.broadcastChanges();
        }
    }

    static @Nullable ClickType parseClickType(@Nullable String clickType) {
        if (clickType == null) {
            return null;
        }
        return switch (clickType.trim().toUpperCase(Locale.ROOT)) {
            case "PICKUP" -> ClickType.PICKUP;
            case "QUICK_MOVE" -> ClickType.QUICK_MOVE;
            case "SWAP" -> ClickType.SWAP;
            case "CLONE" -> ClickType.CLONE;
            case "THROW" -> ClickType.THROW;
            case "PICKUP_ALL" -> ClickType.PICKUP_ALL;
            case "QUICK_CRAFT" -> ClickType.QUICK_CRAFT;
            default -> null;
        };
    }

    @Override
    public boolean isFake() {
        return player != null && PlayerHooks.isFake(player);
    }
}
