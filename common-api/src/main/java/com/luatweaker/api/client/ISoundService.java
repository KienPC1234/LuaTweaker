package com.luatweaker.api.client;

import com.luatweaker.api.annotation.LuaDefault;
import com.luatweaker.api.annotation.LuaDoc;
import com.luatweaker.api.doc.LuaDocFragments;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Low-level client audio service exposing live handle modulation, delayed playback,
 * pause/resume control, category volume mixing, and sound-event introspection.
 */
@LuaDoc(description = "Low-level client audio primitives for live modulation, mixing, and introspection.")
public interface ISoundService {

    String HANDLE_PARAM = "handle: integer";
    String BOOL_RETURN = "boolean";
    String SOURCE_PARAM = "source: string";
    String SOUND_ID_PARAM = "soundId: SoundId";

    @LuaDoc(
        description = "Plays a non-positional (UI) sound after delayTicks client ticks. "
                    + "Returns a handle when loop=true (0 otherwise).",
        params = {SOUND_ID_PARAM, "delayTicks: integer", "[volume: number]", "[pitch: number]",
                  "[source: string]", "[loop: boolean]"},
        returnType = LuaDocFragments.Types.INTEGER
    )
    long playSoundDelayed(String soundId,
                          int delayTicks,
                          @LuaDefault(LuaDocFragments.Defaults.ONE) double volume,
                          @LuaDefault(LuaDocFragments.Defaults.ONE) double pitch,
                          @LuaDefault("MASTER") String source,
                          @LuaDefault("false") boolean loop);

    @LuaDoc(
        description = "Returns true when a tracked looping sound handle is still active.",
        params = {HANDLE_PARAM},
        returnType = BOOL_RETURN
    )
    boolean isSoundPlaying(long handle);

    @LuaDoc(
        description = "Returns a table {id, source, volume, pitch, x, y, z, loop, relative} for a tracked "
                    + "sound handle, or an empty table when invalid or stopped.",
        params = {HANDLE_PARAM},
        returnType = "table"
    )
    @NotNull
    Map<String, Object> getSoundInfo(long handle);

    @LuaDoc(
        description = "Updates the live volume of a tracked looping sound handle (applied on the next audio tick). "
                    + "Returns false when the handle is invalid or stopped.",
        params = {HANDLE_PARAM, "volume: number"},
        returnType = BOOL_RETURN
    )
    boolean updateSoundVolume(long handle, double volume);

    @LuaDoc(
        description = "Updates the live pitch of a tracked looping sound handle (applied on the next audio tick). "
                    + "Returns false when the handle is invalid or stopped.",
        params = {HANDLE_PARAM, "pitch: number"},
        returnType = BOOL_RETURN
    )
    boolean updateSoundPitch(long handle, double pitch);

    @LuaDoc(
        description = "Updates the live 3D world position of a tracked looping sound handle "
                    + "(applied on the next audio tick). Returns false when invalid or non-finite.",
        params = {HANDLE_PARAM, LuaDocFragments.Geometry.X_NUMBER, LuaDocFragments.Geometry.Y_NUMBER,
                  LuaDocFragments.Geometry.Z_NUMBER},
        returnType = BOOL_RETURN
    )
    boolean updateSoundPosition(long handle, double x, double y, double z);

    @LuaDoc(
        description = "Pauses all client audio channels.",
        params = {}
    )
    void pauseAllSounds();

    @LuaDoc(
        description = "Resumes all paused client audio channels.",
        params = {}
    )
    void resumeAllSounds();

    @LuaDoc(
        description = "Returns the Minecraft volume slider value (0.0..1.0) for one sound category.",
        params = {SOURCE_PARAM},
        returnType = "number"
    )
    double getSoundCategoryVolume(String source);

    @LuaDoc(
        description = "Updates the Minecraft volume slider value (0.0..1.0) for one sound category. "
                    + "Returns false when source is blank.",
        params = {SOURCE_PARAM, "volume: number"},
        returnType = BOOL_RETURN
    )
    boolean updateSoundCategoryVolume(String source, double volume);
}
