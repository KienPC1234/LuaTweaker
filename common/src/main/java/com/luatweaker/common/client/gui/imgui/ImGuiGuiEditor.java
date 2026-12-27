package com.luatweaker.common.client.gui.imgui;

import imgui.ImColor;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.ImVec2;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiInputTextFlags;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Dear ImGui powered visual GUI editor for LuaTweaker.
 * Supports both Container Block GUIs and JEI Recipe Category GUIs with
 * live canvas manipulation, hierarchy tree, property inspection, state-binding,
 * and instant Lua code export.
 */
public class ImGuiGuiEditor {


    public enum WidgetType {
        SLOT,
        PROGRESS_ARROW,
        FURNACE_FLAME,
        ENERGY_BAR,
        FLUID_BAR,
        ANIMATED_SPRITE,
        BUTTON,
        LABEL
    }

    public enum SlotRole {
        INPUT,
        OUTPUT,
        FUEL,
        LOCKED,
        CATALYST
    }

    public static class GuiWidget {
        public final WidgetType type;
        public String id;
        public int x;
        public int y;
        public int width;
        public int height;
        public int rotation; // 0, 90, 180, 270
        public String extra;
        public float[] colorRgba = {1.0f, 1.0f, 1.0f, 1.0f};

        // Slot properties
        public SlotRole slotRole = SlotRole.INPUT;
        public String previewItemId = "";
        public boolean locked;

        // Bar properties
        public String barSource = EditorDefaults.DEFAULT_PROGRESS_ID;
        public String currentKey = "";
        public String maxKey = "";

        public GuiWidget(WidgetType type, String id, int x, int y, int width, int height, int rotation, String extra) {
            this.type = type;
            this.id = id;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.rotation = rotation;
            this.extra = extra;
        }
    }

    private String containerId;
    private final List<GuiWidget> widgets = new ArrayList<>();
    private GuiWidget selectedWidget;

    private final EditorHolders.EditorControls controls = new EditorHolders.EditorControls();
    private final EditorHolders.JeiMetadata jei = new EditorHolders.JeiMetadata();
    private final EditorHolders.InspectorBuffers inspector = new EditorHolders.InspectorBuffers();
    private final EditorHolders.DragState drag = new EditorHolders.DragState();
    private final EditorHolders.ToastState toast = new EditorHolders.ToastState();

    public ImGuiGuiEditor(String containerId, int width, int height) {
        this(containerId, width, height, false);
    }

    public ImGuiGuiEditor(String containerId, int width, int height, boolean isJeiMode) {
        this.containerId = containerId != null && !containerId.isBlank() ? containerId : isJeiMode ? "crystal_infusion" : "custom_machine";
        this.controls.jeiMode.set(isJeiMode);
        this.jei.categoryTitle.set(formatDisplayName(this.containerId));
        this.jei.categoryIcon.set("minecraft:furnace");
        this.jei.catalyst.set("minecraft:furnace");

        if (isJeiMode) {
            this.controls.panelWidth.set(width > 0 ? width : 150);
            this.controls.panelHeight.set(height > 0 ? height : 65);
            applyTemplateJeiSmelting();
        } else {
            this.controls.panelWidth.set(width > 0 ? width : 176);
            this.controls.panelHeight.set(height > 0 ? height : 166);
            applyTemplateSmelter();
        }
    }


    public void render() {
        renderMainMenuBar();

        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        float menuH = 22.0f;
        float bottomH = Math.min(220.0f, Math.max(120.0f, displayH * 0.26f));
        float topH = Math.max(100.0f, displayH - menuH - bottomH);
        float leftW = Math.min(340.0f, Math.max(280.0f, displayW * 0.22f));
        float rightW = Math.min(320.0f, Math.max(260.0f, displayW * 0.25f));
        float centerW = Math.max(100.0f, displayW - leftW - rightW);

        // 1. Left Window: Toolbox & Hierarchy
        renderToolboxAndHierarchy(0, menuH, leftW, topH);

        // 2. Center Window: Visual Canvas
        renderCanvasViewport(leftW, menuH, centerW, topH);

        // 3. Right Window: Properties Inspector
        renderPropertiesInspector(displayW - rightW, menuH, rightW, topH);

        // 4. Bottom Window: Live Lua Code Generator
        renderCodeExporter(0, menuH + topH, displayW, bottomH);
    }

    private void renderMainMenuBar() {
        if (!ImGui.beginMainMenuBar()) {
            return;
        }
        renderFileMenu();
        renderModeMenu();
        renderTemplatesMenu();
        renderViewMenu();
        renderModeIndicator();
        if (!toast.message.isEmpty() && System.currentTimeMillis() < toast.expireTime) {
            ImGui.sameLine(ImGui.getWindowWidth() - 340);
            ImGui.textColored(0.2f, 0.9f, 0.4f, 1.0f, toast.message);
        }
        ImGui.endMainMenuBar();
    }

    private void renderFileMenu() {
        if (!ImGui.beginMenu("File")) {
            return;
        }
        if (ImGui.menuItem("New Empty Layout")) {
            widgets.clear();
            selectWidget(null);
            notifyStatus("Created new empty layout");
        }
        if (ImGui.menuItem("Copy Lua Code to Clipboard")) {
            copyToClipboard();
        }
        if (ImGui.menuItem("Save to luamods/exported_gui.lua")) {
            saveToFile();
        }
        ImGui.endMenu();
    }

    private void renderModeMenu() {
        if (!ImGui.beginMenu("Mode")) {
            return;
        }
        if (ImGui.menuItem("Container Block GUI", "", !controls.jeiMode.get())) {
            controls.jeiMode.set(false);
            this.controls.panelWidth.set(176);
            this.controls.panelHeight.set(166);
            applyTemplateSmelter();
            notifyStatus("Switched to Container Block GUI Mode");
        }
        if (ImGui.menuItem("JEI Recipe Category GUI", "", controls.jeiMode.get())) {
            controls.jeiMode.set(true);
            this.controls.panelWidth.set(150);
            this.controls.panelHeight.set(65);
            applyTemplateJeiSmelting();
            notifyStatus("Switched to JEI Recipe Category GUI Mode");
        }
        ImGui.endMenu();
    }

    private void renderTemplatesMenu() {
        if (!ImGui.beginMenu("Templates")) {
            return;
        }
        if (controls.jeiMode.get()) {
            renderJeiTemplateItems();
        } else {
            renderContainerTemplateItems();
        }
        ImGui.endMenu();
    }

    private void renderJeiTemplateItems() {
        if (ImGui.menuItem("JEI: Smelting / Cooking")) { applyTemplateJeiSmelting(); }
        if (ImGui.menuItem("JEI: Crafting 3x3")) { applyTemplateJeiCrafting(); }
        if (ImGui.menuItem("JEI: Crusher / Grinder")) { applyTemplateJeiCrusher(); }
        if (ImGui.menuItem("JEI: Alloy Smelter")) { applyTemplateJeiAlloy(); }
    }

