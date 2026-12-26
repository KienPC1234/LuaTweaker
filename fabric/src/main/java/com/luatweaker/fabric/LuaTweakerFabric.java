package com.luatweaker.fabric;

import com.luatweaker.api.content.IContentService;
import com.luatweaker.api.content.IDatapackService;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.common.LuaTweakerCommon;
import com.luatweaker.common.container.CustomContainerBlockEntity;
import com.luatweaker.common.container.CustomContainerRegistry;
import com.luatweaker.common.entity.EntityDataCopier;
import com.luatweaker.fabric.capability.FabricCapabilityPlatform;
import com.luatweaker.fabric.capability.FabricFluidStorage;
import com.luatweaker.fabric.content.FabricFluidBucketAssets;
import com.luatweaker.fabric.loot.FabricLootTableInjector;
import com.luatweaker.fabric.recipe.FabricRecipeAndLootHandler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

public class LuaTweakerFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        com.luatweaker.common.datapack.DatapackMaterializer.addRebuildHook(
                FabricFluidBucketAssets::inject);
        // Capability layer must exist before startup Lua scripts execute.
        Platform.setCapability(new FabricCapabilityPlatform());
        Platform.setTransferCapability(new com.luatweaker.fabric.capability.FabricTransferCapability());
        LuaTweakerCommon.init();

        IContentService contentService = LuaTweakerCommon.getContentService();
        IDatapackService datapackService = LuaTweakerCommon.getDatapackService();
        if (contentService != null && datapackService != null) {
            FabricFluidBucketAssets.inject(datapackService, contentService);
        }

        for (BlockEntityType<?> type : CustomContainerRegistry.CONTAINER_BE_TYPES.values()) {
            ItemStorage.SIDED.registerForBlockEntity(LuaTweakerFabric::provideItemStorage, type);
            FluidStorage.SIDED.registerForBlockEntity(LuaTweakerFabric::provideFluidStorage, type);
            team.reborn.energy.api.EnergyStorage.SIDED.registerForBlockEntity(
                    LuaTweakerFabric::provideEnergyStorage, type);
        }

        FabricRecipeAndLootHandler.register();
        FabricLootTableInjector.register();
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) ->
                EntityDataCopier.copyPersistentData(oldPlayer, newPlayer));
    }

    @Nullable
    private static InventoryStorage provideItemStorage(BlockEntity be, @Nullable Direction direction) {
        return be instanceof Container container && container.getContainerSize() > 0
                ? InventoryStorage.of(container, direction)
                : null;
    }

    @Nullable
    private static FabricFluidStorage provideFluidStorage(BlockEntity be, @Nullable Direction direction) {
        boolean validSide = direction == null || direction.getAxis() != null;
        return validSide && be instanceof CustomContainerBlockEntity custom && custom.getFluidCapacity() > 0
                ? new FabricFluidStorage(custom)
                : null;
    }

    @Nullable
    private static com.luatweaker.fabric.capability.FabricEnergyStorage provideEnergyStorage(
            BlockEntity be, @Nullable Direction direction) {
        boolean validSide = direction == null || direction.getAxis() != null;
        return validSide && be instanceof CustomContainerBlockEntity custom && custom.getEnergyCapacity() > 0
                ? new com.luatweaker.fabric.capability.FabricEnergyStorage(custom)
                : null;
    }
}
