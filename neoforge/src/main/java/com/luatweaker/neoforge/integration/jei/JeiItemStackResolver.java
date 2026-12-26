package com.luatweaker.neoforge.integration.jei;

import com.luatweaker.api.wrapper.IngredientWrapper;
import com.luatweaker.api.wrapper.ItemCount;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Resolves item ids, {@code #tag} ingredients, and {@link ItemCount} outputs into
 * {@link ItemStack} instances for JEI recipe registration and categories.
 */
final class JeiItemStackResolver {

    private JeiItemStackResolver() {
    }

    static List<ItemStack> parseStacks(@Nullable IngredientWrapper ingredient) {
        if (ingredient == null || ingredient.descriptor() == null) {
            return List.of();
        }
        String desc = ingredient.descriptor().trim();
        if (desc.isEmpty()) {
            return List.of();
        }
        if (desc.startsWith("#")) {
            return resolveTagStacks(desc.substring(1));
        }
        Item item = resolveItem(desc);
        return item == null ? List.of() : List.of(new ItemStack(item));
    }

    static ItemStack parseOutput(@Nullable ItemCount data) {
        if (data == null || data.itemId() == null || data.itemId().isBlank()) {
            return ItemStack.EMPTY;
        }
        Item item = resolveItem(data.itemId().trim());
        if (item == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item, data.count());
        if (data.customName() != null && !data.customName().isEmpty()) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(data.customName()));
        }
        return stack;
    }

    @Nullable
    static ResourceLocation parseResourceLocation(@Nullable String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        String trimmed = rawId.trim();
        return trimmed.contains(":")
                ? ResourceLocation.tryParse(trimmed)
                : ResourceLocation.tryParse("minecraft:" + trimmed);
    }

    @Nullable
    static Item resolveItem(@Nullable String rawId) {
        ResourceLocation rl = parseResourceLocation(rawId);
        if (rl == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
        return item == null || item == Items.AIR ? null : item;
    }

    private static List<ItemStack> resolveTagStacks(String rawTagId) {
        ResourceLocation tagId = parseResourceLocation(rawTagId);
        if (tagId == null) {
            return List.of();
        }
        TagKey<Item> tagKey = TagKey.create(Registries.ITEM, tagId);
        return BuiltInRegistries.ITEM.getTag(tagKey)
                .map(holders -> holders.stream()
                        .map(Holder::value)
                        .filter(item -> item != Items.AIR)
                        .map(ItemStack::new)
                        .toList())
                .orElse(List.of());
    }
}