    private void renderContainerTemplateItems() {
        if (ImGui.menuItem("Smelter / Furnace")) { applyTemplateSmelter(); }
        if (ImGui.menuItem("Crusher / Grinder")) { applyTemplateCrusher(); }
        if (ImGui.menuItem("Alloy Smelter")) { applyTemplateAlloySmelter(); }
        if (ImGui.menuItem("Fluid Infuser")) { applyTemplateFluidInfuser(); }
    }

    private void renderViewMenu() {
        if (!ImGui.beginMenu("View")) {
            return;
        }
        ImGui.checkbox("Show Grid", controls.showGrid);
        if (!controls.jeiMode.get()) {
            ImGui.checkbox("Show Player Inventory Outline", controls.showPlayerInventory);
        }
        ImGui.separator();
        if (ImGui.menuItem("Snap 1px")) { controls.gridSnap = 1; }
        if (ImGui.menuItem("Snap 4px")) { controls.gridSnap = 4; }
        if (ImGui.menuItem("Snap 9px")) { controls.gridSnap = 9; }
        if (ImGui.menuItem("Snap 18px (Slot)")) { controls.gridSnap = 18; }
        ImGui.endMenu();
    }

    private void renderModeIndicator() {
        if (controls.jeiMode.get()) {
            ImGui.textColored(1.0f, 0.8f, 0.2f, 1.0f, "[JEI Recipe Mode]");
        } else {
            ImGui.textColored(0.2f, 0.9f, 0.5f, 1.0f, "[Container Mode]");
        }
    }

    private void renderToolboxAndHierarchy(float x, float y, float w, float h) {
        ImGui.setNextWindowPos(x, y, ImGuiCond.Always);
        ImGui.setNextWindowSize(w, h, ImGuiCond.Always);
        if (ImGui.begin("Toolbox & Hierarchy", EditorDefaults.DOCKED_WINDOW_FLAGS)) {
            renderAddWidgetSection();
            renderGridGenerators();
            ImGui.separator();
            ImGui.text("Widget Hierarchy (" + widgets.size() + "):");
            renderHierarchyList();
            renderSelectionActions();
        }
        ImGui.end();
    }

    private void renderAddWidgetSection() {
        if (!ImGui.collapsingHeader("Add Widgets", ImGuiWindowFlags.None)) {
            return;
        }
        if (ImGui.button("+ Slot", 80, 24)) { addWidget(WidgetType.SLOT); }
        ImGui.sameLine();
        if (ImGui.button("+ Arrow", 80, 24)) { addWidget(WidgetType.PROGRESS_ARROW); }
        ImGui.sameLine();
        if (ImGui.button("+ Flame", 80, 24)) { addWidget(WidgetType.FURNACE_FLAME); }

        if (controls.jeiMode.get()) {
            renderJeiAddButtons();
        } else {
            renderContainerAddButtons();
        }
    }

    private void renderJeiAddButtons() {
        if (ImGui.button("+ Output Slot", 100, 24)) {
            addWidget(WidgetType.SLOT);
            if (selectedWidget != null) {
                selectedWidget.slotRole = SlotRole.OUTPUT;
                selectedWidget.locked = true;
            }
        }
        ImGui.sameLine();
        if (ImGui.button("+ Label", 80, 24)) { addWidget(WidgetType.LABEL); }
    }

    private void renderContainerAddButtons() {
        if (ImGui.button("+ Energy Bar", 80, 24)) { addWidget(WidgetType.ENERGY_BAR); }
        ImGui.sameLine();
        if (ImGui.button("+ Fluid Tank", 80, 24)) { addWidget(WidgetType.FLUID_BAR); }
        ImGui.sameLine();
        if (ImGui.button("+ Sprite", 80, 24)) { addWidget(WidgetType.ANIMATED_SPRITE); }

        if (ImGui.button("+ Button", 80, 24)) { addWidget(WidgetType.BUTTON); }
        ImGui.sameLine();
        if (ImGui.button("+ Label", 80, 24)) { addWidget(WidgetType.LABEL); }
    }

    private void renderGridGenerators() {
        if (!ImGui.collapsingHeader("Multi-Slot Generators", ImGuiWindowFlags.None)) {
            return;
        }
        if (ImGui.button("3x3 Grid (Crafting)", 130, 24)) { generateGrid(3, 3, 20, 8); }
        ImGui.sameLine();
        if (ImGui.button("2x2 Grid", 110, 24)) { generateGrid(2, 2, 24, 14); }
        if (ImGui.button("1x4 Row", 130, 24)) { generateGrid(4, 1, 20, 24); }
        ImGui.sameLine();
        if (ImGui.button("Row 1x3", 110, 24)) { generateGrid(3, 1, 24, 24); }
    }

    private void renderHierarchyList() {
        ImGui.beginChild("HierarchyList", 0, 220, true);
        for (GuiWidget w : widgets) {
            boolean isSelected = Objects.equals(w, selectedWidget);
            String label = String.format("[%s] %s (%d, %d)", w.type.name(), w.id, w.x, w.y);
            if (ImGui.selectable(label, isSelected)) {
                selectWidget(w);
            }
        }
        ImGui.endChild();
    }

    private void renderSelectionActions() {
        if (selectedWidget == null) {
            return;
        }
        if (ImGui.button("Rotate (R)", 90, 24)) {
            selectedWidget.rotation = (selectedWidget.rotation + 90) % 360;
            if (selectedWidget.type == WidgetType.PROGRESS_ARROW || selectedWidget.type == WidgetType.ENERGY_BAR) {
                int tmp = selectedWidget.width;
                selectedWidget.width = selectedWidget.height;
                selectedWidget.height = tmp;
                inspector.widgetW.set(selectedWidget.width);
                inspector.widgetH.set(selectedWidget.height);
            }
        }
        ImGui.sameLine();
        if (ImGui.button("Duplicate", 80, 24)) {
            duplicateSelected();
        }
        ImGui.sameLine();
        if (ImGui.button("Delete", 70, 24)) {
            deleteSelected();
        }
    }

    private void renderCanvasViewport(float x, float y, float w, float h) {
        ImGui.setNextWindowPos(x, y, ImGuiCond.Always);
        ImGui.setNextWindowSize(w, h, ImGuiCond.Always);
        if (ImGui.begin("Canvas Viewport (WYSIWYG)", EditorDefaults.DOCKED_WINDOW_FLAGS)) {
            float pW = controls.panelWidth.get();
            float pH = controls.panelHeight.get();
            float availW = ImGui.getContentRegionAvailX();
            float availH = ImGui.getContentRegionAvailY();
            float zoom = computeCanvasZoom(availW, availH, pW, pH);
            String modeTitle = controls.jeiMode.get() ? "JEI Category Canvas" : "Container Panel Canvas";
            ImGui.text(String.format("%s: %dx%d px | Zoom: %.1fx (auto) | Snap: %dpx",
                    modeTitle, controls.panelWidth.get(), controls.panelHeight.get(), zoom, controls.gridSnap));
            renderSnapButtons();
            ImGui.newLine();
            ImGui.textDisabled("Click/drag widgets on the canvas, select them in the hierarchy, edit values on the right.");

            ImVec2 canvasPos = ImGui.getCursorScreenPos();
            ImDrawList drawList = ImGui.getWindowDrawList();
            float scaledW = pW * zoom;
            float scaledH = pH * zoom;
            float originX = canvasPos.x + Math.max(10.0f, (availW - scaledW) / 2.0f);
            float originY = canvasPos.y + 10;

            drawCanvasBackground(drawList, originX, originY, pW, pH, zoom);
            drawCanvasGrid(drawList, originX, originY, pW, pH, zoom);
            drawGhostInventory(drawList, originX, originY, pW, pH, zoom);
            drawWidgets(drawList, originX, originY, zoom);

            // Mouse Interaction on Canvas
            handleCanvasInput(originX, originY, zoom);

            ImGui.dummy(scaledW + 40, scaledH + 30);
        }
        ImGui.end();
    }

