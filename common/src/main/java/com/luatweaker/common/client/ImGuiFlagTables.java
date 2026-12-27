package com.luatweaker.common.client;

import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiInputTextFlags;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiTableColumnFlags;
import imgui.flag.ImGuiTableFlags;
import imgui.flag.ImGuiWindowFlags;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Name-to-constant tables for the ImGui string DSL exposed to Lua.
 *
 * <p>Each Lua-visible name maps to the real Dear ImGui constant, so a typo fails loudly in
 * {@link MinecraftClientPlatform} instead of silently producing {@code 0}. Keeping the tables
 * here leaves the parser on the platform class branch-free.</p>
 */
final class ImGuiFlagTables {

    private static final String NONE = "None";

    private ImGuiFlagTables() {
    }

    static @NotNull Map<String, Integer> windowFlags() {
        return Map.ofEntries(
                Map.entry(NONE, ImGuiWindowFlags.None),
                Map.entry("NoTitleBar", ImGuiWindowFlags.NoTitleBar),
                Map.entry("NoResize", ImGuiWindowFlags.NoResize),
                Map.entry("NoMove", ImGuiWindowFlags.NoMove),
                Map.entry("NoScrollbar", ImGuiWindowFlags.NoScrollbar),
                Map.entry("NoCollapse", ImGuiWindowFlags.NoCollapse),
                Map.entry("AlwaysAutoResize", ImGuiWindowFlags.AlwaysAutoResize),
                Map.entry("NoBackground", ImGuiWindowFlags.NoBackground),
                Map.entry("NoMouseInputs", ImGuiWindowFlags.NoMouseInputs),
                Map.entry("MenuBar", ImGuiWindowFlags.MenuBar),
                Map.entry("HorizontalScrollbar", ImGuiWindowFlags.HorizontalScrollbar),
                Map.entry("NoFocusOnAppearing", ImGuiWindowFlags.NoFocusOnAppearing),
                Map.entry("NoBringToFrontOnFocus", ImGuiWindowFlags.NoBringToFrontOnFocus),
                Map.entry("AlwaysVerticalScrollbar", ImGuiWindowFlags.AlwaysVerticalScrollbar),
                Map.entry("AlwaysHorizontalScrollbar", ImGuiWindowFlags.AlwaysHorizontalScrollbar),
                Map.entry("NoNavInputs", ImGuiWindowFlags.NoNavInputs),
                Map.entry("NoDecoration", ImGuiWindowFlags.NoDecoration));
    }

    static @NotNull Map<String, Integer> tableFlags() {
        return Map.ofEntries(
                Map.entry(NONE, ImGuiTableFlags.None),
                Map.entry("Resizable", ImGuiTableFlags.Resizable),
                Map.entry("Reorderable", ImGuiTableFlags.Reorderable),
                Map.entry("Hideable", ImGuiTableFlags.Hideable),
                Map.entry("Sortable", ImGuiTableFlags.Sortable),
                Map.entry("NoSavedSettings", ImGuiTableFlags.NoSavedSettings),
                Map.entry("RowBg", ImGuiTableFlags.RowBg),
                Map.entry("Borders", ImGuiTableFlags.Borders),
                Map.entry("SizingFixedFit", ImGuiTableFlags.SizingFixedFit),
                Map.entry("SizingStretchProp", ImGuiTableFlags.SizingStretchProp),
                Map.entry("ScrollX", ImGuiTableFlags.ScrollX),
                Map.entry("ScrollY", ImGuiTableFlags.ScrollY));
    }

    static @NotNull Map<String, Integer> tableColumnFlags() {
        return Map.ofEntries(
                Map.entry(NONE, ImGuiTableColumnFlags.None),
                Map.entry("WidthFixed", ImGuiTableColumnFlags.WidthFixed),
                Map.entry("WidthStretch", ImGuiTableColumnFlags.WidthStretch),
                Map.entry("NoResize", ImGuiTableColumnFlags.NoResize),
                Map.entry("NoReorder", ImGuiTableColumnFlags.NoReorder),
                Map.entry("NoHide", ImGuiTableColumnFlags.NoHide),
                Map.entry("NoSort", ImGuiTableColumnFlags.NoSort),
                Map.entry("NoHeaderLabel", ImGuiTableColumnFlags.NoHeaderLabel));
    }

