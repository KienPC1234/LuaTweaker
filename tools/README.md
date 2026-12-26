# Multi-Platform Minecraft & Modding Inspection Toolkit (`mc_inspect`)

Cross-platform CLI and interactive REPL toolkit (Windows, Linux, macOS) written in pure standard Python 3 with zero external pip dependencies.

Key Features:
* **Forward-Compatible Multi-Version and Multi-Platform**: Automatically discovers Minecraft versions (1.21.1, 1.21.2+, 1.22+) and mod loaders (NeoForge, Fabric, Forge, and Vanilla mapped jars).
* **Automated Workspace Scanning**: Auto-discovers artifacts across all workspace subprojects (`*-platform`, `moddev/artifacts`, `.gradle/loom-cache`, `build/libs`) and global Gradle caches (`fabric-loom`, `forge_gradle`, `neoforged`, `modules-2`).
* **Source & Bytecode Inspection**: Reads official Mojang-mapped Java sources directly from `sources.jar`, disassembles bytecode instructions via `javap`, and parses `.class` files in pure Python for exact call graphs and Mixin points.
* **Bytecode Analysis & AI Context**: `callers`, `callees`, `mixin-points`, `overrides`, token-budgeted `context`, and cross-version API `diff`.
* **Fast Lookup for Registries, Gameplay Primitives, and Capabilities**: Instantly inspects game components, sound events, particles, mob effects, entity types, tags, network packets, and capabilities.

---

## 1. Quick Start

* **Windows**: `tools\mc <command> [args]` or `python tools/mc_inspect.py <command> [args]`
* **Linux / macOS**: `./tools/mc <command> [args]`
* **Interactive Shell / REPL**: `tools\mc shell` (or `tools\mc repl`)
* **Manual Platform Override**: Pass `--platform <neoforge|fabric|forge>` or `--sources <path>` / `--jar <path>`
* **Fuzzy Command Suggestions**: Automatically suggests the closest matching command on typos (e.g. `mc sorce` -> suggests `source`).
* **Global Flags Anywhere**: `--json`, `--refresh`, `--platform`, `--sources`, and `--jar` work before or after the subcommand.
* **Standard Exit Codes**: `0` success, `1` query/runtime failure (missing source/class/method), `2` CLI usage error. With `--json`, errors are emitted as `{"error": "...", "exit_code": N}` on stdout.
* **javap Timeout**: subprocesses time out after 30s by default; override with `MC_JAVAP_TIMEOUT=<seconds>` or `MC_JAVAP=<path>`.

> Smart Short Name Resolution: Any command accepting a class name supports unqualified short names (e.g. `Items` automatically resolves to `net.minecraft.world.item.Items` with 1,333 items rather than `net.minecraft.references.Items`).

---

## 2. Command Reference

