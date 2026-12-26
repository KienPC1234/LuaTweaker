package com.luatweaker.content;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies builder storage and defaults for machine lifecycle, tickInterval, and redstone output hooks.
 */
class MachineLifecycleBuilderTest {

    private static final String MACHINE_ID = "luatweaker:test_machine";

    @Test
    void tickIntervalClampsNonPositiveToOne() {
        BlockBuilderImpl builder = new BlockBuilderImpl(MACHINE_ID);
        builder.tickInterval(0);
        assertEquals(1, builder.getTickInterval(),
                "tickInterval must clamp values below 1 to 1 tick");
    }

    @Test
    void tickIntervalStoresConfiguredPeriod() {
        BlockBuilderImpl builder = new BlockBuilderImpl(MACHINE_ID);
        builder.tickInterval(20);
        assertEquals(20, builder.getTickInterval(),
                "tickInterval must store positive intervals verbatim");
    }

    @Test
    void onGetSignalEnablesSignalSourceFlag() {
        BlockBuilderImpl builder = new BlockBuilderImpl(MACHINE_ID);
        builder.onGetSignal((pos, dir) -> 15);
        assertTrue(builder.isSignalSource(),
                "registering onGetSignal must automatically mark the block as a signal source");
    }

    @Test
    void onGetDirectSignalEnablesSignalSourceAndStoresHandler() {
        BlockBuilderImpl builder = new BlockBuilderImpl(MACHINE_ID);
        builder.onGetDirectSignal((pos, dir) -> 12);
        assertTrue(builder.isSignalSource() && builder.getDirectSignalHandler() != null,
                "registering onGetDirectSignal must enable signal source flag and retain the handler");
    }

    @Test
    void lifecycleAndComparatorHandlersAreStored() {
        BlockBuilderImpl builder = new BlockBuilderImpl(MACHINE_ID);
        builder.onPlace((pos, data) -> {
        }).onRemove((pos, moving) -> {
        }).comparatorOutput(data -> 7);
        assertNotNull(builder.getOnPlaceHandler() != null
                && builder.getOnRemoveHandler() != null
                && builder.getComparatorHandler() != null ? Boolean.TRUE : null,
                "onPlace, onRemove, and comparatorOutput handlers must all be retained on the builder");
    }
}
