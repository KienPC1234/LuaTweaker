package com.luatweaker.interaction;

import com.luatweaker.api.interaction.IInteractableBlock;
import com.luatweaker.api.interaction.IInteractableItem;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** Pins the GeckoLib animation aliases and optional playback arguments on item/block/World tables. */
class AnimationBindingTest {

    private final List<String> calls = new ArrayList<>();
    private ILuaEngine engine;

    @BeforeEach
    void setUp() {
        engine = LuaEngineFactory.create(false);
        InteractionLuaBinding.registerBindings(engine);
        Platform.setInteraction(new RecordingInteraction(calls));
    }

    @AfterEach
    void tearDown() {
        engine.shutdown();
        Platform.setInteraction(null);
    }

    @Test
    void itemBlockAndWorldAnimationAliasesReachThePlatform() {
        IInteractableBlock block = new MockBlock();
        IInteractableItem item = new MockItem();
        engine.getGlobalEnvironment().rawset("testBlock", InteractionLuaBinding.wrapBlock(engine, block));
        engine.getGlobalEnvironment().rawset("testItem", InteractionLuaBinding.wrapItem(engine, item));

        engine.executeStringOrThrow("""
                testBlock:PlayAnimation('pulse', 'controller')
                testBlock:StopAnimation('pulse', 'controller')
                testItem:TriggerAnimation('spin', 'controller')
                testItem:StopAnimation('spin', 'controller')
                World:PlayAnimation({X=1, Y=2, Z=3}, 'pulse', 'controller')
                """, "animation_aliases");

        Assertions.assertEquals(List.of(
                "trigger block controller pulse speed=1.0 loop=false transition=-1.0",
                "stop block controller pulse",
                "trigger item controller spin speed=1.0 loop=false transition=-1.0",
                "stop item controller spin",
                "trigger block controller pulse speed=1.0 loop=false transition=-1.0"),
                calls,
                "all animation aliases must dispatch trigger/stop through the platform bridge");
    }

    @Test
    void speedLoopAndTransitionArgumentsReachThePlatform() {
        IInteractableBlock block = new MockBlock();
        IInteractableItem item = new MockItem();
        engine.getGlobalEnvironment().rawset("testBlock", InteractionLuaBinding.wrapBlock(engine, block));
        engine.getGlobalEnvironment().rawset("testItem", InteractionLuaBinding.wrapItem(engine, item));

        engine.executeStringOrThrow("""
                testBlock:TriggerAnimation('slash', 'action', 2.0, true, 6)
                testItem:PlayAnimation('cast', 'main', 0.5, false, 4)
                World:TriggerAnimation({X=1, Y=2, Z=3}, 'pulse', 'controller', 1.5, true, 8)
                """, "animation_options");

        Assertions.assertEquals(List.of(
                "trigger block action slash speed=2.0 loop=true transition=6.0",
                "trigger item main cast speed=0.5 loop=false transition=4.0",
                "trigger block controller pulse speed=1.5 loop=true transition=8.0"),
                calls,
                "every optional playback argument must be forwarded to the platform");
    }

    private static final class RecordingInteraction implements MockPlatformInteraction {
        private final List<String> calls;

        RecordingInteraction(List<String> calls) {
            this.calls = calls;
        }

        @Override
        public boolean triggerGeoAnimation(Object target, String controllerName,
                                           String animName, double speed, boolean loop) {
            return triggerGeoAnimation(target, controllerName, animName, speed, loop, -1.0);
        }

        @Override
        public boolean triggerGeoAnimation(Object target, String controllerName,
                                           String animName, double speed, boolean loop,
                                           double transitionTicks) {
            calls.add("trigger " + kind(target) + " " + controllerName + " " + animName
                    + " speed=" + speed + " loop=" + loop + " transition=" + transitionTicks);
            return true;
        }

        @Override
        public boolean stopGeoAnimation(Object target, String controllerName, String animName) {
            calls.add("stop " + kind(target) + " " + controllerName + " " + animName);
            return true;
        }

        private static String kind(Object target) {
            return target instanceof IInteractableBlock ? "block"
                    : target instanceof IInteractableItem ? "item" : "other";
        }

        @Override
        public IInteractableBlock getInteractableBlock(String dimension, int x, int y, int z) {
            return new MockBlock();
        }
    }

    private static final class MockBlock implements IInteractableBlock {
        @Override public String getId() { return "minecraft:stone"; }
        @Override public void setId(String blockId) { }
        @Override public int getX() { return 1; }
        @Override public int getY() { return 2; }
        @Override public int getZ() { return 3; }
        @Override public String getDimension() { return "minecraft:overworld"; }
        @Override public boolean breakBlock() { return true; }
        @Override public boolean useBlock(Object actorEntity) { return true; }
        @Override public Object getRawBlockState() { return this; }
    }

    private static final class MockItem implements IInteractableItem {
        @Override public String getId() { return "minecraft:diamond"; }
        @Override public int getCount() { return 1; }
        @Override public void setCount(int count) { }
        @Override public int getSlot() { return 0; }
        @Override public void setSlot(int slot) { }
        @Override public String getOwnerUuid() { return null; }
        @Override public boolean useItem(Object actorEntity) { return true; }
        @Override public boolean drop(Object actorEntity, int count) { return true; }
        @Override public Object getRawItemStack() { return "mock_item"; }
    }
}