    private static float computeCanvasZoom(float availW, float availH, float pW, float pH) {
        float fitW = (availW - 40.0f) / Math.max(1.0f, pW);
        float fitH = (availH - 90.0f) / Math.max(1.0f, pH);
        float fit = Math.max(1.0f, Math.min(4.0f, Math.min(fitW, fitH)));
        return Math.max(1.0f, (float) Math.floor(fit * 2.0f) / 2.0f);
    }

    private static void addScaledText(ImDrawList drawList, float x, float y, int color,
                                      String text, float fontSize) {
        drawList.addText(ImGui.getFont(), Math.round(Math.max(8.0f, fontSize)), x, y, color, text);
    }

    private void renderSnapButtons() {
        ImGui.sameLine();
        if (ImGui.smallButton("Snap 1px")) { controls.gridSnap = 1; }
        ImGui.sameLine();
        if (ImGui.smallButton("Snap 4px")) { controls.gridSnap = 4; }
        ImGui.sameLine();
        if (ImGui.smallButton("Snap 9px")) { controls.gridSnap = 9; }
        ImGui.sameLine();
        if (ImGui.smallButton("Snap 18px")) { controls.gridSnap = 18; }
    }

    private void drawCanvasBackground(ImDrawList drawList, float originX, float originY,
                                      float pW, float pH, float zoom) {
        float w = pW * zoom;
        float h = pH * zoom;
        // 1. Draw Panel Background (#C6C6C6)
        int bgCol = ImColor.rgb(198, 198, 198);
        drawList.addRectFilled(originX, originY, originX + w, originY + h, bgCol);

        // 3D Bevel border
        int whiteCol = ImColor.rgb(255, 255, 255);
        int darkCol = ImColor.rgb(55, 55, 55);
        drawList.addRect(originX, originY, originX + w, originY + h, darkCol, 0, 0, 2.0f);
        drawList.addLine(originX, originY, originX + w, originY, whiteCol, 2.0f);
        drawList.addLine(originX, originY, originX, originY + h, whiteCol, 2.0f);

        // Title
        String titleText = controls.jeiMode.get() ? jei.categoryTitle.get() : containerId;
        addScaledText(drawList, originX + 8, originY + 5, ImColor.rgb(64, 64, 64),
                titleText, Math.min(24.0f, 8.0f * zoom));
    }

    private void drawCanvasGrid(ImDrawList drawList, float originX, float originY,
                                float pW, float pH, float zoom) {
        if (!controls.showGrid.get()) {
            return;
        }
        int gridColor = ImColor.rgba(160, 160, 160, 60);
        for (int xi = 0; xi <= pW; xi += 18) {
            float x = originX + xi * zoom;
            drawList.addLine(x, originY, x, originY + pH * zoom, gridColor, 1.0f);
        }
        for (int yi = 0; yi <= pH; yi += 18) {
            float y = originY + yi * zoom;
            drawList.addLine(originX, y, originX + pW * zoom, y, gridColor, 1.0f);
        }
    }

