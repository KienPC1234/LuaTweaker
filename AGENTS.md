# LuaTweaker — Agent Operating Rules (READ FIRST)

Minecraft 1.21.1 multi-loader mod (Architectury: NeoForge 21.1.242 + Fabric 0.16.10) — a Lua scripting
engine with runtime recipe/content patching. Java 21, Gradle wrapper, `luava 0.3.0` (Lua 5.4), Luau-style Lua.

> **SUPREME RULE — PROVIDE TOOLS, NOT FINISHED WORK (ANTI-KUBEJS):**
> Export low-level, primitive functions to Lua (`Raycast()`, `ApplyDamage()`, `SpawnParticle()`,
> `GetLookVec()`, ...) so script authors assemble their own gameplay. High-level monolithic wrappers
> that hide game logic in Java (e.g. `castMagicSpell()`) are **architectural sabotage**.
>
> **ZERO TOLERANCE:** no hidden code, no silent stubs, no sloppy/untested/broken code, no hallucinations,
> no fake tests, no leaked secrets, no inaccurate docs, no hardcoding. Every change must compile, pass
> tests, pass PMD, and be verified before submission. Violations = instant rejection.

---

# CRITICAL SECTION 0 — Code Honesty & Delivery Integrity (Strictest — Zero Tolerance)

## 0.1 — NO Hidden Code — Absolute Ban

| Forbidden | Required |
|---|---|
| Omitting logic while pretending the task is done | Deliver the full, real implementation |
| Empty/no-op bodies presented as working | Every method contains its actual business logic |
| Silent `catch` blocks | Log with context + handle/rethrow; never hide failures |
| Hiding broken code behind `@Deprecated` / `// TODO` / "unused" | Implement it fully or explicitly report it incomplete |
| Commenting out logic to "compile/pass" | Real logic that compiles and works |
| Fake success from old cache while new path is missing | Fresh real execution path producing real output |
| Registering data with no consumer (e.g. config never read) | Wire the registered data to real behavior, or do not register it |

> Lesson: `registerProjectile` was once log-only and threw away `damage`/`explosionPower`; it is now a
> real `ProjectileRegistry` consumed by the firing layer. Any "registration" API must have a consumer.

## 0.2 — NO Sloppy / Careless Code — Absolute Ban

- **No dead code:** unused imports, fields, methods, locals, parameters.
- **No placeholder values:** returning `0`/`null`/`""`/`false`/constants as if they were real results.
- **No copy-paste duplication:** extract shared logic (e.g. parallel projectile/entity builders and
  repeated binding glue were removed — do not reintroduce).
- **No leftover markers:** `// TODO`, `// FIXME`, `// HACK`, `// WIP`, `// XXX`.
- **No fake signals:** every log, `print()`, and return value must reflect real behavior.
- **No lazy shortcuts:** no hardcoded paths, magic-string dispatch instead of real dispatch, or
  bypassing the module/builder architecture (Section 1).
- **No duplicate API surfaces:** the same concept must not exist twice under different names (see 5.2).

## 0.3 — NO Non-Functional / Broken Code — Absolute Ban

- Every change **must compile** before handover.
- Every change **must pass tests**; add tests for all new behavior; never ship untested logic.
- Every exposed API must work end-to-end: **Java interface → binding → Lua script → runtime effect**.
- No runtime crashes in default-reachable paths (NPE, `ClassCastException`, illegal state).
- Never merge code you have not actually run and verified (build + tests + relevant runtime path).

## 0.4 — NO Silent Stubs — Absolute Ban

A "stub" is any code that is **not** the real implementation. Forbidden unless **all** hold:
1. Explicitly disclosed to the user with exact file and line.
2. Loudly marked in code (`throw new UnsupportedOperationException("STUB <reason>")`,
   `assert false : "STUB ..."`, or `log.warn("STUB ...")`).
3. Follow-up task recorded and user told it remains unfinished.

Forbidden: returning stub values as complete, `Mock*` in production paths, log-only bindings.
`Mock*` exists only in tests.

## 0.5 — NO Hallucinations / Fabricated Code — Absolute Ban

- **Verify every symbol exists** in the exact project/library version. MANDATORY: use
  `tools/mc_inspect.py` (`tools/mc` / `tools/mc.bat`) to inspect Mojmap sources or `javap` the
  mapped JAR before calling any Minecraft/NeoForge API (see 0.17).
- No invented signatures, phantom return types, or imagined registry entries.
- If not 100% sure a symbol/behavior exists, say so — do not guess.

## 0.6 — NO Fake Tests / Fake Coverage — Absolute Ban

- Tests asserting nothing, always passing, or never running = rejection.
- Cover success, error/failure paths, and edge cases (nil, empty, min/max, malformed input).
- Every delivered function must have at least one unit test.
- Run `./gradlew test`; all relevant tests must be green. Report actual pass/fail counts.

## 0.7 — NO Hidden Secrets / Credentials — Absolute Ban

Never commit/embed API keys, tokens, passwords, or database URLs — even placeholders. Scan every diff.

## 0.8 — NO Inaccurate Comments / Documentation — Absolute Ban

- Comments describe what the code **actually** does; delete stale comments.
- `@LuaDoc`, `@param`, `@return`, JavaDoc, README claims must match real signatures/behavior.

