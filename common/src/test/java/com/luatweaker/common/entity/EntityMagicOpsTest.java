package com.luatweaker.common.entity;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies the namespace defaults used for entity attribute and modifier ids.
 */
class EntityMagicOpsTest {

    private static final String ATTRIBUTE_NAMESPACE = "minecraft";
    private static final String MODIFIER_NAMESPACE = "luatweaker";

    @Test
    void attributeIdsDefaultToMinecraftNamespace() {
        assertEquals(ResourceLocation.fromNamespaceAndPath("minecraft", "generic.max_health"),
                EntityMagicOps.parseId("generic.max_health", ATTRIBUTE_NAMESPACE),
                "bare attribute ids must resolve in the minecraft namespace");
    }

    @Test
    void modifierIdsDefaultToLuaTweakerNamespace() {
        assertEquals(ResourceLocation.fromNamespaceAndPath("luatweaker", "script_speed"),
                EntityMagicOps.parseId("script_speed", MODIFIER_NAMESPACE),
                "bare Lua-owned modifier ids must stay in the luatweaker namespace");
    }

    @Test
    void qualifiedIdsPreserveTheirNamespace() {
        assertEquals(ResourceLocation.fromNamespaceAndPath("mymod", "custom_attr"),
                EntityMagicOps.parseId(" mymod:custom_attr ", ATTRIBUTE_NAMESPACE),
                "qualified ids must keep their explicit namespace after trimming");
    }

    @Test
    void blankIdsAreRejected() {
        assertNull(EntityMagicOps.parseId("   ", ATTRIBUTE_NAMESPACE),
                "blank ids must be rejected instead of producing a synthetic identifier");
    }

    @Test
    void nullIdsAreRejected() {
        assertNull(EntityMagicOps.parseId(null, MODIFIER_NAMESPACE),
                "null ids must be rejected instead of producing a synthetic identifier");
    }
}
