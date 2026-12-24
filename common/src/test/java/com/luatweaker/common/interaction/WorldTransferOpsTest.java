package com.luatweaker.common.interaction;

import com.luatweaker.api.pal.IPlatformCapability;
import com.luatweaker.api.pal.IPlatformTransfer;
import com.luatweaker.api.pal.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Simulation-first transfers must never mutate on simulate and must not over-extract. */
class WorldTransferOpsTest {

    private static final String DIM = "minecraft:overworld";

    private IPlatformCapability previousCapability;
    private IPlatformTransfer previousTransfer;
    private FakeCapability capability;

    @BeforeEach
    void setUp() {
        previousCapability = Platform.getCapabilityOrNull();
        previousTransfer = Platform.getTransferCapabilityOrNull();
        capability = new FakeCapability();
        Platform.setCapability(capability);
        Platform.setTransferCapability(new FakeTransfer(capability));
    }

    @AfterEach
    void tearDown() {
        Platform.setCapability(previousCapability);
        Platform.setTransferCapability(previousTransfer);
    }

    @Test
    void energySimulateReportsDestinationRoomWithoutMutating() {
        capability.source.stored = 100;
        capability.destination.stored = 370;
        capability.destination.capacity = 400;

        int result = WorldTransferOps.transferEnergy(DIM, 1, 0, 0, 2, 0, 0, 50, true);

        assertAll("simulate must clip to destination space and leave both blocks untouched",
                () -> assertEquals(30, result, "only 30 energy fits in the destination"),
                () -> assertEquals(100, capability.source.stored, "source must not change on simulate"),
                () -> assertEquals(370, capability.destination.stored, "destination must not change on simulate"));
    }

    @Test
    void energyRealTransferExtractsOnlyWhatDestinationAccepts() {
        capability.source.stored = 100;
        capability.destination.stored = 370;
        capability.destination.capacity = 400;

        int result = WorldTransferOps.transferEnergy(DIM, 1, 0, 0, 2, 0, 0, 50, false);

        assertAll("real transfer must leave the source at the exact accepted amount",
                () -> assertEquals(30, result, "transfer returns the moved amount"),
                () -> assertEquals(70, capability.source.stored, "source lost only what the destination took"),
                () -> assertEquals(400, capability.destination.stored, "destination is now full"));
    }

    @Test
    void itemTransferRespectsDestinationHeadroomWithoutRollbackLoss() {
        capability.source.itemCount = 10;
        capability.destination.itemCount = 61;

        int result = WorldTransferOps.transferItem(DIM,
                new WorldTransferOps.Transfer(1, 0, 0, 0, 2, 0, 0, 0, 10, false));

        assertAll("item transfer must move only the three items the destination can take",
                () -> assertEquals(3, result, "only 3 items fit in the destination"),
                () -> assertEquals(7, capability.source.itemCount, "source keeps the other 7 items"),
                () -> assertEquals(64, capability.destination.itemCount, "destination is full"));
    }

    @Test
    void itemSimulateDoesNotMoveItems() {
        capability.source.itemCount = 10;
        capability.destination.itemCount = 64;

        int result = WorldTransferOps.transferItem(DIM,
                new WorldTransferOps.Transfer(1, 0, 0, 0, 2, 0, 0, 0, 5, true));

        assertAll("full destination reports 0 and nothing moves",
                () -> assertEquals(0, result, "no room in the destination"),
                () -> assertEquals(10, capability.source.itemCount, "source untouched"),
                () -> assertEquals(64, capability.destination.itemCount, "destination untouched"));
    }

    @Test
    void fluidTransferUsesDestinationSpaceWithoutMutatingOnSimulate() {
        capability.source.fluidAmount = 100;
        capability.destination.fluidAmount = 350;

        int predicted = WorldTransferOps.transferFluid(DIM, 1, 0, 0, 2, 0, 0, 80, true);
        int moved = WorldTransferOps.transferFluid(DIM, 1, 0, 0, 2, 0, 0, 80, false);

        assertAll("fluid transfer must be limited by destination capacity",
                () -> assertEquals(50, predicted, "only 50 mB fits in the destination"),
                () -> assertEquals(50, moved, "real move matches the simulation"),
                () -> assertEquals(50, capability.source.fluidAmount, "source keeps the rest"),
                () -> assertEquals(400, capability.destination.fluidAmount, "destination is full"));
    }
}
