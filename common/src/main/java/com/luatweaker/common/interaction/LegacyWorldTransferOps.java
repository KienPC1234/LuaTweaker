package com.luatweaker.common.interaction;

import com.luatweaker.api.pal.IPlatformCapability;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Fallback block-to-block transfers for platforms without an {@code IPlatformTransfer}
 * bridge. Kept intact for test doubles and third-party platforms; real loaders use the
 * simulation-aware path in {@link WorldTransferOps}.
 */
final class LegacyWorldTransferOps {

    private LegacyWorldTransferOps() {
    }

    static int transferEnergy(IPlatformCapability cap, @NotNull String dimension,
                              WorldTransferOps.Transfer request) {
        int extracted = cap.extractEnergy(dimension, request.fromX(), request.fromY(), request.fromZ(),
                request.maxCount(), null);
        if (extracted <= 0) {
            return 0;
        }
        int accepted = cap.insertEnergy(dimension, request.toX(), request.toY(), request.toZ(),
                extracted, null);
        if (accepted < extracted) {
            cap.insertEnergy(dimension, request.fromX(), request.fromY(), request.fromZ(),
                    extracted - accepted, null);
        }
        return accepted;
    }

    static int transferFluid(IPlatformCapability cap, @NotNull String dimension,
                             WorldTransferOps.Transfer request) {
        Map<String, Object> fluidInfo = cap.getFluid(dimension,
                request.fromX(), request.fromY(), request.fromZ(), null);
        if (fluidInfo == null) {
            return 0;
        }
        String fluidId = (String) fluidInfo.get("Id");
        if (fluidId == null || fluidId.isEmpty()) {
            return 0;
        }
        int drained = cap.drainFluid(dimension, request.fromX(), request.fromY(), request.fromZ(),
                fluidId, request.maxCount(), null);
        if (drained <= 0) {
            return 0;
        }
        int filled = cap.fillFluid(dimension, request.toX(), request.toY(), request.toZ(),
                fluidId, drained, null);
        if (filled < drained) {
            cap.fillFluid(dimension, request.fromX(), request.fromY(), request.fromZ(),
                    fluidId, drained - filled, null);
        }
        return filled;
    }

    static int transferItem(IPlatformCapability cap, @NotNull String dimension,
                            WorldTransferOps.Transfer request) {
        Map<String, Object> extracted = cap.extractItem(dimension, request.fromX(), request.fromY(),
                request.fromZ(), request.fromSlot(), request.maxCount(), null);
        if (extracted == null) {
            return 0;
        }
        String itemId = WorldTransferOps.itemIdOf(extracted);
        int count = WorldTransferOps.countOf(extracted);
        if (itemId == null || count <= 0) {
            return 0;
        }
        int inserted = cap.insertItem(dimension, request.toX(), request.toY(), request.toZ(),
                itemId, count, null);
        if (inserted < count) {
            cap.insertItem(dimension, request.fromX(), request.fromY(), request.fromZ(),
                    itemId, count - inserted, null);
        }
        return inserted;
    }
}