    static @NotNull Map<String, Integer> inputFlags() {
        return Map.ofEntries(
                Map.entry(NONE, ImGuiInputTextFlags.None),
                Map.entry("CharsDecimal", ImGuiInputTextFlags.CharsDecimal),
                Map.entry("CharsHexadecimal", ImGuiInputTextFlags.CharsHexadecimal),
                Map.entry("Password", ImGuiInputTextFlags.Password),
                Map.entry("NoUndoRedo", ImGuiInputTextFlags.NoUndoRedo));
    }

    static @NotNull Map<String, Integer> colors() {
        return Map.ofEntries(
                Map.entry("Text", ImGuiCol.Text),
                Map.entry("TextDisabled", ImGuiCol.TextDisabled),
                Map.entry("WindowBg", ImGuiCol.WindowBg),
                Map.entry("Button", ImGuiCol.Button),
                Map.entry("ButtonHovered", ImGuiCol.ButtonHovered),
                Map.entry("ButtonActive", ImGuiCol.ButtonActive),
                Map.entry("FrameBg", ImGuiCol.FrameBg),
                Map.entry("FrameBgHovered", ImGuiCol.FrameBgHovered),
                Map.entry("FrameBgActive", ImGuiCol.FrameBgActive),
                Map.entry("Header", ImGuiCol.Header),
                Map.entry("HeaderHovered", ImGuiCol.HeaderHovered),
                Map.entry("HeaderActive", ImGuiCol.HeaderActive),
                Map.entry("CheckMark", ImGuiCol.CheckMark),
                Map.entry("SliderGrab", ImGuiCol.SliderGrab),
                Map.entry("SliderGrabActive", ImGuiCol.SliderGrabActive),
                Map.entry("TitleBg", ImGuiCol.TitleBg),
                Map.entry("TitleBgActive", ImGuiCol.TitleBgActive),
                Map.entry("Separator", ImGuiCol.Separator),
                Map.entry("Border", ImGuiCol.Border));
    }

    static @NotNull Map<String, Integer> styleVarFloats() {
        return Map.ofEntries(
                Map.entry("Alpha", ImGuiStyleVar.Alpha),
                Map.entry("DisabledAlpha", ImGuiStyleVar.DisabledAlpha),
                Map.entry("WindowRounding", ImGuiStyleVar.WindowRounding),
                Map.entry("WindowBorderSize", ImGuiStyleVar.WindowBorderSize),
                Map.entry("ChildRounding", ImGuiStyleVar.ChildRounding),
                Map.entry("ChildBorderSize", ImGuiStyleVar.ChildBorderSize),
                Map.entry("PopupRounding", ImGuiStyleVar.PopupRounding),
                Map.entry("PopupBorderSize", ImGuiStyleVar.PopupBorderSize),
                Map.entry("FrameRounding", ImGuiStyleVar.FrameRounding),
                Map.entry("FrameBorderSize", ImGuiStyleVar.FrameBorderSize),
                Map.entry("IndentSpacing", ImGuiStyleVar.IndentSpacing),
                Map.entry("ScrollbarSize", ImGuiStyleVar.ScrollbarSize),
                Map.entry("ScrollbarRounding", ImGuiStyleVar.ScrollbarRounding),
                Map.entry("GrabMinSize", ImGuiStyleVar.GrabMinSize),
                Map.entry("GrabRounding", ImGuiStyleVar.GrabRounding),
                Map.entry("TabRounding", ImGuiStyleVar.TabRounding));
    }

    static @NotNull Map<String, Integer> styleVarVec2s() {
        return Map.ofEntries(
                Map.entry("WindowPadding", ImGuiStyleVar.WindowPadding),
                Map.entry("WindowMinSize", ImGuiStyleVar.WindowMinSize),
                Map.entry("WindowTitleAlign", ImGuiStyleVar.WindowTitleAlign),
                Map.entry("FramePadding", ImGuiStyleVar.FramePadding),
                Map.entry("ItemSpacing", ImGuiStyleVar.ItemSpacing),
                Map.entry("ItemInnerSpacing", ImGuiStyleVar.ItemInnerSpacing),
                Map.entry("CellPadding", ImGuiStyleVar.CellPadding),
                Map.entry("ButtonTextAlign", ImGuiStyleVar.ButtonTextAlign),
                Map.entry("SelectableTextAlign", ImGuiStyleVar.SelectableTextAlign));
    }
}
