package com.luatweaker.api.pal;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Optional dry-run and slot-aware transfer primitives used by {@code World:Transfer*}.
 *
 * <p>Loaders implement this when their capability bridge can simulate an operation without
 * mutating state (NeoForge simulate flags, Fabric transactions with abort). World transfer
 * helpers use the simulation to pick a safe transfer amount before extracting anything, so a
 * partial destination no longer forces a rollback into an extraction-only source.</p>
 */
public interface IPlatformTransfer {

    /** Amount destination would accept right now; never mutates. */
    int simulateInsertEnergy(@NotNull String dimension, int x, int y, int z, int amount,
                             @Nullable String side);

    /** Amount source would release right now; never mutates. */
    int simulateExtractEnergy(@NotNull String dimension, int x, int y, int z, int amount,
                              @Nullable String side);

    /** Amount destination would accept right now; never mutates. */
    int simulateFillFluid(@NotNull String dimension, int x, int y, int z,
                          @NotNull String fluidId, int amount, @Nullable String side);

    /** Amount source would release right now; never mutates. */
    int simulateDrainFluid(@NotNull String dimension, int x, int y, int z,
                           @Nullable String fluidId, int amount, @Nullable String side);

    /**
     * Accepts at most {@code count} items, optionally into one specific slot ({@code slot < 0}
     * means any slot). Returns the accepted count; simulates when {@code simulate} is true.
     */
    int insertItemAtSlot(@NotNull String dimension, int x, int y, int z, int slot,
                         @NotNull String itemId, int count, @Nullable String side, boolean simulate);

    /**
     * Reads what extracting from one slot would remove; never mutates.
     *
     * @return {@code {Slot, Id, Count}}, or {@code null} when nothing would be extracted
     */
    @Nullable
    Map<String, Object> simulateExtractItem(@NotNull String dimension, int x, int y, int z,
                                            int slot, int count, @Nullable String side);
}
