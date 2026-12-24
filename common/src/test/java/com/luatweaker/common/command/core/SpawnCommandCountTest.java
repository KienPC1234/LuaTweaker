package com.luatweaker.common.command.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Count parsing for /lt spawn spawn: missing defaults, non-numeric and out-of-range are rejected. */
class SpawnCommandCountTest {

    private static final String SPAWN_SUBCOMMAND = "spawn";
    private static final String ENTITY_ARG = "minecraft:zombie";

    @Test
    void missingCountDefaultsToOne() {
        assertEquals(1, SpawnCommand.parseCount(new MockCommandSender(), SPAWN_SUBCOMMAND, ENTITY_ARG),
            "an omitted count must default to one spawn");
    }

    @Test
    void validCountIsReturned() {
        assertEquals(7, SpawnCommand.parseCount(new MockCommandSender(), SPAWN_SUBCOMMAND, ENTITY_ARG, "7"),
            "a count inside 1..32 must be returned verbatim");
    }

    @Test
    void nonNumericCountIsRejectedLoudly() {
        MockCommandSender sender = new MockCommandSender();
        int result = SpawnCommand.parseCount(sender, SPAWN_SUBCOMMAND, ENTITY_ARG, "many");

        assertEquals(List.of(0, true), List.of(result, sender.failedLoudly()),
            "a non-numeric count must fail and tell the sender it was not a whole number");
    }

    @Test
    void belowRangeCountIsRejectedLoudly() {
        MockCommandSender sender = new MockCommandSender();
        int result = SpawnCommand.parseCount(sender, SPAWN_SUBCOMMAND, ENTITY_ARG, "0");

        assertEquals(List.of(0, true), List.of(result, sender.failedLoudly()),
            "a count below one must fail loudly instead of being clamped silently");
    }

    @Test
    void aboveRangeCountIsRejectedLoudly() {
        MockCommandSender sender = new MockCommandSender();
        int result = SpawnCommand.parseCount(sender, SPAWN_SUBCOMMAND, ENTITY_ARG, "33");

        assertEquals(List.of(0, true), List.of(result, sender.failedLoudly()),
            "a count above 32 must fail loudly instead of being clamped silently");
    }
}
