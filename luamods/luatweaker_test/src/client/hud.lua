-- ================================================================
-- LuaTweaker Test: Client HUD
-- Mana bar + Skill cooldown indicators
-- ================================================================
local GuiService = require("LuaTweaker.GuiService")
local Network = require("LuaTweaker.Network")
local Storage = require("LuaTweaker.Storage")

-- A universal mod's main.lua also runs on a dedicated server, where GuiService has no
-- OnRenderHUD signal. Bail out instead of failing the whole mod load.
if type(GuiService.OnRenderHUD) ~= "table" then
    print("[LuaTweakerTest] Client HUD skipped: no HUD renderer on this side")
    return true
end
local sessionStorage = Storage:GetSessionStorage()

local THIS_MOD = mod
local CONFIG = THIS_MOD and THIS_MOD:GetConfig() or {}

local function getConfig()
    return CONFIG
end

local skillSyncEvent = Network:GetOrCreateRemoteEvent("ArcaneSkillSync")
local manaSyncEvent = Network:GetOrCreateRemoteEvent("ArcaneManaSync")
local lastCastSkill = nil
local lastCastTime = 0

skillSyncEvent.OnClientEvent:Connect(function(skillName, action)
    if action == "cast" then
        lastCastSkill = skillName
        lastCastTime = task.getTimeClock()
    end
end)

-- Update cached mana whenever the server broadcasts it (server fires this every ~1s).
manaSyncEvent.OnClientEvent:Connect(function(mana, maxMana)
    if mana ~= nil then
        sessionStorage:SetAsync("luatweaker_test.client.mana", mana)
    end
    if maxMana ~= nil then
        sessionStorage:SetAsync("luatweaker_test.client.max_mana", maxMana)
    end
end)

local skillOrder = { "crystal_bolt", "frost_nova", "arcane_shield", "meteor_strike" }

local skillDisplayNames = {
    crystal_bolt = "1",
    frost_nova = "2",
    arcane_shield = "3",
    meteor_strike = "4"
}

local skillColors = {
    crystal_bolt = 0x44AAFF,
    frost_nova = 0x88DDFF,
    arcane_shield = 0x6644CC,
    meteor_strike = 0xFF4400
}