## 0.9 — Complete Codebase Awareness (Mandatory Before Any Change)

- Read surrounding code, dependencies, imports, and existing implementations before editing.
- Respect module/builder architecture, Roblox-style Lua conventions, LuaBinder auto-binding (Section 5).
- Environment parity: Java 21, Architectury 13.0.8 (NeoForge 21.1.242 & Fabric 0.16.10),
  `luava 0.3.0` (Lua 5.4), Luau-style Lua.

## 0.10 — NO Silent Errors — Loud, Honest Failure Reporting

- Report every error/warning/limitation at the moment it happens — WHAT, WHERE (`file:line`), WHY, action.
- **Unverified ≠ verified:** label unverifiable steps **UNVERIFIED**; never upgrade silently.
- When uncertain, say "I don't know".

## 0.11 — NO Rule Evasion / Loopholing — Absolute Ban

The SPIRIT of each rule is as binding as its LETTER. No technical bypasses, no partial truths, no
scope-shrinking.

**Quality-gate tampering is rule evasion (zero tolerance):**
- NEVER edit `config/pmd/ruleset.xml`, `config/pmd/probe/*`, `pmdCanary`/`pmdCanaryVerify`, PMD/check
  settings in `build.gradle`, or test wiring to skip, weaken, exclude, suppress, or silence a finding
  so work looks done.
- NEVER add a carve-out type, change a threshold, add `<exclude>`, set `ignoreFailures = true`, or add
  `@SuppressWarnings`/`// NOPMD` on your own initiative — not even "small", "temporary", or "to keep
  the build green".
- A ruleset/gate change requires **EXPLICIT user approval**, recorded as a dated inline comment naming
  the rule, type, and Lua-facing contract that makes the rule a false positive. Never infer approval,
  never self-approve, never edit first and "ask later".
- If a gate blocks you: fix the code properly (composition, not inheritance/metric tricks) or STOP and
  report exact `file:line` + rule + why unfixable without behavior damage + minimal proposal, then
  **WAIT** for the user.
- Sloppy shortcuts to dodge a gate (deleting/renaming tests, fake assertions, artificial inheritance
  ladders, dummy helpers solely to lower metrics) are equally banned.

## 0.12 — Error Handling in Delivered Code — Loud, Never Silent

- **No empty `catch` blocks, ever.** Every `catch` logs with context and takes visible corrective action
  or rethrows.
- Errors surface through the engine logger; failed Lua/Java calls are reported.
- Every error path is tested (at least one test asserting the failure throws/logs).

## 0.13 — Self-Review Checklist — Before Declaring Anything Done

1. Did I compile? Exact output?
2. Did I run tests? Exact passed / failed / skipped?
3. Did PMD report ZERO violations (`pmdMain` + `pmdTest`)? Exact counts?
4. Did I loudly report every error, warning, and UNVERIFIED step?
5. Did I follow the letter **and** spirit of every rule?
6. Did I name every changed file and behavior added?
7. Did I leave `config/pmd/ruleset.xml`, PMD/canary Gradle config, probes, and tests intact unless the
   user explicitly approved a dated ruleset/carve-out change?
8. Am I claiming anything I cannot prove? If yes → label it **UNVERIFIED**.

## 0.14 — NO Hardcoding — Absolute Ban

- Absolute paths, magic numbers, tunables (durations, costs, cooldowns, damage, thresholds) → config
  (`default_config.json` → `luaconfig/<mod_id>.json`) or named `static final` constants.
- Version/platform literals → `gradle.properties` expansion.
- Lua scripts: skill costs, cooldowns, spawn positions, regen rates MUST come from `mod:GetConfig()`
  with sane fallbacks.
- Tests MAY hardcode expected values in assertions — production code never does.

## 0.15 — Verification Gate (Mandatory Before "Done")

1. **Plan → Code → Test → Verify → Report.**
2. **Compile:** `./gradlew build` — MUST pass.
3. **Test:** `./gradlew test` — all relevant tests green.
4. **PMD:** `./gradlew pmdMain pmdTest` — ZERO violations (see 0.16).
5. Complete the self-review checklist (0.13): diff clean, no stubs/dead code/secrets, no unapproved
   gate tampering.
6. Report honestly: what works, what is untested, known limitations.

## 0.16 — PMD Quality Gate — NO Hiding Violations (Strictest — Zero Tolerance)

PMD is the machine enforcer of Sections 0.1–0.3; it is wired into the build, not optional advice.

- **Single source of truth:** root `build.gradle` applies `pmd` to every subproject; ruleset =
  `config/pmd/ruleset.xml`; tool version = `pmd_version` in `gradle.properties`. `pmdMain`/`pmdTest`
  run in `check` with `ignoreFailures = false`, so any finding fails the build. Reports:
  `<module>/build/reports/pmd/`.
- **Canary (`:pmdCanary` + `:pmdCanaryVerify`):** a broken ruleset makes PMD report zero violations and
  exit successfully. The canary runs the real ruleset over `config/pmd/probe/Probe.java`, which trips
  exactly one `SystemPrintln`, and asserts that report exists with exactly that finding. It also fails
  if the probe is missing. Every `pmdMain`/`pmdTest` depends on the verifier, so a silent gate is
  impossible.
- **Commands:** `./gradlew pmdMain pmdTest` (full) or `./gradlew :<module>:pmdMain` (touched module —
  MANDATORY after every Java change).
