package com.luatweaker.common.client;

import com.luatweaker.api.client.IKeyBindService;
import com.luatweaker.api.log.LogStage;
import com.luatweaker.api.log.LuaTweakerLog;
import com.luatweaker.api.pal.Platform;
import com.luatweaker.common.client.luamods.LuamodListScreen;
import com.luatweaker.core.service.LuaServiceRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DynamicKeyMappingHandler {
    public static final String DEFAULT_CATEGORY_KEY = "key.categories.luatweaker";
    public static final String MANAGER_KEY_ID = "key.luatweaker.manager";

    private static final String KEYBIND_SERVICE_NAME = "KeyBindService";
    private static final String LEGACY_CATEGORY_NAME = "luatweaker";
    private static final String INPUT_TYPE_MOUSE = "mouse";
    private static final int UNKNOWN_KEY_CODE = -1;

    private static final Map<String, KeyMappingState> REGISTERED_MAPPINGS = new ConcurrentHashMap<>();
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

    enum KeyModifier {
        NONE, SHIFT, CTRL, ALT
    }

    private static final class KeyMappingState {
        final KeyMapping mapping;
        String payload;
        KeyModifier modifier;
        boolean wasDown;
        boolean pressFired;

        KeyMappingState(KeyMapping mapping, String payload, KeyModifier modifier) {
            this.mapping = mapping;
            this.payload = payload;
            this.modifier = modifier;
        }
    }

    private static KeyMapping managerKey;
    private static IKeyBindService syncedService;
    private static long syncedVersion = -1L;

    private static final int GLFW_LEFT_SHIFT = 340;
    private static final int GLFW_RIGHT_SHIFT = 344;
    private static final int GLFW_LEFT_CONTROL = 341;
    private static final int GLFW_RIGHT_CONTROL = 345;
    private static final int GLFW_LEFT_ALT = 342;
    private static final int GLFW_RIGHT_ALT = 347;
    private static final long NO_WINDOW = 0L;

    private DynamicKeyMappingHandler() {
    }

    public static void init() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        managerKey = new KeyMapping(MANAGER_KEY_ID, InputConstants.Type.KEYSYM,
                InputConstants.UNKNOWN.getValue(), DEFAULT_CATEGORY_KEY);
        KeyMappingRegistry.register(managerKey);

        Object service = LuaServiceRegistry.get(KEYBIND_SERVICE_NAME);
        if (service instanceof IKeyBindService keyBindService) {
            for (IKeyBindService.KeyBindEntry entry : keyBindService.getRegisteredKeyBinds()) {
                KeyMappingState state = createState(entry);
                KeyMappingRegistry.register(state.mapping);
                LuaTweakerLog.get().info(
                        LogStage.SYSTEM,
                        "[KeyMapping] Registered Dynamic KeyBinding with Minecraft Controls: '"
                                + state.mapping.getName() + "' (ID: " + entry.id() + ")"
                );
            }
            syncedService = keyBindService;
            syncedVersion = keyBindService.getRegistrationVersion();
        }

        ClientTickEvent.CLIENT_POST.register(mc -> onClientTick());
    }

    static String normalizeCategory(@Nullable String category) {
        if (category == null || category.isBlank()) {
            return DEFAULT_CATEGORY_KEY;
        }
        String trimmed = category.strip();
        if (LEGACY_CATEGORY_NAME.equalsIgnoreCase(trimmed) || DEFAULT_CATEGORY_KEY.equals(trimmed)) {
            return DEFAULT_CATEGORY_KEY;
        }
        return trimmed;
    }

    static int normalizeDefaultKey(int keyCode, @Nullable String inputType) {
        if (INPUT_TYPE_MOUSE.equals(inputType)) {
            return keyCode >= 0 ? keyCode : UNKNOWN_KEY_CODE;
        }
        return keyCode > 0 ? keyCode : UNKNOWN_KEY_CODE;
    }

    private static KeyMappingState createState(IKeyBindService.KeyBindEntry entry) {
        String descKey = (entry.displayName() != null && !entry.displayName().isBlank())
                ? entry.displayName() : entry.id();
        String categoryKey = normalizeCategory(entry.category());
        InputConstants.Type type = INPUT_TYPE_MOUSE.equals(entry.inputType())
                ? InputConstants.Type.MOUSE : InputConstants.Type.KEYSYM;
        int defaultKey = normalizeDefaultKey(entry.defaultKey(), entry.inputType());
        KeyMapping keyMapping = new KeyMapping(descKey, type, defaultKey, categoryKey);
        KeyMappingState state = new KeyMappingState(
                keyMapping, entry.onPressPayload(), parseModifier(entry.modifier()));
        KeyMappingState previous = REGISTERED_MAPPINGS.put(entry.id(), state);
        if (previous != null) {
            LuaTweakerLog.get().warn(
                    LogStage.SYSTEM,
                    "[KeyMapping] Duplicate keybind id '" + entry.id()
                            + "' overwritten - mods must use unique ids to avoid collisions"
            );
        }
        return state;
    }

    static KeyModifier parseModifier(@Nullable String modifier) {
        if (modifier == null || modifier.isBlank()) {
            return KeyModifier.NONE;
        }
        return switch (modifier.strip().toLowerCase(Locale.ROOT)) {
            case "shift" -> KeyModifier.SHIFT;
            case "ctrl" -> KeyModifier.CTRL;
            case "alt" -> KeyModifier.ALT;
            default -> KeyModifier.NONE;
        };
    }

    static void syncLateKeyBinds(@NotNull IKeyBindService keyBindService) {
        long version = keyBindService.getRegistrationVersion();
        if (keyBindService.equals(syncedService) && version >= 0 && version == syncedVersion) {
            return;
        }
        List<IKeyBindService.KeyBindEntry> registered = keyBindService.getRegisteredKeyBinds();
        refreshExistingMappings(registered);
        for (IKeyBindService.KeyBindEntry entry : collectUnsynced(registered, REGISTERED_MAPPINGS.keySet())) {
            createState(entry);
            LuaTweakerLog.get().info(
                    LogStage.SYSTEM,
                    "[KeyMapping] Late keybind '" + entry.id() + "' active with default key "
                            + entry.defaultKey() + " (Controls GUI listing + rebinding needs a restart)"
            );
        }
        syncedService = keyBindService;
        syncedVersion = version;
    }

    private static void refreshExistingMappings(List<IKeyBindService.KeyBindEntry> entries) {
        for (IKeyBindService.KeyBindEntry entry : entries) {
            if (entry == null || entry.id() == null) {
                continue;
            }
            KeyMappingState existing = REGISTERED_MAPPINGS.get(entry.id());
            if (existing == null) {
                continue;
            }
            KeyModifier updatedModifier = parseModifier(entry.modifier());
            if (shouldRefreshExisting(existing.payload, existing.modifier, entry.onPressPayload(), updatedModifier)) {
                existing.payload = entry.onPressPayload();
                existing.modifier = updatedModifier;
            }
        }
    }

    static boolean shouldRefreshExisting(@Nullable String oldPayload, @NotNull KeyModifier oldModifier,
                                         @Nullable String newPayload, @NotNull KeyModifier newModifier) {
        return !Objects.equals(oldPayload, newPayload) || oldModifier != newModifier;
    }

    static boolean shouldFireRelease(boolean physDown, boolean pressFired) {
        return !physDown && pressFired;
    }

    static List<IKeyBindService.KeyBindEntry> collectUnsynced(
            List<IKeyBindService.KeyBindEntry> all, Set<String> liveIds) {
        List<IKeyBindService.KeyBindEntry> out = new ArrayList<>();
        for (IKeyBindService.KeyBindEntry entry : all) {
            if (entry != null && entry.id() != null && !liveIds.contains(entry.id())) {
                out.add(entry);
            }
        }
        return out;
    }

    public static void onClientTick() {
        Object service = LuaServiceRegistry.get(KEYBIND_SERVICE_NAME);
        IKeyBindService keyBindService = service instanceof IKeyBindService kbs ? kbs : null;
        if (keyBindService != null) {
            syncLateKeyBinds(keyBindService);
        }
        pollManagerKey();
        if (REGISTERED_MAPPINGS.isEmpty()) {
            return;
        }
        long window = windowHandle();
        if (window == NO_WINDOW) {
            return;
        }
        boolean hasScreen = Minecraft.getInstance().screen != null;
        for (Map.Entry<String, KeyMappingState> mapEntry : REGISTERED_MAPPINGS.entrySet()) {
            handleMapping(window, hasScreen, keyBindService, mapEntry.getKey(), mapEntry.getValue());
        }
    }

    private static long windowHandle() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getWindow() != null ? mc.getWindow().getWindow() : NO_WINDOW;
    }

    private static void handleMapping(long window, boolean hasScreen,
                                      @Nullable IKeyBindService keyBindService,
                                      @NotNull String keyBindId,
                                      @NotNull KeyMappingState state) {
        boolean physDown = state.mapping.isDown();
        boolean wasDown = state.wasDown;
        state.wasDown = physDown;
        if (!physDown) {
            handleRelease(keyBindService, keyBindId, state);
            return;
        }
        if (wasDown || hasScreen || !modifierHeld(window, state.modifier) || !Platform.isInitialized()) {
            return;
        }
        state.pressFired = true;
        triggerPress(keyBindService, keyBindId, state);
    }

    private static void handleRelease(@Nullable IKeyBindService keyBindService,
                                      @NotNull String keyBindId,
                                      @NotNull KeyMappingState state) {
        if (!shouldFireRelease(false, state.pressFired)) {
            return;
        }
        state.pressFired = false;
        if (keyBindService != null) {
            keyBindService.triggerKeyBindRelease(keyBindId, state.payload);
        }
    }

    private static void triggerPress(@Nullable IKeyBindService keyBindService,
                                     @NotNull String keyBindId,
                                     @NotNull KeyMappingState state) {
        if (keyBindService != null) {
            keyBindService.triggerKeyBind(keyBindId, state.payload);
        }
        if (state.payload != null && !state.payload.isEmpty()) {
            Platform.getNetwork().sendPayloadPacketToServer(state.payload, "[]");
        }
    }

    private static void pollManagerKey() {
        if (managerKey == null) {
            return;
        }
        boolean clicked = false;
        while (managerKey.consumeClick()) {
            clicked = true;
        }
        if (clicked && Minecraft.getInstance().screen == null) {
            Minecraft.getInstance().setScreen(new LuamodListScreen(null));
        }
    }

    private static boolean modifierHeld(long window, KeyModifier modifier) {
        return switch (modifier) {
            case SHIFT -> InputConstants.isKeyDown(window, GLFW_LEFT_SHIFT)
                    || InputConstants.isKeyDown(window, GLFW_RIGHT_SHIFT);
            case CTRL -> InputConstants.isKeyDown(window, GLFW_LEFT_CONTROL)
                    || InputConstants.isKeyDown(window, GLFW_RIGHT_CONTROL);
            case ALT -> InputConstants.isKeyDown(window, GLFW_LEFT_ALT)
                    || InputConstants.isKeyDown(window, GLFW_RIGHT_ALT);
            case NONE -> true;
        };
    }
}