GuiService.OnRenderHUD:Connect(function(dt)
    local cfg = getConfig()
    local hudCfg = cfg.hud

    -- HUD can be fully disabled via luaconfig/luatweaker_test.json (hud.enabled).
    -- The mana bar + skill slot numbers ("1".."4") are off by default.
    if hudCfg == nil or hudCfg.enabled == false then
        return
    end

    local size = GuiService:GetScreenSize()
    local screenWidth, screenHeight = 0, 0
    if type(size) == "table" or type(size) == "userdata" then
        screenWidth = size.Width or size[1] or size[0] or 1920
        screenHeight = size.Height or size[2] or size[1] or 1080
    end
    if type(screenWidth) == "table" or type(screenWidth) == "userdata" then
        screenWidth = 1920 -- Fallback if somehow width is a table
    end
    if type(screenHeight) == "table" or type(screenHeight) == "userdata" then
        screenHeight = 1080
    end

    -- ==== MANA BAR ====
    local barX = math.max(4, math.min(hudCfg.mana_bar_x or 10, screenWidth - 24))
    local barY = math.max(4, math.min(hudCfg.mana_bar_y or 50, screenHeight - 24))
    local barW = math.max(40, math.min(hudCfg.mana_bar_width or 120, screenWidth - barX - 6))
    local barH = hudCfg.mana_bar_height or 10

    GuiService:DrawRect(barX - 1, barY - 1, barW + 2, barH + 2, 0x000000)
    GuiService:DrawRect(barX, barY, barW, barH, hudCfg.mana_bar_bg)

    local manaPercent = 1.0
    local cachedMana = sessionStorage:GetAsync("luatweaker_test.client.mana")
    local cachedMax = sessionStorage:GetAsync("luatweaker_test.client.max_mana")
    if cachedMana ~= nil and cachedMax ~= nil and cachedMax > 0 then
        manaPercent = math.max(0.0, math.min(1.0, cachedMana / cachedMax))
    end

    local fillWidth = math.floor(barW * manaPercent)
    if fillWidth > 0 then
        GuiService:DrawRect(barX, barY, fillWidth, barH, hudCfg.mana_bar_color)
    end

    local manaText = ""
    if cachedMana ~= nil and cachedMax ~= nil then
        manaText = string.format("%.0f/%.0f", cachedMana, cachedMax)
    else
        manaText = "Mana"
    end
    GuiService:DrawTextCentered(manaText, math.floor(barX + barW / 2), barY + (hudCfg.mana_text_y_offset or 1), 0xFFFFFF, true)

    -- ==== SKILL COOLDOWN ICONS ====
    local iconSize = hudCfg.skill_icon_size
    local spacing = hudCfg.skill_icon_spacing
    local totalWidth = #skillOrder * iconSize + (#skillOrder - 1) * spacing
    local startX = (screenWidth - totalWidth) / 2
    local iconY = screenHeight - iconSize - (hudCfg.skill_icon_bottom_margin or 10)

    for i = 1, #skillOrder do
        local skillName = skillOrder[i]
        local iconX = startX + (i - 1) * (iconSize + spacing)
        local color = skillColors[skillName] or 0x444444

        GuiService:DrawRect(iconX - 1, iconY - 1, iconSize + 2, iconSize + 2, 0x000000)
        GuiService:DrawRect(iconX, iconY, iconSize, iconSize, color)

        local displayName = skillDisplayNames[skillName] or "?"
        GuiService:DrawTextCentered(displayName, iconX + iconSize / 2, iconY + (hudCfg.icon_text_y_offset or 6), 0xFFFFFF, true)
    end

    -- ==== CAST FEEDBACK ====
    if lastCastSkill ~= nil and task.getTimeClock() - lastCastTime < (hudCfg.cast_feedback_seconds or 2.0) then
        local name = lastCastSkill:gsub("_", " ")
        name = name:gsub("^%l", string.upper)
        GuiService:DrawTextCentered(
            name .. "!",
            screenWidth / 2,
            screenHeight / 2 + (hudCfg.cast_feedback_offset_y or -40),
            0xFFFFFF,
            true
        )
    end

    -- ==== DEBUG INFO ====
    if hudCfg.show_debug then
        local modName = THIS_MOD and THIS_MOD.Name or "LuaTweaker Test"
        local modVersion = THIS_MOD and THIS_MOD.Version or "1.0.0"
        GuiService:DrawText(modName .. " v" .. modVersion, hudCfg.debug_text_x or 4, hudCfg.debug_text_y or 4, 0xAAAAAA, false)
        GuiService:DrawText(
            string.format("Mana: %.0f%%", manaPercent * 100),
            hudCfg.debug_text_x or 4, hudCfg.debug_mana_text_y or 14, 0x4488FF, false
        )
    end
end)

-- ==== ORE & ENERGY HIGHLIGHT SCANNER (3D In-World Render) ====
local highlightOresEvent = Network:GetOrCreateRemoteEvent("HighlightOres")
local activeHighlights = {}

highlightOresEvent.OnClientEvent:Connect(function(blocks)
    if type(blocks) == "table" then
        local now = task.getTimeClock()
        for _, b in ipairs(blocks) do
            b._expire = now + 6.0
            table.insert(activeHighlights, b)
        end
    end
end)

local RenderService = require("LuaTweaker.RenderService")
if type(Client) == "table" and type(Client.OnRenderWorld) == "table" and RenderService then
    Client.OnRenderWorld:Connect(function(dt)
        local now = task.getTimeClock()
        local remaining = {}
        for _, b in ipairs(activeHighlights) do
            if b._expire and b._expire > now then
                table.insert(remaining, b)
                local color = 0xAA00FFFF
                if b.Id and string.find(b.Id, "ore") then
                    color = 0xAAFFD700
                elseif b.Id and (string.find(b.Id, "generator") or string.find(b.Id, "battery")) then
                    color = 0xAA00FF66
                end
                RenderService:HighlightBlock(b.X, b.Y, b.Z, color)
            end
        end
        activeHighlights = remaining
    end)
end

print("[LuaTweakerTest] Client HUD loaded: Mana bar + 4 skill slots")