- **Zero-tolerance:** no change is done while PMD reports violations in touched code; new code must not
  introduce new violations.
- **Hiding a violation = instant rejection** (same severity as a silent stub, 0.4). ABSOLUTELY BANNED:
  - `@SuppressWarnings("PMD...")`, `// NOPMD`, or any suppression comment;
  - adding `<exclude>` to the ruleset to dodge a finding;
  - adding a type name to the audited carve-out list unless it is a genuine interface-shape/API-contract
    carve-out **and** explicitly approved + dated by the user;
  - editing/weakening `config/pmd/ruleset.xml` (rules, thresholds, `<exclude>`, carve-outs) or
    PMD/canary/check settings in `build.gradle` without explicit dated user approval;
  - deleting, neutering, disabling, or silencing `pmdCanary`, `pmdCanaryVerify`, or
    `config/pmd/probe/Probe.java`;
  - deleting, neutering, or splitting code/tests just to silence a rule;
  - fake assertion messages (`"check"`, `"ok"`, `"test"` — describe WHAT is verified);
  - shrinking rule scope (e.g. excluding a file) without explicit user approval;
  - **telescoping inheritance to cheat metrics** (`Base1 -> Base2 -> ... -> BaseN` for `TooManyMethods`,
    `ExcessivePublicCount`, `GodClass`, `NcssCount`). Keep a wide Lua facade/SPI implementation in ONE
    cohesive class and request an audited carve-out; multi-responsibility classes refactor via
    **Composition** (independent collaborators), never inheritance chaining.
- **Audited architectural carve-outs:** only the `AUDITED ARCHITECTURAL CARVE-OUTS` block in
  `config/pmd/ruleset.xml`. Each entry suppresses ONE rule on a named type whose method names/arities/
  member count are the Lua-facing contract (LuaBinder, stub generator, platform registration) or a
  25–100 method PAL facade it implements. The rule stays active everywhere else (a new 12-method class
  still fails, verified). 2026-12-26 user-approved: `ModExportHandle` is carved out for
  `TooManyMethods` because it implements the 14-method `IModExports` Lua-facing contract (`IModExports`
  itself is already audited); its methods are required `@Override`s and every other type remains gated.
  Remove a name when the type is split; adding one is an architecture change needing explicit dated
  user approval. Never add a name to silence a new defect.
- **Fix ladder (in order, stop at first that applies):**
  1. Fix the code properly (braces, constants, specific catches, try-with-resources, real asserts).
  2. If the finding reflects intentional design (e.g. broad `catch` as a Lua-callback firewall),
     centralize it in ONE documented helper explaining WHY broad — do not scatter.
  3. If genuinely unfixable without behavior damage, report exact `file:line` + reason to the user and
     WAIT. Never hide.
- **Ruleset / quality-gate tampering ban:** explicit user approval is REQUIRED before changing
  `config/pmd/ruleset.xml` (rules, thresholds, `<exclude>`, carve-outs), `config/pmd/probe/*`,
  `pmdCanary`/`pmdCanaryVerify`, or PMD/check config in `build.gradle`. Approval must be recorded as a
  dated inline XML comment naming exact type + rule + why the rule is a false positive on this
  codebase. Never "optimize", weaken, remove, or silence a gate to get green tests or avoid work; never
  infer approval or edit first and ask later. If blocked, report exact `file:line` + rule + reason and
  WAIT. Unapproved tampering = hiding a violation = instant rejection (0.4/0.11).

## 0.17 — Mandatory Tool: `tools/mc_inspect.py` (Multi-Platform Mojmap & Bytecode Inspector)

To avoid hallucinated symbols/APIs (0.5), use `tools/mc_inspect.py` (`tools/mc` / `tools/mc.bat`).
It auto-discovers NeoForge/Fabric/Forge/Vanilla classpaths, adapts across MC versions, discovers
library JARs (GeckoLib, JEI, etc.), supports `--platform <name>`, `--sources <path>`, `--jar <path>`,
and provides fuzzy command suggestions. **All agents interacting with Minecraft/NeoForge APIs MUST use it:**

| Command | Description | Example |
|---|---|---|
| `status` / `platform` | Active platform, MC version, sources/merged JAR | `tools\mc status` |
| `search <query>` | Search classes by name/regex | `python tools/mc_inspect.py search MobEffect` |
| `source <class> [-m fn]` | View Mojmap source (short names supported) | `tools\mc source MobEffect -m applyEffectTick` |
| `disasm <class> [-c] [-m]` | Disassemble bytecode via javap | `tools\mc disasm 'Util$OS' -m openFile -c` |
| `mixin-points <class> [method]` | Mixin injection points with ordinals | `tools\mc mixin-points Camera setup` |
| `mixin-target <class> [-m fn]` | Emit Mixin descriptor targets | `tools\mc mixin-target Block -m getDrops` |
| `callers` / `callees` / `overrides` | Bytecode-level references/overrides | `tools\mc callers LivingEntity hurt` |
| `usages <symbol>` | Qualified = exact bytecode callers; bare = source regex | `tools\mc usages Animal#hurt` |
| `context` / `diff` / `doctor` | AI context bundle, API diff, environment diagnostics | `tools\mc doctor` |
| `effects` / `potions` / `sounds` / `particles` | Vanilla registries | `tools\mc sounds anvil` |
| `entities` / `capabilities` / `components` | Vanilla/platform registries | `tools\mc entities zombie` |
| `attributes` / `properties` / `packets` / `events` | Vanilla/platform metadata | `tools\mc attributes health` |
| `extensions` / `registries` / `tags` | Platform extensions/registries/tags | `tools\mc extensions item` |
| `tree <class>` / `fields <class>` / `methods <class> [-q]` | Class structure | `tools\mc methods ItemStack -q get` |
| `shaders` / `assets` / `grep` / `subclasses` | Assets and source search | `tools\mc grep "ItemStack"` |

