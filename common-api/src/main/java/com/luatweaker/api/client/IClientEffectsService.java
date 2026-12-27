package com.luatweaker.api.client;

import com.luatweaker.api.annotation.LuaDefault;
import com.luatweaker.api.annotation.LuaDoc;
import com.luatweaker.api.doc.LuaDocFragments;
import com.luatweaker.api.vm.ILuaTable;
import org.jetbrains.annotations.Nullable;

@LuaDoc(description = "Service for client-side visual and audio effects.")
public interface IClientEffectsService {
    @LuaDoc(
        description = "Spawns a particle in the world on the client side. Supports plain particle ids "
                    + "(flame, heart, end_rod, ...) and inline parameterized syntax such as "
                    + "'dust #FF3300 1.5', 'block minecraft:stone', 'item minecraft:diamond', "
                    + "'sculk_charge 0.5', 'shriek 10'.",
        params = {"particleId: ParticleId", LuaDocFragments.Geometry.X_NUMBER,
                  LuaDocFragments.Geometry.Y_NUMBER, LuaDocFragments.Geometry.Z_NUMBER,
                  "vx: number", "vy: number", "vz: number"}
    )
    void spawnParticle(String particleId, double x, double y, double z,
                       @LuaDefault(LuaDocFragments.Defaults.ZERO) double vx,
                       @LuaDefault(LuaDocFragments.Defaults.ZERO) double vy,
                       @LuaDefault(LuaDocFragments.Defaults.ZERO) double vz);

    @LuaDoc(
        description = "Spawns a batch of particles around (x, y, z) within spread box (dx, dy, dz) "
                    + "with velocity scaled by speed. Count is clamped to 1..256.",
        params = {"particleId: ParticleId", LuaDocFragments.Geometry.X_NUMBER,
                  LuaDocFragments.Geometry.Y_NUMBER, LuaDocFragments.Geometry.Z_NUMBER,
                  "[count: integer]", "[dx: number]", "[dy: number]", "[dz: number]",
                  "[speed: number]", "[force: boolean]"}
    )
    void spawnParticles(String particleId, double x, double y, double z,
                        @LuaDefault("1") int count,
                        @LuaDefault(LuaDocFragments.Defaults.ZERO) double dx,
                        @LuaDefault(LuaDocFragments.Defaults.ZERO) double dy,
                        @LuaDefault(LuaDocFragments.Defaults.ZERO) double dz,
                        @LuaDefault(LuaDocFragments.Defaults.ZERO) double speed,
                        @LuaDefault(LuaDocFragments.Defaults.FALSE) boolean force);

    @LuaDoc(
        description = "Spawns a particle configured by an options table. Supported option keys: "
                    + "color/hex (or r, g, b), fromColor, toColor, scale, block, item, roll, delay.",
        params = {"particleId: ParticleId", LuaDocFragments.Geometry.X_NUMBER,
                  LuaDocFragments.Geometry.Y_NUMBER, LuaDocFragments.Geometry.Z_NUMBER,
                  "[vx: number]", "[vy: number]", "[vz: number]",
                  "[options: table]", "[force: boolean]"}
    )
    void spawnParticleOptions(String particleId, double x, double y, double z,
                              @LuaDefault(LuaDocFragments.Defaults.ZERO) double vx,
                              @LuaDefault(LuaDocFragments.Defaults.ZERO) double vy,
                              @LuaDefault(LuaDocFragments.Defaults.ZERO) double vz,
                              @Nullable ILuaTable options,
                              @LuaDefault(LuaDocFragments.Defaults.FALSE) boolean force);

    @LuaDoc(
        description = "Plays a non-positional (UI) sound. Returns a handle when loop=true (0 otherwise) "
                    + "which must be passed to StopSound. source is a Minecraft sound category: "
                    + "MASTER, MUSIC, RECORDS, WEATHER, BLOCKS, HOSTILE, NEUTRAL, PLAYERS, AMBIENT, VOICE.",
        params = {"soundId: SoundId", "[volume: number]", "[pitch: number]", "[source: string]", "[loop: boolean]"},
        returnType = LuaDocFragments.Types.INTEGER
    )
    long playSound(String soundId,
                   @LuaDefault(LuaDocFragments.Defaults.ONE) double volume,
                   @LuaDefault(LuaDocFragments.Defaults.ONE) double pitch,
                   @LuaDefault("MASTER") String source,
                   @LuaDefault(LuaDocFragments.Defaults.FALSE) boolean loop);

    @LuaDoc(
        description = "Plays a positional world sound with distance attenuation. Returns a handle when "
                    + "loop=true (0 otherwise) which must be passed to StopSound.",
        params = {"soundId: SoundId", LuaDocFragments.Geometry.X_NUMBER,
                  LuaDocFragments.Geometry.Y_NUMBER, LuaDocFragments.Geometry.Z_NUMBER,
                  "[volume: number]", "[pitch: number]", "[source: string]", "[loop: boolean]"},
        returnType = LuaDocFragments.Types.INTEGER
    )
    long playSoundAt(String soundId, double x, double y, double z,
                     @LuaDefault(LuaDocFragments.Defaults.ONE) double volume,
                     @LuaDefault(LuaDocFragments.Defaults.ONE) double pitch,
                     @LuaDefault("NEUTRAL") String source,
                     @LuaDefault(LuaDocFragments.Defaults.FALSE) boolean loop);

    @LuaDoc(
        description = "Stops a looping sound started with PlaySound/PlaySoundAt. Returns false when the "
                    + "handle is already stopped, invalid, or refers to a one-shot sound.",
        params = {"handle: integer"},
        returnType = "boolean"
    )
    boolean stopSound(long handle);

    @LuaDoc(
        description = "Stops every playing instance of one sound id in one category.",
        params = {"soundId: SoundId", "[source: string]"}
    )
    void stopSounds(String soundId, @LuaDefault("MASTER") String source);

    @LuaDoc(
        description = "Stops every sound the game is playing (music, ambience and Lua sounds). "
                    + "Use sparingly; the music manager may start a new track. Returns the number of Lua handles dropped.",
        params = {},
        returnType = LuaDocFragments.Types.INTEGER
    )
    int stopAllSounds();

    @LuaDoc(
        description = "Returns how many looping Lua sounds are still tracked (handles not yet stopped).",
        params = {},
        returnType = LuaDocFragments.Types.INTEGER
    )
    int getActiveSoundCount();

    @LuaDoc(
        description = "Flashes the screen with a specific hex color for a given duration. "
                    + "Accepts '#RRGGBB', '#AARRGGBB' and the same values without the leading '#'.",
        params = {"hexColor: string", "[duration: number]"}
    )
    void flashScreen(String hexColor, @LuaDefault("0.3") double duration);
}
