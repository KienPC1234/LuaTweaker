-- ================================================================
-- LuaTweaker Test: Arcane Storage (server side)
--
-- Backs the ImGui terminal shown beside the vanilla Minecraft
-- inventory/container screen. Stored stacks are kept as full SNBT
-- item stacks (NBT/components preserved) in the player's Storage:
--   deposit            store the stack carried by the menu cursor
--   withdraw_cursor    put a stored stack on the vanilla cursor
--   withdraw_inventory give a stored stack straight to the player inventory
--   withdraw_slot      put a stored stack into a real open-menu slot
--
-- All item movement uses vanilla menu rules (clickContainerSlot), so
-- stack limits, locked slots, item filters and swapping stay intact.
-- ================================================================
local Network = require("LuaTweaker.Network")
local Storage = require("LuaTweaker.Storage")

local STORAGE_KEY = "luatweaker_test.arcane_storage"
local networkEvent = Network:GetOrCreateRemoteEvent("luatweaker_test:ImGuiStorage")

local function loadEntries(player)
    local store = Storage:GetPlayerStorage(player:getUuid())
    local raw = store:GetAsync(STORAGE_KEY)
    local entries = {}
    if type(raw) ~= "table" then
        return entries
    end
    for i = 1, #raw do
        local entry = raw[i]
        if type(entry) == "table"
            and type(entry.id) == "string"
            and type(entry.count) == "number"
            and type(entry.nbt) == "string" then
            entries[#entries + 1] = {
                id = entry.id,
                count = math.floor(entry.count),
                nbt = entry.nbt,
            }
        end
    end
    return entries
end

local function saveEntries(player, entries)
    local store = Storage:GetPlayerStorage(player:getUuid())
    store:SetAsync(STORAGE_KEY, entries)
end

local function buildSnapshot(entries)
    local snapshot = {}
    for i = 1, #entries do
        snapshot[i] = { id = entries[i].id, count = entries[i].count }
    end
    return snapshot
end

local function sendSync(player, entries)
    networkEvent:FireClient(player, "sync", buildSnapshot(entries))
end

local function isValidIndex(index, entries)
    return type(index) == "number"
        and index == math.floor(index)
        and index >= 1
        and index <= #entries
end

local function withdrawToSlot(player, entries, entryIndex, slotIndex)
    if player:getCarriedItem() ~= nil then
        return
    end
    local slotCount = player:getContainerSlotCount()
    if type(slotIndex) ~= "number" or slotIndex ~= math.floor(slotIndex)
        or slotIndex < 0 or slotIndex >= slotCount then
        return
    end
    local entry = table.remove(entries, entryIndex)
    if not player:applyCarriedItemNbt(entry.nbt) then
        table.insert(entries, entryIndex, entry)
        return
    end
    player:clickContainerSlot(slotIndex, 0, "PICKUP")
    local leftoverInfo = player:getCarriedItem()
    local leftoverNbt = player:getCarriedItemNbt()
    if leftoverInfo ~= nil and type(leftoverNbt) == "string" and leftoverNbt ~= "" then
        entries[#entries + 1] = {
            id = leftoverInfo.Id,
            count = leftoverInfo.Count,
            nbt = leftoverNbt,
        }
        player:applyCarriedItemNbt("")
    end
end

networkEvent.OnServerEvent:Connect(function(player, action, first, second)
    if player == nil or type(action) ~= "string" then
        return
    end
    local entries = loadEntries(player)

    if action == "request" then
        sendSync(player, entries)
        return
    end

    if action == "deposit" then
        local info = player:getCarriedItem()
        local nbt = player:getCarriedItemNbt()
        if info ~= nil and type(nbt) == "string" and nbt ~= "" then
            entries[#entries + 1] = { id = info.Id, count = info.Count, nbt = nbt }
            if not player:applyCarriedItemNbt("") then
                print("[LuaTweakerTest][Storage] Failed to clear carried cursor after deposit")
            end
            saveEntries(player, entries)
            print("[LuaTweakerTest][Storage] Stored " .. tostring(info.Id) .. " x" .. tostring(info.Count))
        else
            print("[LuaTweakerTest][Storage] Deposit ignored: cursor stack is empty on the server")
        end
        sendSync(player, entries)
        return
    end

    if action == "withdraw_cursor" then
        if not isValidIndex(first, entries) then
            sendSync(player, entries)
            return
        end
        if player:getCarriedItem() ~= nil then
            sendSync(player, entries)
            return
        end
        local entry = table.remove(entries, first)
        if not player:applyCarriedItemNbt(entry.nbt) then
            table.insert(entries, first, entry)
        end
    elseif action == "withdraw_inventory" then
        if not isValidIndex(first, entries) then
            sendSync(player, entries)
            return
        end
        local entry = table.remove(entries, first)
        if not player:giveItemStackNbt(entry.nbt) then
            table.insert(entries, first, entry)
        end
    elseif action == "withdraw_slot" then
        if not isValidIndex(first, entries) then
            sendSync(player, entries)
            return
        end
        withdrawToSlot(player, entries, first, second)
    else
        return
    end

    saveEntries(player, entries)
    sendSync(player, entries)
end)

print("[LuaTweakerTest] ImGui storage handler ready (open inventory to use the panel)")