---

# CRITICAL SECTION 1 — Core Design Philosophy & LuaTweaker Identity

> **CORE PHILOSOPHY: PROVIDE TOOLS (GMOD / ROBLOX / WOW STYLE) — DO NOT DO THE WORK FOR THEM.**
> Never write low-quality/hacky workarounds just to pass tests or finish quickly. Build solid, reusable
> foundational APIs for maximum creative freedom.

## 1.1 API Philosophy (MANDATORY READ)

1. **Provide raw ingredients (low level), not finished dishes (high level).**
   - Good: `Raycast`, `ApplyImpulse`, `PlaySound`, `Timer`, `Events` — users assemble skills, guns,
     magic, minigames.
   - Banned: massive abstractions/wrappers doing everything for the user (e.g. a `MagicSpellBuilder`
     that auto-deducts mana, calculates cooldowns, and spawns particles). Rigid, hard to maintain,
     stifles creativity, breaks at scale.
2. **Code quality and long-term vision first.**
   - Zero low-quality code or hacky workarounds.
   - Java is ONLY a fast, safe, optimized bridge to NeoForge/Minecraft. The game-logic brain stays in Lua.

## 1.2 LuaTweaker Design Identity (Patterns & Conventions)

1. **Content & recipe definitions (static registration):**
   - Chainable builders by namespace: `Content.NewItem("id")`, `Content.NewBlock("id")`,
     `Content.createEntity("id", fn)`, `Recipe.Shaped("id"):Pattern(...):Register()`.
   - Builders declare basic data only. Floating global functions `item()`/`ingredient()` are banned as
     primary APIs (recipe helpers only).
2. **Runtime services & AI logic:**
   - Service/signal PascalCase: `Events:Listen(...)`, `Task:delay(...)`, `World:StrikeLightning(...)`,
     `Vector3.new(...)`.
   - Unified entity API supports both method style (`entity:setHealth(50)`) and property style
     (`entity.Health = 50`) — see 5.2.
3. **Explicit library loading:**
   - Scripts use `require("LuaTweaker.ModuleName")`.
   - Floating magic globals are banned except engine-injected `mod`, `Mod`, `Events`, `Content`, etc.
4. **LuaMod package structure:**
   - `luamods/<mod_id>/manifest.json` + `main.lua` (single entrypoint) + `src/startup`, `src/server`,
     `src/client` + `default_config.json` + `assets/`, `data/`.

## 1.3 5-Step Procedure to Create a New Module

### Step 1 — Declare interface in `common-api` with `@LuaDoc` (+ `@LuaDefault`)
```java
package com.luatweaker.api.example;

import com.luatweaker.api.annotation.LuaDoc;
import com.luatweaker.api.annotation.LuaDefault;

@LuaDoc(description = "Example module management service.")
public interface IExampleModuleService {
    @LuaDoc(description = "Executes an example feature.", params = {"id: string", "power: number"},
            returnType = "void")
    void executeFeature(String id, @LuaDefault("1.0") double power);
}
```
The interface is the **single source of truth**: bindings, EmmyLua stubs, and docs are generated from
it. Do not write manual bindings.

### Step 2 — Implement in `modules/module-<feature>`
```java
public class ExampleModuleServiceImpl implements IExampleModuleService {
    @Override
    public void executeFeature(String id, double power) {
        // Business logic
    }
}
```

### Step 3 — Register via `LuaBinder` (no manual glue)
```java
public class ExampleModuleLuaBinding {
    public static void registerBindings(ILuaEngine engine, IExampleModuleService service) {
        LuaBinder.bind(engine, "ExampleModule", service, IExampleModuleService.class);
    }
}
```
`LuaBinder` converts parameters (`String`/`int`/`double`/`boolean`/table/`IEntity`), strips `self`
from colon calls, generates PascalCase aliases, applies `@LuaDefault`, errors clearly on missing
required args, and converts return values. Manual glue (`getOffset` + `args[i].asInt()` + delegate) is
strictly banned.

### Step 4 — Register in `LuaServiceBootstrap` (+ stub in `LuaStubSynchronizer`)
```java
ExampleModuleLuaBinding.registerBindings(engine, exampleService);
stubGen.registerService("ExampleModule", IExampleModuleService.class);
```
Entity/player wrappers use `stubGen.registerClassStub(IEntity.class, "Entity")` to emit
`---@class Player: Entity` inheritance.

### Step 5 — Use in Lua
```lua
local ExampleModule = require("LuaTweaker.ExampleModule")
ExampleModule:ExecuteFeature("custom_id", 100)
```

---

# CRITICAL SECTION 2 — SOLID Principles (Absolute Compliance)

