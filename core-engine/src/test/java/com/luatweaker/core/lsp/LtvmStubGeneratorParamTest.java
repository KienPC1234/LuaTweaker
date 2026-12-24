package com.luatweaker.core.lsp;

import com.luatweaker.api.entity.IEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the stub generator emits valid LuaCATS parameter annotations and
 * legal Lua function signatures from @LuaDoc's colon/bracket param syntax.
 */
class LtvmStubGeneratorParamTest {

    private static final String OPTIONAL_ANNOTATION = "---@param count? integer";
    private static final String OPTIONAL_SIGNATURE = "function Entity:setEquipment(slot, itemId, count) end";
    private static final String INVALID_OPTIONAL_TOKEN = "[count";
    private static final String SLOT_ANNOTATION = "---@param slot string";
    private static final String ITEM_ANNOTATION = "---@param itemId ItemId";
    private static final String COLON_SLOT_ANNOTATION = "---@param slot: string";

    private static String entityStubs() {
        LtvmStubGenerator generator = new LtvmStubGenerator();
        generator.registerClassStub(IEntity.class, "Entity");
        return generator.getResult();
    }

    @Test
    void optionalParamsEmitLuaCatsOptionalAnnotation() {
        String stubs = entityStubs();
        assertTrue(stubs.contains(OPTIONAL_ANNOTATION),
                "optional params must use LuaCATS name? syntax:\n" + stubs);
    }

    @Test
    void optionalParamsEmitValidLuaFunctionSignature() {
        String stubs = entityStubs();
        assertTrue(stubs.contains(OPTIONAL_SIGNATURE),
                "function signature must not contain JSDoc brackets:\n" + stubs);
    }

    @Test
    void parametersDoNotContainJSDocBracketsInSignature() {
        String stubs = entityStubs();
        assertFalse(stubs.contains(INVALID_OPTIONAL_TOKEN),
                "generated function signatures must be valid Lua:\n" + stubs);
    }

    @Test
    void paramsWithColonEmitSpaceSeparatedLuaCatsType() {
        String stubs = entityStubs();
        assertTrue(stubs.contains(SLOT_ANNOTATION),
                "params must use name type syntax recognized by LuaLS:\n" + stubs);
    }

    @Test
    void registryIdParamsReferenceGeneratedEnumAlias() {
        String stubs = entityStubs();
        assertTrue(stubs.contains(ITEM_ANNOTATION),
                "registry id params must reference their generated enum alias:\n" + stubs);
    }

    @Test
    void colonStyleParamAnnotationIsNotEmitted() {
        String stubs = entityStubs();
        assertFalse(stubs.contains(COLON_SLOT_ANNOTATION),
                "colon-style param annotations are not valid LuaCATS:\n" + stubs);
    }
}
