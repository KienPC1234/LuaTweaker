-- ================================================================
-- LuaTweaker Test: Arcane Storage terminal beside the real MC UI
--
-- Only appears on the Arcane Storage block screen (title
-- "Arcane Storage", luatweaker:imgui_chest). The MC inventory UI
-- stays fully vanilla; this ImGui panel is the storage list:
--   * drag an item from the MC inventory into the Input box (or
--     anywhere over this panel while holding it) -> store
--   * click a stored row -> stack goes onto the vanilla cursor
--   * drag a stored row onto a real MC slot -> move/swap into that slot
--   * shift + click a stored row -> straight into the player inventory
--
-- The server (imgui_storage.lua) owns SNBT stack data; item moves use
-- vanilla ClickType rules so NBT, stack limits and slot rules stay real.
-- ================================================================
local ImGui = require("LuaTweaker.ImGui")

if ImGui:GetVersion() == "unavailable" then
    return true
end

local Network = require("LuaTweaker.Network")
local recipeOk, Recipe = pcall(require, "LuaTweaker.Recipe")
if not recipeOk then
    Recipe = nil
end

local THIS_MOD = mod
local CONFIG = THIS_MOD and THIS_MOD:GetConfig() or {}
local storageCfg = (type(CONFIG) == "table" and type(CONFIG.imgui_storage) == "table")
    and CONFIG.imgui_storage or {}

if storageCfg.enabled == false then
    return true
end

local PANEL_WIDTH = math.max(200, tonumber(storageCfg.panel_width) or 260)
local PANEL_MARGIN = math.max(0, tonumber(storageCfg.panel_margin) or 12)
local LIST_HEIGHT = math.max(80, tonumber(storageCfg.list_height) or 190)
local ROW_HEIGHT = math.max(20, tonumber(storageCfg.row_height) or 28)
local INPUT_SIZE = math.max(32, tonumber(storageCfg.input_size) or 46)
local SHOW_TOOLTIPS = storageCfg.show_tooltips ~= false
local ROW_ICON_SIZE = math.max(16, ROW_HEIGHT - 4)
local PANEL_TITLE = "Arcane Storage"
local PLAYER_MENU_SLOTS = 36

local PAYLOAD_TYPE = "LT_IMGUI_STORAGE_ROW"
local EXTRA_AREA_KEY = "imgui_storage_panel"
local KEY_LEFT_SHIFT = 340
local KEY_RIGHT_SHIFT = 344
local COLOR_INPUT_BG = 0xCC1B1F27
local COLOR_INPUT_BORDER = 0xFF4A5568
local COLOR_INPUT_HOVER = 0xFF22C55E
local COLOR_INPUT_READY = 0xFFFACC15
local COLOR_INPUT_TEXT = 0xFF94A3B8

local event = Network and Network:GetOrCreateRemoteEvent("luatweaker_test:ImGuiStorage") or nil
if event == nil then
    print("[LuaTweakerTest] ImGui storage skipped: Network unavailable")
    return true
end

local entries = {}
local panelVisible = false
local draggingIndex = nil
local previousMouseDown = false
local depositInFlight = false
local jeiAreaActive = false

if Recipe and Recipe.RemoveJeiExtraArea then
    Recipe.RemoveJeiExtraArea(EXTRA_AREA_KEY)
end

local function clearJeiArea()
    if jeiAreaActive and Recipe and Recipe.RemoveJeiExtraArea then
        Recipe.RemoveJeiExtraArea(EXTRA_AREA_KEY)
    end
    jeiAreaActive = false
end

local function shortItemName(itemId)
    local sep = string.find(itemId, ":", 1, true)
    if sep ~= nil then
        return string.sub(itemId, sep + 1)
    end
    return itemId
end

event.OnClientEvent:Connect(function(action, payload)
    if action == "sync" and type(payload) == "table" then
        entries = payload
    end
end)

local function fire(action, ...)
    event:FireServer(action, ...)
end

local function drawStoredRow(index, entry, shiftDown)
    ImGui:PushId("storage_row_" .. index)
    local clicked = ImGui:ItemIcon(entry.id, ROW_ICON_SIZE, entry.count)
    local hovered = ImGui:IsItemHovered()

    if hovered and SHOW_TOOLTIPS then
        ImGui:SetTooltip(entry.id .. " x" .. tostring(entry.count))
    end

    if ImGui:BeginDragDropSource() then
        ImGui:SetDragDropPayload(PAYLOAD_TYPE, tostring(index))
        ImGui:Text(entry.id .. " x" .. tostring(entry.count))
        draggingIndex = index
        ImGui:EndDragDropSource()
    end

    ImGui:SameLine()
    ImGui:Text(shortItemName(entry.id))
    ImGui:SameLine()
    ImGui:TextDisabled("x" .. tostring(entry.count))
    ImGui:PopId()

    if clicked then
        if shiftDown then
            fire("withdraw_inventory", index)
        else
            fire("withdraw_cursor", index)
        end
    end
end

