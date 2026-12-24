# GeckoLib Custom Model & Animation System

LuaTweaker embeds GeckoLib 4 (`software.bernie.geckolib`) directly into the NeoForge and Fabric runtimes. This architecture provides low-level, primitive scripting hooks allowing Lua mod developers to register custom 3D animated models and control animations dynamically at runtime for **Items**, **Blocks**, **Entities**, and **Armor**.

---

## 1. Asset Directory Structure

All GeckoLib models, textures, and animations reside within standard LuaMod asset paths:

```
luamods/<mod_id>/
  assets/
    <namespace>/
      geo/
        item/<name>.geo.json
        block/<name>.geo.json
        entity/<name>.geo.json
        armor/<name>.geo.json
      animations/
        item/<name>.animation.json
        block/<name>.animation.json
        entity/<name>.animation.json
        armor/<name>.animation.json
      textures/
        item/<name>.png
        block/<name>.png
        entity/<name>.png
        armor/<name>.png
```

### Path Resolution Rules
Paths passed to `:GeoModel(...)` accept either:
1. **Explicit ResourceLocation**: `"luatweaker:geo/item/crystal_scythe.geo.json"`
2. **Shorthand Path**: `"geo/item/crystal_scythe.geo.json"` (resolved against the model's own namespace when unprefixed).

Only the model path is required: omit texture/animation paths (or pass `nil`) to derive
them from the model (`textures/<path>.png`, `animations/<path>.animation.json` in the same namespace).
Geo blocks render animated in the world via their block-entity renderer; their inventory
icon stays a plain cube model (handheld geo rendering for blocks is not implemented).

---

## 2. Blockbench Asset Creation Workflow

1. Open **Blockbench**.
2. Select **GeckoLib Animated Model** (Format: GeckoLib 4.0 / 4.x).
3. Set your Project ID / Model Identifier matching your asset name.
4. Model your geometry and map texture coordinates.
5. Create animations in the **Animate** tab:
   - Looping idle animations (`idle`, etc.) with **Loop** mode enabled.
   - Action animations such as `spin`, `attack`, `work`, `open`, etc.
   - Optional keyframes: sound keyframes, particle keyframes, custom instruction keyframes.
6. Export:
   - Model -> `<name>.geo.json` -> `geo/{item,block,entity,armor}/`
   - Animations -> `<name>.animation.json` -> `animations/{item,block,entity,armor}/`
   - Texture -> `<name>.png` -> `textures/{item,block,entity,armor}/`

For emissive rendering, export a second texture named `<name>_glowing.png` next to the
main texture and enable `:GeoGlow()` on the builder.

---

## 3. Lua Registration API

### 3.1 Custom Animated Item

```lua
local Content = require("LuaTweaker.Content")

Content.NewItem("crystal_scythe")
    :MaxStackSize(1)
    :GeoModel(
        "geo/item/crystal_scythe.geo.json",
        "textures/item/crystal_scythe.png",
        "animations/item/crystal_scythe.animation.json",
        "idle" -- Optional default idle animation
    )
    :GeoController("action", "swing_idle", 4) -- Optional extra controller
    :GeoGlow()
    :GeoScale(1.0, 1.0)
    :OnGeoKeyframe(function(event)
        -- event.Type = "sound" | "particle" | "custom"
        print("keyframe: " .. event.Type .. " / " .. event.Instruction)
    end)
    :OnRightClick(function(player, itemStack, hand)
        player:TriggerAnimation("spin", "action", 1.5, false, 6)
        return true
    end)
    :Register()
```

### 3.2 Custom Animated Block

```lua
Content.NewBlock("crystal_reanimator")
    :Material("metal")
    :Hardness(3.5)
    :GeoModel(
        "geo/block/crystal_reanimator.geo.json",
        "textures/block/crystal_reanimator.png",
        "animations/block/crystal_reanimator.animation.json",
        "idle"
    )
    :GeoController("action", "spin_idle", 2)
    :OnRightClick(function(world, pos, player, hand)
        World:PlayAnimation(pos, "pulse", "action", 1.0, false, 4)
        return true
    end)
    :Register()
```

Blocks with a `:GeoModel(...)` specification are automatically backed by a
`CustomContainerBlockEntity` implementing `GeoBlockEntity` and rendered via
`LuaGeoBlockRenderer` using `RenderShape.ENTITYBLOCK_ANIMATED`.

### 3.3 Custom Animated Entity

```lua
Content.NewEntity("crystal_golem", function(builder)
    builder:Attributes({
        maxHealth = 100.0,
        movementSpeed = 0.25,
        attackDamage = 8.0
    })
    :GeoModel(
        "geo/entity/crystal_golem.geo.json",
        "textures/entity/crystal_golem.png",
        "animations/entity/crystal_golem.animation.json",
        "idle"
    )
    :GeoController("attack", "attack_idle", 3)
end)
```

### 3.4 Custom Animated Armor

Use `:GeoModel(...)` on any armor item (`createHelmet`/`createChestplate`/`createLeggings`/`createBoots`
or `type(...)` on an item builder). The armor renders through GeckoLib's `GeoArmorRenderer`
using the standard armor bone names:

`armorHead`, `armorBody`, `armorRightArm`, `armorLeftArm`, `armorRightLeg`, `armorLeftLeg`,
`armorRightBoot`, `armorLeftBoot`.

```lua
startup:createChestplate("crystal_chestplate", function(item)
    item:armorMaterial("my_armor_material")
        :GeoModel("geo/armor/crystal_chestplate.geo.json",
                  "textures/armor/crystal_chestplate.png",
                  "animations/armor/crystal_chestplate.animation.json",
                  "idle")
        :GeoGlow()
end)
```

The same model is used for the inventory/hand item form; scripts can trigger item animations
on the item wrapper and armor animations through the player's equipment as usual.

### 3.5 Builder Options

| Method | Description |
|---|---|
| `:GeoModel(model[, texture[, animation[, defaultAnimation]]])` | Registers the GeckoLib model spec. `defaultAnimation` becomes the implicit `"controller"` default loop when no explicit controller named `"controller"` exists. |
| `:GeoController(name[, defaultAnimation[, transitionTicks]])` | Adds or replaces a controller. Multiple controllers let you play layered/independent animations concurrently. `transitionTicks` is the lerp time between animations on that controller. |
| `:GeoGlow([enabled])` | Enables GeckoLib's auto-glowing layer using the `_glowing.png` texture. Default is disabled. |
| `:GeoScale(scale)` / `:GeoScale(width, height)` | Scales the GeckoLib model in the renderer. Must be finite and `> 0`. |
| `:OnGeoKeyframe(function(event))` | Client-side callback for sound/particle/custom keyframe instructions from the `.animation.json`. |

---

## 4. Runtime Animation Control Primitives

### 4.1 Entity Animation Primitives

```lua
-- Trigger on the default controller
entity:TriggerAnimation("attack")

-- Trigger on a named controller with speed / loop / transition override
entity:TriggerAnimation("attack", "action", 1.5, true, 6)

-- Generic animation entry point (also drives vanilla swing/item animations)
entity:PlayAnimation("attack", 1.0, 4)

-- Stop a triggered animation on a controller
entity:StopAnimation("attack", "action")
```

### 4.2 Block, Item and World Animation Primitives

```lua
-- Block / Item wrappers
block:PlayAnimation(animName, controllerName, speed, loop, transitionTicks)
block:TriggerAnimation(animName, controllerName, speed, loop, transitionTicks)
block:StopAnimation(animName, controllerName)
item:PlayAnimation(animName, controllerName, speed, loop, transitionTicks)
item:TriggerAnimation(animName, controllerName, speed, loop, transitionTicks)
item:StopAnimation(animName, controllerName)

-- World spatial service (block table / position with optional dimension)
World:PlayAnimation(target, animName, controllerName, speed, loop, transitionTicks)
World:TriggerAnimation(target, animName, controllerName, speed, loop, transitionTicks)
World:StopAnimation(target, animName, controllerName)
```

| Parameter | Type | Required | Description | Default |
|---|---|---|---|---|
| `animName` | `string` | Yes | Animation stage name defined in `.animation.json` | None |
| `controllerName` | `string` | No | Target controller name declared with `:GeoController` | `"controller"` |
| `speed` | `number` | No | Playback speed multiplier (`>= 0`, 1 = authored speed). Applied to the triggered animation; resets to 1 when returning to the default loop. | `1.0` |
| `loop` | `boolean` | No | `true` forces the triggered animation to loop; `false` follows the `.animation.json` loop mode. | `false` |
| `transitionTicks` | `number` | No | Transition length in ticks for this trigger; negative keeps the controller's configured transition. | `-1` |

Animation names are registered dynamically on the targeted controller; scripts do not need
to pre-register each name with GeckoLib. Triggered playback options are encoded into the
GeckoLib trigger packet by LuaTweaker and decoded on the client, so speed/loop/transition work
for server-side triggers too.

### 4.3 Keyframe Events

When an animation reaches a sound, particle, or custom-instruction keyframe, LuaTweaker calls
the `:OnGeoKeyframe(function(event))` callback on the client render thread with a table:

| Field | Type | Description |
|---|---|---|
| `Type` | `string` | `"sound"`, `"particle"`, or `"custom"` |
| `Animation` | `string` | Animation stage name currently running |
| `Controller` | `string` | Controller name that raised the keyframe |
| `Tick` | `number` | Controller-adjusted animation tick |
| `Instruction` | `string` | Sound id/instruction, custom instruction text, or particle effect for particles |
| `Effect` | `string?` | Particle effect id (particle keyframes only) |
| `Locator` | `string?` | Particle locator bone name (particle keyframes only) |
| `Script` | `string?` | Particle script text (particle keyframes only) |
| `Target` | `userdata?` | Raw GeckoLib animatable that raised the keyframe |

If no Lua keyframe callback is registered, sound keyframes use GeckoLib's built-in
auto-playing sound handler (`namespace:sound|volume|pitch`), while particle/custom keyframes
are reported by GeckoLib as unhandled. Lua callback errors are caught and logged so a broken
script cannot crash the render thread.

---

## 5. Network Synchronization Architecture

GeckoLib requires animations triggered on the server to be synchronized to all tracking clients:

```
[Lua Script (Server)]
       |
       v
`triggerAnimation(animName, controllerName, speed, loop, transition)`
       |
       v
`GeoBlockEntity.triggerAnim(...)` / `GeoEntity.triggerAnim(...)` / `GeoItem.triggerAnim(...)`
       |
       +---> Client: decodes trigger key, plays locally on RenderThread
       |
       +---> Server: broadcasts GeckoLib Network Packet to Tracking Clients
                   |
                   v
              Clients receive packet and execute animation state transition
```

No manual packet handling is required from script authors. Triggering an animation on the server
automatically propagates to all observing players.

---

## 6. Fallback and 2D Compatibility

When registering a 3D animated item or block:
- Standard 2D fallback item models (`assets/<namespace>/models/item/<name>.json`) can be provided alongside for GUI inventory renderers if desired.
- For blocks, the blockstate (`blockstates/<name>.json`) should point to a model referencing `minecraft:block/cube_all` or an empty model if full 3D entity-block rendering is used exclusively.
- Geo controllers declared in the builder are created the first time the item/block/entity manager is instantiated; changing controller definitions requires reloading the world/client session rather than only `/lt reload`.
