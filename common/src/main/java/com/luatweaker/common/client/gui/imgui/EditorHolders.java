package com.luatweaker.common.client.gui.imgui;

import imgui.type.ImBoolean;
import imgui.type.ImFloat;
import imgui.type.ImInt;
import imgui.type.ImString;

/**
 * Grouped mutable widget buffers and transient UI state for {@link ImGuiGuiEditor}.
 */
interface EditorHolders {

    final class EditorControls {
        final ImBoolean jeiMode = new ImBoolean(false);
        final ImInt panelWidth = new ImInt(176);
        final ImInt panelHeight = new ImInt(166);
        final ImBoolean showGrid = new ImBoolean(true);
        final ImBoolean showPlayerInventory = new ImBoolean(true);
        int gridSnap = 18;
    }

    final class JeiMetadata {
        final ImString categoryTitle = new ImString(64);
        final ImString categoryIcon = new ImString(128);
        final ImString catalyst = new ImString(128);
        final ImInt cookTime = new ImInt(100);
        final ImFloat xp = new ImFloat(1.0f);
    }

    final class InspectorBuffers {
        final ImString id = new ImString(64);
        final ImString extra = new ImString(128);
        final ImString previewItem = new ImString(128);
        final ImString currentKey = new ImString(64);
        final ImString maxKey = new ImString(64);
        final ImInt widgetX = new ImInt();
        final ImInt widgetY = new ImInt();
        final ImInt widgetW = new ImInt();
        final ImInt widgetH = new ImInt();
    }

    final class DragState {
        boolean dragging;
        int startMouseX;
        int startMouseY;
        int startWidgetX;
        int startWidgetY;
    }

    final class ToastState {
        String message = "";
        long expireTime;
    }
}