| Command | Domain | Description | Practical Example |
|---|---|---|---|
| `status` / `platform` | Environment | Displays active platform, Minecraft version, sources JAR, merged JAR, and classpath | `tools\mc status` |
| `source <class> [-m fn]` | Mojmap Source | Displays original Java source from `sources.jar` (supports extracting single methods or line ranges) | `tools\mc source MobEffect -m applyEffectTick` |
| `disasm <class> [-c] [-m]` | Bytecode | Disassembles bytecode instructions via `javap` with resolved classpath | `tools\mc disasm 'Util$OS' -m openFile -c` |
| `effects [query]` | Gameplay | Inspects built-in `MobEffects` (constant, ID, category Beneficial/Harmful/Neutral, color hex) | `tools\mc effects speed` |
| `potions [query]` | Gameplay | Inspects built-in `Potions` (`minecraft:healing`, `swiftness`, etc.) | `tools\mc potions healing` |
| `sounds [query]` | Audio | Inspects 1,580+ built-in `SoundEvents` identifiers | `tools\mc sounds anvil` |
| `particles [query]` | Visual | Inspects 100+ built-in `ParticleTypes` (`flame`, `crit`, `smoke`, etc.) | `tools\mc particles flame` |
| `entities [query]` | Entities | Inspects 130+ built-in `EntityType` constants, Java classes, and MobCategory | `tools\mc entities zombie` |
| `capabilities [query]` | Capabilities | Inspects platform capabilities (NeoForge: `ItemHandler`, `EnergyStorage`, `FluidHandler`; Fabric: Transfer API) | `tools\mc capabilities item` |
| `events [query]` | Events | Inspects platform events (including `@Cancelable`, `@HasResult`, and getter methods) | `tools\mc events damage` |
| `extensions [query]` | Extensions | Inspects platform extension interfaces (`IItemExtension`, etc.) | `tools\mc extensions item` |
| `components [query]` | Data | Inspects Minecraft 1.20.5+ `DataComponents` (NBT replacement: `CUSTOM_DATA`, `FOOD`, etc.) | `tools\mc components food` |
| `attributes [query]` | Entity Stats | Inspects built-in entity `Attributes` (default values, min, max ranges) | `tools\mc attributes health` |
| `properties [query]` | Block States | Inspects 112+ `BlockStateProperties` (`FACING`, `WATERLOGGED`, `POWERED`, etc.) | `tools\mc properties facing` |
| `packets [query]` | Network | Inspects 158+ network protocol packets (`Clientbound*`, `Serverbound*`) | `tools\mc packets block` |
| `registries [query]` | Core | Inspects built-in `BuiltInRegistries` | `tools\mc registries` |
| `tags [category]` | Tags | Inspects built-in TagKeys (item, block, enchantment, entity, biome, fluid) | `tools\mc tags enchantment` |
| `usages <symbol>` | References | Exact bytecode callers for `Class#member` / `Class.member`; bare symbol falls back to source regex | `tools\mc usages LivingEntity#hurt` |
| `callers <class> [method]` | Analysis | Finds exact bytecode call sites (owner + name + descriptor) | `tools\mc callers LivingEntity hurt` |
| `callees <class> [method]` | Analysis | Lists bytecode invocations/field accesses from a method | `tools\mc callees LivingEntity hurt --type INVOKE` |
| `mixin-points <class> [method]` | Mixin | Lists `INVOKE`, `FIELD`, `NEW`, `RETURN` points with target ordinals | `tools\mc mixin-points LivingEntity hurt --type RETURN` |
| `overrides <class> <method>` | Hierarchy | Finds descendant classes overriding a method | `tools\mc overrides LivingEntity hurt` |
| `context <class> [method]` | AI Context | Bundles hierarchy, methods, source, and optional references within `--max-tokens` | `tools\mc --json context LivingEntity hurt --callers --callees --overrides --mixin-points --max-tokens 8000` |
| `diff <old> <new>` | Versioning | Compares class/method/field API between two compiled versions | `tools\mc diff old.jar new.jar --class LivingEntity` |
| `doctor` | Diagnostics | Checks Python, Gradle, JDK/javap, JAR compatibility, mappings, cache | `tools\mc doctor` |
| `tree <class>` | Hierarchy | Displays class inheritance hierarchy (`extends` and `implements`) | `tools\mc tree Zombie` |
| `fields <class> [-q]` | Reflection | Lists declared fields and enum constants | `tools\mc fields InteractionResult` |
| `methods <class> [-q]` | Reflection | Lists declared methods and method signatures | `tools\mc methods ItemStack -q get` |
| `search <query>` | Index | Searches classes by name or regex | `tools\mc search MobEffect` |
| `shell` / `repl` | Interactive | Starts an interactive REPL shell | `tools\mc shell` |
| `--json` | Automation | Outputs results in structured JSON format | `tools\mc --json effects` or `tools\mc effects --json` |

---

## 3. Bytecode Analysis & AI Context Examples

```bash
# Exact callers of a specific overload
tools\mc --json callers LivingEntity hurt --desc "(Lnet/minecraft/world/damagesource/DamageSource;F)Z"

# Mixin injection points with ordinals (ordinal = per exact target, type_ordinal = per point type)
tools\mc --json mixin-points LivingEntity hurt --type INVOKE

# Overrides in subclasses/implementors
tools\mc --json overrides LivingEntity hurt

# Token-budgeted AI bundle
tools\mc --json context LivingEntity hurt \
    --callers --callees --overrides --mixin-points --max-tokens 8000

# API diff (compiled JARs, or sources JARs with a sibling merged JAR)
tools\mc diff path\to\mc-1.21.1.jar path\to\mc-1.21.4.jar --class 'net\.minecraft\.world\.entity\..*'

# Diagnostics & JAR pair compatibility
tools\mc status --json
tools\mc doctor
```

Notes:
* `usages` is exact when given `Class#member` or `--class Class` (scans compiled bytecode by owner + name + descriptor). A bare symbol keeps the legacy source regex behavior for compatibility.
* `context` trims the largest optional sections (`methods`, then source/reference lists) to stay under `--max-tokens` and reports `truncated_sections`, `estimated_tokens`, and per-section totals.
* `diff` compares public/protected API by default; pass `--all` to include private/package-private and synthetic members.

---

## 4. uv Environment & Tests

The tool uses **Python standard library only** (zero third-party packages). `tools/pyproject.toml` + `tools/uv.lock` pin the no-dependency environment for reproducible runs.

```bash
# One-time sync (creates tools/.venv)
uv sync --directory tools

# Run the tool through uv
uv run --directory tools python mc_inspect.py doctor
uv run --directory tools python mc_inspect.py --json context LivingEntity hurt --mixin-points

# Run tests
uv run --directory tools python -m unittest discover -s . -p "test_mc_inspect.py" -v

# Verify environment health
uv lock --project tools --check
uv pip check --python tools/.venv/Scripts/python.exe
```

Verified standard-library modules: `argparse`, `bisect`, `collections`, `dataclasses`, `difflib`, `glob`, `hashlib`, `json`, `os`, `pathlib`, `re`, `shlex`, `shutil`, `struct`, `subprocess`, `sys`, `tempfile`, `typing`, `unittest`, `unittest.mock`, `zipfile`.

External runtime tool: `javap` / `java` (JDK) for `disasm`, `mixin-target`, and legacy `info`/`tree`/`methods`/`fields` commands. Bytecode analysis commands (`callers`, `callees`, `mixin-points`, `overrides`, `context`, `diff`) work without invoking `javap`.
