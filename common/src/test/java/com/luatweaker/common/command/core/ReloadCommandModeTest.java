package com.luatweaker.common.command.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Mode parsing for /lt reload rejects unknown modes instead of silently reloading data. */
class ReloadCommandModeTest {

    @Test
    void noArgumentDefaultsToData() {
        assertEquals("data", ReloadCommand.resolveMode(),
            "a bare /lt reload must default to data mode");
    }

    @Test
    void knownModesAreAcceptedCaseInsensitively() {
        assertEquals(List.of("data", "resources", "all"),
            List.of(
                ReloadCommand.resolveMode("DATA"),
                ReloadCommand.resolveMode("Resources"),
                ReloadCommand.resolveMode("all")),
            "all documented reload modes must be accepted regardless of case");
    }

    @Test
    void unknownModeIsRejected() {
        assertNull(ReloadCommand.resolveMode("resource"),
            "a typo must be rejected instead of silently reloading data");
    }
}
