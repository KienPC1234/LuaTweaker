package com.luatweaker.client;

import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.core.vm.LuaEngineFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * End-to-end Lua binding tests for {@code require("LuaTweaker.Sound")} and
 * {@code require("LuaTweaker.SoundRegistry")}.
 */
class SoundServiceTest {

    private static final long HANDLE = 77L;
    private static final String CAVE = "minecraft:ambient.cave";

    private ILuaEngine engine;
    private final AtomicInteger delayTicks = new AtomicInteger();
    private final AtomicInteger pauses = new AtomicInteger();
    private final AtomicInteger resumes = new AtomicInteger();
    private final AtomicReference<Double> volume = new AtomicReference<>(0.0);
    private final AtomicReference<Double> pitch = new AtomicReference<>(0.0);
    private final AtomicReference<Double> categoryVolume = new AtomicReference<>(0.75);
    private final AtomicReference<String> category = new AtomicReference<>("MASTER");
    private final AtomicReference<List<Double>> position = new AtomicReference<>(List.of());
    private Map<String, Function<Object[], Object>> handlers;

    @BeforeEach
    void setUp() {
        handlers = Map.ofEntries(
                Map.entry("playSoundDelayed", args -> {
                    delayTicks.set((Integer) args[1]);
                    volume.set((Double) args[2]);
                    pitch.set((Double) args[3]);
                    return (Boolean) args[5] ? HANDLE : 0L;
                }),
                Map.entry("isSoundPlaying", args -> (Long) args[0] == HANDLE),
                Map.entry("getSoundInfo", args -> (Long) args[0] == HANDLE
                        ? Map.of("id", CAVE, "volume", volume.get(), "pitch", pitch.get())
                        : Map.of()),
                Map.entry("updateSoundVolume", args -> {
                    volume.set((Double) args[1]);
                    return (Long) args[0] == HANDLE;
                }),
                Map.entry("updateSoundPitch", args -> {
                    pitch.set((Double) args[1]);
                    return (Long) args[0] == HANDLE;
                }),
                Map.entry("updateSoundPosition", args -> {
                    position.set(List.of((Double) args[1], (Double) args[2], (Double) args[3]));
                    return (Long) args[0] == HANDLE;
                }),
                Map.entry("pauseAllSounds", args -> {
                    pauses.incrementAndGet();
                    return null;
                }),
                Map.entry("resumeAllSounds", args -> {
                    resumes.incrementAndGet();
                    return null;
                }),
                Map.entry("getSoundCategoryVolume", args -> categoryVolume.get()),
                Map.entry("updateSoundCategoryVolume", args -> {
                    category.set((String) args[0]);
                    categoryVolume.set((Double) args[1]);
                    return true;
                }),
                Map.entry("hasSound", args -> CAVE.equals(args[0])),
                Map.entry("getAvailableSounds", args -> List.of(CAVE, "minecraft:block.note_block.harp"))
        );
        IPlatformClient proxy = (IPlatformClient) Proxy.newProxyInstance(
                Thread.currentThread().getContextClassLoader(),
                new Class<?>[] {IPlatformClient.class},
                (p, method, args) -> dispatch(method.getName(), args));
        Platform.setClient(proxy);
        engine = LuaEngineFactory.create(true);
        ClientServiceBindings.register(engine);
    }

    @AfterEach
    void tearDown() {
        Platform.setClient(null);
    }

    private Object dispatch(String name, Object... args) {
        Function<Object[], Object> handler = handlers.get(name);
        return handler == null ? null : handler.apply(args);
    }

    @Test
    void soundAndRegistryPrimitivesForwardToPlatform() {
        engine.executeStringOrThrow("""
                local h = Sound:PlaySoundDelayed('minecraft:ambient.cave', 20, 0.4, 1.0, 'AMBIENT', true)
                assert(h == 77, 'delayed looping sound must return handle')
                assert(Sound:IsSoundPlaying(h) == true)
                assert(Sound:UpdateSoundVolume(h, 0.9) == true)
                assert(Sound:UpdateSoundPitch(h, 1.5) == true)
                assert(Sound:UpdateSoundPosition(h, 5, 6, 7) == true)
                local info = Sound:GetSoundInfo(h)
                assert(info.id == 'minecraft:ambient.cave')
                Sound:PauseAllSounds()
                Sound:ResumeAllSounds()
                assert(Sound:UpdateSoundCategoryVolume('MUSIC', 0.25) == true)
                assert(Sound:GetSoundCategoryVolume('MUSIC') == 0.25)
                assert(SoundRegistry:HasSound('minecraft:ambient.cave') == true)
                assert(SoundRegistry:HasSound('minecraft:missing') == false)
                local all = SoundRegistry:GetAvailableSounds()
                assert(#all == 2)
                """, "SoundServiceTest");

        assertEquals(List.of(20, 0.9, 1.5, List.of(5.0, 6.0, 7.0), 1, 1, "MUSIC"),
                List.of(delayTicks.get(), volume.get(), pitch.get(), position.get(),
                        pauses.get(), resumes.get(), category.get()),
                "Sound primitives must forward delay, modulation, pause/resume and category volume");
    }
}