ImGui.OnFrame:Connect(function()
    local bounds = ImGui:GetContainerScreenBounds()
    if bounds == nil or bounds.title ~= PANEL_TITLE then
        clearJeiArea()
        panelVisible = false
        draggingIndex = nil
        previousMouseDown = false
        depositInFlight = false
        return
    end

    local slotCount = ImGui:GetContainerSlotCount()
    if slotCount ~= PLAYER_MENU_SLOTS then
        clearJeiArea()
        return
    end

    if not panelVisible then
        panelVisible = true
        fire("request")
    end

    local mouseX = ImGui:GetMousePosX()
    local mouseY = ImGui:GetMousePosY()
    local mouseDown = ImGui:IsMouseDown(0)
    local mouseClicked = ImGui:IsMouseClicked(0)
    local releasedNow = previousMouseDown and not mouseDown
    local carried = ImGui:GetCarriedItem()
    local hoveredSlot = ImGui:GetContainerSlotAt(mouseX, mouseY)
    local shiftDown = UserInputService:IsKeyDown(KEY_LEFT_SHIFT)
        or UserInputService:IsKeyDown(KEY_RIGHT_SHIFT)

    if carried == nil then
        depositInFlight = false
    end

    local display = ImGui:GetDisplaySize()
    local anchorX = bounds.x + bounds.width + PANEL_MARGIN
    if anchorX + PANEL_WIDTH > display[1] then
        anchorX = bounds.x - PANEL_WIDTH - PANEL_MARGIN
    end
    anchorX = math.max(0, math.floor(anchorX))
    local anchorY = math.max(0, math.floor(bounds.y))

    ImGui:SetNextWindowPos(anchorX, anchorY)
    ImGui:SetNextWindowBgAlpha(0.98)
    local open = ImGui:Begin(PANEL_TITLE, true, "NoTitleBar,NoResize,NoMove,NoCollapse,AlwaysAutoResize")
    if open then
        if Recipe and Recipe.SetJeiExtraArea then
            local guiScale = ImGui:GetGuiScale()
            if guiScale == nil or guiScale <= 0 then
                guiScale = 1.0
            end
            Recipe.SetJeiExtraArea(
                EXTRA_AREA_KEY,
                math.floor(ImGui:GetWindowPosX() / guiScale),
                math.floor(ImGui:GetWindowPosY() / guiScale),
                math.ceil(ImGui:GetWindowWidth() / guiScale),
                math.ceil(ImGui:GetWindowHeight() / guiScale)
            )
            jeiAreaActive = true
        end
        local panelHovered = ImGui:IsWindowHovered()
        ImGui:Text(PANEL_TITLE)
        ImGui:TextDisabled("Stored: " .. tostring(#entries) .. " stack(s)")
        ImGui:Separator()

        local childOpen = ImGui:BeginChild("##storage_list", PANEL_WIDTH - 16, LIST_HEIGHT)
        if childOpen then
            if #entries == 0 then
                ImGui:TextDisabled("Empty - store an item from your inventory")
            else
                for i = 1, #entries do
                    drawStoredRow(i, entries[i], shiftDown)
                end
            end
        end
        ImGui:EndChild()

        ImGui:Separator()
        ImGui:Text("Input (drop / click to store)")
        local inputWidth = PANEL_WIDTH - 28
        local inputClicked = ImGui:InvisibleButton("##storage_input", inputWidth, INPUT_SIZE)
        local rectMin = ImGui:GetItemRectMin()
        local rectMax = ImGui:GetItemRectMax()
        local inputHovered = ImGui:IsItemHovered()
        if rectMin ~= nil and rectMax ~= nil then
            ImGui:DrawRectFilled(rectMin[1], rectMin[2], rectMax[1], rectMax[2], COLOR_INPUT_BG, 4.0)
            local borderColor = COLOR_INPUT_BORDER
            if carried ~= nil and inputHovered then
                borderColor = COLOR_INPUT_READY
            elseif inputHovered then
                borderColor = COLOR_INPUT_HOVER
            end
            ImGui:DrawRect(rectMin[1], rectMin[2], rectMax[1], rectMax[2],
                borderColor, 4.0, (carried ~= nil and inputHovered) and 2.5 or 1.5)
            local label = carried ~= nil and "Click or drop to store" or "Drop item here"
            local labelSize = ImGui:CalcTextSize(label)
            local textX = rectMin[1] + (rectMax[1] - rectMin[1] - labelSize[1]) * 0.5
            local textY = rectMin[2] + (rectMax[2] - rectMin[2] - labelSize[2]) * 0.5
            ImGui:DrawText(textX, textY, COLOR_INPUT_TEXT, label)
        end
        if inputHovered and carried ~= nil and SHOW_TOOLTIPS then
            ImGui:SetTooltip("Drop to store " .. carried.id .. " x" .. tostring(carried.count))
        end

        if carried ~= nil then
            ImGui:Text("Carrying: " .. carried.id .. " x" .. tostring(carried.count))
        else
            ImGui:TextDisabled("Nothing on cursor")
        end

        ImGui:BeginDisabled(carried == nil or depositInFlight)
        if ImGui:Button("Store Carried") and carried ~= nil and not depositInFlight then
            depositInFlight = true
            fire("deposit")
        end
        ImGui:EndDisabled()

        local dropOnPanel = panelHovered and mouseDown
        local dropOnInput = inputHovered
            and (inputClicked or mouseClicked or mouseDown or releasedNow)
        if carried ~= nil and not depositInFlight and (dropOnInput or dropOnPanel) then
            depositInFlight = true
            fire("deposit")
        end

        if draggingIndex ~= nil then
            ImGui:Separator()
            if hoveredSlot > 0 then
                ImGui:Text("Release to move into MC slot #" .. tostring(hoveredSlot))
            else
                ImGui:TextDisabled("Drag over a real MC slot to move")
            end
        end
    end
    ImGui:End()

    if not mouseDown and not mouseClicked then
        depositInFlight = false
    end

    if draggingIndex ~= nil and not mouseDown then
        if hoveredSlot > 0 then
            fire("withdraw_slot", draggingIndex, hoveredSlot - 1)
        end
        draggingIndex = nil
    end

    previousMouseDown = mouseDown
end)

print("[LuaTweakerTest] ImGui storage terminal loaded (right-click Arcane Storage)")
