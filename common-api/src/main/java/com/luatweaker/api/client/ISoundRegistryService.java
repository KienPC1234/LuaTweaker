package com.luatweaker.api.client;

import com.luatweaker.api.annotation.LuaDoc;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Low-level sound-registry introspection service for checking loaded sound events.
 */
@LuaDoc(description = "Client sound-registry introspection primitives.")
public interface ISoundRegistryService {

    @LuaDoc(
        description = "Returns true when soundId exists in the loaded sounds.json registry.",
        params = {"soundId: SoundId"},
        returnType = "boolean"
    )
    boolean hasSound(String soundId);

    @LuaDoc(
        description = "Returns a sorted list of all available sound event ids on the client.",
        params = {},
        returnType = "table"
    )
    @NotNull
    List<String> getAvailableSounds();
}
