package com.luatweaker.common.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.luatweaker.api.entity.IPlayer;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.IPlatformClient;
import com.luatweaker.api.vm.ILuaEngine;
import com.luatweaker.api.vm.ILuaTable;
import com.luatweaker.common.LuaTweakerCommon;
import com.luatweaker.common.client.gui.imgui.ImGuiManager;
import com.luatweaker.common.client.gui.imgui.ImGuiOverlayScreen;
import com.luatweaker.common.entity.EntityDataHolder;
import com.luatweaker.common.entity.MinecraftPlayerWrapper;
import com.luatweaker.common.mixin.AbstractContainerScreenAccessor;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import imgui.ImGui;
import imgui.ImVec2;
import imgui.flag.ImGuiDir;
import imgui.type.ImBoolean;
import imgui.type.ImFloat;
import imgui.type.ImInt;
import imgui.type.ImString;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

public class MinecraftClientPlatform implements IPlatformClient {
    private static final String SYNC_TYPE_NULL = "null";
    private static final String SYNC_TYPE_BOOL = "bool";
    private static final String SYNC_TYPE_NUMBER = "num";
    private static final float MIN_PROGRESS_BAR_EXPLICIT_WIDTH = 0.0f;
    private static final float AUTO_PROGRESS_BAR_WIDTH = -1.0f;
    private static final int MAX_PARTICLE_BATCH = 256;

    private final ClientSoundState soundState = new ClientSoundState();
    private final ClientSoundPlayback soundPlayback = new ClientSoundPlayback(soundState);
    private final ClientSoundModulation soundModulation = new ClientSoundModulation(soundState);
    private final ClientSoundMixer soundMixer = new ClientSoundMixer();

    @Override
    public void spawnParticle(String particleId, double x, double y, double z, double vx, double vy, double vz) {
        spawnParticleOptions(particleId, x, y, z, vx, vy, vz, null, false);
    }

    @Override
    public void spawnParticleOptions(String particleId, double x, double y, double z,
                                     double vx, double vy, double vz,
                                     @Nullable ILuaTable options,
                                     boolean force) {
        if (!isFiniteCoord(x, y, z) || !isFiniteCoord(vx, vy, vz)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "[Particle] ignored non-finite coordinates for '" + particleId + "'");
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        ParticleOptions resolved = ParticleOptionsResolver.resolve(particleId, options);
        if (resolved == null) {
            return;
        }
        mc.execute(() -> {
            if (mc.level != null) {
                mc.level.addParticle(resolved, force, x, y, z, vx, vy, vz);
            }
        });
    }

