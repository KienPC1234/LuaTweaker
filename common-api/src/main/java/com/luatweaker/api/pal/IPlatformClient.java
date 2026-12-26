package com.luatweaker.api.pal;

/**
 * Platform hooks that only exist on a client process.
 *
 * <p>Never resolved on a dedicated server: use {@link Platform#getClientOrNull()}.</p>
 */
public interface IPlatformClient extends IPlatformImGui {
    void spawnParticle(String particleId, double x, double y, double z, double vx, double vy, double vz);

    /**
     * Spawns {@code count} particles distributed randomly inside a {@code (dx, dy, dz)} spread
     * box around {@code (x, y, z)} with velocity magnitude scaled by {@code speed}.
     */
    default void spawnParticles(String particleId, double x, double y, double z,
                                int count, double dx, double dy, double dz,
                                double speed, boolean force) {
        int safeCount = Math.max(1, count);
        for (int i = 0; i < safeCount; i++) {
            spawnParticle(particleId, x, y, z, dx * speed, dy * speed, dz * speed);
        }
    }

    /**
     * Spawns a particle configured by an options table (supports dust, dust_color_transition,
     * block, block_marker, falling_dust, item, sculk_charge, shriek, and plain particles).
     */
    default void spawnParticleOptions(String particleId, double x, double y, double z,
                                      double vx, double vy, double vz,
                                      @org.jetbrains.annotations.Nullable com.luatweaker.api.vm.ILuaTable options,
                                      boolean force) {
        spawnParticle(particleId, x, y, z, vx, vy, vz);
    }

    /**
     * Plays a non-positional UI sound.
     *
     * @param source sound category that owns the volume slider (never {@code null})
     * @param loop   keeps the sound running until it is stopped
     * @return a handle for looping sounds, or {@code 0} for one-shot sounds
     */
    long playSound(String soundId, double volume, double pitch, String source, boolean loop);

    /**
     * Plays a positional world sound.
     *
     * @return a handle for looping sounds, or {@code 0} for one-shot sounds
     */
    long playSoundAt(String soundId, double x, double y, double z,
                     double volume, double pitch, String source, boolean loop);

    /** Stops a looping sound by handle. Returns {@code false} for stale handles. */
    boolean stopSound(long handle);

    /** Stops every instance of one sound id inside one category. */
    void stopSounds(String soundId, String source);

    /** Stops every sound the game is currently playing. Returns the number of Lua handles dropped. */
    int stopAllSounds();

    /** Number of looping sounds still tracked by Lua handles. */
    int getActiveSoundCount();

    /** Plays a non-positional UI sound after {@code delayTicks} client ticks. */
    default long playSoundDelayed(String soundId, int delayTicks,
                                  double volume, double pitch, String source, boolean loop) {
        return playSound(soundId, volume, pitch, source, loop);
    }

    /** Returns true when a tracked handle is active and not stopped. */
    default boolean isSoundPlaying(long handle) { return false; }

    /** Returns a snapshot map for a tracked sound handle, or an empty map when unknown. */
    @org.jetbrains.annotations.NotNull
    default java.util.Map<String, Object> getSoundInfo(long handle) { return java.util.Map.of(); }

    /** Updates the live volume of a tracked sound handle. */
    default boolean updateSoundVolume(long handle, double volume) { return false; }

    /** Updates the live pitch of a tracked sound handle. */
    default boolean updateSoundPitch(long handle, double pitch) { return false; }

    /** Updates the live 3D position of a tracked sound handle. */
    default boolean updateSoundPosition(long handle, double x, double y, double z) { return false; }

    /** Pauses all client audio channels. */
    default void pauseAllSounds() {}

    /** Resumes all paused client audio channels. */
    default void resumeAllSounds() {}

    /** Reads the Minecraft volume slider (0.0..1.0) for a sound category. */
    default double getSoundCategoryVolume(String source) { return 0.0; }

    /** Updates the Minecraft volume slider (0.0..1.0) for a sound category. */
    default boolean updateSoundCategoryVolume(String source, double volume) { return false; }

    /** Returns true when {@code soundId} exists in the loaded sounds.json registry. */
    default boolean hasSound(String soundId) { return false; }

    /** Returns a sorted list of all available sound event ids on the client. */
    @org.jetbrains.annotations.NotNull
    default java.util.List<String> getAvailableSounds() { return java.util.List.of(); }

    int getGuiScaledWidth();

    int getGuiScaledHeight();

    default void openScreen(String screenId, String title, @org.jetbrains.annotations.Nullable com.luatweaker.api.vm.ILuaTable screenTable, @org.jetbrains.annotations.Nullable com.luatweaker.api.vm.ILuaEngine engine, boolean pauseGame) {}

    default void closeScreen() {}

    default boolean isScreenOpen() { return false; }

    @org.jetbrains.annotations.Nullable
    default com.luatweaker.api.entity.IPlayer getLocalPlayer() { return null; }

    /**
     * Renderer backend behind this client. The reference implementation reports
     * "opengl" (1.21.1 ships GL only); a Vulkan future overrides this to "vulkan".
     * The default reports "unknown" so thin platforms stay honest.
     */
    default String getRendererBackend() { return "unknown"; }

    /**
     * Loads a vanilla post-chain resource (e.g. "luatweaker:shaders/post/lt_x.json")
     * through {@code GameRenderer#loadEffect}, replacing any active chain.
     * {@code programName} (e.g. "luatweaker:lt_x") identifies the chain's own
     * program so vec uniforms can be written through a mirror EffectInstance.
     * Default: no client rendering here, so nothing to do.
     */
    default void activateShaderPost(String chainLocation, String programName) {}

    /** Closes the active post chain stack, if any. Default: no-op. */
    default void deactivateShaderPost() {}

    /**
     * Appends a post-chain resource to the active stack (or moves it to the end
     * if already present) so multiple passes compose in order. Default: no-op.
     */
    default void pushShaderPost(String chainLocation, String programName) {}

    /**
     * Removes one post-chain resource from the active stack without affecting
     * other active chains. Default: no-op.
     */
    default void removeShaderPost(String chainLocation) {}

    /**
     * Sets one single-float uniform on the active post chain (mirrors the chain
     * API, which only exposes float). Missing uniforms are safe no-ops.
     * Default: no-op.
     */
    default void setShaderFloat(String uniformName, float value) {}

    /**
     * Sets one vec2/vec3/vec4 uniform on the active pass via a mirror
     * EffectInstance sharing the chain's GL program. Length must be 2-4.
     * Default: no-op.
     */
    default void setShaderFloatVec(String uniformName, float... values) {}

    default void handleClientSyncData(String dataJson) {}

    /**
     * Reloads the client resource pack list (textures, models, languages, sounds)
     * on the client thread. Called by {@code /lt reload resources|all} on an
     * integrated server; dedicated servers have no client and skip this.
     * Default: no-op.
     */
    default void reloadResources() {}
}
