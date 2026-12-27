-- ================================================================
-- LuaTweaker Test: ImGui 36-slot grid & container-side panel sample
--
-- Demonstrates composing low-level ImGui primitives into a 9x4
-- virtual item grid anchored beside any open vanilla container
-- screen (InventoryScreen, ChestScreen, etc.) using:
--   GetContainerScreenBounds, PushId/PopId, ItemIcon,
--   GetItemRectMin/Max, DrawRectFilled/DrawRect,
--   PushStyleVar/PopStyleVar, BeginDragDropSource/Target, Network.
--
-- Opt-in via config: mod config table `imgui_inventory_demo = { enabled = true }`.
-- ================================================================
local ImGui = require("LuaTweaker.ImGui")

if ImGui:GetVersion() == "unavailable" then
    return true
end

local THIS_MOD = mod
local CONFIG = THIS_MOD and THIS_MOD:GetConfig() or {}
local demoCfg = (type(CONFIG) == "table" and type(CONFIG.imgui_inventory_demo) == "table")
    and CONFIG.imgui_inventory_demo or {}

if demoCfg.enabled ~= true then
    return true
end

local Network = require("LuaTweaker.Network")
local swapEvent = Network and Network:GetOrCreateRemoteEvent("SwapVirtualSlot") or nil

local COLS = 9
local ROWS = 4
local SLOT_COUNT = COLS * ROWS
local SLOT_PX = tonumber(demoCfg.slot_size) or 32
local SLOT_GAP = tonumber(demoCfg.slot_gap) or 4
local PANEL_MARGIN = tonumber(demoCfg.panel_margin) or 12
local COLOR_SLOT_BG = 0xAA1F2329
local COLOR_SLOT_BORDER = 0xFF4A5568
local COLOR_SLOT_HOVER = 0xFF22C55E
local PAYLOAD_TYPE = "LT_VIRTUAL_SLOT"

local slots = {}
for i = 1, SLOT_COUNT do
    slots[i] = nil
end
slots[1] = { id = "minecraft:diamond_sword", count = 1 }
slots[2] = { id = "minecraft:golden_apple", count = 8 }
slots[3] = { id = "minecraft:golden_apple", count = 16 }
slots[10] = { id = "minecraft:ender_pearl", count = 12 }

local function swapSlots(fromIdx, toIdx)
    if fromIdx == toIdx or fromIdx < 1 or toIdx < 1 or fromIdx > SLOT_COUNT or toIdx > SLOT_COUNT then
        return
    end
    slots[fromIdx], slots[toIdx] = slots[toIdx], slots[fromIdx]
    if swapEvent and swapEvent.FireServer then
        swapEvent:FireServer(fromIdx, toIdx)
    end
end

local function drawSlot(slotIndex)
    ImGui:PushId("slot_" .. slotIndex)
    local entry = slots[slotIndex]
    local clicked = false
    if entry ~= nil then
        clicked = ImGui:ItemIcon(entry.id, SLOT_PX, entry.count)
    else
        clicked = ImGui:InvisibleButton("##empty", SLOT_PX, SLOT_PX)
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
        ImGui:SetTooltip(entry.id .. " x" .. tostring(entry.count))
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
            if fromIdx ~= nil then
                swapSlots(fromIdx, slotIndex)
            end
        end
        ImGui:EndDragDropTarget()
    end

    ImGui:PopId()
    return clicked
end

ImGui.OnFrame:Connect(function()
    local bounds = ImGui:GetContainerScreenBounds()
    if bounds == nil then
        return
    end

    local anchorX = bounds.x + bounds.width + PANEL_MARGIN
    local anchorY = bounds.y
    ImGui:SetNextWindowPos(anchorX, anchorY)
    ImGui:SetNextWindowBgAlpha(0.92)

    local open = ImGui:Begin("Side Bag (" .. bounds.screenClass .. ")", true, "AlwaysAutoResize,NoCollapse")
    if open then
        ImGui:PushStyleVarVec2("ItemSpacing", SLOT_GAP, SLOT_GAP)
        for row = 0, ROWS - 1 do
            for col = 0, COLS - 1 do
                local slotIndex = row * COLS + col + 1
                drawSlot(slotIndex)
                if col < COLS - 1 then
                    ImGui:SameLine()
                end
            end
        end
        ImGui:PopStyleVar(1)
    end
    ImGui:End()
end)

print("[LuaTweakerTest] ImGui 36-slot inventory grid sample loaded")
