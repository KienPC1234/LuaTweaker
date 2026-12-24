package com.luatweaker.common.interaction;

import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.IPlatformCapability;
import com.luatweaker.api.pal.IPlatformTransfer;
import com.luatweaker.api.pal.Platform;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** Block-to-block energy/fluid/item transfers behind the Lua {@code World} service. */
final class WorldTransferOps {

    private WorldTransferOps() {
    }

    static int transferEnergy(@NotNull String dimension, int fromX, int fromY, int fromZ,
                              int toX, int toY, int toZ, int maxAmount, boolean simulate) {
        if (maxAmount <= 0) {
            return 0;
        }
        IPlatformCapability cap = Platform.getCapability();
        if (cap == null) {
            return 0;
        }
        Transfer request = new Transfer(fromX, fromY, fromZ, 0, toX, toY, toZ, 0, maxAmount, simulate);
        IPlatformTransfer transfer = Platform.getTransferCapabilityOrNull();
        if (transfer == null) {
            return LegacyWorldTransferOps.transferEnergy(cap, dimension, request);
        }
        return safeEnergy(cap, transfer, dimension, request);
    }

    static int transferFluid(@NotNull String dimension, int fromX, int fromY, int fromZ,
                             int toX, int toY, int toZ, int maxAmount, boolean simulate) {
        if (maxAmount <= 0) {
            return 0;
        }
        IPlatformCapability cap = Platform.getCapability();
        if (cap == null) {
            return 0;
        }
        Transfer request = new Transfer(fromX, fromY, fromZ, 0, toX, toY, toZ, 0, maxAmount, simulate);
        IPlatformTransfer transfer = Platform.getTransferCapabilityOrNull();
        if (transfer == null) {
            return LegacyWorldTransferOps.transferFluid(cap, dimension, request);
        }
        return safeFluid(cap, transfer, dimension, request);
    }

    /** One item transfer request (a value object because the PAL signature is 11 parameters). */
    record Transfer(int fromX, int fromY, int fromZ, int fromSlot,
                    int toX, int toY, int toZ, int toSlot, int maxCount, boolean simulate) {
    }

    static int transferItem(@NotNull String dimension, @NotNull Transfer request) {
        if (request.maxCount() <= 0) {
            return 0;
        }
        IPlatformCapability cap = Platform.getCapability();
        if (cap == null) {
            return 0;
        }
        IPlatformTransfer transfer = Platform.getTransferCapabilityOrNull();
        if (transfer == null) {
            return LegacyWorldTransferOps.transferItem(cap, dimension, request);
        }
        return safeItem(cap, transfer, dimension, request);
    }

    private static int safeEnergy(IPlatformCapability cap, IPlatformTransfer transfer,
                                  String dimension, Transfer request) {
        int destSpace = transfer.simulateInsertEnergy(dimension, request.toX(), request.toY(),
                request.toZ(), request.maxCount(), null);
        if (destSpace <= 0) {
            return 0;
        }
        if (request.simulate()) {
            return destSpace;
        }
        int extracted = cap.extractEnergy(dimension, request.fromX(), request.fromY(), request.fromZ(),
                Math.min(request.maxCount(), destSpace), null);
        if (extracted <= 0) {
            return 0;
        }
        int accepted = cap.insertEnergy(dimension, request.toX(), request.toY(), request.toZ(),
                extracted, null);
        if (accepted < extracted) {
            int missing = extracted - accepted;
            int back = cap.insertEnergy(dimension, request.fromX(), request.fromY(), request.fromZ(),
                    missing, null);
            reportRollback("energy", missing - back);
        }
        return accepted;
    }

    private static int safeFluid(IPlatformCapability cap, IPlatformTransfer transfer,
                                 String dimension, Transfer request) {
        Map<String, Object> fluidInfo = cap.getFluid(dimension,
                request.fromX(), request.fromY(), request.fromZ(), null);
        if (fluidInfo == null) {
            return 0;
        }
        String fluidId = (String) fluidInfo.get("Id");
        if (fluidId == null || fluidId.isEmpty()) {
            return 0;
        }
        int destSpace = transfer.simulateFillFluid(dimension, request.toX(), request.toY(),
                request.toZ(), fluidId, request.maxCount(), null);
        if (destSpace <= 0) {
            return 0;
        }
        if (request.simulate()) {
            return destSpace;
        }
        int drained = cap.drainFluid(dimension, request.fromX(), request.fromY(), request.fromZ(),
                fluidId, Math.min(request.maxCount(), destSpace), null);
        if (drained <= 0) {
            return 0;
        }
        int filled = cap.fillFluid(dimension, request.toX(), request.toY(), request.toZ(),
                fluidId, drained, null);
        if (filled < drained) {
            int missing = drained - filled;
            int back = cap.fillFluid(dimension, request.fromX(), request.fromY(), request.fromZ(),
                    fluidId, missing, null);
            reportRollback("fluid", missing - back);
        }
        return filled;
    }

    private static int safeItem(IPlatformCapability cap, IPlatformTransfer transfer,
                                String dimension, Transfer request) {
        Map<String, Object> preview = transfer.simulateExtractItem(dimension,
                request.fromX(), request.fromY(), request.fromZ(), request.fromSlot(),
                request.maxCount(), null);
        if (!hasItemCount(preview)) {
            return 0;
        }
        String previewId = itemIdOf(preview);
        int previewCount = countOf(preview);
        int destAccepted = transfer.insertItemAtSlot(dimension, request.toX(), request.toY(),
                request.toZ(), request.toSlot(), previewId, previewCount, null, true);
        if (destAccepted <= 0) {
            return 0;
        }
        int move = Math.min(previewCount, destAccepted);
        if (request.simulate()) {
            return move;
        }
        Map<String, Object> extracted = cap.extractItem(dimension, request.fromX(), request.fromY(),
                request.fromZ(), request.fromSlot(), move, null);
        if (!hasItemCount(extracted)) {
            return 0;
        }
        String itemId = itemIdOf(extracted);
        int count = countOf(extracted);
        int inserted = transfer.insertItemAtSlot(dimension, request.toX(), request.toY(),
                request.toZ(), request.toSlot(), itemId, count, null, false);
        if (inserted < count) {
            int missing = count - inserted;
            int back = transfer.insertItemAtSlot(dimension, request.fromX(), request.fromY(),
                    request.fromZ(), request.fromSlot(), itemId, missing, null, false);
            reportRollback("item", missing - back);
        }
        return inserted;
    }

    private static boolean hasItemCount(@Nullable Map<String, Object> data) {
        return itemIdOf(data) != null && countOf(data) > 0;
    }

    static @Nullable String itemIdOf(@Nullable Map<String, Object> data) {
        Object raw = data == null ? null : data.get("Id");
        return raw instanceof String id ? id : null;
    }

    static int countOf(@Nullable Map<String, Object> data) {
        Object raw = data == null ? null : data.get("Count");
        return raw instanceof Number number ? number.intValue() : 0;
    }

    private static void reportRollback(String kind, int lost) {
        if (lost > 0) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "[Transfer] Rollback could not return " + lost + " " + kind
                            + " to the source block; the destination refused part of the transfer");
        }
    }
}
