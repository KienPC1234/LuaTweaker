package com.luatweaker.common.client.gui.imgui;

import imgui.flag.ImGuiWindowFlags;

/**
 * Constants shared by the visual GUI editor and its widget templates.
 */
final class EditorDefaults {

    static final String DEFAULT_PROGRESS_ID = "progress";
    static final String DEFAULT_ENERGY_ID = "energy";
    static final String DEFAULT_INPUT_ID = "input";
    static final String DEFAULT_ARROW_ID = "arrow";
    static final String DEFAULT_OUTPUT_ID = "output";
    static final int MIN_SNAP_GRID = 1;
    static final String CALL_END = ")\n";
    static final String STRING_ARG_END = "\")\n";
    static final int DOCKED_WINDOW_FLAGS =
            ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.NoMove | ImGuiWindowFlags.NoResize;

    private EditorDefaults() {
    }
}
