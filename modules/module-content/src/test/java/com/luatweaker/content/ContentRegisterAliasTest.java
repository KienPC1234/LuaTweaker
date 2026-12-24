package com.luatweaker.content;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies lowercase builder register aliases for mob effects and potions. */
class ContentRegisterAliasTest extends ContentFixture {

    @AfterEach
    void clearRegistry() {
        EffectRegistry.clear();
    }

    @Test
    void lowercaseRegisterWorksForMobEffects() {
        engine.executeStringOrThrow("""
                Content.NewMobEffect('mymod:lower_effect')
                    :beneficial()
                    :register()
                """, "LowercaseRegisterMobEffect");

        assertTrue(EffectRegistry.getMobEffects().containsKey("mymod:lower_effect"),
                "mob effect must be registered through lowercase register");
    }

    @Test
    void lowercaseRegisterWorksForPotions() {
        engine.executeStringOrThrow("""
                Content.NewPotion('mymod:lower_potion')
                    :effect('minecraft:speed', 20, 0)
                    :register()
                """, "LowercaseRegisterPotion");

        assertTrue(EffectRegistry.getPotions().containsKey("mymod:lower_potion"),
                "potion must be registered through lowercase register");
    }
}
