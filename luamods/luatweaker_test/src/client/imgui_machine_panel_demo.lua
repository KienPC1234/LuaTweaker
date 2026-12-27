-- ================================================================
-- LuaTweaker Test: Machine Control Panel (ImGui + Container Screen)
--
-- Displays an ImGui side panel anchored right beside any open
-- CustomContainerScreen (e.g. luatweaker:crystal_infuser), while
-- keeping the real container slots, player inventory, and JEI clean:
--   * Uses GetContainerScreenBounds() + GetGuiScale()
--   * Reports its rectangle to JEI via Recipe.SetJeiExtraArea()
--   * Interactive 4x2 drag-and-drop ImGui item slots (PushId/ItemIcon)
--   * Opens Crystal Infusion JEI recipes with one click
-- ================================================================
local ImGui = require("LuaTweaker.ImGui")

if ImGui:GetVersion() == "unavailable" then
    return true
end

local Recipe = require("LuaTweaker.Recipe")
local EXTRA_AREA_KEY = "imgui_machine_panel"
local PANEL_MARGIN_PX = 12
local PANEL_WIDTH_PX = 216
local PANEL_HEIGHT_PX = 315
local REDSTONE_MODES = { "Ignore", "High", "Low" }
local SLOT_COLS = 4
local SLOT_ROWS = 2
local SLOT_COUNT = SLOT_COLS * SLOT_ROWS
local SLOT_PX = 30
local SLOT_GAP = 6
local PAYLOAD_TYPE = "LT_MACHINE_SLOT"
local COLOR_SLOT_BG = 0xAA1F2329
local COLOR_SLOT_BORDER = 0xFF4A5568
local COLOR_SLOT_HOVER = 0xFF22C55E

local overclock = 1.0
local autoEject = true
local redstoneMode = 1
local powerHistory = {}
local areaActive = false

local slots = {}
for i = 1, SLOT_COUNT do
    slots[i] = nil
end
slots[1] = { id = "luatweaker:crystal_shard", count = 2 }
slots[2] = { id = "minecraft:redstone", count = 1 }
slots[3] = { id = "minecraft:amethyst_shard", count = 1 }
slots[4] = { id = "minecraft:diamond", count = 1 }

local function clearJeiArea()
    if areaActive and Recipe and Recipe.RemoveJeiExtraArea then
        Recipe.RemoveJeiExtraArea(EXTRA_AREA_KEY)
        areaActive = false
    end
end

local function drawSlot(slotIndex)
    ImGui:PushId("mslot_" .. slotIndex)
    local entry = slots[slotIndex]
    if entry ~= nil then
        ImGui:ItemIcon(entry.id, SLOT_PX, entry.count)
    else
        ImGui:InvisibleButton("##empty", SLOT_PX, SLOT_PX)
    end

    local rectMin = ImGui:GetItemRectMin()
    local rectMax = ImGui:GetItemRectMax()
    local hovered = ImGui:IsItemHovered()
    if rectMin ~= nil and rectMax ~= nil then
        ImGui:DrawRectFilled(rectMin[1], rectMin[2], rectMax[1], rectMax[2], COLOR_SLOT_BG, 4.0)
        local borderColor = hovered and COLOR_SLOT_HOVER or COLOR_SLOT_BORDER
        ImGui:DrawRect(rectMin[1], rectMin[2], rectMax[1], rectMax[2], borderColor, 4.0, hovered and 2.0 or 1.0)
    end

    if entry ~= nil and hovered then
        ImGui:SetTooltip(entry.id .. " x" .. tostring(entry.count) .. " (drag to swap)")
    end

    if entry ~= nil and ImGui:BeginDragDropSource() then
        ImGui:SetDragDropPayload(PAYLOAD_TYPE, tostring(slotIndex))
        ImGui:Text(entry.id .. " x" .. tostring(entry.count))
        ImGui:EndDragDropSource()
    end

    if ImGui:BeginDragDropTarget() then
        local payload = ImGui:AcceptDragDropPayload(PAYLOAD_TYPE)
        if payload ~= nil then
            local fromIdx = tonumber(payload)
            if fromIdx ~= nil and fromIdx ~= slotIndex and fromIdx >= 1 and fromIdx <= SLOT_COUNT then
                slots[fromIdx], slots[slotIndex] = slots[slotIndex], slots[fromIdx]
            end
        end
        ImGui:EndDragDropTarget()
    end

    ImGui:PopId()
end

ImGui.OnFrame:Connect(function()
    local bounds = ImGui:GetContainerScreenBounds()
    if bounds == nil or bounds.screenClass ~= "CustomContainerScreen" or bounds.title ~= "Crystal Infuser" then
        clearJeiArea()
        return
    end

    local anchorX = bounds.x + bounds.width + PANEL_MARGIN_PX
    local anchorY = bounds.y
    local guiScale = ImGui:GetGuiScale()
    if guiScale == nil or guiScale <= 0 then
        guiScale = 1.0
    end

    if Recipe and Recipe.SetJeiExtraArea then
        Recipe.SetJeiExtraArea(
            EXTRA_AREA_KEY,
            math.floor(anchorX / guiScale),
            math.floor(anchorY / guiScale),
            math.ceil(PANEL_WIDTH_PX / guiScale),
            math.ceil(PANEL_HEIGHT_PX / guiScale)
        )
        areaActive = true
    end

    ImGui:SetNextWindowPos(anchorX, anchorY)
    ImGui:SetNextWindowSize(PANEL_WIDTH_PX, PANEL_HEIGHT_PX)
    ImGui:SetNextWindowBgAlpha(0.94)

    local open = ImGui:Begin("Machine Control", true, "NoCollapse,NoResize")
    if open then
        ImGui:Text("Crystal Infuser")
        ImGui:Separator()

        overclock = ImGui:SliderFloat("Overclock", overclock, 0.5, 4.0)
        autoEject = ImGui:Checkbox("Auto-Eject", autoEject)
        redstoneMode = ImGui:Combo("Redstone", redstoneMode, REDSTONE_MODES)

        local load = 40.0 * overclock * overclock
        powerHistory[#powerHistory + 1] = load
        if #powerHistory > 48 then
            table.remove(powerHistory, 1)
        end
        ImGui:PlotLines("FE/t", powerHistory)

        ImGui:Separator()
        ImGui:Text("Drag & Drop Slots:")
        ImGui:PushStyleVarVec2("ItemSpacing", SLOT_GAP, SLOT_GAP)
        for row = 0, SLOT_ROWS - 1 do
            for col = 0, SLOT_COLS - 1 do
                local slotIndex = row * SLOT_COLS + col + 1
                drawSlot(slotIndex)
                if col < SLOT_COLS - 1 then
                    ImGui:SameLine()
                end
            end
        end
        ImGui:PopStyleVar(1)

        ImGui:Separator()
        if ImGui:Button("View JEI Recipes") then
            if Recipe and Recipe.ShowJeiCategories then
                local ok = Recipe.ShowJeiCategories({ "luatweaker:crystal_infusion" })
                print("[MachinePanel] ShowJeiCategories(luatweaker:crystal_infusion) -> " .. tostring(ok))
            end
        end
    end
    ImGui:End()
end)

print("[LuaTweakerTest] Machine ImGui side panel loaded (open Crystal Infuser to view)")
