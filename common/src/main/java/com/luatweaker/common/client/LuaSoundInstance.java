package com.luatweaker.common.client;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tickable sound instance for Lua-driven playback.
 *
 * <p>Implements {@link TickableSoundInstance} so Lua scripts can modulate volume,
 * pitch, and world position live via handle primitives ({@code SetSoundVolume},
 * {@code SetSoundPitch}, {@code SetSoundPosition}). An immutable snapshot inside
 * an {@link AtomicReference} keeps cross-thread updates atomic without locking
 * on the audio tick.</p>
 */
final class LuaSoundInstance extends AbstractSoundInstance implements TickableSoundInstance {

    private record TargetState(float volume, float pitch, double x, double y, double z, boolean stopped) {}

    private final boolean loopingFlag;
    private final AtomicReference<TargetState> target;

    private LuaSoundInstance(@NotNull ResourceLocation location,
                             @NotNull SoundSource source,
                             float volume, float pitch, boolean loop,
                             boolean relative, double x, double y, double z) {
        super(location, source, SoundInstance.createUnseededRandom());
        this.volume = volume;
        this.pitch = pitch;
        this.looping = loop;
        this.loopingFlag = loop;
        this.relative = relative;
        this.x = x;
        this.y = y;
        this.z = z;
        this.attenuation = relative ? Attenuation.NONE : Attenuation.LINEAR;
        this.target = new AtomicReference<>(new TargetState(volume, pitch, x, y, z, false));
    }

    /** Non-positional UI sound (no panning, no distance falloff). */
    static LuaSoundInstance uiSound(@NotNull ResourceLocation location,
                                    @NotNull SoundSource source,
                                    float volume, float pitch, boolean loop) {
        return new LuaSoundInstance(location, source, volume, pitch, loop, true, 0.0, 0.0, 0.0);
    }

    /** Positional world sound with linear distance attenuation. */
    static LuaSoundInstance world(@NotNull ResourceLocation location,
                                  @NotNull SoundSource source,
                                  float volume, float pitch, boolean loop,
                                  double x, double y, double z) {
        return new LuaSoundInstance(location, source, volume, pitch, loop, false, x, y, z);
    }

    void setTargetVolume(float volume) {
        target.updateAndGet(s -> new TargetState(volume, s.pitch(), s.x(), s.y(), s.z(), s.stopped()));
    }

    void setTargetPitch(float pitch) {
        target.updateAndGet(s -> new TargetState(s.volume(), pitch, s.x(), s.y(), s.z(), s.stopped()));
    }

    void setTargetPosition(double x, double y, double z) {
        target.updateAndGet(s -> new TargetState(s.volume(), s.pitch(), x, y, z, s.stopped()));
    }

    void requestStop() {
        target.updateAndGet(s -> new TargetState(s.volume(), s.pitch(), s.x(), s.y(), s.z(), true));
    }

    @Override
    public boolean isStopped() {
        return target.get().stopped();
    }

    @Override
    public void tick() {
        TargetState state = target.get();
        this.volume = state.volume();
        this.pitch = state.pitch();
        this.x = state.x();
        this.y = state.y();
        this.z = state.z();
    }

    @NotNull
    Map<String, Object> snapshot() {
        TargetState state = target.get();
        return Map.of(
                "id", getLocation().toString(),
                "source", getSource().name(),
                "volume", (double) state.volume(),
                "pitch", (double) state.pitch(),
                "x", state.x(),
                "y", state.y(),
                "z", state.z(),
                "loop", loopingFlag,
                "relative", relative
        );
    }
}
