package com.luatweaker.api.pal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies the registry platform accessors follow the same null-guard contract
 * as the other Platform helpers.
 */
class PlatformRegistryTest {

    @Test
    void uninitializedRegistryAccessThrows() {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        Platform.setRegistries(null);
        try {
            assertThrows(IllegalStateException.class, Platform::getRegistries,
                    "getRegistries must fail loudly when no registry bridge was installed");
        } finally {
            Platform.setRegistries(previous);
        }
    }

    @Test
    void registriesAccessorReturnsInstalledBridge() {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        IPlatformRegistries fake = emptyRegistries();
        Platform.setRegistries(fake);
        try {
            assertSame(fake, Platform.getRegistries(),
                    "getRegistries must return the installed bridge");
        } finally {
            Platform.setRegistries(previous);
        }
    }

    @Test
    void registriesOrNullAccessorReturnsInstalledBridge() {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        IPlatformRegistries fake = emptyRegistries();
        Platform.setRegistries(fake);
        try {
            assertSame(fake, Platform.getRegistriesOrNull(),
                    "getRegistriesOrNull must return the installed bridge");
        } finally {
            Platform.setRegistries(previous);
        }
    }

    @Test
    void registriesOrNullAccessorReturnsNullWhenCleared() {
        IPlatformRegistries previous = Platform.getRegistriesOrNull();
        Platform.setRegistries(null);
        try {
            assertNull(Platform.getRegistriesOrNull(),
                    "getRegistriesOrNull must return null when no bridge is installed");
        } finally {
            Platform.setRegistries(previous);
        }
    }

    private static IPlatformRegistries emptyRegistries() {
        return new IPlatformRegistries() {
            @Override
            public Map<String, List<String>> snapshotRegistryIds() {
                return Map.of();
            }
        };
    }
}
