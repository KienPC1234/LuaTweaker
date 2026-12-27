package com.luatweaker.common.entity;

import com.luatweaker.common.support.MinecraftBootstrapExtension;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Optional;

/** SNBT save/parse round-trip used by the virtual storage primitives keeps stack data. */
@ExtendWith(MinecraftBootstrapExtension.class)
class ItemStackSnbtRoundTripTest {

    @Test
    void savedSnbtParsesBackToSameStack() throws Exception {
        RegistryAccess access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        ItemStack original = new ItemStack(Items.DIAMOND_SWORD, 1);
        original.setDamageValue(17);
        String snbt = original.save(access).toString();
        CompoundTag tag = TagParser.parseTag(snbt);
        Optional<ItemStack> parsed = ItemStack.parse(access, tag);

        Assertions.assertEquals(Optional.of(17), parsed.map(ItemStack::getDamageValue),
                "saved item SNBT must parse back into the same damaged stack");
    }
}