    private void drawGhostInventory(ImDrawList drawList, float originX, float originY,
                                    float pW, float pH, float zoom) {
        if (controls.jeiMode.get() || !controls.showPlayerInventory.get()) {
            return;
        }
        int ghostCol = ImColor.rgba(140, 140, 140, 90);
        float cell = 18.0f * zoom;
        float invX = originX + (pW * zoom - 162.0f * zoom) / 2.0f;
        float invY = originY + (pH - 84.0f) * zoom;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawList.addRect(invX + col * cell, invY + row * cell,
                        invX + col * cell + cell, invY + row * cell + cell,
                        ghostCol, 0, 0, 1.0f);
            }
        }
        float hotbarY = originY + (pH - 24.0f) * zoom;
        for (int col = 0; col < 9; col++) {
            drawList.addRect(invX + col * cell, hotbarY, invX + col * cell + cell, hotbarY + cell,
                    ghostCol, 0, 0, 1.0f);
        }
        addScaledText(drawList, invX, invY - 10.0f * zoom, ImColor.rgb(64, 64, 64),
                "Inventory", Math.min(20.0f, 7.0f * zoom));
    }

    private void drawWidgets(ImDrawList drawList, float originX, float originY, float zoom) {
        long now = System.currentTimeMillis();
        float animProgress = now % 2000L / 2000.0f;
        float flameAnim = 0.5f + 0.5f * (float) Math.sin(now / 150.0);
        for (GuiWidget w : widgets) {
            drawWidget(w, drawList, originX, originY, animProgress, flameAnim, zoom);
        }
    }

    private void drawWidget(GuiWidget w, ImDrawList drawList, float originX, float originY,
                            float animProgress, float flameAnim, float zoom) {
        float wx = originX + w.x * zoom;
        float wy = originY + w.y * zoom;
        float ww = w.width * zoom;
        float wh = w.height * zoom;
        float line = Math.max(1.0f, zoom * 0.5f);
        int whiteCol = ImColor.rgb(255, 255, 255);
        int darkCol = ImColor.rgb(55, 55, 55);
        int midCol = ImColor.rgb(139, 139, 139);

        switch (w.type) {
            case SLOT -> {
                // Slot 3D inset cavity
                drawList.addRectFilled(wx, wy, wx + ww, wy + wh, midCol);
                drawList.addLine(wx, wy, wx + ww, wy, darkCol, line);
                drawList.addLine(wx, wy, wx, wy + wh, darkCol, line);
                drawList.addLine(wx, wy + wh, wx + ww, wy + wh, whiteCol, line);
                drawList.addLine(wx + ww, wy, wx + ww, wy + wh, whiteCol, line);

                // Role badge
                String roleStr = switch (w.slotRole) {
                    case INPUT -> "IN";
                    case OUTPUT -> "OUT";
                    case FUEL -> "FL";
                    case LOCKED -> "LCK";
                    case CATALYST -> "CAT";
                };
                int roleColor = switch (w.slotRole) {
                    case INPUT -> ImColor.rgb(33, 150, 83);
                    case OUTPUT -> ImColor.rgb(242, 153, 74);
                    case FUEL -> ImColor.rgb(235, 87, 87);
                    case LOCKED -> ImColor.rgb(130, 130, 130);
                    case CATALYST -> ImColor.rgb(47, 128, 237);
                };
                float badgeSize = Math.min(18.0f, Math.max(8.0f, wh * 0.42f));
                addScaledText(drawList, wx + 2, wy + 1, roleColor, roleStr, badgeSize);

                if (!w.previewItemId.isEmpty()) {
                    String shortItem = w.previewItemId.contains(":") ? w.previewItemId.split(":")[1] : w.previewItemId;
                    addScaledText(drawList, wx + 2, wy + wh * 0.55f, ImColor.rgb(40, 40, 40),
                            shortItem.substring(0, Math.min(4, shortItem.length())),
                            Math.min(14.0f, Math.max(7.0f, wh * 0.28f)));
                }
            }
            case PROGRESS_ARROW -> {
                drawList.addRectFilled(wx, wy, wx + ww, wy + wh, ImColor.rgba(80, 80, 80, 180));
                drawList.addRect(wx, wy, wx + ww, wy + wh, darkCol, 0, 0, line);
                float fillW = ww * animProgress;
                drawList.addRectFilled(wx, wy, wx + fillW, wy + wh, ImColor.rgba(255, 200, 0, 200));

                String arrIcon = switch (w.rotation) {
                    case 90 -> "v";
                    case 180 -> "<";
                    case 270 -> "^";
                    default -> ">";
                };
                float arrowSize = Math.min(18.0f, Math.max(9.0f, wh * 0.65f));
                addScaledText(drawList, wx + ww * 0.5f - arrowSize * 0.25f,
                        wy + wh * 0.5f - arrowSize * 0.5f, ImColor.rgb(255, 255, 255), arrIcon, arrowSize);
            }
            case FURNACE_FLAME -> {
                drawList.addRectFilled(wx, wy, wx + ww, wy + wh, ImColor.rgba(50, 50, 50, 180));
                drawList.addRect(wx, wy, wx + ww, wy + wh, darkCol, 0, 0, line);
                float fillH = wh * flameAnim;
                drawList.addRectFilled(wx, wy + wh - fillH, wx + ww, wy + wh,
                        ImColor.rgb(255, (int) (120 * flameAnim + 80), 0));
                addScaledText(drawList, wx + 2, wy + 1, ImColor.rgb(255, 255, 255), "F",
                        Math.min(14.0f, Math.max(8.0f, wh * 0.5f)));
            }
            case ENERGY_BAR -> {
                drawList.addRectFilled(wx, wy, wx + ww, wy + wh, ImColor.rgba(30, 30, 30, 220));
                drawList.addRect(wx, wy, wx + ww, wy + wh, darkCol, 0, 0, line);
                float fillH = wh * 0.75f;
                drawList.addRectFilled(wx + 1, wy + wh - fillH, wx + ww - 1, wy + wh - 1,
                        ImColor.rgb(0, 230, 118));
                addScaledText(drawList, wx + 2, wy + 2, ImColor.rgb(255, 255, 255), "FE",
                        Math.min(14.0f, Math.max(8.0f, ww * 0.5f)));
            }
            case FLUID_BAR -> {
                drawList.addRectFilled(wx, wy, wx + ww, wy + wh, ImColor.rgba(30, 30, 30, 220));
                drawList.addRect(wx, wy, wx + ww, wy + wh, darkCol, 0, 0, line);
                float fillH = wh * 0.60f;
                drawList.addRectFilled(wx + 1, wy + wh - fillH, wx + ww - 1, wy + wh - 1,
                        ImColor.rgb(33, 150, 243));
                addScaledText(drawList, wx + 2, wy + 2, ImColor.rgb(255, 255, 255), "mB",
                        Math.min(14.0f, Math.max(8.0f, ww * 0.5f)));
            }
            case ANIMATED_SPRITE -> {
                drawList.addRectFilled(wx, wy, wx + ww, wy + wh, ImColor.rgba(60, 60, 80, 200));
                drawList.addRect(wx, wy, wx + ww, wy + wh, darkCol, 0, 0, line);
                addScaledText(drawList, wx + 2, wy + 2, ImColor.rgb(200, 200, 255), "SPR",
                        Math.min(14.0f, Math.max(8.0f, wh * 0.45f)));
            }
            case BUTTON -> {
                drawList.addRectFilled(wx, wy, wx + ww, wy + wh, ImColor.rgb(180, 180, 180));
                drawList.addRect(wx, wy, wx + ww, wy + wh, darkCol, 0, 0, line);
                addScaledText(drawList, wx + 4, wy + 2, ImColor.rgb(20, 20, 20),
                        w.extra.isEmpty() ? "BTN" : w.extra,
                        Math.min(16.0f, Math.max(8.0f, wh * 0.55f)));
            }
            case LABEL -> {
                int col = ImColor.rgba(w.colorRgba[0], w.colorRgba[1], w.colorRgba[2], w.colorRgba[3]);
                addScaledText(drawList, wx, wy, col, w.extra.isEmpty() ? "Text" : w.extra,
                        Math.min(20.0f, Math.max(9.0f, wh * 0.75f)));
            }
        }

        // Selection highlight
        if (Objects.equals(w, selectedWidget)) {
            int selCol = ImColor.rgb(255, 215, 0);
            drawList.addRect(wx - 2, wy - 2, wx + ww + 2, wy + wh + 2, selCol, 0, 0, 2.0f);
        }
    }

    private void handleCanvasInput(float originX, float originY, float zoom) {
        ImVec2 mousePos = ImGui.getMousePos();
        float mx = mousePos.x;
        float my = mousePos.y;
        boolean leftDown = ImGui.isMouseDown(0);

        if (ImGui.isWindowHovered() && ImGui.isMouseClicked(0)) {
            trySelectWidget(mx, my, originX, originY, zoom);
        }

        if (drag.dragging && leftDown && selectedWidget != null) {
            dragSelected(mx, my, zoom);
        } else if (!leftDown) {
            drag.dragging = false;
        }
    }

    private void trySelectWidget(float mx, float my, float originX, float originY, float zoom) {
        GuiWidget hit = findWidgetAt((mx - originX) / zoom, (my - originY) / zoom);
        if (hit == null) {
            selectWidget(null);
            return;
        }
        selectWidget(hit);
        drag.dragging = true;
        drag.startMouseX = (int) mx;
        drag.startMouseY = (int) my;
        drag.startWidgetX = hit.x;
        drag.startWidgetY = hit.y;
    }

    private @Nullable GuiWidget findWidgetAt(float canvasX, float canvasY) {
        for (int i = widgets.size() - 1; i >= 0; i--) {
            GuiWidget w = widgets.get(i);
            if (canvasX >= w.x && canvasX <= w.x + w.width
                    && canvasY >= w.y && canvasY <= w.y + w.height) {
                return w;
            }
        }
        return null;
    }

    private void dragSelected(float mx, float my, float zoom) {
        float dx = (mx - drag.startMouseX) / zoom;
        float dy = (my - drag.startMouseY) / zoom;
        int newX = drag.startWidgetX + Math.round(dx);
        int newY = drag.startWidgetY + Math.round(dy);

        if (controls.gridSnap > EditorDefaults.MIN_SNAP_GRID) {
            newX = Math.round((float) newX / controls.gridSnap) * controls.gridSnap;
            newY = Math.round((float) newY / controls.gridSnap) * controls.gridSnap;
        }

        selectedWidget.x = Math.max(0, Math.min(controls.panelWidth.get() - selectedWidget.width, newX));
        selectedWidget.y = Math.max(0, Math.min(controls.panelHeight.get() - selectedWidget.height, newY));
        inspector.widgetX.set(selectedWidget.x);
        inspector.widgetY.set(selectedWidget.y);
    }

    private void renderPropertiesInspector(float x, float y, float w, float h) {
        ImGui.setNextWindowPos(x, y, ImGuiCond.Always);
        ImGui.setNextWindowSize(w, h, ImGuiCond.Always);
        if (ImGui.begin("Properties Inspector", EditorDefaults.DOCKED_WINDOW_FLAGS)) {
            if (controls.jeiMode.get()) {
                renderJeiMetadata();
            }
            if (selectedWidget == null) {
                renderCanvasDimensions();
            } else {
                renderSelectedWidgetProperties();
            }
        }
        ImGui.end();
    }

    private void renderJeiMetadata() {
        ImGui.textColored(1.0f, 0.8f, 0.2f, 1.0f, "JEI Category Metadata:");
        ImGui.inputText("Category Title", jei.categoryTitle);
        ImGui.inputText("Icon Item", jei.categoryIcon);
        ImGui.inputText("Catalyst", jei.catalyst);
        ImGui.dragInt("Cook Time (ticks)", jei.cookTime.getData(), 5.0f, 10, 1200);
        ImGui.dragFloat("XP Reward", jei.xp.getData(), 0.1f, 0.0f, 100.0f);
        ImGui.separator();
    }

    private void renderCanvasDimensions() {
        ImGui.textColored(0.7f, 0.7f, 0.7f, 1.0f, "Select a widget on canvas or hierarchy.");
        ImGui.separator();
        ImGui.text("Canvas Dimensions:");
        ImGui.inputInt("Width", controls.panelWidth);
        ImGui.inputInt("Height", controls.panelHeight);
    }

    private void renderSelectedWidgetProperties() {
        ImGui.textColored(0.2f, 0.8f, 1.0f, 1.0f, "Widget: " + selectedWidget.type.name());
        ImGui.separator();
        renderWidgetTransform();
        ImGui.separator();
        renderWidgetTypeProperties();
    }

    private void renderWidgetTransform() {
        renderWidgetGeometry();
        renderRotationButtons();
    }

    private void renderWidgetGeometry() {
        if (ImGui.inputText("ID", inspector.id)) {
            selectedWidget.id = inspector.id.get();
        }
        if (ImGui.dragInt("X", inspector.widgetX.getData(), 1.0f, 0, controls.panelWidth.get())) {
            selectedWidget.x = inspector.widgetX.get();
        }
        if (ImGui.dragInt("Y", inspector.widgetY.getData(), 1.0f, 0, controls.panelHeight.get())) {
            selectedWidget.y = inspector.widgetY.get();
        }
        if (ImGui.dragInt("Width", inspector.widgetW.getData(), 1.0f, 4, controls.panelWidth.get())) {
            selectedWidget.width = inspector.widgetW.get();
        }
        if (ImGui.dragInt("Height", inspector.widgetH.getData(), 1.0f, 4, controls.panelHeight.get())) {
            selectedWidget.height = inspector.widgetH.get();
        }
    }

    private void renderRotationButtons() {
        ImGui.text("Rotation: " + selectedWidget.rotation + "°");
        if (ImGui.button("0°")) { selectedWidget.rotation = 0; }
        ImGui.sameLine();
        if (ImGui.button("90°")) { selectedWidget.rotation = 90; }
        ImGui.sameLine();
        if (ImGui.button("180°")) { selectedWidget.rotation = 180; }
        ImGui.sameLine();
        if (ImGui.button("270°")) { selectedWidget.rotation = 270; }
    }

    private void renderWidgetTypeProperties() {
        if (selectedWidget.type == WidgetType.SLOT) {
            renderSlotProperties();
        } else if (selectedWidget.type == WidgetType.PROGRESS_ARROW
                || selectedWidget.type == WidgetType.ENERGY_BAR
                || selectedWidget.type == WidgetType.FLUID_BAR) {
            renderBarProperties();
        } else if (selectedWidget.type == WidgetType.LABEL || selectedWidget.type == WidgetType.BUTTON) {
            renderTextProperties();
        }
    }

    private void renderSlotProperties() {
        ImGui.textColored(0.4f, 1.0f, 0.4f, 1.0f,
                controls.jeiMode.get() ? "JEI Recipe Slot Role:" : "Slot State-Binding:");
        if (ImGui.beginCombo("Role", selectedWidget.slotRole.name())) {
            for (SlotRole r : SlotRole.values()) {
                if (ImGui.selectable(r.name(), r == selectedWidget.slotRole)) {
                    selectedWidget.slotRole = r;
                    selectedWidget.locked = (r == SlotRole.OUTPUT || r == SlotRole.LOCKED);
                }
            }
            ImGui.endCombo();
        }

        if (ImGui.inputText("Preview Item", inspector.previewItem)) {
            selectedWidget.previewItemId = inspector.previewItem.get();
        }
        if (!controls.jeiMode.get()) {
            selectedWidget.locked = ImGui.checkbox("Locked (Output Slot)", selectedWidget.locked);
        }
    }

    private void renderBarProperties() {
        ImGui.textColored(0.4f, 1.0f, 0.4f, 1.0f, "Bar State-Binding:");
        if (ImGui.inputText("Source Type", inspector.extra)) {
            selectedWidget.extra = inspector.extra.get();
            selectedWidget.barSource = inspector.extra.get();
        }
        if (!controls.jeiMode.get()) {
            if (ImGui.inputText("Current Key", inspector.currentKey)) {
                selectedWidget.currentKey = inspector.currentKey.get();
            }
            if (ImGui.inputText("Max Key", inspector.maxKey)) {
                selectedWidget.maxKey = inspector.maxKey.get();
            }
        }
    }

    private void renderTextProperties() {
        if (ImGui.inputText("Text / Label", inspector.extra)) {
            selectedWidget.extra = inspector.extra.get();
        }
        ImGui.colorEdit4("Color", selectedWidget.colorRgba);
    }

    private void renderCodeExporter(float x, float y, float w, float h) {
        ImGui.setNextWindowPos(x, y, ImGuiCond.Always);
        ImGui.setNextWindowSize(w, h, ImGuiCond.Always);
        if (ImGui.begin("Lua Code Exporter", EditorDefaults.DOCKED_WINDOW_FLAGS)) {

            if (ImGui.button("Copy Lua Code to Clipboard", 220, 26)) {
                copyToClipboard();
            }
            ImGui.sameLine();
            if (ImGui.button("Save to luamods/exported_gui.lua", 240, 26)) {
                saveToFile();
            }

            String code = generateLuaCode();
            ImString codeHolder = new ImString(code);
            ImGui.inputTextMultiline("##LuaOutput", codeHolder, ImGui.getContentRegionAvailX(), ImGui.getContentRegionAvailY() - 10, ImGuiInputTextFlags.ReadOnly);
        }
        ImGui.end();
    }

    private void selectWidget(GuiWidget w) {
        this.selectedWidget = w;
        if (w != null) {
            inspector.id.set(w.id);
            inspector.extra.set(w.extra != null ? w.extra : "");
            inspector.previewItem.set(w.previewItemId != null ? w.previewItemId : "");
            inspector.currentKey.set(w.currentKey != null ? w.currentKey : "");
            inspector.maxKey.set(w.maxKey != null ? w.maxKey : "");
            inspector.widgetX.set(w.x);
            inspector.widgetY.set(w.y);
            inspector.widgetW.set(w.width);
            inspector.widgetH.set(w.height);
        }
    }

    private void addWidget(WidgetType type) {
        int x = 20;
        int y = 20;
        int w = 18;
        int h = 18;
        String id = "widget_" + widgets.size();
        String extra = "";

        switch (type) {
            case SLOT -> {
                w = 18; h = 18;
                id = "slot_" + getSlotCount();
                extra = String.valueOf(getSlotCount());
            }
            case PROGRESS_ARROW -> {
                w = 24; h = 17;
                id = EditorDefaults.DEFAULT_PROGRESS_ID;
                extra = EditorDefaults.DEFAULT_PROGRESS_ID;
            }
            case FURNACE_FLAME -> {
                w = 14; h = 14;
                id = "flame";
                extra = "fuel";
            }
            case ENERGY_BAR -> {
                w = 14; h = 50;
                id = EditorDefaults.DEFAULT_ENERGY_ID;
                extra = EditorDefaults.DEFAULT_ENERGY_ID;
            }
            case FLUID_BAR -> {
                w = 16; h = 50;
                id = "fluid";
                extra = "fluid";
            }
            case ANIMATED_SPRITE -> {
                w = 16; h = 16;
                id = "gear";
            }
            case BUTTON -> {
                w = 40; h = 16;
                id = "btn_start";
                extra = "Start";
            }
            case LABEL -> {
                w = 60; h = 10;
                id = "lbl_status";
                extra = "Status: OK";
            }
        }

        GuiWidget widget = new GuiWidget(type, id, x, y, w, h, 0, extra);
        widgets.add(widget);
        selectWidget(widget);
        notifyStatus("Added " + type.name());
    }

    private int getSlotCount() {
        int count = 0;
        for (GuiWidget w : widgets) {
            if (w.type == WidgetType.SLOT) { count++; }
        }
        return count;
    }

    private void generateGrid(int cols, int rows, int startX, int startY) {
        int baseSlot = getSlotCount();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                addGridSlot(baseSlot + r * cols + c, startX + c * 18, startY + r * 18);
            }
        }
        notifyStatus(String.format("Generated %dx%d slot grid", cols, rows));
    }

    private void addGridSlot(int idx, int x, int y) {
        GuiWidget w = new GuiWidget(WidgetType.SLOT, "slot_" + idx, x, y, 18, 18, 0, String.valueOf(idx));
        widgets.add(w);
    }

    private void duplicateSelected() {
        if (selectedWidget == null) { return; }
        GuiWidget clone = new GuiWidget(selectedWidget.type, selectedWidget.id + "_copy",
                selectedWidget.x + 10, selectedWidget.y + 10, selectedWidget.width, selectedWidget.height,
                selectedWidget.rotation, selectedWidget.extra);
        clone.slotRole = selectedWidget.slotRole;
        clone.previewItemId = selectedWidget.previewItemId;
        clone.locked = selectedWidget.locked;
        clone.barSource = selectedWidget.barSource;
        clone.currentKey = selectedWidget.currentKey;
        clone.maxKey = selectedWidget.maxKey;
        widgets.add(clone);
        selectWidget(clone);
        notifyStatus("Duplicated widget");
    }

    private void deleteSelected() {
        if (selectedWidget == null) { return; }
        widgets.remove(selectedWidget);
        selectWidget(null);
        notifyStatus("Deleted widget");
    }

    // Container templates
    private void applyTemplateSmelter() {
        widgets.clear();
        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_input", 56, 17, 18, 18, 0, "0"));
        widgets.get(0).previewItemId = "minecraft:raw_iron";
        widgets.get(0).slotRole = SlotRole.INPUT;

        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_fuel", 56, 53, 18, 18, 0, "1"));
        widgets.get(1).previewItemId = "minecraft:coal";
        widgets.get(1).slotRole = SlotRole.FUEL;

        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_output", 116, 35, 18, 18, 0, "2"));
        widgets.get(2).previewItemId = "minecraft:iron_ingot";
        widgets.get(2).slotRole = SlotRole.OUTPUT;
        widgets.get(2).locked = true;

        widgets.add(new GuiWidget(WidgetType.FURNACE_FLAME, "flame", 57, 37, 14, 14, 0, "fuel"));
        widgets.add(new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_PROGRESS_ID, 79, 34, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID));
        selectWidget(widgets.get(0));
        notifyStatus("Loaded Smelter template");
    }

    private void applyTemplateCrusher() {
        widgets.clear();
        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_input", 44, 35, 18, 18, 0, "0"));
        widgets.get(0).previewItemId = "minecraft:iron_ore";

        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_out1", 104, 35, 18, 18, 0, "1"));
        widgets.get(1).previewItemId = "minecraft:raw_iron";
        widgets.get(1).slotRole = SlotRole.OUTPUT;
        widgets.get(1).locked = true;

        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_out2", 126, 35, 18, 18, 0, "2"));
        widgets.get(2).previewItemId = "minecraft:cobblestone";
        widgets.get(2).slotRole = SlotRole.OUTPUT;
        widgets.get(2).locked = true;

        widgets.add(new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_PROGRESS_ID, 68, 34, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID));
        widgets.add(new GuiWidget(WidgetType.ENERGY_BAR, EditorDefaults.DEFAULT_ENERGY_ID, 16, 18, 14, 50, 0, EditorDefaults.DEFAULT_ENERGY_ID));
        selectWidget(widgets.get(0));
        notifyStatus("Loaded Crusher template");
    }

    private void applyTemplateAlloySmelter() {
        widgets.clear();
        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_in1", 44, 21, 18, 18, 0, "0"));
        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_in2", 66, 21, 18, 18, 0, "1"));
        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_fuel", 55, 53, 18, 18, 0, "2"));
        widgets.get(2).slotRole = SlotRole.FUEL;

        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_out", 124, 35, 18, 18, 0, "3"));
        widgets.get(3).slotRole = SlotRole.OUTPUT;
        widgets.get(3).locked = true;

        widgets.add(new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_PROGRESS_ID, 90, 34, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID));
        widgets.add(new GuiWidget(WidgetType.ENERGY_BAR, EditorDefaults.DEFAULT_ENERGY_ID, 16, 18, 14, 50, 0, EditorDefaults.DEFAULT_ENERGY_ID));
        selectWidget(widgets.get(0));
        notifyStatus("Loaded Alloy Smelter template");
    }

    private void applyTemplateFluidInfuser() {
        widgets.clear();
        widgets.add(new GuiWidget(WidgetType.FLUID_BAR, "fluid_tank", 18, 18, 16, 50, 0, "fluid"));
        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_input", 54, 35, 18, 18, 0, "0"));
        widgets.add(new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_PROGRESS_ID, 78, 34, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID));
        widgets.add(new GuiWidget(WidgetType.SLOT, "slot_out", 116, 35, 18, 18, 0, "1"));
        widgets.get(2).slotRole = SlotRole.OUTPUT;
        widgets.get(2).locked = true;
        widgets.add(new GuiWidget(WidgetType.ENERGY_BAR, EditorDefaults.DEFAULT_ENERGY_ID, 146, 18, 14, 50, 0, EditorDefaults.DEFAULT_ENERGY_ID));
        selectWidget(widgets.get(0));
        notifyStatus("Loaded Fluid Infuser template");
    }

    // JEI Recipe Templates
    private void applyTemplateJeiSmelting() {
        widgets.clear();
        GuiWidget inSlot = new GuiWidget(WidgetType.SLOT, EditorDefaults.DEFAULT_INPUT_ID, 20, 20, 18, 18, 0, EditorDefaults.DEFAULT_INPUT_ID);
        inSlot.previewItemId = "minecraft:raw_iron";
        inSlot.slotRole = SlotRole.INPUT;
        widgets.add(inSlot);

        GuiWidget flame = new GuiWidget(WidgetType.FURNACE_FLAME, "flame", 21, 42, 14, 14, 0, "fuel");
        widgets.add(flame);

        GuiWidget arrow = new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_ARROW_ID, 55, 20, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID);
        widgets.add(arrow);

        GuiWidget outSlot = new GuiWidget(WidgetType.SLOT, EditorDefaults.DEFAULT_OUTPUT_ID, 100, 20, 18, 18, 0, EditorDefaults.DEFAULT_OUTPUT_ID);
        outSlot.previewItemId = "minecraft:iron_ingot";
        outSlot.slotRole = SlotRole.OUTPUT;
        outSlot.locked = true;
        widgets.add(outSlot);

        selectWidget(inSlot);
        notifyStatus("Loaded JEI Smelting Recipe template");
    }

    private void applyTemplateJeiCrafting() {
        widgets.clear();
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                addCraftingSlot(r, c);
            }
        }
        GuiWidget arrow = new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_ARROW_ID, 78, 24, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID);
        widgets.add(arrow);

        GuiWidget outSlot = new GuiWidget(WidgetType.SLOT, EditorDefaults.DEFAULT_OUTPUT_ID, 112, 24, 18, 18, 0, EditorDefaults.DEFAULT_OUTPUT_ID);
        outSlot.slotRole = SlotRole.OUTPUT;
        outSlot.locked = true;
        widgets.add(outSlot);

        selectWidget(widgets.get(0));
        notifyStatus("Loaded JEI 3x3 Crafting Recipe template");
    }

    private void addCraftingSlot(int row, int col) {
        GuiWidget inSlot = new GuiWidget(WidgetType.SLOT, "in_" + (row * 3 + col),
                15 + col * 18, 6 + row * 18, 18, 18, 0, EditorDefaults.DEFAULT_INPUT_ID);
        inSlot.slotRole = SlotRole.INPUT;
        widgets.add(inSlot);
    }

    private void applyTemplateJeiCrusher() {
        widgets.clear();
        GuiWidget inSlot = new GuiWidget(WidgetType.SLOT, EditorDefaults.DEFAULT_INPUT_ID, 20, 22, 18, 18, 0, EditorDefaults.DEFAULT_INPUT_ID);
        inSlot.slotRole = SlotRole.INPUT;
        widgets.add(inSlot);

        GuiWidget arrow = new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_ARROW_ID, 50, 22, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID);
        widgets.add(arrow);

        GuiWidget out1 = new GuiWidget(WidgetType.SLOT, "out1", 85, 22, 18, 18, 0, EditorDefaults.DEFAULT_OUTPUT_ID);
        out1.slotRole = SlotRole.OUTPUT;
        out1.locked = true;
        widgets.add(out1);

        GuiWidget out2 = new GuiWidget(WidgetType.SLOT, "out2", 108, 22, 18, 18, 0, EditorDefaults.DEFAULT_OUTPUT_ID);
        out2.slotRole = SlotRole.OUTPUT;
        out2.locked = true;
        widgets.add(out2);

        selectWidget(inSlot);
        notifyStatus("Loaded JEI Crusher Recipe template");
    }

    private void applyTemplateJeiAlloy() {
        widgets.clear();
        GuiWidget in1 = new GuiWidget(WidgetType.SLOT, "in1", 20, 12, 18, 18, 0, EditorDefaults.DEFAULT_INPUT_ID);
        in1.slotRole = SlotRole.INPUT;
        widgets.add(in1);

        GuiWidget in2 = new GuiWidget(WidgetType.SLOT, "in2", 20, 34, 18, 18, 0, EditorDefaults.DEFAULT_INPUT_ID);
        in2.slotRole = SlotRole.INPUT;
        widgets.add(in2);

        GuiWidget arrow = new GuiWidget(WidgetType.PROGRESS_ARROW, EditorDefaults.DEFAULT_ARROW_ID, 55, 22, 24, 17, 0, EditorDefaults.DEFAULT_PROGRESS_ID);
        widgets.add(arrow);

        GuiWidget out = new GuiWidget(WidgetType.SLOT, "out", 95, 22, 18, 18, 0, EditorDefaults.DEFAULT_OUTPUT_ID);
        out.slotRole = SlotRole.OUTPUT;
        out.locked = true;
        widgets.add(out);

        selectWidget(in1);
        notifyStatus("Loaded JEI Alloy Smelter Recipe template");
    }

    public String generateLuaCode() {
        if (controls.jeiMode.get()) {
            return generateJeiLuaCode();
        }
        return generateContainerLuaCode();
    }

    private String generateJeiLuaCode() {
        StringBuilder sb = new StringBuilder(4096);
        String id = containerId;
        sb.append("-- ==========================================================================\n"
                + "-- Auto-generated by LuaTweaker Dear ImGui GUI Editor (JEI Mode)\n-- Category UID: ")
            .append(id).append(" (").append(controls.panelWidth.get()).append('x').append(controls.panelHeight.get())
            .append(EditorDefaults.CALL_END + "-- ==========================================================================\n\n"
                    + "local Recipe = require(\"LuaTweaker.Recipe\")\n\n"
                    + "-- 1. Register Custom JEI Recipe Category Layout\nRecipe.NewJeiCategory(\"")
            .append(id).append(EditorDefaults.STRING_ARG_END)
            .append("    :Title(\"").append(jei.categoryTitle.get()).append(EditorDefaults.STRING_ARG_END);

        if (!jei.categoryIcon.get().isBlank()) {
            sb.append("    :Icon(\"").append(jei.categoryIcon.get()).append(EditorDefaults.STRING_ARG_END);
        }
        sb.append("    :Size(").append(controls.panelWidth.get()).append(", ").append(controls.panelHeight.get()).append(EditorDefaults.CALL_END);

        if (!jei.catalyst.get().isBlank()) {
            sb.append("    :Catalyst(\"").append(jei.catalyst.get()).append(EditorDefaults.STRING_ARG_END);
        }

        appendJeiSlots(sb);

        List<String> inItems = new ArrayList<>();
        List<String> outItems = new ArrayList<>();
        collectJeiItems(inItems, outItems);

        sb.append("    :Register()\n\n-- 2. Add Recipes to this JEI Category\nRecipe.AddJeiRecipe(\"")
            .append(id)
            .append("\", {\n    inputs = { ");
        appendItemList(sb, inItems);
        sb.append(" },\n    outputs = { ");
        appendItemList(sb, outItems);
        sb.append(" },\n    cookTime = ").append(jei.cookTime.get()).append(", -- ").append(jei.cookTime.get() / 20)
            .append("s\n    xp = ").append(jei.xp.get()).append("\n})\n");

        return sb.toString();
    }

    private void appendJeiSlots(StringBuilder sb) {
        for (GuiWidget w : widgets) {
            if (w.type == WidgetType.SLOT) {
                boolean isInput = w.slotRole != SlotRole.OUTPUT;
                sb.append("    :Slot(").append(w.x).append(", ").append(w.y).append(", ").append(isInput).append(EditorDefaults.CALL_END);
            } else if (w.type == WidgetType.PROGRESS_ARROW) {
                sb.append("    :Arrow(").append(w.x).append(", ").append(w.y).append(EditorDefaults.CALL_END);
            } else if (w.type == WidgetType.FURNACE_FLAME) {
                sb.append("    :Flame(").append(w.x).append(", ").append(w.y).append(EditorDefaults.CALL_END);
            }
        }
    }

    private void collectJeiItems(List<String> inItems, List<String> outItems) {
        for (GuiWidget w : widgets) {
            if (w.type != WidgetType.SLOT) {
                continue;
            }
            String item = w.previewItemId.isBlank() ? "minecraft:iron_ingot" : w.previewItemId;
            if (w.slotRole == SlotRole.OUTPUT) {
                outItems.add(item);
            } else {
                inItems.add(item);
            }
        }
    }

    private static void appendItemList(StringBuilder sb, List<String> items) {
        for (int i = 0; i < items.size(); i++) {
            sb.append('"').append(items.get(i)).append('"');
            if (i < items.size() - 1) { sb.append(", "); }
        }
    }

    private String generateContainerLuaCode() {
        StringBuilder sb = new StringBuilder(4096);
        String id = containerId;
        sb.append("-- ==========================================================================\n"
                + "-- Auto-generated by LuaTweaker Dear ImGui GUI Editor (Container Mode)\n-- Container: ")
            .append(id).append(" (").append(controls.panelWidth.get()).append('x').append(controls.panelHeight.get())
            .append(EditorDefaults.CALL_END + "-- ==========================================================================\n\n"
                    + "local Content = require(\"LuaTweaker.Content\")\n"
                    + "\nContent.NewBlock(\"")
            .append(id).append(EditorDefaults.STRING_ARG_END)
            .append("    :DisplayName(\"").append(formatDisplayName(id)).append(EditorDefaults.STRING_ARG_END);

        int slotCount = getSlotCount();
        int rows = Math.max(1, (int) Math.ceil(slotCount / 9.0));
        sb.append("    :Container(").append(rows).append(", ").append(Math.min(9, slotCount)).append(", \"drop\")\n");

        appendContainerSlots(sb);
        appendContainerBars(sb);

        sb.append("    :OnTick(function(data)\n"
                + "        local World = require(\"LuaTweaker.World\")\n"
                + "        local pos = { X = data.X, Y = data.Y, Z = data.Z }\n"
                + "        local inv = World:GetContainer(pos)\n"
                + "        if not inv then return end\n\n"
                + "        -- Sample machine processing loop with state-binding\n"
                + "        local input = inv:GetSlot(0)\n"
                + "        if input and input.Count > 0 then\n"
                + "            data.Progress = (data.Progress or 0) + 0.05\n"
                + "            if data.Progress >= 1.0 then\n"
                + "                data.Progress = 0\n"
                + "                inv:ExtractItem(0, 1)\n"
                + "                inv:InsertItem(1, \"minecraft:iron_ingot\", 1)\n"
                + "            end\n"
                + "        else\n"
                + "            data.Progress = 0\n"
                + "        end\n"
                + "    end)\n"
                + "    :Register()\n");

        return sb.toString();
    }

    private void appendContainerSlots(StringBuilder sb) {
        int sIdx = 0;
        for (GuiWidget w : widgets) {
            if (w.type != WidgetType.SLOT) {
                continue;
            }
            sb.append("    :SlotPosition(").append(sIdx).append(", ").append(w.x).append(", ").append(w.y).append(EditorDefaults.CALL_END);
            if (w.locked || w.slotRole == SlotRole.OUTPUT || w.slotRole == SlotRole.LOCKED) {
                sb.append("    :LockSlot(").append(sIdx).append(", true)\n");
            }
            sIdx++;
        }
    }

    private void appendContainerBars(StringBuilder sb) {
        for (GuiWidget w : widgets) {
            if (w.type == WidgetType.PROGRESS_ARROW || w.type == WidgetType.FURNACE_FLAME
                    || w.type == WidgetType.ENERGY_BAR || w.type == WidgetType.FLUID_BAR) {
                String source = (w.extra != null && !w.extra.isBlank()) ? w.extra : EditorDefaults.DEFAULT_PROGRESS_ID;
                sb.append("    :GuiBar(\"").append(w.id).append("\", ")
                  .append(w.x).append(", ").append(w.y).append(", ")
                  .append(w.width).append(", ").append(w.height).append(", \"")
                  .append(source).append(EditorDefaults.STRING_ARG_END);
            } else if (w.type == WidgetType.BUTTON) {
                sb.append("    :Button(\"").append(w.id).append("\", ")
                  .append(w.x).append(", ").append(w.y).append(", ")
                  .append(w.width).append(", ").append(w.height).append(", \"")
                  .append(w.extra).append(EditorDefaults.STRING_ARG_END);
            }
        }
    }

    private void copyToClipboard() {
        String code = generateLuaCode();
        ImGui.setClipboardText(code);
        notifyStatus("Lua code copied to clipboard!");
    }

    private void saveToFile() {
        String code = generateLuaCode();
        File dir = new File("luamods");
        if (!dir.exists()) { dir.mkdirs(); }
        File outFile = new File(dir, "exported_gui.lua");
        try (var writer = Files.newBufferedWriter(outFile.toPath(), StandardCharsets.UTF_8)) {
            writer.write(code);
            notifyStatus("Saved to " + outFile.getPath());
        } catch (IOException e) {
            notifyStatus("Error saving file: " + e.getMessage());
        }
    }

    private void notifyStatus(String msg) {
        this.toast.message = msg;
        this.toast.expireTime = System.currentTimeMillis() + 4000L;
    }

    private String formatDisplayName(String id) {
        String[] parts = id.replace('_', ' ').replace('-', ' ').split("\\s+");
        StringBuilder sb = new StringBuilder(4096);
        for (String p : parts) {
            if (!p.isEmpty()) {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
            }
        }
        return sb.toString().trim();
    }
}