| Principle | Enforcement |
|---|---|
| **S**ingle Responsibility | One reason to change per class/module/method. Layers: `common-api` pure abstraction; `core-engine` VM/LuaBinder/proxy/logger/stubs; `modules/*` one domain; `common` shared MC PAL/registrars/mixins; `neoforge`/`fabric` loader entrypoints + native capabilities. |
| **O**pen/Closed | Add features by adding code, not changing running code. `InterceptionHelper` is closed; `LuaServiceRegistry` extends via `register()`. |
| **L**iskov Substitution | Every PAL implementation substitutes its base type; `Mock*` tests must pass alongside real implementations. |
| **I**nterface Segregation | Small focused interfaces. If an implementation must stub a method → split the interface immediately. |
| **D**ependency Inversion | Only `common`, `neoforge`, `fabric` import Minecraft/loader APIs. `common-api` has zero dependencies. Module graph is a strict DAG. |

---

# CRITICAL SECTION 3 — Java Coding Conventions

- **Java 21:** records for immutable DTOs, sealed hierarchies, pattern-matching switch, text blocks,
  `Optional` only for nullable returns.
- **Nullability:** `@NotNull`/`@Nullable` on EVERY parameter and return value.
- **Naming:** packages `com.luatweaker.<module>.<feature>` (singular); class PascalCase; method camelCase
  (one verb); constants `UPPER_SNAKE_CASE`; boolean `is*/has*/can*`.
- **Encapsulation:** fields `private final`; collection getters return `List.copyOf()`/unmodifiable
  views; builder pattern for 3+ parameters; **no mutable statics** except documented intentional
  registries (`LuaServiceRegistry`, `EventServiceImpl`, `ProjectileRegistry`).
- **Exceptions:** catch specific exceptions, never blanket `catch (Exception e)`; use
  try-with-resources; all error paths have unit tests.
- **Formatting:** K&R braces, 4 spaces, no tabs, max 120 chars, no wildcard imports, mandatory `@Override`.

---

# CRITICAL SECTION 4 — Cross-Platform Architecture (PAL)

- `core-engine` + `modules/*` MUST NOT import `net.minecraft.*`, `net.neoforged.*`, or `net.fabricmc.*`.
- All platform calls route through `Platform.getInstance().<method>()` or `Platform.getX()`.
- New capability → add to `Platform` interface + shared logic in `common` (`Minecraft*Platform`) +
  loader hooks in `neoforge`/`fabric` — zero consumer changes.
- Tests do not require a Minecraft runtime (mock through interfaces).

---

# CRITICAL SECTION 5 — Anti-Boilerplate & Runtime Architecture Rules (Mandatory)

> These rules are derived from real fixed bugs. Violations resurrect old defects.

## 5.1 — Bindings Mandatory via LuaBinder (Manual Glue BANNED)

- New service bindings: `LuaBinder.bind(engine, name, impl, apiClass, aliases...)`.
- Hot-path per-instance wrapper tables (entities, players, recurring handle types): use
  `LuaBinder.bindPrototype(engine, apiClass, receiverExtractor)` cached once per engine in a
  `WeakHashMap<ILuaEngine, ...>` with a shared metatable — never per-instance `bindTable(...)`.
- Optional parameters use `@LuaDefault` on the interface — no manual fallback logic.
- Copying old glue (`int off = (args.length > 0 && args[0].isTable()) ? 1 : 0;` + `args[off].asInt()`
  + delegate) is strictly banned.
- Exceptions with valid rationale: builder DSL (`ContentLuaBinding`), complex parsing
  (`RecipesLuaBinding`), custom-lifecycle wrappers (`StorageLuaBinding`, `NetworkLuaBinding`).

## 5.2 — ONE Unified Entity API (Dual Parallel Wrappers BANNED)

- `IEntity` is the sole wrapper. `MinecraftEntityWrapper` + `MinecraftPlayerWrapper` are
  implementations; `MinecraftInteractableEntity implements IEntity` (no secondary view).
- Lua entity/player tables: `EntitiesLuaBinding.createEntityLuaTable` / `createPlayerLuaTable` wrap
  `{ __entity = userdata }` onto shared per-engine prototypes (`LuaBinder.bindPrototype` +
  `EntityPropertyAliases`). Direct property aliases dispatch to Java lambdas in `EntityPropertyTable`
  (prototype methods like `CanFly`/`IsPassenger` take precedence) and cache `Vector3.new` per engine —
  re-entering `engine.callFunction` for known properties is banned.
- Creating a second entity API (e.g. old `wrapEntity`, `ShootProjectile` vs `shootProjectile`) is
  strictly banned.
- Projectiles: **exactly one** firing place — `EntityInteractionHelper.shootProjectile`/
  `shootProjectileAt` + `MinecraftInteractableEntity` overrides delegating to it. `ProjectileRegistry`
  stores real definitions consumed by that firing layer; dual switch tables are banned.

## 5.3 — Event Bus: Shared + Replace Semantics

- `EventServiceImpl` uses **one map shared across all engines**; `Listen` **replaces** old listeners
  (newest engine wins) — no listener accumulation.
- Rationale: item handler closures pin to the startup engine — shared dispatch forwards to the active
  runtime engine.
- Per-instance listener maps (double-firing) or clearing at the wrong lifecycle stage are banned.