    @Override
    public void spawnParticles(String particleId, double x, double y, double z,
                               int count, double dx, double dy, double dz,
                               double speed, boolean force) {
        if (!isFiniteCoord(x, y, z) || !isFiniteCoord(dx, dy, dz) || !Double.isFinite(speed)) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM, "[Particle] ignored non-finite batch parameters for '" + particleId + "'");
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        ParticleOptions resolved = ParticleOptionsResolver.resolve(particleId, null);
        if (resolved == null) {
            return;
        }
        int safeCount = Math.max(1, Math.min(MAX_PARTICLE_BATCH, count));
        if (count > MAX_PARTICLE_BATCH) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[Particle] clamped particle batch count from " + count + " to " + MAX_PARTICLE_BATCH);
        }
        mc.execute(() -> {
            if (mc.level == null) {
                return;
            }
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            for (int i = 0; i < safeCount; i++) {
                double ox = x + (rng.nextGaussian() * dx);
                double oy = y + (rng.nextGaussian() * dy);
                double oz = z + (rng.nextGaussian() * dz);
                double vx = rng.nextGaussian() * speed;
                double vy = rng.nextGaussian() * speed;
                double vz = rng.nextGaussian() * speed;
                mc.level.addParticle(resolved, force, ox, oy, oz, vx, vy, vz);
            }
        });
    }

    private static boolean isFiniteCoord(double a, double b, double c) {
        return Double.isFinite(a) && Double.isFinite(b) && Double.isFinite(c);
    }

    @Override
    public long playSound(String soundId, double volume, double pitch, String source, boolean loop) {
        return soundPlayback.playSound(soundId, volume, pitch, source, loop);
    }

    @Override
    public long playSoundAt(String soundId, double x, double y, double z,
                            double volume, double pitch, String source, boolean loop) {
        return soundPlayback.playSoundAt(soundId, x, y, z, volume, pitch, source, loop);
    }

    @Override
    public long playSoundDelayed(String soundId, int delayTicks,
                                 double volume, double pitch, String source, boolean loop) {
        return soundPlayback.playSoundDelayed(soundId, delayTicks, volume, pitch, source, loop);
    }

    @Override
    public boolean stopSound(long handle) {
        return soundPlayback.stopSound(handle);
    }

    @Override
    public void stopSounds(String soundId, String source) {
        soundPlayback.stopSounds(soundId, source);
    }

    @Override
    public int stopAllSounds() {
        return soundPlayback.stopAllSounds();
    }

    @Override
    public int getActiveSoundCount() {
        return soundPlayback.getActiveSoundCount();
    }

    @Override
    public boolean isSoundPlaying(long handle) {
        return soundModulation.isSoundPlaying(handle);
    }

    @Override
    @NotNull
    public Map<String, Object> getSoundInfo(long handle) {
        return soundModulation.getSoundInfo(handle);
    }

    @Override
    public boolean updateSoundVolume(long handle, double volume) {
        return soundModulation.updateSoundVolume(handle, volume);
    }

    @Override
    public boolean updateSoundPitch(long handle, double pitch) {
        return soundModulation.updateSoundPitch(handle, pitch);
    }

    @Override
    public boolean updateSoundPosition(long handle, double x, double y, double z) {
        return soundModulation.updateSoundPosition(handle, x, y, z);
    }

    @Override
    public void pauseAllSounds() {
        soundMixer.pauseAllSounds();
    }

    @Override
    public void resumeAllSounds() {
        soundMixer.resumeAllSounds();
    }

    @Override
    public double getSoundCategoryVolume(String source) {
        return soundMixer.getSoundCategoryVolume(source);
    }

    @Override
    public boolean updateSoundCategoryVolume(String source, double volume) {
        return soundMixer.updateSoundCategoryVolume(source, volume);
    }

    @Override
    public boolean hasSound(String soundId) {
        return soundMixer.hasSound(soundId);
    }

    @Override
    @NotNull
    public List<String> getAvailableSounds() {
        return soundMixer.getAvailableSounds();
    }

    @Override
    public int getGuiScaledWidth() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    @Override
    public int getGuiScaledHeight() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    @Override
    public void openScreen(String screenId, String title,
                           @Nullable ILuaTable screenTable,
                           @Nullable ILuaEngine engine,
                           boolean pauseGame) {
        Minecraft.getInstance().tell(() -> {
            Component titleComp = Component.literal(title != null ? title : "");
            Minecraft.getInstance().setScreen(new LuaCanvasScreen(screenId, titleComp, engine, screenTable, pauseGame));
        });
    }

    @Override
    public void closeScreen() {
        Minecraft.getInstance().tell(() -> {
            if (Minecraft.getInstance().screen instanceof LuaCanvasScreen) {
                Minecraft.getInstance().setScreen(null);
            }
        });
    }

    @Override
    public boolean isScreenOpen() {
        return Minecraft.getInstance().screen instanceof LuaCanvasScreen;
    }

    @Override
    @Nullable
    public IPlayer getLocalPlayer() {
        if (Minecraft.getInstance().player != null) {
            return new MinecraftPlayerWrapper(Minecraft.getInstance().player);
        }
        return null;
    }

    private final ShaderPostChainController shaderController = new ShaderPostChainController();

    @Override
    public String getRendererBackend() {
        // 1.21.1 ships an OpenGL renderer only; a Vulkan future overrides this.
        return Minecraft.getInstance().getWindow() != null ? "opengl" : "unknown";
    }

    @Override
    public void activateShaderPost(String chainLocation, String programName) {
        Objects.requireNonNull(programName);
        shaderController.activate(chainLocation);
    }

    @Override
    public void deactivateShaderPost() {
        shaderController.deactivate();
    }

    @Override
    public void pushShaderPost(String chainLocation, String programName) {
        Objects.requireNonNull(programName);
        shaderController.push(chainLocation);
    }

    @Override
    public void removeShaderPost(String chainLocation) {
        shaderController.remove(chainLocation);
    }

    @Override
    public void setShaderFloat(String uniformName, float value) {
        shaderController.setFloat(uniformName, value);
    }

    @Override
    public void setShaderFloatVec(String uniformName, float[] values) {
        shaderController.setFloatVec(uniformName, values);
    }

    public void updateShaderGlobals() {
        shaderController.processActiveChain(0.0f);
    }

    public void processShaderPostChain(float partialTick) {
        shaderController.processActiveChain(partialTick);
    }

    public void prepareShaderPostChain(@NotNull PostChain chain) {
        shaderController.prepareChain(chain);
    }

    @Override
    public void handleClientSyncData(String dataJson) {
        if (!hasSyncTarget(dataJson)) {
            return;
        }
        try {
            JsonObject obj = JsonParser.parseString(dataJson).getAsJsonObject();
            if (!hasSyncFields(obj)) {
                LuaTweakerLog.get().warn(LogStage.SYSTEM,
                        "Ignoring malformed client sync payload (missing key/val/type): " + dataJson);
                return;
            }
            applySyncedValue(((EntityDataHolder) Minecraft.getInstance().player).getPersistentData(),
                    obj.get("key").getAsString(),
                    obj.get("val").getAsString(),
                    obj.get("type").getAsString());
        } catch (JsonParseException | IllegalStateException | NumberFormatException
                 | UnsupportedOperationException e) {
            LuaTweakerLog.get().error(LogStage.SYSTEM,
                    "Failed to apply synced data (" + dataJson + "): " + e.getMessage());
        }
    }

    private static boolean hasSyncTarget(@Nullable String dataJson) {
        return Minecraft.getInstance().player != null && dataJson != null && !dataJson.isBlank();
    }

    private static boolean hasSyncFields(@NotNull JsonObject obj) {
        return obj.has("key") && obj.has("val") && obj.has("type");
    }

    /** Writes one synced key into the player's persistent data, honouring the wire type tag. */
    private static void applySyncedValue(@NotNull CompoundTag tag,
                                         @NotNull String key,
                                         @NotNull String value,
                                         @NotNull String type) {
        if (SYNC_TYPE_NULL.equals(type) || SYNC_TYPE_NULL.equals(value)) {
            tag.remove(key);
            return;
        }
        if (SYNC_TYPE_BOOL.equals(type)) {
            tag.putBoolean(key, Boolean.parseBoolean(value));
            return;
        }
        if (SYNC_TYPE_NUMBER.equals(type)) {
            tag.putDouble(key, Double.parseDouble(value));
            return;
        }
        tag.putString(key, value);
    }

    // ==== IMGUI BRIDGE (render thread only) ====
    //
    // Frame lifecycle is engine-owned: the render listener opens the frame,
    // fires ImGui.OnFrame synchronously, then closes it. Widgets called
    // anywhere else throw a Lua-readable error naming the signal.
    // Item icons are recorded during the frame and drawn with the vanilla
    // item renderer right after the ImGui pass (flushImGuiItems), because
    // ImGui has no access to Minecraft's sprite atlas.

    private boolean imguiFrameOpen;
    private int imguiWindowDepth;
    private int imguiChildDepth;
    private int imguiTreeDepth;
    private int imguiTableDepth;
    private int imguiTabBarDepth;
    private int imguiTabItemDepth;
    private int imguiMenuDepth;
    private int imguiPopupDepth;
    private int imguiDisabledDepth;
    private int imguiTooltipDepth;
    private int imguiComboDepth;
    private int imguiItemWidthDepth;
    private int imguiDragSourceDepth;
    private int imguiDragTargetDepth;
    private int imguiIdDepth;
    private int imguiGroupDepth;
    private int imguiStyleVarDepth;
    private int imguiClipRectDepth;
    private boolean imguiFrameHadWindow;
    private boolean imguiLastWantCaptureMouse;
    private boolean imguiLastWantCaptureKeyboard;
    private boolean imguiLastWantTextInput;
    private final List<PendingImGuiItem> pendingImGuiItems = new ArrayList<>();
    private final Set<String> warnedUnknownImGuiItems = new HashSet<>();

    private record PendingImGuiItem(String itemId, int x, int y, int sizePx, int count) {}

    /**
     * Render-thread scratch buffers. Every widget runs synchronously inside
     * the frame on the render thread (the input hook never calls widgets), so
     * reusing these instead of allocating per widget per frame is safe and
     * keeps the hottest path allocation-free. Values are copied out before
     * each method returns, so sequential (even nested) Lua calls cannot alias.
     */
    private final float[] imguiScratchF = new float[4];
    private final int[] imguiScratchI = new int[1];
    private final ImInt imguiScratchImInt = new ImInt();
    private final ImFloat imguiScratchImFloat = new ImFloat();

    /**
     * Parsed flag/color caches. Flag strings are re-parsed once per window per
     * frame otherwise (split + switch on the hot path); the mapping is a pure
     * function of the string, so a bounded LRU is exact. Render thread only.
     */
    private final Map<String, Integer> imguiWindowFlagCache = boundedImGuiCache();
    private final Map<String, Integer> imguiTableFlagCache = boundedImGuiCache();
    private final Map<String, Integer> imguiTableColumnFlagCache = boundedImGuiCache();
    private final Map<String, Integer> imguiInputFlagCache = boundedImGuiCache();
    private final Map<String, Integer> imguiColorCache = boundedImGuiCache();
    private final Map<String, Integer> imguiStyleVarFloatCache = boundedImGuiCache();
    private final Map<String, Integer> imguiStyleVarVec2Cache = boundedImGuiCache();

    private static Map<String, Integer> boundedImGuiCache() {
        return new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
                return size() > 256;
            }
        };
    }

    /** Bounded pure-function cache: render thread only, no locking needed. */
    private static int cachedFlags(Map<String, Integer> cache, String key,
                                   Function<String, Integer> parse) {
        String normalized = key == null ? "" : key;
        Integer hit = cache.get(normalized);
        if (hit != null) {
            return hit;
        }
        int bits = parse.apply(normalized);
        cache.put(normalized, bits);
        return bits;
    }

    private void requireImGuiFrame(String widget) {
        if (!imguiFrameOpen) {
            throw new IllegalStateException(
                    "[ImGui] " + widget + " must be called inside ImGui.OnFrame"
                    + " (connect with ImGui.OnFrame:Connect(function() ... end)).");
        }
    }

    @Override
    public void imguiBeginFrame() {
        if (Minecraft.getInstance().getWindow() == null) {
            return;
        }
        long handle = Minecraft.getInstance().getWindow().getWindow();
        ImGuiManager.ensureInitialized(handle);
        if (!ImGuiManager.isInitialized()) {
            // Native library failed to load: never open a frame or touch ImGui natives.
            imguiFrameOpen = false;
            return;
        }
        Window window = Minecraft.getInstance().getWindow();
        int screenW = window.getScreenWidth();
        int screenH = window.getScreenHeight();
        float scaleX = screenW > 0 ? (float) window.getWidth() / screenW : 1.0f;
        float scaleY = screenH > 0 ? (float) window.getHeight() / screenH : 1.0f;
        double mouseX = Minecraft.getInstance().mouseHandler != null ? Minecraft.getInstance().mouseHandler.xpos() : -1;
        double mouseY = Minecraft.getInstance().mouseHandler != null ? Minecraft.getInstance().mouseHandler.ypos() : -1;
        ImGuiManager.startFrame(screenW, screenH, scaleX, scaleY, mouseX, mouseY);
        imguiFrameOpen = true;
        imguiFrameHadWindow = false;
        pendingImGuiItems.clear();
    }


    /**
     * Best-effort unwind of one leaked ImGui stack left open by Lua code.
     *
     * <p>WHY BROAD: {@code ImGui.endX()} calls into native ImGui state that a Lua
     * script may have corrupted (unbalanced Begin/End); they fail with unchecked
     * exceptions only. Letting one propagate would abort frame cleanup and leak
     * every remaining stack, so the failure is logged (or deliberately silenced
     * for stacks whose warning would be noise) and unwinding stops. This is the
     * single choke point for these firewalls instead of a scattered
     * {@code catch (RuntimeException)} per stack.
     */
    private void drainImGuiStack(BooleanSupplier remaining, Runnable decrement,
            Runnable endCall, String stackName, boolean warn) {
        while (remaining.getAsBoolean()) {
            decrement.run();
            boolean closed = ImGuiNativeGuard.run(endCall, failure -> {
                if (warn) {
                    LuaTweakerLog.get().warn(LogStage.SYSTEM,
                            "[ImGui] auto-closing " + stackName + " failed: " + failure.getMessage());
                }
            });
            if (!closed) {
                break;
            }
        }
    }

    @Override
    public void imguiEndFrame() {
        if (!imguiFrameOpen) {
            return;
        }
        int leakedWindows = imguiWindowDepth;
        int leakedChildren = imguiChildDepth;
        int leakedTables = imguiTableDepth;
        int leakedTabBars = imguiTabBarDepth;
        int leakedMenus = imguiMenuDepth + imguiTreeDepth + imguiTabItemDepth;
        int leakedPopups = imguiPopupDepth + imguiComboDepth;
        drainImGuiStack(() -> imguiChildDepth > 0, () -> imguiChildDepth--, ImGui::endChild,
                "a child region", true);
        drainImGuiStack(() -> imguiWindowDepth > 0, () -> imguiWindowDepth--, ImGui::end,
                "a window", true);
        // Innermost-first would be ideal; in practice a leaked frame is already
        // broken Lua, so close the remaining stacks best-effort and warn once.
        drainImGuiStack(() -> imguiTableDepth > 0, () -> imguiTableDepth--, ImGui::endTable,
                "a table", true);
        drainImGuiStack(() -> imguiTabItemDepth > 0, () -> imguiTabItemDepth--, ImGui::endTabItem,
                "a tab item", false);
        drainImGuiStack(() -> imguiTabBarDepth > 0, () -> imguiTabBarDepth--, ImGui::endTabBar,
                "a tab bar", true);
        drainImGuiStack(() -> imguiMenuDepth > 0, () -> imguiMenuDepth--, ImGui::endMenu,
                "a menu", false);
        drainImGuiStack(() -> imguiTreeDepth > 0, () -> imguiTreeDepth--, ImGui::treePop,
                "a tree node", false);
        drainImGuiStack(() -> imguiPopupDepth > 0, () -> imguiPopupDepth--, ImGui::endPopup,
                "a popup", false);
        drainImGuiStack(() -> imguiComboDepth > 0, () -> imguiComboDepth--, ImGui::endCombo,
                "a combo", false);
        drainImGuiStack(() -> imguiTooltipDepth > 0, () -> imguiTooltipDepth--, ImGui::endTooltip,
                "a tooltip", false);
        drainImGuiStack(() -> imguiDisabledDepth > 0, () -> imguiDisabledDepth--, ImGui::endDisabled,
                "a disabled scope", false);
        drainImGuiStack(() -> imguiItemWidthDepth > 0, () -> imguiItemWidthDepth--, ImGui::popItemWidth,
                "an item width", false);
        drainImGuiStack(() -> imguiDragSourceDepth > 0, () -> imguiDragSourceDepth--, ImGui::endDragDropSource,
                "a drag source", false);
        drainImGuiStack(() -> imguiDragTargetDepth > 0, () -> imguiDragTargetDepth--, ImGui::endDragDropTarget,
                "a drag target", false);
        drainImGuiStack(() -> imguiClipRectDepth > 0, () -> imguiClipRectDepth--,
                () -> ImGui.getWindowDrawList().popClipRect(), "a clip rect", false);
        drainImGuiStack(() -> imguiStyleVarDepth > 0, () -> imguiStyleVarDepth--,
                () -> ImGui.popStyleVar(1), "a style var", false);
        drainImGuiStack(() -> imguiGroupDepth > 0, () -> imguiGroupDepth--, ImGui::endGroup,
                "a group", false);
        drainImGuiStack(() -> imguiIdDepth > 0, () -> imguiIdDepth--, ImGui::popID,
                "an id scope", false);
        // Counters never go negative, so "any leaked" is just a non-zero sum of
        // the pre-drain snapshots and the stacks that only drain (never open).
        int leakedTotal = leakedWindows + leakedChildren + leakedTables + leakedTabBars
                + leakedMenus + leakedPopups + imguiDisabledDepth + imguiTooltipDepth
                + imguiItemWidthDepth + imguiDragSourceDepth + imguiDragTargetDepth
                + imguiClipRectDepth + imguiStyleVarDepth + imguiGroupDepth + imguiIdDepth;
        if (leakedTotal > 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] unbalanced Begin/End detected (" + leakedWindows + " window(s), "
                            + leakedChildren + " child region(s), " + leakedTables + " table(s), "
                            + leakedTabBars + " tab bar(s), " + leakedMenus + " menu/tree/tab item(s), "
                            + leakedPopups + " popup/combo(s), " + imguiDisabledDepth + " disabled scope(s), "
                            + imguiTooltipDepth + " tooltip(s), " + imguiItemWidthDepth + " item width(s), "
                            + imguiDragSourceDepth + " drag source(s), " + imguiDragTargetDepth
                            + " drag target(s) left open); the frame auto-closed the leftovers."
                            + " Pair every Begin with End (and BeginChild with EndChild, etc.).");
        }
        imguiFrameOpen = false;
        updateImGuiCaptureState(imguiFrameHadWindow);
        ImGuiManager.endFrame();
    }

    /** Latches ImGui's capture flags after a frame owned by any host screen. */
    public void updateImGuiCaptureState(boolean hadWindow) {
        imguiLastWantCaptureMouse = ImGui.getIO().getWantCaptureMouse() && hadWindow;
        imguiLastWantCaptureKeyboard = ImGui.getIO().getWantCaptureKeyboard() && hadWindow;
        imguiLastWantTextInput = ImGui.getIO().getWantTextInput() && hadWindow;
    }

    /**
     * Redraws the carried menu stack above the ImGui pass so the vanilla cursor
     * item stays visible when an ImGui panel overlaps it. Coordinates match
     * {@link net.minecraft.client.gui.screens.inventory.AbstractContainerScreen#render}.
     */
    public void drawCarriedItemOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
        if (graphics == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.player.containerMenu == null) {
            return;
        }
        ItemStack carried = mc.player.containerMenu.getCarried();
        if (carried.isEmpty()) {
            return;
        }
        int x = mouseX - 8;
        int y = mouseY - 8;
        RenderSystem.disableDepthTest();
        try {
            graphics.pose().pushPose();
            graphics.pose().translate(0.0f, 0.0f, 232.0f);
            graphics.renderItem(carried, x, y);
            graphics.renderItemDecorations(mc.font, carried, x, y);
            graphics.pose().popPose();
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    /**
     * Draws item icons recorded by {@link #imguiItemIcon} during the frame.
     * Converts ImGui display coordinates ({@code screenWidth} x {@code screenHeight})
     * into Minecraft GUI-scaled coordinates and scales the icon matrix to match
     * {@code pending.sizePx()}.
     */
    public void flushImGuiItems(GuiGraphics graphics) {
        if (pendingImGuiItems.isEmpty() || graphics == null) {
            return;
        }
        Window window = Minecraft.getInstance().getWindow();
        float scaleX = window != null
                ? (float) window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth()) : 1.0f;
        float scaleY = window != null
                ? (float) window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight()) : 1.0f;
        for (PendingImGuiItem pending : pendingImGuiItems) {
            ResourceLocation location = ResourceLocation.tryParse(pending.itemId());
            Item item = location == null
                    ? null : BuiltInRegistries.ITEM.get(location);
            if (item == null || item == Items.AIR) {
                if (warnedUnknownImGuiItems.add(pending.itemId())) {
                    LuaTweakerLog.get().debug(LogStage.SYSTEM,
                            "[ImGui] ItemIcon skipped: unknown item '" + pending.itemId() + "'");
                }
                continue;
            }
            renderImGuiItem(graphics, pending, item, scaleX, scaleY);
        }
        pendingImGuiItems.clear();
    }

    private void renderImGuiItem(GuiGraphics graphics, PendingImGuiItem pending,
                                 Item item, float scaleX, float scaleY) {
        ItemStack stack =
                new ItemStack(item, pending.count());
        float guiX = pending.x() * scaleX;
        float guiY = pending.y() * scaleY;
        float basePx = pending.sizePx() > 0 ? (float) pending.sizePx() : 16.0f;
        float itemScale = basePx * scaleX / 16.0f;
        graphics.pose().pushPose();
        graphics.pose().translate(guiX, guiY, 0.0f);
        graphics.pose().scale(itemScale, itemScale, 1.0f);
        graphics.renderItem(stack, 0, 0);
        graphics.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0);
        graphics.pose().popPose();
    }

    /** Latched at endFrame: safe to consult from input-event threads. */
    public boolean imguiWantsMouseForGame() {
        return imguiLastWantCaptureMouse;
    }

    /** Latched at endFrame: safe to consult from input-event threads. */
    public boolean imguiWantsKeyboardForGame() {
        return imguiLastWantCaptureKeyboard;
    }

    /** Latched at endFrame: true only while the user is typing in a field. */
    public boolean imguiWantsTextInput() {
        return imguiLastWantTextInput;
    }

    @Override
    public boolean imguiIsFrameOpen() {
        return imguiFrameOpen;
    }

    @Override
    public boolean imguiBegin(String title, boolean open, String windowFlagsCsv) {
        requireImGuiFrame("Begin");
        ImBoolean openState = new ImBoolean(open);
        ImGui.begin(title, openState, cachedFlags(imguiWindowFlagCache, windowFlagsCsv, MinecraftClientPlatform::parseImGuiWindowFlags));
        imguiWindowDepth++;
        imguiFrameHadWindow = true;
        return openState.get();
    }

    @Override
    public void imguiEnd() {
        requireImGuiFrame("End");
        if (imguiWindowDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] End() with no open window; call ignored (pair every Begin with End).");
            return;
        }
        imguiWindowDepth--;
        ImGui.end();
    }

    @Override
    public boolean imguiBeginChild(String id, float width, float height) {
        requireImGuiFrame("BeginChild");
        boolean open = ImGui.beginChild(id, width, height);
        imguiChildDepth++;
        return open;
    }

    @Override
    public void imguiEndChild() {
        requireImGuiFrame("EndChild");
        if (imguiChildDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] EndChild() with no open child; call ignored.");
            return;
        }
        imguiChildDepth--;
        ImGui.endChild();
    }

    @Override
    public void imguiSetNextWindowSize(float width, float height) {
        requireImGuiFrame("SetNextWindowSize");
        ImGui.setNextWindowSize(width, height);
    }

    @Override
    public void imguiSetNextWindowPos(float x, float y) {
        requireImGuiFrame("SetNextWindowPos");
        ImGui.setNextWindowPos(x, y);
    }

    @Override
    public void imguiSameLine() {
        requireImGuiFrame("SameLine");
        ImGui.sameLine();
    }

    @Override
    public void imguiNewLine() {
        requireImGuiFrame("NewLine");
        ImGui.newLine();
    }

    @Override
    public void imguiSpacing() {
        requireImGuiFrame("Spacing");
        ImGui.spacing();
    }

    @Override
    public void imguiSeparator() {
        requireImGuiFrame("Separator");
        ImGui.separator();
    }

    @Override
    public void imguiIndent() {
        requireImGuiFrame("Indent");
        ImGui.indent();
    }

    @Override
    public void imguiUnindent() {
        requireImGuiFrame("Unindent");
        ImGui.unindent();
    }

    @Override
    public void imguiSetCursorPosX(float x) {
        requireImGuiFrame("SetCursorPosX");
        ImGui.setCursorPosX(x);
    }

    @Override
    public void imguiText(String message) {
        requireImGuiFrame("Text");
        ImGui.text(message);
    }

    @Override
    public void imguiBulletText(String message) {
        requireImGuiFrame("BulletText");
        ImGui.bulletText(message);
    }

    @Override
    public boolean imguiButton(String label) {
        requireImGuiFrame("Button");
        return ImGui.button(label);
    }

    @Override
    public boolean imguiSmallButton(String label) {
        requireImGuiFrame("SmallButton");
        return ImGui.smallButton(label);
    }

    @Override
    public boolean imguiCheckbox(String label, boolean checked) {
        requireImGuiFrame("Checkbox");
        // Explicit wrapper (not the boolean overload): the returned value is
        // the new state by contract of the canonical overload.
        ImBoolean state = new ImBoolean(checked);
        ImGui.checkbox(label, state);
        return state.get();
    }

    @Override
    public boolean imguiRadioButton(String label, boolean active) {
        requireImGuiFrame("RadioButton");
        return ImGui.radioButton(label, active);
    }

    @Override
    public double imguiSliderFloat(String label, double value, double min, double max) {
        requireImGuiFrame("SliderFloat");
        imguiScratchF[0] = (float) value;
        ImGui.sliderFloat(label, imguiScratchF, (float) min, (float) max);
        return imguiScratchF[0];
    }

    @Override
    public int imguiSliderInt(String label, int value, int min, int max) {
        requireImGuiFrame("SliderInt");
        imguiScratchI[0] = value;
        ImGui.sliderInt(label, imguiScratchI, min, max);
        return imguiScratchI[0];
    }

    @Override
    public double imguiDragFloat(String label, double value, double speed, double min, double max) {
        requireImGuiFrame("DragFloat");
        imguiScratchF[0] = (float) value;
        ImGui.dragFloat(label, imguiScratchF, (float) speed, (float) min, (float) max);
        return imguiScratchF[0];
    }

    @Override
    public int imguiDragInt(String label, int value, double speed, int min, int max) {
        requireImGuiFrame("DragInt");
        imguiScratchI[0] = value;
        ImGui.dragInt(label, imguiScratchI, (float) speed, min, max);
        return imguiScratchI[0];
    }

    @Override
    public String imguiInputText(String label, String current, boolean multiline) {
        requireImGuiFrame(multiline ? "InputTextMultiline" : "InputText");
        String seed = current == null ? "" : current;
        ImString buffer = new ImString(seed, Math.max(seed.length() + 128, 256));
        if (multiline) {
            ImGui.inputTextMultiline(label, buffer);
        } else {
            ImGui.inputText(label, buffer);
        }
        return buffer.get();
    }

    @Override
    public int imguiInputInt(String label, int value) {
        requireImGuiFrame("InputInt");
        imguiScratchImInt.set(value);
        ImGui.inputInt(label, imguiScratchImInt);
        return imguiScratchImInt.get();
    }

    @Override
    public double imguiInputFloat(String label, double value) {
        requireImGuiFrame("InputFloat");
        imguiScratchImFloat.set((float) value);
        ImGui.inputFloat(label, imguiScratchImFloat);
        return imguiScratchImFloat.get();
    }

    @Override
    public int imguiCombo(String label, int currentOneBased, String[] items) {
        requireImGuiFrame("Combo");
        imguiScratchImInt.set(currentOneBased - 1);
        ImGui.combo(label, imguiScratchImInt, items);
        int clamped = Math.min(Math.max(imguiScratchImInt.get(), 0), items.length - 1);
        return clamped + 1;
    }

    @Override
    public List<Double> imguiColorEdit(String label, double r, double g, double b, double a) {
        requireImGuiFrame("ColorEdit");
        float[] v = { (float) r, (float) g, (float) b, (float) a };
        ImGui.colorEdit4(label, v);
        return List.of((double) v[0], (double) v[1], (double) v[2], (double) v[3]);
    }

    @Override
    public void imguiProgressBar(double fraction, String label) {
        imguiProgressBar(fraction, label, 0.0, 0.0);
    }

    @Override
    public void imguiProgressBar(double fraction, String label, double width, double height) {
        requireImGuiFrame("ProgressBar");
        float w = (float) width;
        float h = (float) height;
        if (w <= MIN_PROGRESS_BAR_EXPLICIT_WIDTH) {
            w = AUTO_PROGRESS_BAR_WIDTH;
        }
        String overlay = label == null ? "" : label;
        ImGui.progressBar((float) fraction, w, h, overlay);
    }

    @Override
    public boolean imguiCollapsingHeader(String label) {
        requireImGuiFrame("CollapsingHeader");
        return ImGui.collapsingHeader(label);
    }

    @Override
    public boolean imguiTreeNode(String label) {
        requireImGuiFrame("TreeNode");
        // Dear ImGui pushes the tree stack ONLY when this returns true, so the
        // depth counter follows the result — TreePop on a closed node is a
        // no-op instead of a stack underflow.
        boolean open = ImGui.treeNode(label);
        if (open) {
            imguiTreeDepth++;
        }
        return open;
    }

    @Override
    public void imguiTreePop() {
        requireImGuiFrame("TreePop");
        if (imguiTreeDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] TreePop() with no open TreeNode; call ignored"
                    + " (call TreePop only inside 'if TreeNode then ... end').");
            return;
        }
        imguiTreeDepth--;
        ImGui.treePop();
    }

    @Override
    public boolean imguiSelectable(String label, boolean selected) {
        requireImGuiFrame("Selectable");
        return ImGui.selectable(label, selected);
    }

    @Override
    public boolean imguiIsItemHovered() {
        requireImGuiFrame("IsItemHovered");
        return ImGui.isItemHovered();
    }

    @Override
    public boolean imguiIsItemClicked() {
        requireImGuiFrame("IsItemClicked");
        return ImGui.isItemClicked();
    }

    @Override
    public boolean imguiIsWindowHovered() {
        requireImGuiFrame("IsWindowHovered");
        return ImGui.isWindowHovered();
    }

    @Override
    public boolean imguiWantCaptureMouse() {
        return imguiFrameOpen && ImGui.getIO().getWantCaptureMouse();
    }

    @Override
    public boolean imguiWantCaptureKeyboard() {
        return imguiFrameOpen && ImGui.getIO().getWantCaptureKeyboard();
    }

    @Override
    public void imguiPushStyleColor(String colorName, int argb) {
        requireImGuiFrame("PushStyleColor");
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >>> 16) & 0xFF) / 255.0f;
        float g = ((argb >>> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        ImGui.pushStyleColor(cachedFlags(imguiColorCache, colorName, MinecraftClientPlatform::parseImGuiColor), r, g, b, a);
    }

    @Override
    public void imguiPopStyleColor(int count) {
        requireImGuiFrame("PopStyleColor");
        ImGui.popStyleColor(count);
    }

    @Override
    public boolean imguiItemIcon(String itemId, int sizePx, int count) {
        requireImGuiFrame("ItemIcon");
        int slotIndex = pendingImGuiItems.size();
        ImGui.pushID(slotIndex);
        boolean clicked;
        ImVec2 min;
        try {
            clicked = ImGui.invisibleButton("##lt_item_" + itemId + "_" + sizePx, sizePx, sizePx);
            min = ImGui.getItemRectMin();
        } finally {
            ImGui.popID();
        }
        pendingImGuiItems.add(new PendingImGuiItem(itemId, (int) min.x, (int) min.y, sizePx, count));
        return clicked;
    }

    @Override
    public void imguiDrawItemIcon(String itemId, float x, float y, int sizePx, int count) {
        requireImGuiFrame("DrawItemIcon");
        pendingImGuiItems.add(new PendingImGuiItem(itemId == null ? "" : itemId, (int) x, (int) y,
                Math.max(sizePx, 8), Math.max(count, 1)));
    }

    @Override
    public boolean imguiShowDemoWindow(boolean open) {
        requireImGuiFrame("ShowDemoWindow");
        ImBoolean state = new ImBoolean(open);
        ImGui.showDemoWindow(state);
        return state.get();
    }

    @Override
    public String imguiGetVersion() {
        return ImGui.getVersion();
    }

    @Override
    public boolean imguiBeginTable(String id, int columns, String flagsCsv) {
        requireImGuiFrame("BeginTable");
        boolean open = ImGui.beginTable(id, columns, cachedFlags(imguiTableFlagCache, flagsCsv, MinecraftClientPlatform::parseImGuiTableFlags));
        imguiTableDepth++;
        imguiFrameHadWindow = true;
        return open;
    }

    @Override
    public void imguiEndTable() {
        requireImGuiFrame("EndTable");
        if (imguiTableDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] EndTable() with no open table; call ignored.");
            return;
        }
        imguiTableDepth--;
        ImGui.endTable();
    }

    @Override
    public void imguiTableNextRow() {
        requireImGuiFrame("TableNextRow");
        ImGui.tableNextRow();
    }

    @Override
    public boolean imguiTableNextColumn() {
        requireImGuiFrame("TableNextColumn");
        return ImGui.tableNextColumn();
    }

    @Override
    public void imguiTableSetupColumn(String name, float width, String flagsCsv) {
        requireImGuiFrame("TableSetupColumn");
        ImGui.tableSetupColumn(name,
                cachedFlags(imguiTableColumnFlagCache, flagsCsv, MinecraftClientPlatform::parseImGuiTableColumnFlags),
                width);
    }

    @Override
    public void imguiTableHeadersRow() {
        requireImGuiFrame("TableHeadersRow");
        ImGui.tableHeadersRow();
    }

    @Override
    public boolean imguiBeginTabBar(String id) {
        requireImGuiFrame("BeginTabBar");
        boolean open = ImGui.beginTabBar(id);
        imguiTabBarDepth++;
        return open;
    }

    @Override
    public void imguiEndTabBar() {
        requireImGuiFrame("EndTabBar");
        if (imguiTabBarDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] EndTabBar() with no open tab bar; call ignored.");
            return;
        }
        imguiTabBarDepth--;
        ImGui.endTabBar();
    }

    @Override
    public boolean imguiBeginTabItem(String label) {
        requireImGuiFrame("BeginTabItem");
        // Like TreeNode: the stack pushes ONLY on true, so EndTabItem runs
        // only for selected tabs instead of underflowing.
        boolean selected = ImGui.beginTabItem(label);
        if (selected) {
            imguiTabItemDepth++;
        }
        return selected;
    }

    @Override
    public void imguiEndTabItem() {
        requireImGuiFrame("EndTabItem");
        if (imguiTabItemDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] EndTabItem() with no selected tab; call ignored"
                    + " (call EndTabItem only inside 'if BeginTabItem then ... end').");
            return;
        }
        imguiTabItemDepth--;
        ImGui.endTabItem();
    }

    @Override
    public boolean imguiBeginMenuBar() {
        requireImGuiFrame("BeginMenuBar");
        return ImGui.beginMenuBar();
    }

    @Override
    public void imguiEndMenuBar() {
        requireImGuiFrame("EndMenuBar");
        ImGui.endMenuBar();
    }

    @Override
    public boolean imguiBeginMenu(String label) {
        requireImGuiFrame("BeginMenu");
        // Pushes ONLY on true, mirroring TreeNode/TabItem guards.
        boolean open = ImGui.beginMenu(label);
        if (open) {
            imguiMenuDepth++;
        }
        return open;
    }

    @Override
    public void imguiEndMenu() {
        requireImGuiFrame("EndMenu");
        if (imguiMenuDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] EndMenu() with no open menu; call ignored"
                    + " (call EndMenu only inside 'if BeginMenu then ... end').");
            return;
        }
        imguiMenuDepth--;
        ImGui.endMenu();
    }

    @Override
    public boolean imguiMenuItem(String label, String shortcut, boolean selected, boolean enabled) {
        requireImGuiFrame("MenuItem");
        return ImGui.menuItem(label, shortcut, selected, enabled);
    }

    @Override
    public int imguiListBox(String label, int currentOneBased, String[] items) {
        requireImGuiFrame("ListBox");
        imguiScratchImInt.set(currentOneBased - 1);
        ImGui.listBox(label, imguiScratchImInt, items);
        int clamped = Math.min(Math.max(imguiScratchImInt.get(), 0), items.length - 1);
        return clamped + 1;
    }

    @Override
    public void imguiImage(String textureId, float width, float height) {
        requireImGuiFrame("Image");
        if (width <= 0 || height <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] Image skipped: width and height must be positive.");
            return;
        }
        int glId = resolveImGuiTextureId(textureId);
        if (glId < 0) {
            return;
        }
        // No V flip: ImGui maps uv0 to the quad's top-left, vanilla GUI blits
        // map (u0,v0) to the top-left too, and the first uploaded row is the
        // PNG's top row in both — so default UVs render upright. Visually
        // UNVERIFIED in-game (headless CI cannot open a GL context); if the
        // in-game check shows an inverted image, flip to (0,1)-(1,0) here.
        ImGui.image(glId, width, height);
    }

    @Override
    public void imguiImageSub(String textureId, float width, float height,
                              float u0, float v0, float u1, float v1) {
        requireImGuiFrame("ImageSub");
        if (width <= 0 || height <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] ImageSub skipped: width and height must be positive.");
            return;
        }
        int glId = resolveImGuiTextureId(textureId);
        if (glId < 0) {
            return;
        }
        // Raw pass-through: these are the exact UVs vanilla sampling uses, so
        // atlas regions keep the orientation the game gives them.
        ImGui.image(glId, width, height, u0, v0, u1, v1);
    }

    /**
     * Resolves a registry texture to its GL id, loading it on first use.
     * Vanilla {@code getTexture} auto-registers a {@code SimpleTexture} and
     * uploads synchronously on the calling (render) thread — one hitch per
     * unique texture, then cached. Returns -1 for unknown ids (one debug line
     * per id so broken paths are visible without spamming the log).
     */
    private int resolveImGuiTextureId(String textureId) {
        if (textureId == null || textureId.isBlank() || !textureServicesReady()) {
            return -1;
        }
        ResourceLocation location = ResourceLocation.tryParse(textureId);
        if (location == null || !textureLoaded(location)) {
            warnUnknownTexture(textureId, "unknown texture");
            return -1;
        }
        int glId = Minecraft.getInstance().getTextureManager().getTexture(location).getId();
        if (glId < 0) {
            warnUnknownTexture(textureId, "texture has no GL id yet");
        }
        return glId;
    }

    private static boolean textureServicesReady() {
        return Minecraft.getInstance().getTextureManager() != null
                && Minecraft.getInstance().getResourceManager() != null;
    }

    private static boolean textureLoaded(@NotNull ResourceLocation location) {
        return Minecraft.getInstance().getResourceManager().getResource(location).isPresent();
    }

    /** Debug-logs once per unknown id so broken paths stay visible without spamming the log. */
    private void warnUnknownTexture(@NotNull String textureId,
                                    @NotNull String reason) {
        if (warnedUnknownImGuiTextures.add(textureId)) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] Image skipped: " + reason + " '" + textureId + "'");
        }
    }

    @Override
    public @Nullable List<Double> imguiSpriteUv(String atlasId, String spriteId) {
        requireImGuiFrame("GetSpriteUv");
        if (Minecraft.getInstance() == null || Minecraft.getInstance().getModelManager() == null) {
            return null;
        }
        ResourceLocation atlasLocation =
                ResourceLocation.tryParse(atlasId);
        ResourceLocation spriteLocation =
                ResourceLocation.tryParse(spriteId);
        if (atlasLocation == null || spriteLocation == null) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] GetSpriteUv skipped: malformed atlas or sprite id.");
            return null;
        }
        TextureAtlasSprite sprite =
                ImGuiNativeGuard.supply(
                        () -> Minecraft.getInstance().getModelManager().getAtlas(atlasLocation).getSprite(spriteLocation),
                        null,
                        ImGuiNativeGuard.debugLogger(
                                () -> "[ImGui] GetSpriteUv failed for '" + spriteId + "'"));
        if (sprite == null) {
            return null;
        }
        // Missing sprites resolve to the missing-texture sprite (never null),
        // so callers always get a drawable box — check the pixels, not nil.
        return List.of((double) sprite.getU0(), (double) sprite.getV0(),
                (double) sprite.getU1(), (double) sprite.getV1());
    }

    @Override
    public void imguiOpenPopup(String id) {
        requireImGuiFrame("OpenPopup");
        ImGui.openPopup(id);
    }

    @Override
    public boolean imguiBeginPopup(String id) {
        requireImGuiFrame("BeginPopup");
        // Pushes ONLY on true — EndPopup runs only for open popups.
        boolean open = ImGui.beginPopup(id);
        if (open) {
            imguiPopupDepth++;
        }
        return open;
    }

    @Override
    public void imguiEndPopup() {
        requireImGuiFrame("EndPopup");
        if (imguiPopupDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] EndPopup() with no open popup; call ignored"
                    + " (call EndPopup only inside 'if BeginPopup then ... end').");
            return;
        }
        imguiPopupDepth--;
        ImGui.endPopup();
    }

    @Override
    public boolean imguiBeginPopupModal(String title, boolean open) {
        requireImGuiFrame("BeginPopupModal");
        ImBoolean state = new ImBoolean(open);
        boolean shown = ImGui.beginPopupModal(title, state);
        if (shown) {
            imguiPopupDepth++;
        }
        return state.get();
    }

    @Override
    public void imguiCloseCurrentPopup() {
        requireImGuiFrame("CloseCurrentPopup");
        ImGui.closeCurrentPopup();
    }

    @Override
    public boolean imguiBeginPopupContextItem(String id) {
        requireImGuiFrame("BeginPopupContextItem");
        boolean open = id == null || id.isEmpty()
                ? ImGui.beginPopupContextItem()
                : ImGui.beginPopupContextItem(id);
        if (open) {
            imguiPopupDepth++;
        }
        return open;
    }

    @Override
    public void imguiOpenPopupOnItemClick(String id) {
        requireImGuiFrame("OpenPopupOnItemClick");
        if (id == null || id.isEmpty()) {
            ImGui.openPopupOnItemClick();
        } else {
            ImGui.openPopupOnItemClick(id);
        }
    }

    @Override
    public void imguiBeginTooltip() {
        requireImGuiFrame("BeginTooltip");
        ImGui.beginTooltip();
        imguiTooltipDepth++;
    }

    @Override
    public void imguiEndTooltip() {
        requireImGuiFrame("EndTooltip");
        if (imguiTooltipDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] EndTooltip() with no open tooltip; call ignored.");
            return;
        }
        imguiTooltipDepth--;
        ImGui.endTooltip();
    }

    @Override
    public void imguiSetTooltip(String text) {
        requireImGuiFrame("SetTooltip");
        ImGui.setTooltip(text);
    }

    @Override
    public void imguiBeginDisabled(boolean disabled) {
        requireImGuiFrame("BeginDisabled");
        ImGui.beginDisabled(disabled);
        imguiDisabledDepth++;
    }

    @Override
    public void imguiEndDisabled() {
        requireImGuiFrame("EndDisabled");
        if (imguiDisabledDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] EndDisabled() with no open scope; call ignored.");
            return;
        }
        imguiDisabledDepth--;
        ImGui.endDisabled();
    }

    @Override
    public void imguiSetScrollHereY() {
        requireImGuiFrame("SetScrollHereY");
        ImGui.setScrollHereY();
    }

    @Override
    public void imguiSetKeyboardFocusHere() {
        requireImGuiFrame("SetKeyboardFocusHere");
        ImGui.setKeyboardFocusHere();
    }

    @Override
    public void imguiSetNextItemOpen(boolean open) {
        requireImGuiFrame("SetNextItemOpen");
        ImGui.setNextItemOpen(open);
    }

    @Override
    public void imguiTextColored(float r, float g, float b, String message) {
        requireImGuiFrame("TextColored");
        ImGui.textColored(r, g, b, 1.0f, message);
    }

    @Override
    public void imguiTextWrapped(String message) {
        requireImGuiFrame("TextWrapped");
        ImGui.textWrapped(message);
    }

    @Override
    public void imguiTextDisabled(String message) {
        requireImGuiFrame("TextDisabled");
        ImGui.textDisabled(message);
    }

    @Override
    public void imguiLabelText(String label, String value) {
        requireImGuiFrame("LabelText");
        ImGui.labelText(label, value);
    }

    @Override
    public boolean imguiArrowButton(String id, String direction) {
        requireImGuiFrame("ArrowButton");
        return ImGui.arrowButton(id, parseImGuiArrowDir(direction));
    }

    @Override
    public boolean imguiTabItemButton(String label) {
        requireImGuiFrame("TabItemButton");
        return ImGui.tabItemButton(label);
    }

    @Override
    public boolean imguiBeginMainMenuBar() {
        requireImGuiFrame("BeginMainMenuBar");
        return ImGui.beginMainMenuBar();
    }

    @Override
    public void imguiEndMainMenuBar() {
        requireImGuiFrame("EndMainMenuBar");
        ImGui.endMainMenuBar();
    }

    @Override
    public void imguiPushItemWidth(float width) {
        requireImGuiFrame("PushItemWidth");
        ImGui.pushItemWidth(width);
        imguiItemWidthDepth++;
    }

    @Override
    public void imguiPopItemWidth() {
        requireImGuiFrame("PopItemWidth");
        if (imguiItemWidthDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] PopItemWidth() with no pushed width; call ignored.");
            return;
        }
        imguiItemWidthDepth--;
        ImGui.popItemWidth();
    }

    @Override
    public void imguiSetNextItemWidth(float width) {
        requireImGuiFrame("SetNextItemWidth");
        ImGui.setNextItemWidth(width);
    }

    @Override
    public boolean imguiBeginCombo(String label, String preview) {
        requireImGuiFrame("BeginCombo");
        // Pushes ONLY on true, like menus and tab items.
        boolean open = ImGui.beginCombo(label, preview);
        if (open) {
            imguiComboDepth++;
        }
        return open;
    }

    @Override
    public void imguiEndCombo() {
        requireImGuiFrame("EndCombo");
        if (imguiComboDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] EndCombo() with no open combo; call ignored"
                    + " (call EndCombo only inside 'if BeginCombo then ... end').");
            return;
        }
        imguiComboDepth--;
        ImGui.endCombo();
    }

    @Override
    public void imguiPlotLines(String label, float[] values) {
        requireImGuiFrame("PlotLines");
        if (values == null || values.length == 0) {
            return;
        }
        ImGui.plotLines(label, values, values.length);
    }

    @Override
    public void imguiPlotHistogram(String label, float[] values) {
        requireImGuiFrame("PlotHistogram");
        if (values == null || values.length == 0) {
            return;
        }
        ImGui.plotHistogram(label, values, values.length);
    }

    @Override
    public String imguiInputTextFlags(String label, String current, String flagsCsv) {
        requireImGuiFrame("InputTextFlags");
        String seed = current == null ? "" : current;
        ImString buffer = new ImString(seed, Math.max(seed.length() + 128, 256));
        ImGui.inputText(label, buffer,
                cachedFlags(imguiInputFlagCache, flagsCsv, MinecraftClientPlatform::parseImGuiInputFlags));
        return buffer.get();
    }

    @Override
    public boolean imguiIsItemActive() {
        requireImGuiFrame("IsItemActive");
        return ImGui.isItemActive();
    }

    @Override
    public boolean imguiIsItemFocused() {
        requireImGuiFrame("IsItemFocused");
        return ImGui.isItemFocused();
    }

    @Override
    public boolean imguiIsItemVisible() {
        requireImGuiFrame("IsItemVisible");
        return ImGui.isItemVisible();
    }

    @Override
    public boolean imguiIsItemEdited() {
        requireImGuiFrame("IsItemEdited");
        return ImGui.isItemEdited();
    }

    @Override
    public List<Double> imguiCalcTextSize(String text) {
        requireImGuiFrame("CalcTextSize");
        return List.of((double) ImGui.calcTextSizeX(text), (double) ImGui.calcTextSizeY(text));
    }

    @Override
    public List<Double> imguiGetItemRectSize() {
        requireImGuiFrame("GetItemRectSize");
        return List.of((double) ImGui.getItemRectSizeX(), (double) ImGui.getItemRectSizeY());
    }

    @Override
    public boolean imguiBeginDragDropSource() {
        requireImGuiFrame("BeginDragDropSource");
        // Pushes ONLY on true — EndDragDropSource runs only while dragging.
        boolean dragging = ImGui.beginDragDropSource();
        if (dragging) {
            imguiDragSourceDepth++;
        }
        return dragging;
    }

    @Override
    public boolean imguiSetDragDropPayload(String type, String data) {
        requireImGuiFrame("SetDragDropPayload");
        return ImGui.setDragDropPayload(type, data);
    }

    @Override
    public void imguiEndDragDropSource() {
        requireImGuiFrame("EndDragDropSource");
        if (imguiDragSourceDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] EndDragDropSource() with no active source; call ignored."
                    + " (call EndDragDropSource only inside 'if BeginDragDropSource then ... end').");
            return;
        }
        imguiDragSourceDepth--;
        ImGui.endDragDropSource();
    }

    @Override
    public boolean imguiBeginDragDropTarget() {
        requireImGuiFrame("BeginDragDropTarget");
        boolean hovered = ImGui.beginDragDropTarget();
        if (hovered) {
            imguiDragTargetDepth++;
        }
        return hovered;
    }

    @Override
    public String imguiAcceptDragDropPayload(String type) {
        requireImGuiFrame("AcceptDragDropPayload");
        // String payloads only: Lua sends strings, Lua receives strings.
        // Foreign payload families return null instead of throwing.
        return ImGuiNativeGuard.supply(
                () -> ImGui.<String>acceptDragDropPayload(type, String.class),
                null,
                ImGuiNativeGuard.debugLogger(
                        () -> "[ImGui] AcceptDragDropPayload('" + type + "') miss"));
    }

    @Override
    public void imguiEndDragDropTarget() {
        requireImGuiFrame("EndDragDropTarget");
        if (imguiDragTargetDepth <= 0) {
            LuaTweakerLog.get().debug(LogStage.SYSTEM,
                    "[ImGui] EndDragDropTarget() with no active target; call ignored."
                    + " (call EndDragDropTarget only inside 'if BeginDragDropTarget then ... end').");
            return;
        }
        imguiDragTargetDepth--;
        ImGui.endDragDropTarget();
    }

    private final Set<String> warnedUnknownImGuiTextures = new HashSet<>();

    /**
     * Name-to-bit mapping using the real Dear ImGui constants (no hardcoded
     * bits: the values are ABI and must come from the binding). Unknown names
     * fail fast with the valid list, mirroring the KeyNames pattern.
     */
    private static final String WINDOW_FLAG_VALID =
            "None,NoTitleBar,NoResize,NoMove,NoScrollbar,NoCollapse,AlwaysAutoResize,NoBackground,"
            + "NoMouseInputs,MenuBar,HorizontalScrollbar,NoFocusOnAppearing,NoBringToFrontOnFocus,"
            + "AlwaysVerticalScrollbar,AlwaysHorizontalScrollbar,NoNavInputs,NoDecoration";
    private static final String TABLE_FLAG_VALID =
            "None,Resizable,Reorderable,Hideable,Sortable,RowBg,Borders,"
            + "SizingFixedFit,SizingStretchProp,ScrollX,ScrollY,NoSavedSettings";
    private static final String TABLE_COLUMN_FLAG_VALID =
            "None,WidthFixed,WidthStretch,NoResize,NoReorder,NoHide,NoSort,NoHeaderLabel";
    private static final String INPUT_FLAG_VALID =
            "None,CharsDecimal,CharsHexadecimal,Password,NoUndoRedo";
    private static final String COLOR_VALID =
            "Text,TextDisabled,WindowBg,Button,ButtonHovered,ButtonActive,FrameBg,FrameBgHovered,"
            + "FrameBgActive,Header,HeaderHovered,HeaderActive,CheckMark,SliderGrab,SliderGrabActive,"
            + "TitleBg,TitleBgActive,Separator,Border";

    /** Name-to-constant tables: a lookup keeps the parser branch-free as the flag set grows. */
    private static final Map<String, Integer> WINDOW_FLAGS = ImGuiFlagTables.windowFlags();
    private static final Map<String, Integer> TABLE_FLAGS = ImGuiFlagTables.tableFlags();
    private static final Map<String, Integer> TABLE_COLUMN_FLAGS = ImGuiFlagTables.tableColumnFlags();
    private static final Map<String, Integer> INPUT_FLAGS = ImGuiFlagTables.inputFlags();
    private static final Map<String, Integer> IMGUI_COLORS = ImGuiFlagTables.colors();

    static int parseImGuiWindowFlags(String csv) {
        return parseFlagCsv(csv, WINDOW_FLAGS, "ImGui:Begin unknown window flag '", WINDOW_FLAG_VALID);
    }

    static int parseImGuiTableFlags(String csv) {
        return parseFlagCsv(csv, TABLE_FLAGS, "ImGui:BeginTable unknown table flag '", TABLE_FLAG_VALID);
    }

    /**
     * Column flags use the real {@code ImGuiTableColumnFlags} constants.
     * Same fail-fast contract as the other flag parsers.
     */
    static int parseImGuiTableColumnFlags(String csv) {
        return parseFlagCsv(csv, TABLE_COLUMN_FLAGS,
                "ImGui:TableSetupColumn unknown column flag '", TABLE_COLUMN_FLAG_VALID);
    }

    /** Input-text flags use the real {@code ImGuiInputTextFlags} constants. */
    static int parseImGuiInputFlags(String csv) {
        return parseFlagCsv(csv, INPUT_FLAGS, "ImGui:InputTextFlags unknown flag '", INPUT_FLAG_VALID);
    }

    /**
     * Shared CSV-to-bitmask parser. Blank input is {@code 0}; an unknown name fails fast with the
     * command-specific prefix plus the full list of accepted names.
     */
    private static int parseFlagCsv(@Nullable String csv,
                                    @NotNull Map<String, Integer> lookup,
                                    @NotNull String unknownPrefix,
                                    @NotNull String validList) {
        if (csv == null || csv.isBlank()) {
            return 0;
        }
        int bits = 0;
        for (String raw : csv.split(",")) {
            String name = raw.strip();
            if (name.isEmpty()) {
                continue;
            }
            Integer flag = lookup.get(name);
            if (flag == null) {
                throw new IllegalArgumentException(unknownPrefix + name + "'. Valid: " + validList + ".");
            }
            bits |= flag;
        }
        return bits;
    }

    /** Arrow directions use the real {@code ImGuiDir} constants. */
    static int parseImGuiArrowDir(String name) {
        if (name == null) {
            throw new IllegalArgumentException(
                    "ImGui:ArrowButton needs a direction: Left,Right,Up,Down.");
        }
        return switch (name.strip().toLowerCase(Locale.ROOT)) {
            case "left" -> ImGuiDir.Left;
            case "right" -> ImGuiDir.Right;
            case "up" -> ImGuiDir.Up;
            case "down" -> ImGuiDir.Down;
            default -> throw new IllegalArgumentException(
                    "ImGui:ArrowButton unknown direction '" + name + "'."
                    + " Valid: Left,Right,Up,Down.");
        };
    }

    @Override
    public void imguiSetScreen(boolean open) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        mc.execute(() -> {
            if (open) {
                if (!(mc.screen instanceof ImGuiOverlayScreen)) {
                    mc.setScreen(createImGuiOverlay());
                }
            } else if (mc.screen instanceof ImGuiOverlayScreen overlay) {
                overlay.setFrameRenderer(null);
                mc.setScreen(null);
            }
        });
    }

    private static ImGuiOverlayScreen createImGuiOverlay() {
        ImGuiOverlayScreen overlay = new ImGuiOverlayScreen();
        // The HUD path deliberately skips ImGui while this screen is active. Without
        // a frame renderer the overlay only dims the game; the ImGui window would
        // appear only after ESC closed the screen.
        overlay.setFrameRenderer(graphics -> {
            ILuaEngine engine = LuaTweakerCommon.getActiveEngine();
            if (engine != null) {
                MinecraftClientEventListener.renderImGuiFrameFromScreen(engine, graphics);
            }
        });
        return overlay;
    }

    @Override
    public boolean imguiIsScreenOpen() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.screen instanceof ImGuiOverlayScreen;
    }

    @Override
    public boolean imguiToggleScreen() {
        boolean nextState = !imguiIsScreenOpen();
        imguiSetScreen(nextState);
        return nextState;
    }

    @Override
    public boolean imguiInvisibleButton(String id, double width, double height) {
        requireImGuiFrame("InvisibleButton");
        return ImGui.invisibleButton(id == null ? "" : id, (float) width, (float) height);
    }

    @Override
    public double imguiGetMousePosX() {
        requireImGuiFrame("GetMousePosX");
        return ImGui.getMousePosX();
    }

    @Override
    public double imguiGetMousePosY() {
        requireImGuiFrame("GetMousePosY");
        return ImGui.getMousePosY();
    }

    @Override
    public double imguiGetCursorPosX() {
        requireImGuiFrame("GetCursorPosX");
        return ImGui.getCursorPosX();
    }

    @Override
    public double imguiGetCursorPosY() {
        requireImGuiFrame("GetCursorPosY");
        return ImGui.getCursorPosY();
    }

    @Override
    public void imguiSetCursorPos(double x, double y) {
        requireImGuiFrame("SetCursorPos");
        ImGui.setCursorPos((float) x, (float) y);
    }

    @Override
    public double imguiGetWindowPosX() {
        requireImGuiFrame("GetWindowPosX");
        return ImGui.getWindowPosX();
    }

    @Override
    public double imguiGetWindowPosY() {
        requireImGuiFrame("GetWindowPosY");
        return ImGui.getWindowPosY();
    }

    @Override
    public double imguiGetWindowWidth() {
        requireImGuiFrame("GetWindowWidth");
        return ImGui.getWindowWidth();
    }

    @Override
    public double imguiGetWindowHeight() {
        requireImGuiFrame("GetWindowHeight");
        return ImGui.getWindowHeight();
    }

    @Override
    public void imguiPushId(String id) {
        requireImGuiFrame("PushId");
        ImGui.pushID(id == null ? "" : id);
        imguiIdDepth++;
    }

    @Override
    public void imguiPopId() {
        requireImGuiFrame("PopId");
        if (imguiIdDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] PopId() with no open id scope; call ignored.");
            return;
        }
        imguiIdDepth--;
        ImGui.popID();
    }

    @Override
    public void imguiBeginGroup() {
        requireImGuiFrame("BeginGroup");
        ImGui.beginGroup();
        imguiGroupDepth++;
    }

    @Override
    public void imguiEndGroup() {
        requireImGuiFrame("EndGroup");
        if (imguiGroupDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] EndGroup() with no open group; call ignored.");
            return;
        }
        imguiGroupDepth--;
        ImGui.endGroup();
    }

    @Override
    public void imguiPushStyleVar(String varName, float value) {
        requireImGuiFrame("PushStyleVar");
        int styleVar = cachedFlags(imguiStyleVarFloatCache, varName, ImGuiDrawHelper::parseStyleVarFloat);
        ImGui.pushStyleVar(styleVar, value);
        imguiStyleVarDepth++;
    }

    @Override
    public void imguiPushStyleVarVec2(String varName, float x, float y) {
        requireImGuiFrame("PushStyleVarVec2");
        int styleVar = cachedFlags(imguiStyleVarVec2Cache, varName, ImGuiDrawHelper::parseStyleVarVec2);
        ImGui.pushStyleVar(styleVar, x, y);
        imguiStyleVarDepth++;
    }

    @Override
    public void imguiPopStyleVar(int count) {
        requireImGuiFrame("PopStyleVar");
        int safeCount = Math.min(Math.max(1, count), imguiStyleVarDepth);
        if (safeCount <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] PopStyleVar() with no pushed style var; call ignored.");
            return;
        }
        imguiStyleVarDepth -= safeCount;
        ImGui.popStyleVar(safeCount);
    }

    @Override
    public void imguiSetNextWindowBgAlpha(float alpha) {
        requireImGuiFrame("SetNextWindowBgAlpha");
        ImGui.setNextWindowBgAlpha(Math.max(0.0f, Math.min(1.0f, alpha)));
    }

    @Override
    public void imguiSetWindowFontScale(float scale) {
        requireImGuiFrame("SetWindowFontScale");
        ImGui.setWindowFontScale(Math.max(0.1f, scale));
    }

    @Override
    public List<Double> imguiGetContentRegionAvail() {
        requireImGuiFrame("GetContentRegionAvail");
        return List.of(
                (double) ImGui.getContentRegionAvailX(),
                (double) ImGui.getContentRegionAvailY());
    }

    @Override
    public List<Double> imguiGetDisplaySize() {
        requireImGuiFrame("GetDisplaySize");
        return List.of(
                (double) ImGui.getIO().getDisplaySizeX(),
                (double) ImGui.getIO().getDisplaySizeY());
    }

    @Override
    public double imguiGetGuiScale() {
        Window window = Minecraft.getInstance().getWindow();
        return window != null ? window.getGuiScale() : 1.0;
    }

    @Override
    public List<Double> imguiGetItemRectMin() {
        requireImGuiFrame("GetItemRectMin");
        return List.of(
                (double) ImGui.getItemRectMinX(),
                (double) ImGui.getItemRectMinY());
    }

    @Override
    public List<Double> imguiGetItemRectMax() {
        requireImGuiFrame("GetItemRectMax");
        return List.of(
                (double) ImGui.getItemRectMaxX(),
                (double) ImGui.getItemRectMaxY());
    }

    @Override
    public boolean imguiIsMouseClicked(int button) {
        requireImGuiFrame("IsMouseClicked");
        return ImGui.isMouseClicked(button);
    }

    @Override
    public boolean imguiIsMouseDown(int button) {
        requireImGuiFrame("IsMouseDown");
        return ImGui.isMouseDown(button);
    }

    @Override
    public boolean imguiIsMouseDragging(int button) {
        requireImGuiFrame("IsMouseDragging");
        return ImGui.isMouseDragging(button);
    }

    @Override
    public double imguiGetMouseWheel() {
        requireImGuiFrame("GetMouseWheel");
        return ImGui.getIO().getMouseWheel();
    }

    @Override
    public boolean imguiIsKeyPressed(int keyCode) {
        requireImGuiFrame("IsKeyPressed");
        return ImGui.isKeyPressed(keyCode);
    }

    @Override
    public boolean imguiIsKeyDown(int keyCode) {
        requireImGuiFrame("IsKeyDown");
        return ImGui.isKeyDown(keyCode);
    }

    @Override
    public String imguiGetClipboardText() {
        requireImGuiFrame("GetClipboardText");
        String text = ImGui.getClipboardText();
        return text == null ? "" : text;
    }

    @Override
    public void imguiSetClipboardText(String text) {
        requireImGuiFrame("SetClipboardText");
        ImGui.setClipboardText(text == null ? "" : text);
    }

    @Override
    public void imguiDrawLine(float x1, float y1, float x2, float y2, int argb, float thickness) {
        requireImGuiFrame("DrawLine");
        ImGui.getWindowDrawList().addLine(
                x1, y1, x2, y2, ImGuiDrawHelper.argbToImGuiAbgr(argb), thickness);
    }

    @Override
    public void imguiDrawRect(float x1, float y1, float x2, float y2, int argb, float rounding, float thickness) {
        requireImGuiFrame("DrawRect");
        ImGui.getWindowDrawList().addRect(
                x1, y1, x2, y2, ImGuiDrawHelper.argbToImGuiAbgr(argb), rounding, 0, thickness);
    }

    @Override
    public void imguiDrawRectFilled(float x1, float y1, float x2, float y2, int argb, float rounding) {
        requireImGuiFrame("DrawRectFilled");
        ImGui.getWindowDrawList().addRectFilled(
                x1, y1, x2, y2, ImGuiDrawHelper.argbToImGuiAbgr(argb), rounding);
    }

    @Override
    public void imguiDrawCircle(float cx, float cy, float radius, int argb, int segments, float thickness) {
        requireImGuiFrame("DrawCircle");
        ImGui.getWindowDrawList().addCircle(
                cx, cy, radius, ImGuiDrawHelper.argbToImGuiAbgr(argb), segments, thickness);
    }

    @Override
    public void imguiDrawCircleFilled(float cx, float cy, float radius, int argb, int segments) {
        requireImGuiFrame("DrawCircleFilled");
        ImGui.getWindowDrawList().addCircleFilled(
                cx, cy, radius, ImGuiDrawHelper.argbToImGuiAbgr(argb), segments);
    }

    @Override
    public void imguiDrawText(float x, float y, int argb, String text) {
        requireImGuiFrame("DrawText");
        ImGui.getWindowDrawList().addText(
                x, y, ImGuiDrawHelper.argbToImGuiAbgr(argb), text == null ? "" : text);
    }

    @Override
    public void imguiPushClipRect(float x1, float y1, float x2, float y2) {
        requireImGuiFrame("PushClipRect");
        ImGui.getWindowDrawList().pushClipRect(x1, y1, x2, y2, true);
        imguiClipRectDepth++;
    }

    @Override
    public void imguiPopClipRect() {
        requireImGuiFrame("PopClipRect");
        if (imguiClipRectDepth <= 0) {
            LuaTweakerLog.get().warn(LogStage.SYSTEM,
                    "[ImGui] PopClipRect() with no open clip rect; call ignored.");
            return;
        }
        imguiClipRectDepth--;
        ImGui.getWindowDrawList().popClipRect();
    }

    @Override
    public @Nullable Map<String, Object> imguiGetContainerScreenBounds() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null
                || !(mc.screen instanceof AbstractContainerScreen<?> containerScreen)) {
            return null;
        }
        AbstractContainerScreenAccessor accessor =
                (AbstractContainerScreenAccessor) containerScreen;
        double guiScale = mc.getWindow().getGuiScale();
        return ImGuiDrawHelper.scaleContainerBounds(
                accessor.getLeftPos(),
                accessor.getTopPos(),
                accessor.getImageWidth(),
                accessor.getImageHeight(),
                guiScale,
                containerScreen.getClass().getSimpleName(),
                containerScreen.getTitle().getString());
    }

    @Override
    public List<Double> imguiGetCursorScreenPos() {
        requireImGuiFrame("GetCursorScreenPos");
        return List.of(
                (double) ImGui.getCursorScreenPosX(),
                (double) ImGui.getCursorScreenPosY());
    }

    @Override
    public void imguiSetCursorScreenPos(float x, float y) {
        requireImGuiFrame("SetCursorScreenPos");
        ImGui.setCursorScreenPos(x, y);
    }

    @Override
    public void imguiDummy(float width, float height) {
        requireImGuiFrame("Dummy");
        ImGui.dummy(width, height);
    }

    @Override
    public void imguiSetNextWindowSizeConstraints(float minW, float minH, float maxW, float maxH) {
        requireImGuiFrame("SetNextWindowSizeConstraints");
        ImGui.setNextWindowSizeConstraints(minW, minH, maxW, maxH);
    }

    @Override
    public void imguiSetNextWindowCollapsed(boolean collapsed) {
        requireImGuiFrame("SetNextWindowCollapsed");
        ImGui.setNextWindowCollapsed(collapsed);
    }

    @Override
    public boolean imguiIsWindowFocused() {
        requireImGuiFrame("IsWindowFocused");
        return ImGui.isWindowFocused();
    }

    @Override
    public boolean imguiIsItemClickedButton(int button) {
        requireImGuiFrame("IsItemClickedButton");
        return ImGui.isItemClicked(button);
    }

    @Override
    public boolean imguiIsItemDeactivatedAfterEdit() {
        requireImGuiFrame("IsItemDeactivatedAfterEdit");
        return ImGui.isItemDeactivatedAfterEdit();
    }

    @Override
    public List<Double> imguiGetMouseDragDelta(int button) {
        requireImGuiFrame("GetMouseDragDelta");
        return List.of(
                (double) ImGui.getMouseDragDeltaX(button),
                (double) ImGui.getMouseDragDeltaY(button));
    }

    @Override
    public void imguiDrawRectFilledMultiColor(float x1, float y1, float x2, float y2,
                                              int colTopLeft, int colTopRight, int colBotRight, int colBotLeft) {
        requireImGuiFrame("DrawRectFilledMultiColor");
        ImGui.getWindowDrawList().addRectFilledMultiColor(
                x1, y1, x2, y2,
                ImGuiDrawHelper.argbToImGuiAbgr(colTopLeft),
                ImGuiDrawHelper.argbToImGuiAbgr(colTopRight),
                ImGuiDrawHelper.argbToImGuiAbgr(colBotRight),
                ImGuiDrawHelper.argbToImGuiAbgr(colBotLeft));
    }

    @Override
    public void imguiDrawTriangleFilled(float x1, float y1, float x2, float y2,
                                        float x3, float y3, int argbColor) {
        requireImGuiFrame("DrawTriangleFilled");
        ImGui.getWindowDrawList().addTriangleFilled(
                x1, y1, x2, y2, x3, y3, ImGuiDrawHelper.argbToImGuiAbgr(argbColor));
    }

    @Override
    public int imguiDockSpaceOverViewport() {
        requireImGuiFrame("DockSpaceOverViewport");
        return ImGui.dockSpaceOverViewport();
    }

    @Override
    public @Nullable Map<String, Object> imguiGetCarriedItem() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.player.containerMenu == null) {
            return null;
        }
        return stackInfoMap(mc.player.containerMenu.getCarried(), -1);
    }

    @Override
    public int imguiGetContainerSlotCount() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !(mc.screen instanceof AbstractContainerScreen<?> screen)) {
            return 0;
        }
        return screen.getMenu().slots.size();
    }

    @Override
    public @Nullable Map<String, Object> imguiGetContainerSlot(int oneBasedIndex) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !(mc.screen instanceof AbstractContainerScreen<?> screen)) {
            return null;
        }
        int zeroBased = oneBasedIndex - 1;
        if (zeroBased < 0 || zeroBased >= screen.getMenu().slots.size()) {
            return null;
        }
        return stackInfoMap(screen.getMenu().slots.get(zeroBased).getItem(), oneBasedIndex);
    }

    @Override
    public @Nullable Map<String, Object> imguiGetContainerSlotBounds(int oneBasedIndex) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null
                || !(mc.screen instanceof AbstractContainerScreen<?> screen)) {
            return null;
        }
        int zeroBased = oneBasedIndex - 1;
        var slots = screen.getMenu().slots;
        if (zeroBased < 0 || zeroBased >= slots.size()) {
            return null;
        }
        var slot = slots.get(zeroBased);
        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) screen;
        return ImGuiDrawHelper.scaleSlotBounds(
                accessor.getLeftPos(), accessor.getTopPos(),
                slot.x, slot.y, mc.getWindow().getGuiScale(), oneBasedIndex);
    }

    @Override
    public int imguiGetContainerSlotAt(float x, float y) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null
                || !(mc.screen instanceof AbstractContainerScreen<?> screen)) {
            return 0;
        }
        double guiScale = mc.getWindow().getGuiScale();
        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) screen;
        int left = accessor.getLeftPos();
        int top = accessor.getTopPos();
        var slots = screen.getMenu().slots;
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            if (ImGuiDrawHelper.slotContainsPoint(x, y, left, top, slot.x, slot.y, guiScale)) {
                return i + 1;
            }
        }
        return 0;
    }

    @Nullable
    private static Map<String, Object> stackInfoMap(ItemStack stack, int oneBasedIndex) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (oneBasedIndex > 0) {
            return Map.of("index", oneBasedIndex, "id", id, "count", stack.getCount());
        }
        return Map.of("id", id, "count", stack.getCount());
    }

    @Override
    public void reloadResources() {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().reloadResourcePacks());
    }

    /**
     * Name-to-constant mapping using the real ImGuiCol values. Same fail-fast
     * contract as the window flags.
     */
    static int parseImGuiColor(String name) {
        if (name == null) {
            throw new IllegalArgumentException("ImGui:PushStyleColor needs a color name.");
        }
        Integer color = IMGUI_COLORS.get(name);
        if (color == null) {
            throw new IllegalArgumentException(
                    "ImGui:PushStyleColor unknown color '" + name + "'. Valid: " + COLOR_VALID + ".");
        }
        return color;
    }
}
