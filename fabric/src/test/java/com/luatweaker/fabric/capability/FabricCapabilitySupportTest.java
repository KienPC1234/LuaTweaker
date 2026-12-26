package com.luatweaker.fabric.capability;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies side parsing edge cases in Fabric capability support.
 */
class FabricCapabilitySupportTest {

    @Test
    void parseSideResolvesValidNamesRegardlessOfCaseOrWhitespace() {
        List<Direction> parsed = List.of(
                FabricCapabilitySupport.parseSide(" north "),
                FabricCapabilitySupport.parseSide("UP"));

        assertEquals(List.of(Direction.NORTH, Direction.UP), parsed,
                "valid side names must resolve to matching Direction values regardless of case or whitespace");
    }

    @Test
    void parseSideReturnsNullForMissingOrUnknownInputs() {
        List<Direction> parsed = Arrays.asList(
                FabricCapabilitySupport.parseSide(null),
                FabricCapabilitySupport.parseSide("   "),
                FabricCapabilitySupport.parseSide("diagonal"));

        assertEquals(Arrays.asList(null, null, null), parsed,
                "null, blank, and unknown side names must all return null");
    }

    @Test
    void parseSideReturnsNullForEmptyString() {
        assertNull(FabricCapabilitySupport.parseSide(""),
                "empty side string must return null for unsided capability access");
    }
}