## 5.4 — Item/Block Handlers Dispatch ONLY Server-Side

- `ItemRegistrar` / `BlockRegistrar`: Lua handlers run ONLY when `!level.isClientSide()`; the client
  only consumes clicks (`sidedSuccess`).
- Dispatching Lua events on both sides is banned — client-side casting deducts mana, sets invalid
  cooldowns, and fails to fire projectiles (`ClientLevel`).

## 5.5 — Thread Safety: Synchronized VM Entry Points

- `LuavaEngine` uses an **execution gate** (`Semaphore`) instead of `synchronized`:
  `executeString`/`executeScript`/`callFunctionMulti`/`registerGlobal` acquire the gate when called from
  external threads (server/render/reload).
- Coroutine threads (created by `task._run_deferred`) **do not acquire the gate** — they belong to the
  resuming operation while its thread is parked waiting; this avoids deadlocks when Java callbacks call
  back into the engine (e.g. `task.getTimeClock` → `engine.wrapNumber`).
- Adding synchronization/gating to `wrapString`/`wrapNumber`/`wrapBoolean`/`nilValue`/`createTable` is
  banned: they are pure factories called from coroutine threads; locks deadlock.
- Render callbacks (`OnRenderHUD`) MUST use `Signal:FireSync` (synchronous, render thread with
  `GuiGraphics`) — async Fire for render is banned. `Signal:FireSync` routes through
  `LuaSignalDispatcher` (cached per-engine lookups + `hasListeners` fast-exit); `Signal:Fire` is async.
- Coroutines/deferred tasks execute via `task._run_deferred` (`luava 0.3.0` stackless
  `LuaCoroutine(LuaClosure)` for Lua closures, virtual threads only when yielding across Java frames;
  calls run inline inside the caller's execution gate) — direct `coroutine.resume` in `task._tick` is
  banned.
- `ILuaEngine.shutdown()` closes the `LuaState`, releases coroutine/proxy caches, and cancels pending
  tasks before engine replacement during reloads. `describeDiagnostics()` is wired into `/lt doctor`.

## 5.6 — Network: Clientbound → Network Service of ACTIVE Engine

Clientbound packets route to `LuaServiceRegistry.get("NetworkServiceImpl")` (active engine where mods
load and listeners connect) — never the client engine service (never loads mods → empty remoteEvents,
broken HUD/effects).

## 5.7 — Stub Generator: Inheritance + Class Stubs for Wrappers

- `generateClassStub` emits `---@class X: Parent` for inherited interfaces; transitive scans use
  `classNameByType`.
- Entity/player wrappers: `registerClassStub(IEntity.class, "Entity")`,
  `registerClassStub(IPlayer.class, "Player")`.

## 5.8 — Config-Driven Tunables

Skill costs, cooldowns, regen rates, boss health, spawn offsets, GUI geometries come from
`default_config.json` → `mod:GetConfig()` with sensible fallbacks. Hardcoding in Lua is banned (0.14).

## 5.9 — Pure ASCII Logs

Log output (files and console) uses ASCII only: `=== BEGIN RELOAD ===`, `->`, `-`. Box-drawing,
em-dashes, and unicode arrows in log strings are banned.

## 5.10 — Dynamic Bridge Architecture (Hybrid Proxy Pattern)

- **`DynamicJavaProxy`** (`core-engine/src/main/java/com/luatweaker/core/bind/DynamicJavaProxy.java`)
  auto-forwards property/method access for Java objects in Lua:
  - `__index`: `obj.Health` → `getHealth()` or `isHealth()`
  - `__newindex`: `obj.Health = 20` → `setHealth(20)`
  - method call: `obj:teleport(0, 100, 0)` → exact method match
- **Security model — smart package blacklist (CRITICAL):**
  1. **VM isolation:** strip `os.*`, `io.*`, `package.loadlib`.
  2. **Method blacklist:** block `getClass`, `wait`, `notify`, `notifyAll`, `clone`, `finalize`,
     `hashCode`.
  3. **Package blacklist:** block `java.lang.Runtime`, `java.lang.Process`,
     `java.lang.ProcessBuilder`, `java.lang.System`, `java.lang.Thread`, `java.lang.Class`,
     `java.lang.ClassLoader`, `java.lang.reflect.*`, `java.lang.invoke.*`, `java.io.*`, `java.nio.*`,
     `java.net.*`, `javax.net.*`, `sun.*`, `com.sun.*`, `jdk.*`.
  - All packages not blacklisted are permitted for cross-mod interop (GregTech, Create, Mekanism, ...).
  - Check order: package blacklist → method blacklist → cache → reflection → remapper.
- **`RuntimeRemapper`** (`core-engine/src/main/java/com/luatweaker/core/remap/RuntimeRemapper.java`)
  solves production obfuscation (Mojmap → SRG: `getHealth` → `m_21223_`):
  fallback tiers exact name → heuristic (case-insensitive + substring) → signature match; caches in
  `ConcurrentHashMap`; auto-detects dev vs production; integrated in
  `DynamicJavaProxy.findMethodCached()` when exact lookup misses.
- **Use cases:** raw NeoForge events, modded properties without manual wrappers, arbitrary cross-mod
  objects. **NOT** for core hot-path APIs with manual wrappers (Entity/Player/Block/Item).
- **Performance:** cached `ConcurrentHashMap<Class<?>, Map<String, Method>>`; target < 2x manual wrapper
  overhead.

## 5.11 — Hot-Path & Allocation Discipline (Anti-Fragmentation Rules)

- **Shared per-engine prototypes:** any recurring Lua object backed by a Java interface (`IEntity`,
  `IPlayer`, future handle types) binds methods once per `ILuaEngine` via `LuaBinder.bindPrototype`
  (`WeakHashMap<ILuaEngine, ...>`) + shared metatable. Rebuilding closures per entity/event/scan is
  strictly banned.
- **One synchronous signal dispatcher (`LuaSignalDispatcher`):** every `common`/module hook firing
  bootstrap signals (`RunService.*`, `GuiService.OnRenderHUD`, `ImGui.OnFrame`,
  `UserInputService.InputBegan/InputEnded`, `Client.OnRenderWorld`, `Client.OnKeyBindPressed/Released`)
  routes through `com.luatweaker.core.signal.LuaSignalDispatcher` (`core-engine`). Copy-pasting
  `globals -> service -> signal -> _listeners -> FireSync` lookup is banned. It caches
  `(signal, FireSync)` per engine and skips argument wrapping when `_listeners` is empty.
- **Fast-exit before VM entry on empty queues/listeners & version-gated polling:**
  - Game events in `common` use `EventDispatcher.postLazy` / `postCancellable` (or check
    `EventDispatcher.hasListenersFor(...)` first) so tables/wrappers allocate only with listeners.
  - Tick task pumping (`LuaTweakerCommon.tickActiveEngineTasks`) caches `task` table handles per engine
    (`TaskPumpCache`), skips `task._tick` when `task._hasPending == false`, and calls
    `TaskServiceImpl.tick(engine)` directly only when `getQueuedTaskCount() > 0` instead of bouncing
    Java → Lua `_java_tick` → Java on idle ticks.
  - Keybind polling (`DynamicKeyMappingHandler`) uses `IKeyBindService.getRegistrationVersion()` to
    skip per-tick resyncs when no keybinds were added, pre-parses `KeyModifier` enums, and keeps edge
    state (`wasDown`) in `KeyMappingState`.
- **Long-lived AI/callback bridges cache and latch shutdown:** per-tick per-entity objects (e.g.
  `MinecraftLuaGoal`) resolve function refs (`GoalCallbacks`) once at construction and latch an
  `engineClosed` flag after the first `IllegalStateException` from a reloaded engine instead of
  repeating `rawget`/exception catches every tick.
- **Render-thread scratch reuse & per-frame indices:** per-frame hooks
  (`MinecraftWorldRenderEventListener.onRenderLevel` / `projectToClip` / `findInLevel`) check listener
  presence before copying matrices, reuse `ThreadLocal` scratch buffers (`float[16]`, JOML `Vector3f`,
  `Quaternionf`, `Vector4f`, `Matrix4f`), and index `level.entitiesForRendering()` once per frame in a
  cleared `ThreadLocal<Map<UUID, Entity>>` instead of O(N) scans per `GetEntity(uuid)`.

---

# Project Structure (Current)

| Module | Role | Depends On |
|---|---|---|
| `common-api/` | Pure Java 21: PAL, VM interfaces, `@LuaDoc`/`@LuaDefault`, object wrappers | `modules/module-integration-api` (pure types only) |
| `modules/module-integration-api/` | Integration contracts (Geo/JEI specs + service interfaces). Zero deps | *(none)* |
| `core-engine/` | Luava VM wrapper, **LuaBinder**, **DynamicJavaProxy**, async logger (ASCII), linter, stub generator, LuaModManager | `common-api` |
| `modules/module-content/` | Content builders (items/blocks/fluids/entities/tabs/keybinds), ProjectileRegistry | `common-api`, `core-engine` |
| `modules/module-recipes/` | Recipe manipulation + builder DSL | `common-api`, `core-engine` |
| `modules/module-events/` | Shared event bus (replace semantics) | `common-api`, `core-engine` |
| `modules/module-entities/` | Unified entity/player tables, AI goals, LuaBinder bindings | `common-api`, `core-engine` |
| `modules/module-interaction/` | World/block interaction, entity wrapping | `common-api`, `core-engine`, `module-entities` |
| `modules/module-network/` | Remote events/functions | `common-api`, `core-engine` |
| `modules/module-client/` | GuiService, ClientEffects, keybinds, RunService | `common-api`, `core-engine` |
| `modules/module-storage/` | World/player/session data stores | `common-api`, `core-engine` |
| `modules/module-tasks/` | Task scheduler bridge | `common-api`, `core-engine` |
| `modules/module-math/` | Vector3/Vector2/Color3, math/string extensions, `Curve` path samplers | `common-api`, `core-engine` |
| `modules/module-text/` | Minecraft text components (literal/translate/keybind/score, styles, JSON/legacy) | `common-api`, `core-engine` |
| `modules/module-interception/` | Anvil/brewing/trade interception | `common-api`, `core-engine` |
| `modules/module-command/` | Custom Brigadier top-level Lua command service | `common-api`, `core-engine` |
| `modules/module-loot/` | Loot table manipulation (mob drops, chest loot, block drops, fishing) | `common-api`, `core-engine` |
| `modules/module-worldgen/` | Ore, vegetation, mixed vein, biome modifier planning | `common-api`, `core-engine` |
| `modules/module-noise/` | Deterministic Simplex, fBm, ridged, Voronoi, domain-warp noise | `common-api`, `core-engine` |
| `modules/module-dimensions/` | Custom dimensions + custom biomes (`Biomes` + `Dimensions`) | `common-api`, `core-engine` |
| `modules/module-spawnrules/` | Programmable Lua entity spawn rules per dimension | `common-api`, `core-engine` |
| `modules/module-structures/` | Single-template NBT structure registration and runtime placement | `common-api`, `core-engine` |
| `modules/module-update/` | Declarative update checker (https-only) + permission-gated `Net:HttpGet` (`net.http`) | `common-api`, `core-engine` |
| `common/` | Shared Architectury MC PAL, registrars, mixins, commands | `common-api`, `core-engine`, `modules/*` |
| `neoforge/` | Runnable NeoForge 21.1.242 loader (capabilities, fluids, JEI, events) | `common`, `modules/*`, NeoForge |
| `fabric/` | Runnable Fabric 1.21.1 loader (transfer storage, rendering, loot/events) | `common`, `modules/*`, Fabric API |

Entrypoints: `com.luatweaker.common.LuaTweakerCommon`, `com.luatweaker.neoforge.LuaTweakerNeoForge`
(`@Mod("luatweaker")`), `com.luatweaker.fabric.LuaTweakerFabric`.

---

# Build & Run

```sh
./gradlew build                                                  # full build (CI)
./gradlew :neoforge:classes :neoforge:syncLuaMods                # dev build + sync assets
./gradlew :fabric:classes :fabric:syncLuaMods
./gradlew :neoforge:runClient                                    # or runServer
./gradlew :fabric:runClient                                      # or runServer
./gradlew test                                                   # all tests
./gradlew pmdMain pmdTest                                        # full PMD gate
./gradlew :modules:module-recipes:test --tests *EngineTest       # single test class
```

Environment: Java 21 (Temurin), Gradle wrapper, Architectury Loom (NeoForge 21.1.242 + Fabric Loader
0.16.10). CI: `.github/workflows/build.yml`.

---

# LuaMod Directory (Game Run Dir)

- `luamods/<mod_id>/manifest.json` — identity + metadata (`id`, `name`, `author`, `version`, `main`,
  `permissions`, `update_url`).
- `luamods/<mod_id>/default_config.json` — defaults copied to `luaconfig/<mod_id>.json`.
- `luamods/<mod_id>/main.lua` — single autonomous entrypoint requiring `src/startup`, `src/server`,
  `src/client`.
- `luamods/<mod_id>/assets/` + `data/` — auto-mounted virtual resourcepack & datapack roots.
- `.luatweaker/stubs/` — auto-generated EmmyLua stubs (class inheritance included).
- `logs/luatweaker/mods/<mod_id>.log` — dedicated per-mod engine output.
- Execution stages: `startup` (content registration) → `server` (runtime) → `client` (HUD/keybind) —
  all required via `main.lua`; reload instantiates a fresh engine and re-loads mods.
- Dev workspace: `luamods/` is synced to `neoforge/run/luamods/` and `fabric/run/luamods/` by
  `syncLuaMods`.

> **Network security (module-update):** update checks are declarative only — `"update_url": "https://..."`
> in `manifest.json` is fetched engine-side over HTTPS and exposed read-only via
> `mod:GetUpdateStatus()` / `Update`. Free HTTP (`Net:HttpGet`) is denied by default; it requires the
> `"net.http"` manifest permission and triggers red warnings in chat/logs.

---

# Lua Script Style — Roblox (Luau) Convention

- `local` on all variables; implicit globals banned except engine-injected APIs.
- Colon method calls: `object:method()`, chain up to ~3 calls max.
- Banners `-- ==== SECTION ====`, 4-space indent, max 120 chars, line break before operators.
- EmmyLua annotations for public functions: `---@param player Player`, `---@return boolean`
  (use class stubs `Player`/`Entity`).
- Naming: local `camelCase`, API export `PascalCase`, constants `UPPER_SNAKE_CASE`, boolean
  `is*/has*/can*`, callback `on*`.
- Banned: `goto`, single-letter variables except `i`, massive string concatenation (use `[[ ]]` /
  `table.concat`).
- Script order: banner → `require` → config (`mod:GetConfig()`) → constants → private functions →
  public API → final `print()`.

---

# In-Game Commands

- `/lt reload` — hot-reload Lua, regenerate stubs, re-apply recipes.
- `/lt doctor` — health diagnostics: mods + per-mod load errors + engine/service status.
- `/lt hand` — inspect held item/block.
- `/lt syntax <file>` — syntax check.
- `/lt list` — list loaded mods/scripts.
- `/lt debug [on|off]` — toggle debug logging.

---

# Test Quirks

- Tests use `Mock*` interfaces — no Minecraft runtime required.
- `AsyncFileLogger` shuts down in `@AfterAll`.
- `RecipeScriptFixture.findScriptFile()` resolves test Lua fixtures from
  `modules/module-recipes/src/test/resources/`.
- Every module has its own `build.gradle` with JUnit dependencies; new modules add test dependencies
  if needed.
