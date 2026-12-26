#!/usr/bin/env python3
"""
mc_inspect.py - Multi-Platform Minecraft & Modding Inspection Toolkit & Disassembler.

Supports:
- Minecraft versions: 1.21.1+ and forward-compatible across version upgrades
- Platforms: NeoForge, Fabric, Forge, and Vanilla mapped jars
- Smart platform auto-discovery (pairs merged_jar + sources_jar, ignores 3rd-party mod sources)
- Persistent temp-dir index cache for fast repeated invocations (--refresh, cache info|clear)
- Official Mojang-mapped Java sources directly from sources.jar
- Compiled bytecode via javap (with auto-resolved classpath)
- Mixin-ready target descriptor generator ('mixin-target')
- Vanilla shaders & assets inspection ('shaders', 'assets')
- Subclass/implementor search ('subclasses') and fast regex grep ('grep')
- Bytecode-level analysis: callers, callees, mixin-points, overrides
- Token-budgeted AI context bundle ('context') and API diff ('diff')
- Environment diagnostics ('doctor') with JAR pair compatibility checks
- Game mechanics & Registry inspection:
    * Components, Attributes, Properties, Packets, Effects, Potions,
      Sounds, Particles, Entities, Registries, Tags, Capabilities, Events, Extensions
- Interactive REPL shell ('mc shell') with fuzzy command suggestions
"""

import argparse
import difflib
import glob
import hashlib
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

import mc_bytecode as mb

# Terminal color codes (ANSI)
USE_COLOR = sys.stdout.isatty() and os.environ.get("NO_COLOR") is None

CYAN = "\033[96m" if USE_COLOR else ""
GREEN = "\033[92m" if USE_COLOR else ""
YELLOW = "\033[93m" if USE_COLOR else ""
RED = "\033[91m" if USE_COLOR else ""
MAGENTA = "\033[95m" if USE_COLOR else ""
BOLD = "\033[1m" if USE_COLOR else ""
DIM = "\033[2m" if USE_COLOR else ""
RESET = "\033[0m" if USE_COLOR else ""

CACHE_VERSION = 5
DEFAULT_JAVAP_TIMEOUT = 30.0

try:
    JAVAP_TIMEOUT = float(os.environ.get("MC_JAVAP_TIMEOUT", str(DEFAULT_JAVAP_TIMEOUT)))
    if JAVAP_TIMEOUT <= 0:
        JAVAP_TIMEOUT = DEFAULT_JAVAP_TIMEOUT
except ValueError:
    JAVAP_TIMEOUT = DEFAULT_JAVAP_TIMEOUT

CLI_EXIT_OK = 0
CLI_EXIT_ERROR = 1
CLI_EXIT_USAGE = 2

THIRD_PARTY_MOD_MARKERS = (
    "teamreborn", "energy-", "geckolib", "jei-", "rei-", "emi-",
    "architectury", "luava", "cloth-config", "modmenu", "sodium", "iris",
    "lithium", "fabric-api", "kotlin", "mixin",
)

LIB_CLASSPATH_MARKERS = (
    "geckolib", "jei", "rei", "emi", "luava", "architectury",
)

VALID_COMMANDS = [
    "search", "find", "source", "disasm", "javap", "info", "tree", "methods", "fields",
    "events", "extensions", "registries", "tags", "components", "attributes", "properties",
    "packets", "effects", "potions", "sounds", "particles", "entities", "capabilities", "caps",
    "usages", "references", "refs", "grep", "subclasses", "mixin-target", "mixin",
    "callers", "callees", "mixin-points", "context", "diff", "overrides", "doctor",
    "shaders", "assets", "cache", "classpath", "status", "platform", "shell", "repl", "-i",
    "-f", "-s", "-d", "list-methods",
]

GLOBAL_VALUE_OPTIONS = ("--platform", "--sources", "--jar")
GLOBAL_FLAG_OPTIONS = ("--json", "--refresh")


def get_repo_root() -> Path:
    cur = Path(__file__).resolve().parent
    while cur != cur.parent:
        if (cur / ".git").exists() or (cur / "settings.gradle").exists() or (cur / "settings.gradle.kts").exists():
            return cur
        cur = cur.parent
    return Path(__file__).resolve().parent.parent


def get_cache_dir() -> Path:
    return Path(tempfile.gettempdir()) / "mc_inspect"


def suggest_command(typed: str) -> Optional[str]:
    matches = difflib.get_close_matches(typed.lower(), VALID_COMMANDS, n=1, cutoff=0.5)
    return matches[0] if matches else None


def _is_sources_jar(name_lower: str) -> bool:
    return bool(re.search(r"[-_.]sources\.jar$", name_lower))


def _is_third_party_jar(name_lower: str) -> bool:
    return any(marker in name_lower for marker in THIRD_PARTY_MOD_MARKERS)


def _jar_stat(path: Optional[Path]) -> Optional[Dict[str, int]]:
    if not path or not path.exists():
        return None
    st = path.stat()
    return {"size": st.st_size, "mtime_ns": st.st_mtime_ns}


def _score_mc_sources_jar(path: Path, pref_lower: str) -> int:
    name_l = path.name.lower()
    path_l = str(path).lower()
    if "intermediary" in name_l or "resource" in name_l:
        return -100
    if _is_third_party_jar(name_l):
        return -50

    score = 0
    if "sourcesandcompiled" in name_l:
        score += 130
    elif "minecraft-merged" in name_l:
        score += 100
    elif "minecraft-client" in name_l or "minecraft-common" in name_l:
        score += 70
    elif "neoforge" in name_l or "minecraft" in name_l:
        score += 50
    elif "fabric" in name_l:
        score += 20

    if pref_lower and (pref_lower in name_l or pref_lower in path_l):
        score += 40
    if "mojang" in name_l or "layered" in name_l:
        score += 15
    if "1.21.1" in name_l:
        score += 5
    return score


def _score_mc_merged_jar(path: Path, pref_lower: str) -> int:
    name_l = path.name.lower()
    path_l = str(path).lower()
    if "intermediary" in name_l or "resource" in name_l or _is_sources_jar(name_l):
        return -100
    if _is_third_party_jar(name_l):
        return -50

    score = 0
    if "sourcesandcompiled" in name_l:
        score += 130
    elif "minecraft-merged" in name_l:
        score += 100
    elif "minecraft-clientonly" in name_l or "minecraft-client-only" in name_l:
        score += 65
    elif "minecraft-client" in name_l or "minecraft-common" in name_l:
        score += 55
    elif "merged" in name_l or "mapped" in name_l:
        score += 40

    if pref_lower and (pref_lower in name_l or pref_lower in path_l):
        score += 40
    if "mojang" in name_l:
        score += 10
    if "layered" in name_l:
        score += 8
    if "1.21.1" in name_l:
        score += 5
    return score


def get_project_mc_version(repo_root: Path) -> Optional[str]:
    props = repo_root / "gradle.properties"
    if not props.is_file():
        return None
    try:
        for line in props.read_text(encoding="utf-8", errors="ignore").splitlines():
            m = re.match(r"^\s*minecraft_version\s*=\s*([0-9]+\.[0-9]+(?:\.[0-9]+)?)\s*$", line)
            if m:
                return m.group(1)
    except OSError:
        pass
    return None


def _jar_detected_mc_version(jar: Path) -> Optional[str]:
    try:
        with zipfile.ZipFile(jar, "r") as z:
            if "net/minecraft/DetectedVersion.java" in z.namelist():
                src = z.read("net/minecraft/DetectedVersion.java").decode("utf-8", errors="ignore")
                m = re.search(r'this\.name\s*=\s*"([^"]+)"', src)
                if m:
                    return m.group(1)
    except (zipfile.BadZipFile, OSError):
        pass
    m_name = re.search(r"(?:minecraft|client|server|merged)[-_](1\.[0-9]+(?:\.[0-9]+)?)", jar.name)
    return m_name.group(1) if m_name else None


def _jar_has_prefix(jar: Path, prefix: str) -> bool:
    try:
        with zipfile.ZipFile(jar, "r") as z:
            return any(n.startswith(prefix) for n in z.namelist())
    except (zipfile.BadZipFile, OSError):
        return False


def _sibling_sources_jar(merged_jar: Path) -> Optional[Path]:
    stem = merged_jar.name[:-4] if merged_jar.name.lower().endswith(".jar") else merged_jar.name
    for candidate_name in (f"{stem}-sources.jar", f"{stem}_sources.jar", f"{stem}.sources.jar"):
        cand = merged_jar.parent / candidate_name
        if cand.exists():
            return cand
    return None


def _sibling_merged_jar(sources_jar: Path) -> Optional[Path]:
    cleaned = re.sub(r"[-_.]sources\.jar$", ".jar", sources_jar.name, flags=re.IGNORECASE)
    if cleaned != sources_jar.name:
        cand = sources_jar.parent / cleaned
        if cand.exists():
            return cand
    return None


# -----------------------------------------------------------------------------
# Jar Discovery & Indexing (Multi-Platform, Cached)
# -----------------------------------------------------------------------------

class JarIndex:
    """Manages discovery, persistent caching, and rapid lookup across platforms and versions."""

    def __init__(
        self,
        repo_root: Path,
        platform_pref: Optional[str] = None,
        custom_sources: Optional[str] = None,
        custom_merged: Optional[str] = None,
        refresh_cache: bool = False,
    ):
        self.repo_root = repo_root
        self.platform_pref = platform_pref or os.environ.get("MC_PLATFORM")
        self.custom_sources = custom_sources or os.environ.get("MC_SOURCES_JAR")
        self.custom_merged = custom_merged or os.environ.get("MC_MERGED_JAR")
        self.refresh_cache = refresh_cache

        self.merged_jar: Optional[Path] = None
        self.sources_jar: Optional[Path] = None
        self.assets_jar: Optional[Path] = None
        self.all_jars: List[Path] = []
        self.extra_sources_jars: List[Path] = []
        self._source_index: Set[str] = set()
        self._source_namelist: List[str] = []
        self._simple_name_map: Dict[str, List[str]] = {}
        self._merged_simple_map: Optional[Dict[str, List[str]]] = None
        self._merged_namelist: Optional[List[str]] = None
        self._jar_entries_cache: Dict[str, Set[str]] = {}
        self.class_cache = mb.ClassCache()
        self._hierarchy_cache: Optional[Dict[str, Dict[str, Any]]] = None

        self.discovered_platforms: List[Dict[str, Any]] = []
        self.active_platform_type: str = "Unknown"
        self.active_platform_version: str = "Unknown"
        self.active_mc_version: str = "Unknown"

        self.cache_hit: bool = False
        self.cache_path: Path = self._compute_cache_path()

        if not self._can_use_cache() or not self._load_cache():
            self._discover_all()
            if self._can_use_cache():
                self._save_cache()

    def _compute_cache_path(self) -> Path:
        key_raw = f"{self.repo_root}|{self.platform_pref or 'auto'}"
        digest = hashlib.sha256(key_raw.encode("utf-8")).hexdigest()[:16]
        return get_cache_dir() / f"index_{digest}.json"

    def _can_use_cache(self) -> bool:
        return not self.refresh_cache and not self.custom_sources and not self.custom_merged

    def _load_cache(self) -> bool:
        if not self.cache_path.exists():
            return False
        try:
            data = json.loads(self.cache_path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            return False

        if data.get("cache_version") != CACHE_VERSION:
            return False

        src_str = data.get("sources_jar")
        mrg_str = data.get("merged_jar")
        ast_str = data.get("assets_jar")

        src_path = Path(src_str) if src_str else None
        mrg_path = Path(mrg_str) if mrg_str else None
        ast_path = Path(ast_str) if ast_str else None

        if src_path and _jar_stat(src_path) != data.get("sources_stat"):
            return False
        if mrg_path and _jar_stat(mrg_path) != data.get("merged_stat"):
            return False
        if ast_path and not ast_path.exists():
            return False

        self.sources_jar = src_path
        self.merged_jar = mrg_path
        self.assets_jar = ast_path
        self.all_jars = [Path(p) for p in data.get("all_jars", []) if Path(p).exists()]
        self.extra_sources_jars = [Path(p) for p in data.get("extra_sources_jars", []) if Path(p).exists()]
        self.discovered_platforms = data.get("discovered_platforms", [])
        self.active_platform_type = data.get("active_platform_type", "Unknown")
        self.active_platform_version = data.get("active_platform_version", "Unknown")
        self.active_mc_version = data.get("active_mc_version", "Unknown")
        self._source_namelist = data.get("source_namelist", [])
        self._source_index = {
            e[:-5].replace("/", ".") for e in self._source_namelist if e.endswith(".java")
        }
        simple_map: Dict[str, List[str]] = {}
        for cls_name in self._source_index:
            simple = cls_name.split(".")[-1]
            simple_map.setdefault(simple.lower(), []).append(cls_name)
        self._simple_name_map = simple_map
        self.cache_hit = True
        return True

    def _save_cache(self) -> None:
        try:
            self.cache_path.parent.mkdir(parents=True, exist_ok=True)
            payload = {
                "cache_version": CACHE_VERSION,
                "sources_jar": str(self.sources_jar) if self.sources_jar else None,
                "sources_stat": _jar_stat(self.sources_jar),
                "merged_jar": str(self.merged_jar) if self.merged_jar else None,
                "merged_stat": _jar_stat(self.merged_jar),
                "assets_jar": str(self.assets_jar) if self.assets_jar else None,
                "all_jars": [str(p) for p in self.all_jars],
                "extra_sources_jars": [str(p) for p in self.extra_sources_jars],
                "discovered_platforms": self.discovered_platforms,
                "active_platform_type": self.active_platform_type,
                "active_platform_version": self.active_platform_version,
                "active_mc_version": self.active_mc_version,
                "source_namelist": self._source_namelist,
            }
            self.cache_path.write_text(json.dumps(payload), encoding="utf-8")
        except OSError:
            pass

    def _index_sources_jar(self) -> None:
        if not self.sources_jar or not self.sources_jar.exists():
            return
        try:
            with zipfile.ZipFile(self.sources_jar, "r") as z:
                self._source_namelist = [n for n in z.namelist() if n.endswith(".java")]
                for entry in self._source_namelist:
                    cls_name = entry[:-5].replace("/", ".")
                    self._source_index.add(cls_name)
                    simple = cls_name.split(".")[-1]
                    self._simple_name_map.setdefault(simple.lower(), []).append(cls_name)
        except (zipfile.BadZipFile, OSError):
            pass

    def _discover_all(self) -> None:
        pref_lower = (self.platform_pref or "").lower()
        target_mc_ver = get_project_mc_version(self.repo_root)
        gradle_home = Path(os.environ.get("GRADLE_USER_HOME", os.path.expanduser("~/.gradle")))

        # Fast path: explicit sources + merged JARs (no broad Gradle/workspace scan needed).
        if self.custom_sources and self.custom_merged:
            self.sources_jar = Path(self.custom_sources)
            self.merged_jar = Path(self.custom_merged)
            if self.merged_jar.exists():
                self.all_jars.append(self.merged_jar)
            self._index_sources_jar()
            self._detect_environment_info(target_mc_ver)
            if self.merged_jar.exists() and _jar_has_prefix(self.merged_jar, "assets/minecraft/shaders/"):
                self.assets_jar = self.merged_jar
            return

        mc_src_candidates: List[Path] = []
        mc_merged_candidates: List[Path] = []

        # 1. Scan workspace subprojects for platform artifact folders
        for child in sorted(self.repo_root.iterdir()):
            if not child.is_dir() or child.name.startswith("."):
                continue
            if not (child.name.endswith("-platform") or "platform" in child.name.lower() or (child / "build.gradle").exists()):
                continue

            patterns = [
                child / "build" / "moddev" / "artifacts" / "*.jar",
                child / "build" / "loom-cache" / "**" / "*.jar",
                child / ".gradle" / "loom-cache" / "**" / "*.jar",
                child / "build" / "libs" / "*.jar",
            ]
            found_jars: List[Path] = []
            for pat in patterns:
                for match in glob.glob(str(pat), recursive=True):
                    found_jars.append(Path(match))

            p_type = "Unknown"
            if "neoforge" in child.name.lower():
                p_type = "NeoForge"
            elif "fabric" in child.name.lower():
                p_type = "Fabric"
            elif "forge" in child.name.lower():
                p_type = "Forge"

            has_mc = False
            for jar in found_jars:
                name_l = jar.name.lower()
                if "extra" in name_l or "resource" in name_l:
                    continue
                if _is_sources_jar(name_l):
                    if _score_mc_sources_jar(jar, pref_lower) > 0:
                        mc_src_candidates.append(jar)
                        has_mc = True
                    elif jar not in self.extra_sources_jars:
                        self.extra_sources_jars.append(jar)
                elif _score_mc_merged_jar(jar, pref_lower) > 0:
                    mc_merged_candidates.append(jar)
                    has_mc = True
                    if jar not in self.all_jars:
                        self.all_jars.append(jar)
            if has_mc:
                self.discovered_platforms.append({"name": child.name, "platform_type": p_type})

        # 2. Scan Gradle fabric-loom minecraftMaven & neoforged caches
        loom_maven = gradle_home / "caches" / "fabric-loom" / "minecraftMaven"
        if loom_maven.is_dir():
            for jar in loom_maven.rglob("*.jar"):
                name_l = jar.name.lower()
                if "intermediary" in name_l or "resource" in name_l:
                    continue
                if _is_sources_jar(name_l):
                    if _score_mc_sources_jar(jar, pref_lower) > 0:
                        mc_src_candidates.append(jar)
                elif _score_mc_merged_jar(jar, pref_lower) > 0:
                    mc_merged_candidates.append(jar)

        for cache_sub in ("forge_gradle", "neoforged"):
            cache_dir = gradle_home / "caches" / cache_sub
            if not cache_dir.is_dir():
                continue
            for jar in cache_dir.rglob("*.jar"):
                name_l = jar.name.lower()
                if "intermediary" in name_l or "fancymodloader" in name_l or "resource" in name_l:
                    continue
                if _is_sources_jar(name_l) and _score_mc_sources_jar(jar, pref_lower) > 0:
                    mc_src_candidates.append(jar)
                elif _score_mc_merged_jar(jar, pref_lower) > 0:
                    mc_merged_candidates.append(jar)

        # Full Mojmap Minecraft+NeoForge sources produced by neoformruntime (preferred ONLY if MC version matches)
        neoform_dir = gradle_home / "caches" / "neoformruntime" / "intermediate_results"
        if neoform_dir.is_dir():
            for pattern in (
                "sourcesAndCompiled*_output.jar",
                "decompile_*_output.jar",
                "transformSources_*_output.zip",
                "sourcesWithNeoForge_*_output.zip",
            ):
                for jar in sorted(neoform_dir.glob(pattern)):
                    if not jar.is_file():
                        continue
                    jar_ver = _jar_detected_mc_version(jar)
                    if target_mc_ver and jar_ver and jar_ver != target_mc_ver:
                        continue
                    mc_src_candidates.append(jar)

        # 3. Choose the best matched (merged_jar, sources_jar) pair
        score_pref = pref_lower or "neoforge"

        def _ver_bonus(p: Path) -> int:
            if not target_mc_ver:
                return 0
            return 100 if target_mc_ver in str(p) else -100

        mc_merged_candidates = sorted(
            set(mc_merged_candidates),
            key=lambda p: (_ver_bonus(p), _score_mc_merged_jar(p, score_pref), str(p)),
            reverse=True,
        )
        mc_src_candidates = sorted(
            set(mc_src_candidates),
            key=lambda p: (_score_mc_sources_jar(p, score_pref), p.stat().st_size if p.exists() else 0),
            reverse=True,
        )

        if self.custom_merged:
            self.merged_jar = Path(self.custom_merged)
        elif mc_merged_candidates:
            paired = next((j for j in mc_merged_candidates if _sibling_sources_jar(j) is not None), None)
            self.merged_jar = paired or mc_merged_candidates[0]

        if self.custom_sources:
            self.sources_jar = Path(self.custom_sources)
        elif mc_src_candidates:
            self.sources_jar = mc_src_candidates[0]
            # Keep other version-matched source jars as fallback layers (e.g. NeoForge patches
            # plus full decompiled Minecraft sources) so get_source can search across them.
            for cand in mc_src_candidates:
                if cand != self.sources_jar and cand not in self.extra_sources_jars:
                    self.extra_sources_jars.append(cand)
            if self.merged_jar:
                sib_src = _sibling_sources_jar(self.merged_jar)
                if sib_src and sib_src != self.sources_jar and sib_src not in self.extra_sources_jars:
                    self.extra_sources_jars.append(sib_src)

        if not self.merged_jar and self.sources_jar:
            sib_mrg = _sibling_merged_jar(self.sources_jar)
            if sib_mrg:
                self.merged_jar = sib_mrg

        if self.merged_jar and self.merged_jar not in self.all_jars:
            self.all_jars.insert(0, self.merged_jar)

        # 4. Add known mod library jars from Gradle cache (bounded scan)
        modules_root = gradle_home / "caches" / "modules-2" / "files-2.1"
        if modules_root.is_dir():
            for group_name in ("software.bernie.geckolib", "mezz.jei", "dev.architectury", "me.shedaniel", "dev.emi"):
                group_dir = modules_root / group_name
                if not group_dir.is_dir():
                    continue
                for jar in group_dir.rglob("*.jar"):
                    name_l = jar.name.lower()
                    if _is_sources_jar(name_l) or "javadoc" in name_l:
                        continue
                    if any(k in name_l for k in LIB_CLASSPATH_MARKERS) and jar not in self.all_jars:
                        self.all_jars.append(jar)

        # 5. Index primary sources.jar
        self._index_sources_jar()

        # 6. Detect environment info and locate assets_jar (vanilla shaders/textures/lang)
        self._detect_environment_info(target_mc_ver)
        self.assets_jar = self._discover_assets_jar(gradle_home, mc_merged_candidates)

    def _discover_assets_jar(self, gradle_home: Path, mc_merged_candidates: List[Path]) -> Optional[Path]:
        if self.merged_jar and self.merged_jar.exists() and _jar_has_prefix(self.merged_jar, "assets/minecraft/shaders/"):
            return self.merged_jar

        mc_ver = self.active_mc_version if self.active_mc_version != "Unknown" else ""
        candidates: List[Path] = []
        for jar in mc_merged_candidates:
            if jar != self.merged_jar:
                candidates.append(jar)
        loom_ver_dir = gradle_home / "caches" / "fabric-loom" / mc_ver if mc_ver else None
        if loom_ver_dir and loom_ver_dir.is_dir():
            candidates.extend(sorted(loom_ver_dir.glob("minecraft-*.jar")))

        # Prefer matching MC version
        candidates.sort(key=lambda p: (0 if (mc_ver and mc_ver in str(p)) else 1, 0 if "merged" in p.name.lower() else 1, p.name))
        for cand in candidates:
            if cand.exists() and _jar_has_prefix(cand, "assets/minecraft/shaders/"):
                return cand
        return None

    def _detect_environment_info(self, target_mc_ver: Optional[str] = None) -> None:
        primary_jars = [j for j in (self.merged_jar, self.sources_jar) if j]
        is_neoforge = any("neoforge" in str(j).lower() for j in primary_jars) or any(
            c.startswith("net.neoforged.") for c in self._source_index
        )
        is_fabric = any("fabric" in str(j).lower() for j in primary_jars) or any(
            c.startswith("net.fabricmc.") for c in self._source_index
        )
        is_forge = any("forge" in str(j).lower() and "neoforge" not in str(j).lower() for j in primary_jars)

        if is_neoforge:
            self.active_platform_type = "NeoForge"
        elif is_fabric:
            self.active_platform_type = "Fabric"
        elif is_forge:
            self.active_platform_type = "Forge"
        else:
            self.active_platform_type = "Vanilla Minecraft"

        for j in primary_jars + self.all_jars:
            jname = j.name
            m_neo = re.search(r"neoforge-([0-9.]+)", jname)
            if m_neo:
                self.active_platform_version = m_neo.group(1)
                break
            m_fab = re.search(r"fabric-loader-([0-9.]+)", jname)
            if m_fab:
                self.active_platform_version = m_fab.group(1)
                break
            m_for = re.search(r"forge-([0-9.]+)", jname)
            if m_for:
                self.active_platform_version = m_for.group(1)
                break

        det_src = self.get_source_raw("net/minecraft/DetectedVersion.java")
        if det_src:
            m_ver = re.search(r'this\.name\s*=\s*"([^"]+)"', det_src)
            if m_ver:
                self.active_mc_version = m_ver.group(1)

        if self.active_mc_version == "Unknown":
            if target_mc_ver:
                self.active_mc_version = target_mc_ver
            for j in primary_jars + self.all_jars:
                m_mc = re.search(r"(?:minecraft|client|server|merged)[-_](1\.[0-9]+(?:\.[0-9]+)?)", j.name)
                if m_mc:
                    self.active_mc_version = m_mc.group(1)
                    break
            if self.active_mc_version == "Unknown" and self.active_platform_version.startswith("21.1"):
                self.active_mc_version = "1.21.1"

    def _ensure_merged_simple_map(self) -> Dict[str, List[str]]:
        if self._merged_simple_map is not None:
            return self._merged_simple_map
        m: Dict[str, List[str]] = {}
        if self.merged_jar and self.merged_jar.exists():
            for entry in self._merged_entries():
                if entry.endswith(".class"):
                    cls = entry[:-6].replace("/", ".")
                    simple = cls.split(".")[-1]
                    m.setdefault(simple.lower(), []).append(cls)
        self._merged_simple_map = m
        return m

    def _merged_entries(self) -> List[str]:
        if self._merged_namelist is None:
            names: List[str] = []
            if self.merged_jar and self.merged_jar.exists():
                try:
                    with zipfile.ZipFile(self.merged_jar, "r") as z:
                        names = z.namelist()
                except (zipfile.BadZipFile, OSError):
                    names = []
            self._merged_namelist = names
        return self._merged_namelist

    def jar_entries(self, jar: Path) -> Set[str]:
        key = str(jar)
        cached = self._jar_entries_cache.get(key)
        if cached is not None:
            return cached
        entries: Set[str] = set()
        try:
            with zipfile.ZipFile(jar, "r") as z:
                entries = set(z.namelist())
        except (zipfile.BadZipFile, OSError):
            entries = set()
        self._jar_entries_cache[key] = entries
        return entries

    def bytecode_jars(self, include_libraries: bool = False) -> List[Path]:
        jars: List[Path] = []
        if include_libraries:
            jars = [j for j in self.all_jars if j.is_file()]
            if self.merged_jar and self.merged_jar.is_file() and self.merged_jar not in jars:
                jars.insert(0, self.merged_jar)
        else:
            if self.merged_jar and self.merged_jar.is_file():
                jars = [self.merged_jar]
            else:
                jars = [j for j in self.all_jars if j.is_file()]
        return jars

    def load_bytecode_class(self, class_name: str, include_libraries: bool = False) -> Optional[mb.ClassFile]:
        resolved = self.resolve_class(class_name)
        internal = resolved.replace(".", "/")
        cls = mb.load_class_from_jars(self.bytecode_jars(include_libraries), internal, cache=self.class_cache)
        if cls is not None:
            return cls
        if not include_libraries:
            remaining = [j for j in self.all_jars if j.is_file() and j not in self.bytecode_jars(False)]
            cls = mb.load_class_from_jars(remaining, internal, cache=self.class_cache)
        return cls

    def get_hierarchy(self) -> Dict[str, Dict[str, Any]]:
        if self._hierarchy_cache is None:
            self._hierarchy_cache = mb.build_hierarchy(self.bytecode_jars(False))
        return self._hierarchy_cache

    def has_class(self, resolved_name: str) -> bool:
        internal = resolved_name.replace(".", "/")
        entry = internal + ".class"
        if self.merged_jar and entry in self.jar_entries(self.merged_jar):
            return True
        return resolved_name in self._source_index

    def get_classpath(self) -> str:
        sep = ";" if os.name == "nt" else ":"
        return sep.join(str(j) for j in self.all_jars)

    def resolve_class(self, name: str) -> str:
        """Resolves simple, inner, or partial class names to fully qualified names."""
        if "." in name:
            # Handle Outer.Inner when Outer is a simple name
            parts = name.split(".")
            if len(parts) == 2 and parts[0][0:1].isupper() and parts[1][0:1].isupper():
                outer = self.resolve_class(parts[0])
                if "." in outer:
                    return f"{outer}${parts[1]}"
            return name

        # Handle Outer$Inner where Outer is a simple name
        if "$" in name:
            outer_name, inner_name = name.split("$", 1)
            outer_resolved = self.resolve_class(outer_name)
            return f"{outer_resolved}${inner_name}"

        matches = self._simple_name_map.get(name.lower(), [])
        if not matches:
            merged_map = self._ensure_merged_simple_map()
            matches = merged_map.get(name.lower(), [])
        if not matches:
            candidates = [c for c in self._source_index if name.lower() in c.split(".")[-1].lower()]
            if candidates:
                matches = candidates

        if len(matches) == 1:
            return matches[0]

        if len(matches) > 1:
            def rank_package(pkg: str) -> int:
                if "net.minecraft.client.renderer." in pkg or "net.minecraft.client.gui." in pkg:
                    return 2
                if "net.minecraft.world.item." in pkg or "net.minecraft.world.level.block." in pkg:
                    return 1
                if "net.minecraft.world.entity." in pkg or "net.minecraft.world.level." in pkg or "net.minecraft.world.effect." in pkg:
                    return 2
                if "net.minecraft.core." in pkg or "net.minecraft.sounds." in pkg or "net.minecraft.tags." in pkg:
                    return 3
                if "net.minecraft.client." in pkg or "net.minecraft.server." in pkg:
                    return 4
                if "net.minecraft.network." in pkg or "net.minecraft.resources." in pkg:
                    return 5
                if "net.neoforged." in pkg or "net.fabricmc." in pkg or "net.minecraftforge." in pkg:
                    return 6
                if "net.minecraft.references." in pkg or "net.minecraft.data." in pkg:
                    return 10
                return 8

            exact_matches = [c for c in matches if c.split(".")[-1].lower() == name.lower()]
            pool = exact_matches if exact_matches else matches
            pool.sort(key=rank_package)
            return pool[0]

        return name

    def find_classes(self, query: str, limit: int = 50) -> List[Tuple[str, str]]:
        pattern = re.compile(query, re.IGNORECASE)
        results: List[Tuple[str, str]] = []
        seen: Set[str] = set()

        for cls in sorted(self._source_index):
            if pattern.search(cls):
                results.append((cls, "sources.jar"))
                seen.add(cls)
                if len(results) >= limit:
                    return results

        for jar in self.all_jars:
            try:
                with zipfile.ZipFile(jar, "r") as z:
                    for entry in z.namelist():
                        if entry.endswith(".class") and "$" not in entry:
                            cls = entry[:-6].replace("/", ".")
                            if cls not in seen and pattern.search(cls):
                                results.append((cls, jar.name))
                                seen.add(cls)
                                if len(results) >= limit:
                                    return results
            except (zipfile.BadZipFile, OSError):
                continue
        return results

    def get_source_raw(self, zip_path: str) -> Optional[str]:
        if not self.sources_jar or not self.sources_jar.exists():
            return None
        try:
            with zipfile.ZipFile(self.sources_jar, "r") as z:
                if zip_path in z.namelist():
                    with z.open(zip_path) as f:
                        return f.read().decode("utf-8", errors="replace")
        except (zipfile.BadZipFile, OSError):
            pass
        return None

    def get_source(self, class_name: str) -> Optional[str]:
        resolved = self.resolve_class(class_name)
        top_class = resolved.split("$")[0]
        zip_path = top_class.replace(".", "/") + ".java"
        src = self.get_source_raw(zip_path)
        if src:
            return src
        for extra in self.extra_sources_jars:
            try:
                with zipfile.ZipFile(extra, "r") as z:
                    if zip_path in z.namelist():
                        with z.open(zip_path) as f:
                            return f.read().decode("utf-8", errors="replace")
            except (zipfile.BadZipFile, OSError):
                continue
        return None


# -----------------------------------------------------------------------------
# Java Source & Syntax Highlighting
# -----------------------------------------------------------------------------

def highlight_java(text: str) -> str:
    """Lightweight ANSI syntax highlighting for Java sources."""
    if not USE_COLOR:
        return text

    keywords = (
        r"\b(public|protected|private|static|final|abstract|default|class|interface|enum|record|"
        r"extends|implements|throws|return|void|new|this|super|if|else|switch|case|break|"
        r"continue|for|while|do|try|catch|finally|throw|instanceof|synchronized|volatile|transient)\b"
    )
    types = r"\b(int|long|short|byte|float|double|boolean|char|String|Object|ItemStack|LivingEntity|Player|Level)\b"
    annotations = r"(@[A-Za-z0-9_]+)"
    strings = r"(\"[^\"]*\")"

    lines = []
    for line in text.splitlines():
        if line.strip().startswith("//"):
            lines.append(f"{DIM}{line}{RESET}")
            continue
        l = re.sub(keywords, f"{MAGENTA}\\1{RESET}", line)
        l = re.sub(annotations, f"{YELLOW}\\1{RESET}", l)
        l = re.sub(types, f"{CYAN}\\1{RESET}", l)
        l = re.sub(strings, f"{GREEN}\\1{RESET}", l)
        lines.append(l)
    return "\n".join(lines)


def _is_method_declaration_line(line: str, method_name: str) -> bool:
    stripped = line.strip()
    if not stripped or stripped.startswith(("//", "*", "/*", "return ", "if ", "if(", "while ", "for ", "switch ", "else", "new ")):
        return False
    # Reject obvious call sites: this.foo(, obj.foo(, foo( at statement start after assignment
    if re.search(r"[.\s=+(]" + re.escape(method_name) + r"\s*\(", stripped) and not re.search(
        r"\b(?:public|protected|private|static|final|abstract|default|synchronized|native)\b.*\b"
        + re.escape(method_name) + r"\s*\(",
        stripped,
    ):
        # Allow package-private return type declarations like "void foo(" or "PostChain load("
        decl_pat = r"^[A-Za-z0-9_<>\[\].,\s@?]+\s+" + re.escape(method_name) + r"\s*\("
        if not re.match(decl_pat, stripped):
            return False
        prefix = stripped.split(method_name + "(", 1)[0].strip()
        if any(tok in prefix for tok in ("=", ".", "return", "throw", "case")):
            return False
    if "=" in stripped.split(method_name, 1)[0]:
        return False
    return bool(re.search(r"\b" + re.escape(method_name) + r"\s*\(", stripped))


def extract_method_sources(source_text: str, method_name: str) -> List[str]:
    """Extracts all matching method declarations (falls back to first call match if none found)."""
    lines = source_text.splitlines()
    name_pat = re.compile(r"\b" + re.escape(method_name) + r"\s*\(")
    matches: List[str] = []

    def capture_from(idx: int) -> Tuple[str, int]:
        start_idx = idx
        while start_idx > 0 and lines[start_idx - 1].strip().startswith(("@", "/*", "*", "//")):
            start_idx -= 1
        depth = 0
        found_open = False
        for j in range(idx, len(lines)):
            clean = re.sub(r'"(\\.|[^"\\])*"', '""', lines[j])
            clean = re.sub(r"'(\\.|[^'\\])*'", "''", clean)
            clean = re.sub(r"//.*$", "", clean)
            for ch in clean:
                if ch == "{":
                    depth += 1
                    found_open = True
                elif ch == "}":
                    depth -= 1
                    if found_open and depth == 0:
                        return "\n".join(lines[start_idx: j + 1]), j
            if not found_open and ";" in clean and depth == 0:
                return "\n".join(lines[start_idx: j + 1]), j
        return "\n".join(lines[start_idx: min(len(lines), idx + 25)]), idx

    i = 0
    while i < len(lines):
        if name_pat.search(lines[i]) and _is_method_declaration_line(lines[i], method_name):
            block, end_idx = capture_from(i)
            matches.append(block)
            i = end_idx + 1
            continue
        i += 1

    if matches:
        return matches

    for idx, line in enumerate(lines):
        if name_pat.search(line):
            block, _ = capture_from(idx)
            return [block]
    return []


# -----------------------------------------------------------------------------
# Bytecode Disassembler via javap
# -----------------------------------------------------------------------------

def resolve_javap_binary() -> str:
    override = os.environ.get("MC_JAVAP")
    if override:
        return override
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        exe = "javap.exe" if os.name == "nt" else "javap"
        candidate = Path(java_home) / "bin" / exe
        if candidate.is_file():
            return str(candidate)
    return "javap"


def is_tool_error_output(text: str) -> bool:
    return text.startswith("Error:") or text.startswith("javap error")


def run_javap(class_name: str, index: JarIndex, verbose: bool = False, bytecode: bool = False, signatures: bool = False) -> str:
    resolved = index.resolve_class(class_name)
    cp = index.get_classpath()

    cmd = [resolve_javap_binary()]
    if cp:
        cmd.extend(["-cp", cp])
    if not bytecode and not verbose:
        cmd.append("-p")
    if signatures:
        cmd.append("-s")
    if bytecode:
        cmd.append("-c")
    if verbose:
        cmd.append("-v")
    cmd.append(resolved)

    try:
        proc = subprocess.run(
            cmd,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            check=False,
            timeout=JAVAP_TIMEOUT,
        )
        if proc.returncode == 0:
            return proc.stdout
        return f"javap error (exit {proc.returncode}):\n{proc.stderr.strip()}"
    except FileNotFoundError:
        return "Error: 'javap' command not found in PATH. Ensure JDK 21 is installed and available."
    except subprocess.TimeoutExpired:
        return f"Error: javap timed out after {JAVAP_TIMEOUT:g}s for '{resolved}'."
    except OSError as exc:
        return f"Error: failed to execute javap: {exc}"


def parse_class_members(javap_output: str) -> Dict[str, Any]:
    lines = javap_output.splitlines()
    res: Dict[str, Any] = {"constructors": [], "methods": [], "fields": [], "header": ""}
    for line in lines:
        line_s = line.strip()
        if not line_s or line_s.startswith(("//", "Compiled from", "}", "{", "static {};")):
            continue
        if any(line_s.startswith(p) for p in ("public class", "public interface", "public enum", "public record", "class ", "interface ", "public final class", "public abstract class")):
            res["header"] = line_s
            continue
        if "(" in line_s and ")" in line_s and ";" in line_s:
            sig_head = line_s.split("(", 1)[0].strip().split()
            if sig_head and (len(sig_head) <= 2 and sig_head[-1].endswith(".")):
                res["constructors"].append(line_s)
            else:
                res["methods"].append(line_s)
        elif ";" in line_s:
            res["fields"].append(line_s)
    return res


def inspect_mixin_targets(class_name: str, index: JarIndex, method_filter: Optional[str] = None) -> List[Dict[str, str]]:
    """Generates Mixin-ready target strings (Lpkg/Cls;methodName(desc)ret) from javap -s -p."""
    resolved = index.resolve_class(class_name)
    raw = run_javap(resolved, index, signatures=True)
    if raw.startswith("javap error") or raw.startswith("Error:"):
        return [{"error": raw}]

    internal = resolved.replace(".", "/")
    lines = raw.splitlines()
    results: List[Dict[str, str]] = []
    flt = method_filter.lower() if method_filter else None

    i = 0
    while i < len(lines):
        line = lines[i].strip()
        if i + 1 < len(lines) and lines[i + 1].strip().startswith("descriptor:"):
            desc = lines[i + 1].strip().split("descriptor:", 1)[1].strip()
            if "(" in line and ")" in line:
                name_part = line.split("(", 1)[0].strip().split()[-1]
                # Constructor detection
                if name_part == resolved or name_part == resolved.split(".")[-1]:
                    m_name = "<init>"
                else:
                    m_name = name_part
                kind = "method"
            else:
                m_name = line.rstrip(";").split()[-1]
                kind = "field"

            if not flt or flt in m_name.lower():
                target = f"L{internal};{m_name}{desc}" if kind == "method" else f"L{internal};{m_name}:{desc}"
                results.append({"kind": kind, "name": m_name, "signature": line, "descriptor": desc, "target": target})
            i += 2
            continue
        i += 1
    return results


# -----------------------------------------------------------------------------
# Assets & Shaders Inspection (Client & Rendering Focus)
# -----------------------------------------------------------------------------

def inspect_shaders(index: JarIndex, query: Optional[str] = None, shader_type: str = "all") -> List[Dict[str, Any]]:
    """Lists vanilla Minecraft shader definitions and GLSL files from assets_jar."""
    if not index.assets_jar or not index.assets_jar.exists():
        return []

    prefix = "assets/minecraft/shaders/"
    type_l = shader_type.lower()
    if type_l in ("core", "post", "program", "include"):
        prefix = f"assets/minecraft/shaders/{type_l}/"

    pattern = re.compile(query, re.IGNORECASE) if query else None
    results: List[Dict[str, Any]] = []

    try:
        with zipfile.ZipFile(index.assets_jar, "r") as z:
            for entry in sorted(z.namelist()):
                if not entry.startswith(prefix) or entry.endswith("/"):
                    continue
                rel = entry[len("assets/minecraft/shaders/"):]
                if pattern and not pattern.search(rel):
                    continue
                info: Dict[str, Any] = {"path": rel, "entry": entry}
                if entry.endswith(".json"):
                    try:
                        data = json.loads(z.read(entry).decode("utf-8", errors="replace"))
                        if "uniforms" in data and isinstance(data["uniforms"], list):
                            info["uniforms"] = [u.get("name", "") for u in data["uniforms"] if isinstance(u, dict)]
                        if "samplers" in data and isinstance(data["samplers"], list):
                            info["samplers"] = [s.get("name", "") for s in data["samplers"] if isinstance(s, dict)]
                        if "targets" in data and isinstance(data["targets"], list):
                            info["targets"] = [t if isinstance(t, str) else t.get("name", "") for t in data["targets"]]
                        if "passes" in data and isinstance(data["passes"], list):
                            info["passes"] = [p.get("name", "") for p in data["passes"] if isinstance(p, dict)]
                    except (json.JSONDecodeError, OSError):
                        pass
                results.append(info)
    except (zipfile.BadZipFile, OSError):
        pass
    return results


def read_asset_text(index: JarIndex, name_or_entry: str, default_prefix: str = "") -> Tuple[Optional[str], Optional[str]]:
    if not index.assets_jar or not index.assets_jar.exists():
        return None, None
    needle = name_or_entry.lstrip("/")
    candidates = [needle]
    if default_prefix and not needle.startswith(default_prefix):
        candidates.append(default_prefix + needle)
    if default_prefix and not needle.endswith((".json", ".fsh", ".vsh", ".glsl", ".txt", ".mcmeta")):
        candidates.append(default_prefix + needle + ".json")

    try:
        with zipfile.ZipFile(index.assets_jar, "r") as z:
            names = z.namelist()
            for cand in candidates:
                if cand in names:
                    return cand, z.read(cand).decode("utf-8", errors="replace")
            # Substring fallback
            needle_l = needle.lower()
            for n in names:
                if default_prefix and not n.startswith(default_prefix):
                    continue
                if needle_l in n.lower() and not n.endswith("/"):
                    return n, z.read(n).decode("utf-8", errors="replace")
    except (zipfile.BadZipFile, OSError):
        pass
    return None, None


def inspect_assets(index: JarIndex, query: str = "", limit: int = 80) -> List[str]:
    if not index.assets_jar or not index.assets_jar.exists():
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    results: List[str] = []
    try:
        with zipfile.ZipFile(index.assets_jar, "r") as z:
            for entry in sorted(z.namelist()):
                if entry.endswith("/") or not (entry.startswith("assets/") or entry.startswith("data/")):
                    continue
                if pattern and not pattern.search(entry):
                    continue
                results.append(entry)
                if len(results) >= limit:
                    break
    except (zipfile.BadZipFile, OSError):
        pass
    return results


# -----------------------------------------------------------------------------
# Inspection Commands: Events, Capabilities, Registries, Components, Gameplay
# -----------------------------------------------------------------------------

def inspect_events(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, Any]]:
    if not index.sources_jar or not index.sources_jar.exists():
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    results = []
    try:
        with zipfile.ZipFile(index.sources_jar, "r") as z:
            for entry in z.namelist():
                if not entry.endswith(".java") or "package-info" in entry:
                    continue
                if not ("event" in entry.lower() and "Event" in entry):
                    continue
                cls_name = entry[:-5].replace("/", ".")
                if pattern and not pattern.search(cls_name):
                    continue
                try:
                    src = z.read(entry).decode("utf-8", errors="ignore")
                except OSError:
                    continue
                if "class " not in src:
                    continue
                is_cancelable = "@Cancelable" in src or "ICancellableEvent" in src
                has_result = "@Event.HasResult" in src or "@HasResult" in src
                getters = re.findall(r"public\s+([A-Za-z0-9_<>\[\]]+)\s+(get[A-Z][A-Za-z0-9_]*)\s*\(\)", src)
                results.append({
                    "class": cls_name,
                    "cancelable": is_cancelable,
                    "has_result": has_result,
                    "getters": [f"{name}(): {ret}" for ret, name in getters[:12]],
                })
    except (zipfile.BadZipFile, OSError):
        pass
    results.sort(key=lambda x: x["class"])
    return results


def inspect_capabilities(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, Any]]:
    results = []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    src = index.get_source_raw("net/neoforged/neoforge/capabilities/Capabilities.java")
    if src:
        inner_classes = re.findall(r"public\s+static\s+final\s+class\s+([A-Za-z0-9_]+)\s*\{([^}]+)\}", src)
        for class_name, body in inner_classes:
            caps = re.findall(
                r"public\s+static\s+final\s+([A-Za-z0-9_<>@\s,]+)\s+([A-Z0-9_]+)\s*=\s*([A-Za-z0-9_]+)\.([A-Za-z0-9_]+)\(",
                body,
            )
            for cap_type, cap_field, factory_cls, factory_method in caps:
                full_name = f"Capabilities.{class_name}.{cap_field}"
                clean_type = re.sub(r"\s+", " ", cap_type).strip()
                if pattern and not (pattern.search(full_name) or pattern.search(class_name) or pattern.search(clean_type)):
                    continue
                results.append({
                    "platform": "NeoForge",
                    "capability": full_name,
                    "domain": class_name,
                    "field": cap_field,
                    "type": clean_type,
                    "factory": f"{factory_cls}.{factory_method}",
                })
    if not results and index.active_platform_type == "Fabric":
        for entry in index._source_namelist:
            if "fabric/api/transfer/v1" in entry and entry.endswith(".java"):
                cls_name = entry[:-5].replace("/", ".")
                simple = cls_name.split(".")[-1]
                if pattern and not pattern.search(cls_name):
                    continue
                results.append({
                    "platform": "Fabric",
                    "capability": simple,
                    "domain": "TransferAPI",
                    "field": simple,
                    "type": cls_name,
                    "factory": "FabricTransfer",
                })
    return results


def inspect_extensions(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, Any]]:
    if not index.sources_jar or not index.sources_jar.exists():
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    results = []
    try:
        with zipfile.ZipFile(index.sources_jar, "r") as z:
            for entry in z.namelist():
                if not entry.endswith(".java") or "package-info" in entry or "extensions" not in entry.lower():
                    continue
                cls_name = entry[:-5].replace("/", ".")
                if pattern and not pattern.search(cls_name):
                    continue
                try:
                    src = z.read(entry).decode("utf-8", errors="ignore")
                except OSError:
                    continue
                methods = re.findall(r"default\s+([A-Za-z0-9_<>\[\],\s]+)\s+([A-Za-z0-9_]+)\s*\(([^)]*)\)", src)
                results.append({
                    "interface": cls_name,
                    "methods": [f"{name}({params.strip()}): {ret.strip()}" for ret, name, params in methods[:15]],
                })
    except (zipfile.BadZipFile, OSError):
        pass
    results.sort(key=lambda x: x["interface"])
    return results


def inspect_registries(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/core/registries/BuiltInRegistries.java") or index.get_source_raw("net/minecraft/core/Registry.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    matches = re.findall(r"Registry<([^>]+)>\s+([A-Z_]+)\s*=\s*registerSimple\(\s*Registries\.([A-Z_]+)", src)
    if not matches:
        matches = [(m[0], m[1], m[1]) for m in re.findall(r"Registry<([^>]+)>\s+([A-Z_]+)\s*=", src)]
    return [
        {"registry": field_name, "type": elem_type, "key": f"Registries.{reg_key}"}
        for elem_type, field_name, reg_key in matches
        if not pattern or pattern.search(field_name) or pattern.search(elem_type)
    ]


def inspect_tags(index: JarIndex, category: str = "item") -> List[Tuple[str, str]]:
    mapping = {
        "item": "net/minecraft/tags/ItemTags.java",
        "block": "net/minecraft/tags/BlockTags.java",
        "enchantment": "net/minecraft/tags/EnchantmentTags.java",
        "entity": "net/minecraft/tags/EntityTypeTags.java",
        "biome": "net/minecraft/tags/BiomeTags.java",
        "fluid": "net/minecraft/tags/FluidTags.java",
    }
    cat_lower = category.lower()
    target_file = mapping.get(cat_lower) or next((v for k, v in mapping.items() if k in cat_lower), mapping["item"])
    src = index.get_source_raw(target_file)
    if not src:
        return []
    return [(n, f"#{tid}") for n, tid in re.findall(r"TagKey<[^>]+>\s+([A-Z_]+)\s*=\s*(?:bind|create)\(\"([^\"]+)\"\)", src)]


def inspect_components(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/core/component/DataComponents.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    matches = re.findall(r"public\s+static\s+final\s+DataComponentType<([^>]+)>\s+([A-Z_]+)\s*=\s*register\(\s*\"([^\"]+)\"", src)
    return [
        {"constant": f, "id": f"minecraft:{cid}", "type": vt.strip()}
        for vt, f, cid in matches
        if not pattern or pattern.search(f) or pattern.search(cid) or pattern.search(vt)
    ]


def inspect_attributes(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/world/entity/ai/attributes/Attributes.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    matches = re.findall(
        r"Holder<Attribute>\s+([A-Z_]+)\s*=\s*register\(\s*\"([^\"]+)\",\s*new\s+RangedAttribute\(\"[^\"]+\",\s*([^,]+),\s*([^,]+),\s*([^)]+)\)",
        src,
    )
    return [
        {"name": f, "id": f"minecraft:{aid}", "default": d.strip(), "range": f"[{lo.strip()} .. {hi.strip()}]"}
        for f, aid, d, lo, hi in matches
        if not pattern or pattern.search(f) or pattern.search(aid)
    ]


def inspect_properties(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/world/level/block/state/properties/BlockStateProperties.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    matches = re.findall(r"public\s+static\s+final\s+([A-Za-z0-9_<>]+)\s+([A-Z0-9_]+)\s*=\s*([A-Za-z]+)\.create\(\"([^\"]+)\"", src)
    return [
        {"property": f, "id": pid, "type": pt.strip()}
        for pt, f, _, pid in matches
        if not pattern or pattern.search(f) or pattern.search(pid)
    ]


def inspect_packets(index: JarIndex, direction_or_query: Optional[str] = None) -> List[Dict[str, str]]:
    if not index.sources_jar or not index.sources_jar.exists():
        return []
    results = []
    target_dir = "net/minecraft/network/protocol/game"
    pattern = re.compile(direction_or_query, re.IGNORECASE) if direction_or_query else None
    try:
        with zipfile.ZipFile(index.sources_jar, "r") as z:
            for entry in z.namelist():
                if entry.startswith(target_dir) and entry.endswith("Packet.java"):
                    name = entry.split("/")[-1][:-5]
                    direction = "CLIENTBOUND" if name.startswith("Clientbound") else ("SERVERBOUND" if name.startswith("Serverbound") else "COMMON")
                    if pattern and not (pattern.search(name) or pattern.search(direction)):
                        continue
                    results.append({"name": name, "direction": direction, "class": entry[:-5].replace("/", ".")})
    except (zipfile.BadZipFile, OSError):
        pass
    results.sort(key=lambda x: (x["direction"], x["name"]))
    return results


def inspect_effects(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/world/effect/MobEffects.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    results = []
    for const_name, effect_id, body in re.findall(
        r"public\s+static\s+final\s+Holder<MobEffect>\s+([A-Z0-9_]+)\s*=\s*register\(\s*\"([^\"]+)\"(.*?);",
        src,
        re.DOTALL,
    ):
        m_cat = re.search(r"MobEffectCategory\.(BENEFICIAL|HARMFUL|NEUTRAL)", body)
        category = m_cat.group(1) if m_cat else "BENEFICIAL"
        m_col = re.search(r",\s*([0-9]{5,8})\b", body)
        color_str = f"#{int(m_col.group(1)):06x}" if m_col else ""
        if pattern and not (pattern.search(const_name) or pattern.search(effect_id) or pattern.search(category)):
            continue
        results.append({"constant": const_name, "id": f"minecraft:{effect_id}", "category": category, "color": color_str})
    return results


def inspect_potions(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/world/item/alchemy/Potions.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    matches = re.findall(r"public\s+static\s+final\s+Holder<Potion>\s+([A-Z0-9_]+)\s*=\s*register\(\s*\"([^\"]+)\"", src)
    return [
        {"constant": c, "id": f"minecraft:{pid}"}
        for c, pid in matches
        if not pattern or pattern.search(c) or pattern.search(pid)
    ]


def inspect_sounds(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/sounds/SoundEvents.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    matches = re.findall(
        r"public\s+static\s+final\s+(?:Holder\.Reference<SoundEvent>|SoundEvent)\s+([A-Z0-9_]+)\s*=\s*(?:register|registerForHolder)\(\"([^\"]+)\"\);",
        src,
    )
    return [
        {"constant": c, "id": f"minecraft:{sid}"}
        for c, sid in matches
        if not pattern or pattern.search(c) or pattern.search(sid)
    ]


def inspect_particles(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, Any]]:
    src = index.get_source_raw("net/minecraft/core/particles/ParticleTypes.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    matches = re.findall(
        r"public\s+static\s+final\s+(ParticleType<[^>]+>|SimpleParticleType)\s+([A-Z0-9_]+)\s*=\s*register\(\s*\"([^\"]+)\",\s*(true|false)",
        src,
    )
    return [
        {"constant": c, "id": f"minecraft:{pid}", "type": pt.strip(), "always_render": ov == "true"}
        for pt, c, pid, ov in matches
        if not pattern or pattern.search(c) or pattern.search(pid) or pattern.search(pt)
    ]


def inspect_entities(index: JarIndex, query: Optional[str] = None) -> List[Dict[str, str]]:
    src = index.get_source_raw("net/minecraft/world/entity/EntityType.java")
    if not src:
        return []
    pattern = re.compile(query, re.IGNORECASE) if query else None
    results = []
    for ent_cls, const_name, ent_id, body in re.findall(
        r"public\s+static\s+final\s+EntityType<([^>]+)>\s+([A-Z0-9_]+)\s*=\s*register\(\s*\"([^\"]+)\"(.*?);",
        src,
        re.DOTALL,
    ):
        m_cat = re.search(r"MobCategory\.([A-Z_]+)", body)
        category = m_cat.group(1) if m_cat else "MISC"
        if pattern and not (pattern.search(const_name) or pattern.search(ent_id) or pattern.search(ent_cls)):
            continue
        results.append({"constant": const_name, "id": f"minecraft:{ent_id}", "class": ent_cls.strip(), "category": category})
    return results


def build_class_tree(class_name: str, index: JarIndex) -> Dict[str, Any]:
    resolved = index.resolve_class(class_name)
    raw = run_javap(resolved, index, verbose=False, bytecode=False)
    members = parse_class_members(raw)
    header = members.get("header", "")
    m_extends = re.search(r"extends\s+([A-Za-z0-9_.$]+)", header)
    m_implements = re.search(r"implements\s+([^{]+)", header)
    return {
        "class": resolved,
        "header": header,
        "super": m_extends.group(1) if m_extends else None,
        "interfaces": [i.strip() for i in m_implements.group(1).split(",")] if m_implements else [],
    }


def search_subclasses(target: str, index: JarIndex, limit: int = 50) -> List[Dict[str, str]]:
    if not index.sources_jar or not index.sources_jar.exists():
        return []
    resolved = index.resolve_class(target)
    simple = resolved.split(".")[-1].split("$")[-1]
    needle = simple.encode("utf-8")
    pat = re.compile(
        r"\b(?:class|interface|enum|record)\s+([A-Za-z0-9_]+)(?:<[^>]*>)?\s+"
        r"(extends|implements)\s+([^{]+)",
    )
    results: List[Dict[str, str]] = []
    try:
        with zipfile.ZipFile(index.sources_jar, "r") as z:
            for entry in index._source_namelist:
                try:
                    raw = z.read(entry)
                except OSError:
                    continue
                if needle not in raw:
                    continue
                text = raw.decode("utf-8", errors="ignore")
                for m in pat.finditer(text):
                    sub_name, rel, clause = m.group(1), m.group(2), m.group(3)
                    if re.search(r"\b" + re.escape(simple) + r"\b", clause):
                        cls_name = entry[:-5].replace("/", ".")
                        results.append({"class": cls_name, "type": sub_name, "relation": rel, "clause": clause.strip()})
                        if len(results) >= limit:
                            return results
    except (zipfile.BadZipFile, OSError):
        pass
    return results


def search_sources_grep(
    pattern_str: str,
    index: JarIndex,
    limit: int = 40,
    path_filter: Optional[str] = None,
    ignore_case: bool = False,
    include_workspace: bool = False,
) -> List[Tuple[str, int, str]]:
    flags = re.IGNORECASE if ignore_case else 0
    pattern = re.compile(pattern_str, flags)
    literal_hint = pattern_str.encode("utf-8") if (not ignore_case and re.fullmatch(r"[A-Za-z0-9_.$]+", pattern_str)) else None
    p_flt = path_filter.lower() if path_filter else None
    results: List[Tuple[str, int, str]] = []

    if index.sources_jar and index.sources_jar.exists():
        try:
            with zipfile.ZipFile(index.sources_jar, "r") as z:
                for entry in index._source_namelist:
                    if p_flt and p_flt not in entry.lower():
                        continue
                    try:
                        raw = z.read(entry)
                    except OSError:
                        continue
                    if literal_hint and literal_hint not in raw:
                        continue
                    content = raw.decode("utf-8", errors="ignore")
                    if not pattern.search(content):
                        continue
                    cls_name = entry[:-5].replace("/", ".")
                    for line_num, line in enumerate(content.splitlines(), 1):
                        if pattern.search(line):
                            results.append((cls_name, line_num, line.strip()))
                            if len(results) >= limit:
                                return results
        except (zipfile.BadZipFile, OSError):
            pass

    if include_workspace and len(results) < limit:
        for java_file in sorted(index.repo_root.rglob("*.java")):
            rel = str(java_file.relative_to(index.repo_root)).replace("\\", "/")
            if "/build/" in rel or "/." in rel:
                continue
            if p_flt and p_flt not in rel.lower():
                continue
            try:
                content = java_file.read_text(encoding="utf-8", errors="ignore")
            except OSError:
                continue
            if not pattern.search(content):
                continue
            for line_num, line in enumerate(content.splitlines(), 1):
                if pattern.search(line):
                    results.append((rel, line_num, line.strip()))
                    if len(results) >= limit:
                        return results
    return results


def search_usages(symbol: str, index: JarIndex, limit: int = 30, path_filter: Optional[str] = None) -> List[Tuple[str, int, str]]:
    return search_sources_grep(r"\b" + re.escape(symbol) + r"\b", index, limit=limit, path_filter=path_filter)


# -----------------------------------------------------------------------------
# Bytecode Analysis: Callers, Callees, Mixin Points, Overrides, Context
# -----------------------------------------------------------------------------

def _internal_name(dotted: str) -> str:
    return dotted.replace(".", "/")


def _dotted_name(internal: str) -> str:
    return internal.replace("/", ".")


def _load_target_class(index: JarIndex, class_name: str) -> Tuple[Optional[mb.ClassFile], str, Optional[str]]:
    resolved = index.resolve_class(class_name)
    cls = index.load_bytecode_class(resolved)
    if cls is None:
        return None, resolved, (
            f"Class '{class_name}' ({resolved}) not found in compiled bytecode JAR. "
            "Ensure a merged/mapped JAR is available or pass --jar <path>."
        )
    return cls, resolved, None


def _select_methods(
    cls: mb.ClassFile,
    method_name: Optional[str],
    descriptor: Optional[str],
    allow_all: bool = True,
) -> Tuple[List[mb.MemberInfo], Optional[str]]:
    search_name = method_name
    if search_name in ("<init>", "init", "constructor", cls.simple_name()):
        search_name = "<init>"

    if search_name is None and descriptor is None:
        if not allow_all:
            return [], f"Method name is required for class '{cls.dotted_name()}'."
        return [m for m in cls.methods if m.name != "<clinit>"], None

    candidates = [
        m for m in cls.methods
        if m.name != "<clinit>"
        and (search_name is None or m.name == search_name)
        and (descriptor is None or m.descriptor == descriptor)
    ]
    if candidates:
        return candidates, None

    available = sorted({m.name for m in cls.methods if m.name != "<clinit>"})
    if search_name:
        suggestions = difflib.get_close_matches(search_name, available, n=5, cutoff=0.45)
        hint = f" Did you mean: {', '.join(suggestions)}?" if suggestions else ""
        if descriptor:
            matching_names = sorted({m.name for m in cls.methods if m.name == search_name and m.name != "<clinit>"})
            if matching_names:
                descs = [m.descriptor for m in cls.methods if m.name == search_name]
                hint = f" Available descriptors for '{search_name}': {', '.join(descs)}"
        return [], f"Method '{search_name}' not found in '{cls.dotted_name()}'.{hint}"
    return [], f"No method matching descriptor '{descriptor}' found in '{cls.dotted_name()}'."


def _method_summary(methods: List[mb.MemberInfo]) -> List[Dict[str, str]]:
    return [
        {
            "name": m.name,
            "descriptor": m.descriptor,
            "signature": m.signature(),
            "flags": m.flags_string(),
        }
        for m in methods
    ]


def analyze_callers(
    index: JarIndex,
    class_name: str,
    method_name: Optional[str] = None,
    descriptor: Optional[str] = None,
    limit: int = 200,
    include_libraries: bool = False,
) -> Tuple[Optional[Dict[str, Any]], Optional[str]]:
    cls, resolved, err = _load_target_class(index, class_name)
    if err or cls is None:
        return None, err
    methods, err = _select_methods(cls, method_name, descriptor, allow_all=method_name is None and descriptor is None)
    if err:
        return None, err
    if not methods:
        return None, f"No methods selected in '{resolved}'."
    targets = [(m.name, m.descriptor) for m in methods]
    scanned = mb.scan_callers(
        index.bytecode_jars(include_libraries=include_libraries),
        cls.name,
        targets,
        limit=limit,
        class_cache=index.class_cache,
    )
    result: Dict[str, Any] = {
        "class": resolved,
        "class_internal": cls.name,
        "methods": _method_summary(methods),
        "callers": scanned["callers"],
        "total": scanned["total"],
        "returned": len(scanned["callers"]),
        "truncated": scanned["truncated"],
        "scanned_classes": scanned["scanned_classes"],
        "scanned_jars": scanned["scanned_jars"],
    }
    return result, None


def analyze_callees(
    index: JarIndex,
    class_name: str,
    method_name: Optional[str] = None,
    descriptor: Optional[str] = None,
    limit: int = 200,
    type_filter: str = "all",
) -> Tuple[Optional[Dict[str, Any]], Optional[str]]:
    cls, resolved, err = _load_target_class(index, class_name)
    if err or cls is None:
        return None, err
    methods, err = _select_methods(cls, method_name, descriptor, allow_all=method_name is None and descriptor is None)
    if err:
        return None, err
    if not methods:
        return None, f"No methods selected in '{resolved}'."
    all_callees = mb.collect_callees(cls, methods)
    if type_filter.lower() != "all":
        wanted = type_filter.upper()
        all_callees = [c for c in all_callees if c["type"] == wanted]
    total = len(all_callees)
    truncated = total > limit
    return {
        "class": resolved,
        "class_internal": cls.name,
        "methods": _method_summary(methods),
        "callees": all_callees[:limit],
        "total": total,
        "returned": min(total, limit),
        "truncated": truncated,
    }, None


def analyze_mixin_points(
    index: JarIndex,
    class_name: str,
    method_name: Optional[str] = None,
    descriptor: Optional[str] = None,
    point_type: str = "all",
    limit: Optional[int] = None,
) -> Tuple[Optional[Dict[str, Any]], Optional[str]]:
    cls, resolved, err = _load_target_class(index, class_name)
    if err or cls is None:
        return None, err
    methods, err = _select_methods(cls, method_name, descriptor, allow_all=method_name is None and descriptor is None)
    if err:
        return None, err
    if not methods:
        return None, f"No methods selected in '{resolved}'."
    points = mb.collect_mixin_points(cls, methods)
    if point_type.lower() != "all":
        wanted = point_type.upper()
        points = [p for p in points if p["type"] == wanted]
    total = len(points)
    truncated = limit is not None and total > limit
    if limit is not None:
        points = points[:limit]
    return {
        "class": resolved,
        "class_internal": cls.name,
        "methods": _method_summary(methods),
        "points": points,
        "total": total,
        "returned": len(points),
        "truncated": truncated,
    }, None


def analyze_overrides(
    index: JarIndex,
    class_name: str,
    method_name: Optional[str] = None,
    descriptor: Optional[str] = None,
    limit: int = 200,
) -> Tuple[Optional[Dict[str, Any]], Optional[str]]:
    cls, resolved, err = _load_target_class(index, class_name)
    if err or cls is None:
        return None, err
    methods, err = _select_methods(cls, method_name, descriptor, allow_all=False)
    if err:
        return None, err
    instance_methods = [m for m in methods if not (m.access & (mb.ACC_STATIC | mb.ACC_PRIVATE))]
    if not instance_methods:
        return {
            "class": resolved,
            "methods": _method_summary(methods),
            "overrides": [],
            "total": 0,
            "returned": 0,
            "truncated": False,
            "descendants_scanned": 0,
            "note": "Selected method(s) are static or private and cannot be overridden.",
        }, None
    targets = [(m.name, m.descriptor) for m in instance_methods]
    hierarchy = index.get_hierarchy()
    res = mb.find_overrides(
        index.bytecode_jars(False),
        cls.name,
        targets,
        hierarchy=hierarchy,
        class_cache=index.class_cache,
        limit=limit,
    )
    return {
        "class": resolved,
        "class_internal": cls.name,
        "methods": _method_summary(instance_methods),
        "overrides": res["overrides"],
        "total": res["total"],
        "returned": len(res["overrides"]),
        "truncated": res["truncated"],
        "descendants_scanned": res["descendants_scanned"],
    }, None


def _split_qualified_symbol(index: JarIndex, symbol: str, explicit_class: Optional[str] = None) -> Tuple[Optional[str], Optional[str]]:
    if explicit_class:
        return explicit_class, symbol
    for sep in ("#", "::"):
        if sep in symbol:
            class_part, member_part = symbol.split(sep, 1)
            return class_part, member_part
    if "." in symbol:
        left, right = symbol.rsplit(".", 1)
        if left and right:
            resolved_left = index.resolve_class(left)
            if index.has_class(resolved_left):
                return left, right
    return None, None


def analyze_usages(
    index: JarIndex,
    symbol: str,
    limit: int = 30,
    path_filter: Optional[str] = None,
    explicit_class: Optional[str] = None,
    descriptor: Optional[str] = None,
) -> Tuple[Optional[List[Dict[str, Any]]], Optional[str]]:
    class_part, member_part = _split_qualified_symbol(index, symbol, explicit_class=explicit_class)
    if class_part and member_part:
        cls, resolved, err = _load_target_class(index, class_part)
        if err or cls is None:
            return None, err
        search_name = member_part
        if search_name in (cls.simple_name(), "<init>", "init", "constructor"):
            search_name = "<init>"
        methods = [
            m for m in cls.methods
            if m.name == search_name and (descriptor is None or m.descriptor == descriptor)
        ]
        fields = [
            f for f in cls.fields
            if f.name == search_name and (descriptor is None or f.descriptor == descriptor)
        ]
        if not methods and not fields:
            return None, (
                f"Member '{member_part}' not found in '{resolved}'. "
                "Use 'mc methods' or 'mc fields' to list available members."
            )
        scanned = mb.scan_callers(
            index.bytecode_jars(False),
            cls.name,
            [(m.name, m.descriptor) for m in methods],
            target_fields=[(f.name, f.descriptor) for f in fields],
            limit=limit,
            class_cache=index.class_cache,
        )
        source_cache: Dict[str, Optional[List[str]]] = {}
        items: List[Dict[str, Any]] = []
        for hit in scanned["callers"]:
            line_no = hit.get("line")
            code = ""
            if line_no is not None:
                caller_cls = hit["class"]
                if caller_cls not in source_cache:
                    src = index.get_source(caller_cls)
                    source_cache[caller_cls] = src.splitlines() if src else None
                lines = source_cache.get(caller_cls)
                if lines and 1 <= line_no <= len(lines):
                    code = lines[line_no - 1].strip()
            if not code:
                code = f"{hit['instruction']} {hit['target']}"
            items.append({
                "class": hit["class"],
                "line": line_no,
                "code": code,
                "method": hit["method"],
                "method_signature": hit["method_signature"],
                "kind": hit["kind"],
                "target": hit["target"],
                "instruction": hit["instruction"],
                "offset": hit["offset"],
            })
        return items, None

    if descriptor is not None and not explicit_class:
        return None, "--desc requires a qualified member symbol like Class#method or --class <Class>."
    hits = search_sources_grep(
        r"\b" + re.escape(symbol) + r"\b",
        index,
        limit=limit,
        path_filter=path_filter,
    )
    return [
        {"class": c, "line": n, "code": s, "kind": "source_regex"}
        for c, n, s in hits
    ], None


def _build_class_header(cls: mb.ClassFile) -> str:
    flags = mb.access_flags_to_string(cls.access)
    kind = "interface" if cls.access & mb.ACC_INTERFACE else ("enum" if cls.access & mb.ACC_ENUM else "class")
    parts = [p for p in (flags, kind, cls.dotted_name()) if p]
    if cls.super_name and cls.super_name != "java/lang/Object":
        parts.extend(["extends", _dotted_name(cls.super_name)])
    if cls.interfaces:
        parts.extend(["implements", ", ".join(_dotted_name(i) for i in cls.interfaces)])
    return " ".join(parts)


def _estimate_tokens(text: str) -> int:
    return max(1, (len(text) + 3) // 4)


def _context_size_tokens(ctx: Dict[str, Any]) -> int:
    probe = dict(ctx)
    probe["estimated_tokens"] = 999999
    probe["budget_ok"] = True
    return _estimate_tokens(json.dumps(probe, indent=2, ensure_ascii=False))


def fit_context_to_budget(ctx: Dict[str, Any], max_tokens: int) -> Dict[str, Any]:
    ctx["budget_tokens"] = max_tokens
    ctx["truncated"] = False
    ctx["truncated_sections"] = []
    if max_tokens <= 0:
        ctx["estimated_tokens"] = _context_size_tokens(ctx)
        ctx["budget_ok"] = True
        return ctx

    def record_truncated(section: str) -> None:
        if section not in ctx["truncated_sections"]:
            ctx["truncated_sections"].append(section)

    # Phase 1: trim the full declared-method summary first (matching_methods stays intact),
    # but keep a useful slice of methods if the rest of the bundle can be trimmed.
    while _context_size_tokens(ctx) > max_tokens:
        methods_list = ctx.get("methods")
        if not isinstance(methods_list, list) or len(methods_list) <= 12:
            break
        count = len(methods_list)
        new_len = max(12, count // 2 if count > 2 else 0)
        if new_len >= count:
            new_len = count - 1
        ctx["methods"] = methods_list[:new_len]
        record_truncated("methods")
        counts = ctx.get("counts")
        if isinstance(counts, dict):
            counts["methods_returned"] = len(ctx["methods"])

    # Phase 2: trim the largest remaining content block (source or reference lists).
    while _context_size_tokens(ctx) > max_tokens:
        candidates: List[Tuple[str, int, int]] = []
        source = ctx.get("source")
        if isinstance(source, dict) and isinstance(source.get("code"), str) and source["code"]:
            candidates.append(("source", len(source["code"]), len(source["code"].splitlines())))
        for key in ("callers", "callees", "overrides", "mixin_points"):
            value = ctx.get(key)
            if isinstance(value, list) and value:
                candidates.append((key, len(json.dumps(value, ensure_ascii=False)), len(value)))
        if not candidates:
            break
        candidates.sort(key=lambda c: c[1], reverse=True)
        key, _, count = candidates[0]
        if key == "source":
            lines = ctx["source"]["code"].splitlines()
            keep = count // 2 if count > 2 else 0
            if keep >= count:
                keep = count - 1
            if keep <= 0:
                ctx["source"]["code"] = ""
            else:
                ctx["source"]["code"] = "\n".join(lines[:keep]) + f"\n// ... ({count - keep} lines truncated)"
            ctx["source"]["truncated"] = True
            ctx["source"]["lines_returned"] = keep
            record_truncated("source")
        else:
            items = ctx[key]
            new_len = count // 2 if count > 2 else 0
            if new_len >= count:
                new_len = count - 1
            ctx[key] = items[:new_len]
            record_truncated(key)
            counts = ctx.get("counts")
            if isinstance(counts, dict):
                counts[f"{key}_returned"] = len(ctx[key])

    # Phase 3: last resort - reduce the methods summary below the soft floor.
    while _context_size_tokens(ctx) > max_tokens:
        methods_list = ctx.get("methods")
        if not isinstance(methods_list, list) or not methods_list:
            break
        count = len(methods_list)
        new_len = count // 2 if count > 2 else 0
        if new_len >= count:
            new_len = count - 1
        ctx["methods"] = methods_list[:new_len]
        record_truncated("methods")
        counts = ctx.get("counts")
        if isinstance(counts, dict):
            counts["methods_returned"] = len(ctx["methods"])

    ctx["estimated_tokens"] = _context_size_tokens(ctx)
    ctx["budget_ok"] = ctx["estimated_tokens"] <= max_tokens
    ctx["truncated"] = bool(ctx["truncated_sections"])
    return ctx


def analyze_context(
    index: JarIndex,
    class_name: str,
    method_name: Optional[str] = None,
    descriptor: Optional[str] = None,
    include_callers: bool = False,
    include_callees: bool = False,
    include_overrides: bool = False,
    include_mixin_points: bool = False,
    max_tokens: int = 8000,
    reference_limit: int = 80,
) -> Tuple[Optional[Dict[str, Any]], Optional[str]]:
    cls, resolved, err = _load_target_class(index, class_name)
    if err or cls is None:
        return None, err
    all_methods = [m for m in cls.methods if m.name != "<clinit>"]
    if method_name or descriptor:
        selected_methods, err = _select_methods(cls, method_name, descriptor, allow_all=True)
        if err:
            return None, err
    else:
        selected_methods = []

    header = _build_class_header(cls)
    hierarchy = {
        "class": resolved,
        "header": header,
        "super": _dotted_name(cls.super_name) if cls.super_name else None,
        "interfaces": [_dotted_name(i) for i in cls.interfaces],
        "access": mb.access_flags_to_string(cls.access),
    }
    if cls.super_name == "java/lang/Object":
        hierarchy["super"] = "java.lang.Object"

    source_text = index.get_source(resolved)
    source_info: Dict[str, Any] = {"available": source_text is not None}
    if source_text is not None:
        if method_name:
            search_name = method_name
            if search_name in ("<init>", "init", "constructor", cls.simple_name()):
                search_name = cls.simple_name()
            blocks = extract_method_sources(source_text, search_name)
            if blocks:
                code = "\n\n// --- overload ---\n\n".join(blocks)
                source_info.update({
                    "method": method_name,
                    "overloads": len(blocks),
                    "code": code,
                    "lines_total": len(code.splitlines()),
                    "lines_returned": len(code.splitlines()),
                    "truncated": False,
                })
            else:
                source_info["error"] = f"Method '{method_name}' not found in Java source for '{resolved}'."
        else:
            lines_total = len(source_text.splitlines())
            source_info.update({
                "code": source_text,
                "lines_total": lines_total,
                "lines_returned": lines_total,
                "truncated": False,
            })
    else:
        source_info["error"] = "Source not available in sources.jar (bytecode metadata is still included)."

    context: Dict[str, Any] = {
        "class": resolved,
        "class_internal": cls.name,
        "platform": index.active_platform_type,
        "minecraft_version": index.active_mc_version,
        "query": {"method": method_name, "descriptor": descriptor},
        "hierarchy": hierarchy,
        "methods": [f"{m.flags_string()} {m.signature()}" for m in all_methods],
        "matching_methods": _method_summary(selected_methods) if (method_name or descriptor) else [],
        "source": source_info,
        "counts": {
            "methods_total": len(all_methods),
            "methods_returned": len(all_methods),
            "matching_methods_total": len(selected_methods),
        },
        "included_sections": ["hierarchy", "methods", "source"],
    }
    ref_methods = selected_methods if selected_methods else all_methods
    target_methods = [(m.name, m.descriptor) for m in ref_methods]

    if include_callers:
        scanned = mb.scan_callers(
            index.bytecode_jars(False),
            cls.name,
            target_methods,
            limit=reference_limit,
            class_cache=index.class_cache,
        )
        context["callers"] = scanned["callers"]
        context["counts"]["callers_total"] = scanned["total"]
        context["counts"]["callers_returned"] = len(scanned["callers"])
        context["included_sections"].append("callers")

    if include_callees:
        all_callees = mb.collect_callees(cls, ref_methods)
        context["callees"] = all_callees[:reference_limit]
        context["counts"]["callees_total"] = len(all_callees)
        context["counts"]["callees_returned"] = len(context["callees"])
        context["included_sections"].append("callees")

    if include_mixin_points:
        all_points = mb.collect_mixin_points(cls, ref_methods)
        context["mixin_points"] = all_points[:reference_limit]
        context["counts"]["mixin_points_total"] = len(all_points)
        context["counts"]["mixin_points_returned"] = len(context["mixin_points"])
        context["included_sections"].append("mixin_points")

    if include_overrides:
        instance_methods = [m for m in ref_methods if not (m.access & (mb.ACC_STATIC | mb.ACC_PRIVATE))]
        if instance_methods:
            hierarchy_map = index.get_hierarchy()
            res = mb.find_overrides(
                index.bytecode_jars(False),
                cls.name,
                [(m.name, m.descriptor) for m in instance_methods],
                hierarchy=hierarchy_map,
                class_cache=index.class_cache,
                limit=reference_limit,
            )
            context["overrides"] = res["overrides"]
            context["counts"]["overrides_total"] = res["total"]
            context["counts"]["overrides_returned"] = len(res["overrides"])
            context["counts"]["overrides_descendants_scanned"] = res["descendants_scanned"]
        else:
            context["overrides"] = []
            context["counts"]["overrides_total"] = 0
            context["counts"]["overrides_returned"] = 0
        context["included_sections"].append("overrides")

    fit_context_to_budget(context, max_tokens)
    return context, None


def format_context_text(ctx: Dict[str, Any]) -> str:
    lines: List[str] = []
    lines.append(f"{BOLD}=== Context: {CYAN}{ctx['class']}{RESET} ===")
    lines.append(f"Platform: {ctx.get('platform')} (MC {ctx.get('minecraft_version')})")
    hierarchy = ctx.get("hierarchy", {})
    if hierarchy.get("header"):
        lines.append(f"Header: {hierarchy['header']}")
    if hierarchy.get("super"):
        lines.append(f"Superclass: {YELLOW}{hierarchy['super']}{RESET}")
    if hierarchy.get("interfaces"):
        lines.append("Interfaces: " + ", ".join(f"{GREEN}{i}{RESET}" for i in hierarchy["interfaces"]))

    matching = ctx.get("matching_methods") or []
    if matching:
        lines.append(f"\n{BOLD}Matching methods ({len(matching)}):{RESET}")
        for m in matching[:20]:
            lines.append(f"  {m['flags']} {m['signature']}  {DIM}{m['descriptor']}{RESET}")

    methods = ctx.get("methods") or []
    counts = ctx.get("counts") or {}
    lines.append(f"\n{BOLD}Declared methods ({counts.get('methods_total', len(methods))} total, {len(methods)} shown):{RESET}")
    for sig in methods[:40]:
        lines.append(f"  {sig}")
    if len(methods) > 40:
        lines.append(f"  {DIM}... ({len(methods) - 40} more){RESET}")

    source = ctx.get("source") or {}
    lines.append(f"\n{BOLD}Source:{RESET}")
    if source.get("available") and source.get("code"):
        lines.append(highlight_java(source["code"]))
    elif source.get("error"):
        lines.append(f"  {YELLOW}{source['error']}{RESET}")
    else:
        lines.append("  (empty)")

    for section, title in (("callers", "Callers"), ("callees", "Callees"), ("mixin_points", "Mixin points"), ("overrides", "Overrides")):
        if section in ctx:
            items = ctx.get(section) or []
            total = counts.get(f"{section}_total", len(items))
            lines.append(f"\n{BOLD}{title} ({len(items)} shown / {total} total):{RESET}")
            for item in items:
                if section == "callers":
                    line_part = f":{item.get('line')}" if item.get("line") is not None else ""
                    lines.append(f"  {CYAN}{item.get('class')}{RESET}.{item.get('method')}{line_part} -> {item.get('instruction')} {item.get('target')}")
                elif section == "callees":
                    line_part = f" [line {item.get('line')}]" if item.get("line") is not None else ""
                    lines.append(f"  [{item.get('type')}] {item.get('instruction')} {item.get('target')}{line_part}")
                elif section == "mixin_points":
                    lines.append(f"  [{item.get('type')}] ordinal={item.get('ordinal')} (type_ordinal={item.get('type_ordinal')}) line={item.get('line')} -> {item.get('target')}")
                elif section == "overrides":
                    lines.append(f"  {CYAN}{item.get('class')}{RESET} -> {item.get('signature')} [{item.get('access')}]")
    if ctx.get("truncated"):
        lines.append(f"\n{YELLOW}Truncated to token budget ({ctx.get('estimated_tokens')}/{ctx.get('budget_tokens')} tokens): {', '.join(ctx.get('truncated_sections', []))}{RESET}")
    return "\n".join(lines)


# -----------------------------------------------------------------------------
# Diff, Compatibility & Doctor
# -----------------------------------------------------------------------------

def _jar_file_version(path: Optional[Path]) -> Optional[str]:
    if not path:
        return None
    match = re.search(r"(?<![0-9.])1\.[0-9]+(?:\.[0-9]+)?(?![0-9.])", path.name)
    return match.group(0) if match else None


def _detected_version_in_jar(jar: Optional[Path]) -> Optional[str]:
    if not jar or not jar.is_file():
        return None
    try:
        with zipfile.ZipFile(jar, "r") as z:
            names = set(z.namelist())
            if "net/minecraft/DetectedVersion.java" in names:
                src = z.read("net/minecraft/DetectedVersion.java").decode("utf-8", errors="ignore")
                match = re.search(r'this\.name\s*=\s*"([^"]+)"', src)
                if match:
                    return match.group(1)
            if "net/minecraft/DetectedVersion.class" in names:
                raw = z.read("net/minecraft/DetectedVersion.class")
                versions = re.findall(rb"1\.\d+(?:\.\d+)?", raw)
                if versions:
                    return versions[0].decode("ascii", errors="ignore")
    except (zipfile.BadZipFile, KeyError, OSError):
        return None
    return None


def build_jar_compatibility_report(index: JarIndex) -> Dict[str, Any]:
    issues: List[str] = []
    sources = index.sources_jar
    merged = index.merged_jar
    sources_version = _detected_version_in_jar(sources)
    merged_version = _detected_version_in_jar(merged)
    name_src_ver = _jar_file_version(sources)
    name_mrg_ver = _jar_file_version(merged)

    if not sources or not sources.is_file():
        issues.append("sources JAR is missing")
    if not merged or not merged.is_file():
        issues.append("merged/mapped JAR is missing")

    sibling_pair = False
    if sources and merged and sources.is_file() and merged.is_file():
        expected_sibling = _sibling_sources_jar(merged)
        sibling_pair = expected_sibling is not None and expected_sibling.resolve() == sources.resolve()
        if not sibling_pair:
            src_stem = re.sub(r"[-_.]sources\.jar$", "", sources.name, flags=re.IGNORECASE)
            mrg_stem = re.sub(r"\.jar$", "", merged.name, flags=re.IGNORECASE)
            if src_stem != mrg_stem:
                issues.append("sources JAR filename does not pair with merged JAR filename")

    all_versions = {v for v in (sources_version, merged_version, name_src_ver, name_mrg_ver) if v}
    if sources_version and merged_version and sources_version != merged_version:
        issues.append(f"detected MC version mismatch: sources={sources_version}, merged={merged_version}")
    elif name_src_ver and name_mrg_ver and name_src_ver != name_mrg_ver:
        issues.append(f"filename MC version mismatch: sources={name_src_ver}, merged={name_mrg_ver}")
    elif len(all_versions) > 1:
        issues.append(f"conflicting MC versions detected: {', '.join(sorted(all_versions))}")

    shared_sources = 0
    overlap_ratio: Optional[float] = None
    if sources and merged and sources.is_file() and merged.is_file() and index._source_index:
        merged_classes = {entry[:-6] for entry in index._merged_entries() if entry.endswith(".class") and not entry.startswith("META-INF/versions/")}
        source_classes = {name.replace(".", "/") for name in index._source_index}
        if source_classes:
            shared_sources = len(source_classes & merged_classes)
            overlap_ratio = round(shared_sources / len(source_classes), 4)
            if overlap_ratio < 0.5:
                issues.append(
                    f"low source/bytecode class overlap ({shared_sources}/{len(source_classes)} = {overlap_ratio:.0%})"
                )

    compatible = not issues if (sources and merged) else False
    return {
        "compatible": compatible,
        "sibling_pair": sibling_pair,
        "sources_version": sources_version or name_src_ver,
        "merged_version": merged_version or name_mrg_ver,
        "sources_class_count": len(index._source_index),
        "shared_source_classes": shared_sources,
        "overlap_ratio": overlap_ratio,
        "issues": issues,
    }


def _resolve_diff_target_jar(path_str: str) -> Tuple[Optional[Path], Optional[str]]:
    path = Path(path_str)
    if not path.exists():
        return None, f"Path not found: '{path_str}'."
    jar: Optional[Path] = None
    if path.is_dir():
        jars = sorted(
            p for p in path.iterdir()
            if p.is_file() and p.suffix.lower() in (".jar", ".zip") and not p.name.lower().endswith(".backup")
        )
        if not jars:
            jars = sorted(
                p for p in path.rglob("*.jar")
                if p.is_file() and not p.name.lower().endswith(".backup")
            )
        class_jars = [p for p in jars if _jar_has_prefix_name(p, ".class")]
        if not class_jars:
            return None, f"No compiled .class JAR found in directory '{path_str}'."
        class_jars.sort(key=lambda p: (_score_mc_merged_jar(p, ""), str(p)), reverse=True)
        jar = class_jars[0]
    elif path.is_file():
        jar = path
    else:
        return None, f"Unsupported path: '{path_str}'."

    if not _jar_has_prefix_name(jar, ".class"):
        sibling = _sibling_merged_jar(jar)
        if sibling and sibling.is_file() and _jar_has_prefix_name(sibling, ".class"):
            jar = sibling
        else:
            return None, (
                f"'{jar}' does not contain compiled .class files and no sibling merged JAR was found. "
                "Pass a compiled/mapped JAR (or a sources JAR with its merged sibling)."
            )
    return jar, None


def _jar_has_prefix_name(jar: Path, suffix: str) -> bool:
    try:
        with zipfile.ZipFile(jar, "r") as z:
            return any(name.endswith(suffix) for name in z.namelist())
    except (zipfile.BadZipFile, OSError):
        return False


def _tool_version_output(binary: str, args: List[str], timeout: float = 5.0) -> Tuple[Optional[str], Optional[str]]:
    try:
        proc = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, check=False, timeout=timeout)
        output = (proc.stdout or "") + (proc.stderr or "")
        if proc.returncode != 0:
            return None, output.strip() or f"exit {proc.returncode}"
        return output.strip(), None
    except FileNotFoundError:
        return None, f"'{binary}' not found"
    except subprocess.TimeoutExpired:
        return None, f"'{binary}' timed out after {timeout:g}s"
    except OSError as exc:
        return None, str(exc)


def _parse_java_major(version_output: str) -> Optional[int]:
    match = re.search(r'version\s+"(\d+)(?:\.(\d+))?', version_output)
    if not match:
        match = re.search(r'^(?:openjdk|java)\s+(\d+)', version_output, re.MULTILINE)
    if not match:
        return None
    major = int(match.group(1))
    if major == 1 and match.lastindex and match.lastindex >= 2 and match.group(2):
        return int(match.group(2))
    return major


def run_doctor(index: JarIndex) -> Dict[str, Any]:
    checks: List[Dict[str, Any]] = []

    def add(name: str, status: str, detail: str) -> None:
        checks.append({"name": name, "status": status, "detail": detail})

    py_ver = f"{sys.version_info.major}.{sys.version_info.minor}.{sys.version_info.micro}"
    add("python", "ok" if sys.version_info >= (3, 9) else "fail", py_ver)

    gradlew = index.repo_root / ("gradlew.bat" if os.name == "nt" else "gradlew")
    wrapper_props = index.repo_root / "gradle" / "wrapper" / "gradle-wrapper.properties"
    gradle_ok = gradlew.is_file() and wrapper_props.is_file()
    gradle_detail = f"gradle.properties MC={get_project_mc_version(index.repo_root) or 'unknown'}"
    if wrapper_props.is_file():
        try:
            dist = ""
            for line in wrapper_props.read_text(encoding="utf-8", errors="ignore").splitlines():
                if "distributionUrl=" in line:
                    dist = line.split("=", 1)[1].strip().split("/")[-1]
                    break
            if dist:
                gradle_detail += f", wrapper={dist}"
        except OSError:
            pass
    add("gradle", "ok" if gradle_ok else "warn", gradle_detail)

    javap_bin = resolve_javap_binary()
    javap_out, javap_err = _tool_version_output(javap_bin, [javap_bin, "-version"])
    if javap_out:
        javap_first = javap_out.splitlines()[0]
        javap_match = re.match(r"(\d+)\.(\d+)", javap_first)
        javap_major = None
        if javap_match:
            major_a = int(javap_match.group(1))
            javap_major = int(javap_match.group(2)) if major_a == 1 else major_a
        if javap_major is not None and javap_major < 21:
            add("javap", "warn", f"{javap_bin} -> {javap_first} (project targets Java 21; set JAVA_HOME or install JDK 21)")
        else:
            add("javap", "ok", f"{javap_bin} -> {javap_first}")
    else:
        add("javap", "fail", f"{javap_bin}: {javap_err}")

    java_bin = str(Path(javap_bin).with_name("java.exe" if os.name == "nt" else "java")) if os.path.isabs(javap_bin) else "java"
    java_out, java_err = _tool_version_output(java_bin, [java_bin, "-version"])
    if java_out:
        major = _parse_java_major(java_out)
        first_line = java_out.splitlines()[0]
        if major is not None and major < 21:
            add("java", "warn", f"{first_line} (project targets Java 21; set JAVA_HOME or PATH to JDK 21)")
        else:
            add("java", "ok", first_line)
    else:
        add("java", "warn", f"java not found/usable: {java_err}")

    for label, path in (("sources_jar", index.sources_jar), ("merged_jar", index.merged_jar), ("assets_jar", index.assets_jar)):
        if path and path.is_file():
            add(label, "ok", f"{path} ({path.stat().st_size} bytes)")
        else:
            add(label, "fail" if label != "assets_jar" else "warn", str(path) if path else "not discovered")

    compat = build_jar_compatibility_report(index)
    compat_status = "ok" if compat["compatible"] else ("fail" if not compat["issues"] else "fail")
    if not index.sources_jar or not index.merged_jar:
        compat_status = "fail"
    elif compat["issues"]:
        compat_status = "fail"
    add("jar_compatibility", compat_status, "; ".join(compat["issues"]) if compat["issues"] else f"overlap={compat['overlap_ratio']}")

    cache_dir = get_cache_dir()
    cache_writable = False
    try:
        cache_dir.mkdir(parents=True, exist_ok=True)
        probe = cache_dir / ".mc_inspect_write_probe"
        probe.write_text("ok", encoding="utf-8")
        probe.unlink(missing_ok=True)
        cache_writable = True
    except OSError:
        cache_writable = False
    add("cache", "ok" if cache_writable else "fail", f"{index.cache_path} (hit={index.cache_hit}, writable={cache_writable})")

    gradle_home = Path(os.environ.get("GRADLE_USER_HOME", os.path.expanduser("~/.gradle")))
    mappings_found: List[str] = []
    if index.active_mc_version and index.active_mc_version != "Unknown":
        neoform_mapping = gradle_home / "caches" / "neoformruntime" / "artifacts" / f"minecraft_{index.active_mc_version}_client_mappings.txt"
        if neoform_mapping.is_file():
            mappings_found.append(str(neoform_mapping))
    for pattern in ("**/mappings.tiny", "**/*mappings*.tiny"):
        try:
            for candidate in gradle_home.glob(f"caches/fabric-loom/{index.active_mc_version}/{pattern}"):
                if candidate.is_file():
                    mappings_found.append(str(candidate))
                    break
        except OSError:
            break
    add("mappings", "ok" if mappings_found else "warn", mappings_found[0] if mappings_found else "no mapping file found for active MC version")

    fail_count = sum(1 for c in checks if c["status"] == "fail")
    warn_count = sum(1 for c in checks if c["status"] == "warn")
    return {
        "ok": fail_count == 0,
        "checks": checks,
        "summary": {"ok": len(checks) - fail_count - warn_count, "warn": warn_count, "fail": fail_count},
        "jar_compatibility": compat,
    }


# -----------------------------------------------------------------------------
# Interactive REPL Shell & Command Dispatcher
# -----------------------------------------------------------------------------

class CLIUsageError(Exception):
    def __init__(self, message: str, usage: Optional[str] = None):
        super().__init__(message)
        self.message = message
        self.usage = usage


class CLIExit(Exception):
    def __init__(self, status: int = 0, message: Optional[str] = None):
        super().__init__(message or "")
        self.status = status
        self.message = message


class ToolArgumentParser(argparse.ArgumentParser):
    def error(self, message: str) -> None:
        raise CLIUsageError(message, usage=self.format_usage().strip())

    def exit(self, status: int = 0, message: Optional[str] = None) -> None:
        raise CLIExit(status, message)


def normalize_global_args(argv: List[str]) -> List[str]:
    """Lifts global options (--json/--refresh/--platform/--sources/--jar) to the front.

    Allows both `mc --json effects` and `mc effects --json`, and makes `--platform fabric shell`
    work without fragile sys.argv[1] checks.
    """
    lifted: List[str] = []
    rest: List[str] = []
    i = 0
    while i < len(argv):
        token = argv[i]
        if token == "--":
            rest.extend(argv[i:])
            break
        if token in GLOBAL_FLAG_OPTIONS:
            lifted.append(token)
            i += 1
            continue
        if token in GLOBAL_VALUE_OPTIONS:
            lifted.append(token)
            if i + 1 < len(argv):
                lifted.append(argv[i + 1])
                i += 2
            else:
                i += 1
            continue
        if any(token.startswith(opt + "=") for opt in GLOBAL_VALUE_OPTIONS):
            lifted.append(token)
            i += 1
            continue
        rest.append(token)
        i += 1
    return lifted + rest


def first_command_token(normalized_argv: List[str]) -> Optional[str]:
    i = 0
    while i < len(normalized_argv):
        token = normalized_argv[i]
        if token == "--":
            return normalized_argv[i + 1] if i + 1 < len(normalized_argv) else None
        if token in GLOBAL_VALUE_OPTIONS:
            i += 2
            continue
        if token in GLOBAL_FLAG_OPTIONS or any(token.startswith(opt + "=") for opt in GLOBAL_VALUE_OPTIONS):
            i += 1
            continue
        if token in ("-s", "-d", "-f", "-i"):
            return token
        if token.startswith("-"):
            if token in ("-h", "--help"):
                return None
            i += 1
            continue
        return token
    return None


def report_error(message: str, json_mode: bool, code: int = CLI_EXIT_ERROR, usage: Optional[str] = None) -> int:
    if json_mode:
        payload: Dict[str, Any] = {"error": message, "exit_code": code}
        if usage:
            payload["usage"] = usage
        print(json.dumps(payload, indent=2, ensure_ascii=False))
    else:
        if usage:
            print(usage, file=sys.stderr)
        print(f"{RED}Error: {message}{RESET}", file=sys.stderr)
    return code


def _command_error(message: str, args: argparse.Namespace, code: int = CLI_EXIT_ERROR) -> int:
    return report_error(message, bool(getattr(args, "json", False)), code)


def run_repl(index: JarIndex) -> None:
    print(f"{BOLD}{CYAN}=== Minecraft & Multi-Platform Inspection REPL ==={RESET}")
    print(f"{DIM}Platform: {YELLOW}{index.active_platform_type}{RESET} {DIM}(MC {index.active_mc_version}){RESET}")
    print(f"{DIM}Type 'help' for commands, 'exit' to quit.{RESET}\n")

    while True:
        try:
            line = input(f"{BOLD}{GREEN}mc>{RESET} ").strip()
            if not line:
                continue
            if line in ("exit", "quit", "q"):
                print("Bye!")
                break
            if line in ("help", "?"):
                print("Commands: search, source, disasm, info, tree, methods, fields, mixin-target,")
                print("          mixin-points, callers, callees, overrides, context, diff, doctor,")
                print("          shaders, assets, subclasses, grep, usages, events, capabilities,")
                print("          extensions, effects, potions, sounds, particles, entities, components,")
                print("          attributes, properties, packets, tags, registries, cache, status, classpath")
                continue
            dispatch_command(shlex.split(line), index)
        except (KeyboardInterrupt, EOFError):
            print("\nExiting REPL.")
            break
        except Exception as e:
            print(f"{RED}Error: {e}{RESET}")


def dispatch_command(cmd_args: List[str], index: JarIndex) -> int:
    normalized = normalize_global_args(cmd_args)
    json_mode = "--json" in normalized
    command_token = first_command_token(normalized)
    if command_token and command_token not in VALID_COMMANDS:
        sugg = suggest_command(command_token)
        message = f"Unknown command '{command_token}'."
        if sugg:
            message += f" Did you mean: '{sugg}'?"
        return report_error(message, json_mode, CLI_EXIT_USAGE)
    parser = build_parser()
    try:
        args = parser.parse_args(normalized)
    except CLIExit as exc:
        if exc.message:
            stream = sys.stdout if exc.status == 0 else sys.stderr
            stream.write(exc.message)
        return exc.status
    except CLIUsageError as exc:
        return report_error(exc.message, json_mode, CLI_EXIT_USAGE, usage=exc.usage)
    if not args.command:
        parser.print_help()
        return CLI_EXIT_OK
    try:
        return execute_command(args, index)
    except re.error as exc:
        return report_error(f"Invalid regular expression: {exc}", bool(getattr(args, "json", False)), CLI_EXIT_USAGE)
    except (zipfile.BadZipFile, OSError) as exc:
        return report_error(f"I/O error: {exc}", bool(getattr(args, "json", False)), CLI_EXIT_ERROR)
    except Exception as exc:  # noqa: BLE001 - top-level CLI error boundary
        if os.environ.get("MC_DEBUG"):
            raise
        return report_error(f"{type(exc).__name__}: {exc}", bool(getattr(args, "json", False)), CLI_EXIT_ERROR)


def execute_command(args: argparse.Namespace, index: JarIndex) -> int:
    cmd = args.command
    if cmd in ("status", "platform"):
        compatibility = build_jar_compatibility_report(index)
        mismatch = not compatibility["compatible"]
        status_info = {
            "platform": index.active_platform_type,
            "platform_version": index.active_platform_version,
            "minecraft_version": index.active_mc_version,
            "sources_jar": str(index.sources_jar) if index.sources_jar else None,
            "merged_jar": str(index.merged_jar) if index.merged_jar else None,
            "assets_jar": str(index.assets_jar) if index.assets_jar else None,
            "indexed_classes": len(index._source_index),
            "extra_sources_count": len(index.extra_sources_jars),
            "discovered_platforms": [p["name"] for p in index.discovered_platforms],
            "classpath_count": len(index.all_jars),
            "cache_hit": index.cache_hit,
            "cache_path": str(index.cache_path),
            "sources_merged_mismatch": mismatch,
            "jar_compatibility": compatibility,
        }
        if args.json:
            print(json.dumps(status_info, indent=2))
        else:
            print(f"{BOLD}=== Inspection Environment Status ==={RESET}")
            print(f"  Active Platform:    {CYAN}{index.active_platform_type}{RESET} (Version: {YELLOW}{index.active_platform_version}{RESET})")
            print(f"  Minecraft Version:  {GREEN}{index.active_mc_version}{RESET}")
            print(f"  Sources JAR:        {index.sources_jar or RED + 'None' + RESET}")
            print(f"  Merged/Mapped JAR:  {index.merged_jar or RED + 'None' + RESET}")
            print(f"  Assets JAR:         {index.assets_jar or RED + 'None' + RESET}")
            print(f"  Indexed Classes:    {len(index._source_index)} (extra sources jars: {len(index.extra_sources_jars)})")
            print(f"  Discovered Modules: {', '.join(p['name'] for p in index.discovered_platforms) if index.discovered_platforms else 'None'}")
            print(f"  Classpath JARs:     {len(index.all_jars)} total")
            print(f"  Index Cache:        {'HIT' if index.cache_hit else 'REBUILT'} ({index.cache_path})")
            if mismatch:
                print(f"  {YELLOW}WARNING: sources/merged JAR compatibility issue(s): {'; '.join(compatibility['issues'])}{RESET}")

    elif cmd == "cache":
        action = args.action
        if action == "clear":
            cdir = get_cache_dir()
            removed = 0
            if cdir.is_dir():
                for f in cdir.glob("index_*.json"):
                    f.unlink(missing_ok=True)
                    removed += 1
            if args.json:
                print(json.dumps({"cache_dir": str(cdir), "removed": removed}, indent=2))
            else:
                print(f"Cleared {removed} cache file(s) from {cdir}")
        else:
            exists = index.cache_path.exists()
            size = index.cache_path.stat().st_size if exists else 0
            info = {"path": str(index.cache_path), "exists": exists, "size_bytes": size, "hit": index.cache_hit}
            if args.json:
                print(json.dumps(info, indent=2))
            else:
                print(f"Cache path: {index.cache_path}")
                print(f"Exists: {exists} | Size: {size} bytes | Current run hit: {index.cache_hit}")

    elif cmd in ("search", "find", "-f"):
        matches = index.find_classes(args.query, args.limit)
        if args.json:
            print(json.dumps([{"class": c, "jar": j} for c, j in matches], indent=2))
        else:
            print(f"{BOLD}Found {len(matches)} class(es) matching '{args.query}':{RESET}")
            for c, j in matches:
                print(f"  {CYAN}{c}{RESET} {DIM}({j}){RESET}")

    elif cmd in ("source", "-s"):
        resolved = index.resolve_class(args.class_name)
        src = index.get_source(resolved)
        if not src:
            return _command_error(
                f"Source not found for '{args.class_name}' ({resolved}) in sources.jar. "
                "Run 'mc status' to inspect discovered source JARs.",
                args,
            )

        if args.method:
            blocks = extract_method_sources(src, args.method)
            if not blocks:
                return _command_error(f"Method '{args.method}' not found in source for '{resolved}'.", args)
            if args.all_overloads:
                src = "\n\n// --- overload ---\n\n".join(blocks)
            else:
                idx = max(0, min(len(blocks) - 1, args.overload - 1))
                src = blocks[idx]
        elif args.lines:
            parts = args.lines.split(":")
            if len(parts) != 2 or not parts[0].isdigit() or not parts[1].isdigit():
                return _command_error(f"Invalid --lines value '{args.lines}'. Expected START:END, e.g. 1:40.", args, CLI_EXIT_USAGE)
            start, end = int(parts[0]), int(parts[1])
            if start < 1 or end < start:
                return _command_error(f"Invalid --lines range '{args.lines}'. START must be >= 1 and <= END.", args, CLI_EXIT_USAGE)
            src = "\n".join(src.splitlines()[max(0, start - 1):end])

        if args.json:
            print(json.dumps({"class": resolved, "source": src}, indent=2))
        else:
            print(highlight_java(src))

    elif cmd in ("disasm", "javap", "-d"):
        resolved = index.resolve_class(args.class_name)
        raw = run_javap(resolved, index, verbose=args.verbose, bytecode=args.code)
        if is_tool_error_output(raw):
            return _command_error(raw, args)
        if args.method:
            filtered = []
            capturing = False
            for line in raw.splitlines():
                if re.search(r"\b" + re.escape(args.method) + r"\b", line):
                    capturing = True
                elif capturing and any(line.startswith(p) for p in ("  public ", "  protected ", "  private ", "}")):
                    if not line.strip().startswith("Code:"):
                        capturing = False
                if capturing:
                    filtered.append(line)
            if not filtered:
                return _command_error(f"Method '{args.method}' not found in javap output for '{resolved}'.", args)
            out = "\n".join(filtered)
        else:
            out = raw
        if args.json:
            print(json.dumps({"class": resolved, "output": out}, indent=2))
        else:
            print(out)

    elif cmd in ("mixin-target", "mixin"):
        targets = inspect_mixin_targets(args.class_name, index, args.method)
        resolved = index.resolve_class(args.class_name)
        if targets and "error" in targets[0]:
            return _command_error(targets[0]["error"], args)
        if args.json:
            print(json.dumps(targets, indent=2))
        else:
            print(f"{BOLD}Mixin targets for {CYAN}{resolved}{RESET} ({len(targets)} found):")
            for t in targets:
                print(f"  [{t['kind']}] {GREEN}{t['target']}{RESET}")
                print(f"         {DIM}{t['signature']}{RESET}")

    elif cmd == "shaders":
        if args.show:
            entry, text = read_asset_text(index, args.show, default_prefix="assets/minecraft/shaders/")
            if text is None:
                return _command_error(f"Shader '{args.show}' not found in assets JAR.", args)
            if args.json:
                print(json.dumps({"entry": entry, "content": text}, indent=2))
            else:
                print(f"{BOLD}=== {entry} ==={RESET}")
                print(text)
            return CLI_EXIT_OK
        items = inspect_shaders(index, args.query, args.type)
        if args.json:
            print(json.dumps(items, indent=2))
        else:
            print(f"{BOLD}Vanilla Shaders ({len(items)} found):{RESET}")
            for it in items:
                extras = []
                if it.get("uniforms"):
                    extras.append("uniforms=" + ",".join(it["uniforms"]))
                if it.get("samplers"):
                    extras.append("samplers=" + ",".join(it["samplers"]))
                if it.get("passes"):
                    extras.append("passes=" + ",".join(it["passes"]))
                suffix = f" {DIM}({'; '.join(extras)}){RESET}" if extras else ""
                print(f"  {CYAN}{it['path']}{RESET}{suffix}")

    elif cmd == "assets":
        if args.show:
            entry, text = read_asset_text(index, args.show)
            if text is None:
                return _command_error(f"Asset '{args.show}' not found in assets JAR.", args)
            if args.json:
                print(json.dumps({"entry": entry, "content": text}, indent=2))
            else:
                print(f"{BOLD}=== {entry} ==={RESET}")
                print(text)
            return CLI_EXIT_OK
        entries = inspect_assets(index, args.query, args.limit)
        if args.json:
            print(json.dumps(entries, indent=2))
        else:
            print(f"{BOLD}Assets ({len(entries)} shown):{RESET}")
            for e in entries:
                print(f"  {e}")

    elif cmd == "info":
        resolved = index.resolve_class(args.class_name)
        raw = run_javap(resolved, index)
        if is_tool_error_output(raw):
            return _command_error(raw, args)
        members = parse_class_members(raw)
        has_src = index.get_source(resolved) is not None
        info_data = {
            "class": resolved,
            "header": members.get("header", ""),
            "has_source": has_src,
            "fields_count": len(members["fields"]),
            "constructors_count": len(members["constructors"]),
            "methods_count": len(members["methods"]),
        }
        if args.json:
            print(json.dumps(info_data, indent=2))
        else:
            print(f"{BOLD}=== Class: {CYAN}{resolved}{RESET} ===")
            if members.get("header"):
                print(f"Declaration: {members['header']}")
            print(f"Source in sources.jar: {GREEN + 'YES' if has_src else RED + 'NO'}{RESET}")
            print(f"Fields: {len(members['fields'])} | Constructors: {len(members['constructors'])} | Methods: {len(members['methods'])}")

    elif cmd == "tree":
        resolved = index.resolve_class(args.class_name)
        raw_tree = run_javap(resolved, index)
        if is_tool_error_output(raw_tree):
            return _command_error(raw_tree, args)
        tree_info = build_class_tree(resolved, index)
        if args.json:
            print(json.dumps(tree_info, indent=2))
        else:
            print(f"{BOLD}=== Hierarchy Tree for {CYAN}{resolved}{RESET} ===")
            print(f"Header: {tree_info['header']}")
            if tree_info["super"]:
                print(f"  {BOLD}Extends:{RESET} {YELLOW}{tree_info['super']}{RESET}")
            if tree_info["interfaces"]:
                print(f"  {BOLD}Implements:{RESET}")
                for iface in tree_info["interfaces"]:
                    print(f"    - {GREEN}{iface}{RESET}")

    elif cmd == "subclasses":
        subs = search_subclasses(args.class_name, index, args.limit)
        if args.json:
            print(json.dumps(subs, indent=2))
        else:
            print(f"{BOLD}Found {len(subs)} subclass(es)/implementor(s) of '{args.class_name}':{RESET}")
            for s in subs:
                print(f"  {CYAN}{s['class']}{RESET} {DIM}({s['relation']} {s['clause']}){RESET}")

    elif cmd in ("methods", "list-methods"):
        resolved = index.resolve_class(args.class_name)
        raw = run_javap(resolved, index)
        if is_tool_error_output(raw):
            return _command_error(raw, args)
        members = parse_class_members(raw)
        methods = members["methods"]
        if args.filter:
            flt = args.filter.lower()
            methods = [m for m in methods if flt in m.lower()]
        if args.json:
            print(json.dumps({"class": resolved, "methods": methods}, indent=2))
        else:
            print(f"{BOLD}Methods in {CYAN}{resolved}{RESET} ({len(methods)} found):")
            for m in methods:
                print(f"  {m}")

    elif cmd == "fields":
        resolved = index.resolve_class(args.class_name)
        raw = run_javap(resolved, index)
        if is_tool_error_output(raw):
            return _command_error(raw, args)
        members = parse_class_members(raw)
        fields = members["fields"]
        if args.filter:
            flt = args.filter.lower()
            fields = [f for f in fields if flt in f.lower()]
        if args.json:
            print(json.dumps({"class": resolved, "fields": fields}, indent=2))
        else:
            print(f"{BOLD}Fields in {CYAN}{resolved}{RESET} ({len(fields)} found):")
            for f in fields:
                print(f"  {f}")

    elif cmd == "events":
        evs = inspect_events(index, args.query)
        if args.json:
            print(json.dumps(evs, indent=2))
        else:
            print(f"{BOLD}Found {len(evs)} Platform Event(s):{RESET}")
            for e in evs:
                badge = f"{GREEN}[CANCELABLE]{RESET}" if e["cancelable"] else f"{DIM}[NON-CANCELABLE]{RESET}"
                res_badge = f" {YELLOW}[HAS-RESULT]{RESET}" if e["has_result"] else ""
                print(f"\n* {BOLD}{CYAN}{e['class']}{RESET} {badge}{res_badge}")
                if e["getters"]:
                    print(f"  {DIM}Getters:{RESET} " + ", ".join(e["getters"][:6]))

    elif cmd in ("capabilities", "caps"):
        caps = inspect_capabilities(index, args.query)
        if args.json:
            print(json.dumps(caps, indent=2))
        else:
            print(f"{BOLD}Found {len(caps)} Capability Definition(s):{RESET}")
            for c in caps:
                print(f"  {CYAN}{c['capability']:<36}{RESET} [{YELLOW}{c['platform']}{RESET}] -> {GREEN}{c['type']}{RESET}")

    elif cmd == "extensions":
        exts = inspect_extensions(index, args.query)
        if args.json:
            print(json.dumps(exts, indent=2))
        else:
            print(f"{BOLD}Found {len(exts)} Platform Extension Interface(s):{RESET}")
            for x in exts:
                print(f"\n* {BOLD}{CYAN}{x['interface']}{RESET}")
                for m in x["methods"][:6]:
                    print(f"    {DIM}default{RESET} {m}")

    elif cmd == "registries":
        regs = inspect_registries(index, args.query)
        if args.json:
            print(json.dumps(regs, indent=2))
        else:
            print(f"{BOLD}Found {len(regs)} BuiltInRegistries:{RESET}")
            for r in regs:
                print(f"  {CYAN}{r['registry']:<26}{RESET} -> {r['type']} {DIM}({r['key']}){RESET}")

    elif cmd == "tags":
        tags = inspect_tags(index, args.category)
        if args.json:
            print(json.dumps([{"name": n, "tag": t} for n, t in tags], indent=2))
        else:
            print(f"{BOLD}Built-in {args.category.capitalize()}Tags ({len(tags)} found):{RESET}")
            for name, tag_id in tags:
                print(f"  {CYAN}{name:<32}{RESET} -> {GREEN}{tag_id}{RESET}")

    elif cmd == "components":
        comps = inspect_components(index, args.query)
        if args.json:
            print(json.dumps(comps, indent=2))
        else:
            print(f"{BOLD}Minecraft DataComponents ({len(comps)} found):{RESET}")
            for c in comps:
                print(f"  {CYAN}{c['constant']:<26}{RESET} -> {GREEN}{c['id']:<32}{RESET} {DIM}({c['type']}){RESET}")

    elif cmd == "attributes":
        attrs = inspect_attributes(index, args.query)
        if args.json:
            print(json.dumps(attrs, indent=2))
        else:
            print(f"{BOLD}Minecraft Attributes ({len(attrs)} found):{RESET}")
            for a in attrs:
                print(f"  {CYAN}{a['name']:<28}{RESET} -> {GREEN}{a['id']:<36}{RESET} default={YELLOW}{a['default']:<5}{RESET} {DIM}{a['range']}{RESET}")

    elif cmd == "properties":
        props = inspect_properties(index, args.query)
        if args.json:
            print(json.dumps(props, indent=2))
        else:
            print(f"{BOLD}BlockStateProperties ({len(props)} found):{RESET}")
            for p in props:
                print(f"  {CYAN}{p['property']:<28}{RESET} -> {GREEN}{p['id']:<24}{RESET} {DIM}({p['type']}){RESET}")

    elif cmd == "packets":
        pkts = inspect_packets(index, args.query)
        if args.json:
            print(json.dumps(pkts, indent=2))
        else:
            print(f"{BOLD}Game Protocol Packets ({len(pkts)} found):{RESET}")
            for p in pkts:
                badge = f"{CYAN}[CLIENT]{RESET}" if p["direction"] == "CLIENTBOUND" else f"{YELLOW}[SERVER]{RESET}"
                print(f"  {badge} {p['name']:<38} {DIM}({p['class']}){RESET}")

    elif cmd == "effects":
        effs = inspect_effects(index, args.query)
        if args.json:
            print(json.dumps(effs, indent=2))
        else:
            print(f"{BOLD}Minecraft MobEffects ({len(effs)} found):{RESET}")
            for e in effs:
                badge = f"{GREEN}[BENEFICIAL]{RESET}" if e["category"] == "BENEFICIAL" else (f"{RED}[HARMFUL]{RESET}" if e["category"] == "HARMFUL" else f"{YELLOW}[NEUTRAL]{RESET}")
                col = f" color={e['color']}" if e["color"] else ""
                print(f"  {CYAN}{e['constant']:<24}{RESET} -> {GREEN}{e['id']:<30}{RESET} {badge}{DIM}{col}{RESET}")

    elif cmd == "potions":
        pots = inspect_potions(index, args.query)
        if args.json:
            print(json.dumps(pots, indent=2))
        else:
            print(f"{BOLD}Minecraft Potions ({len(pots)} found):{RESET}")
            for p in pots:
                print(f"  {CYAN}{p['constant']:<24}{RESET} -> {GREEN}{p['id']}{RESET}")

    elif cmd == "sounds":
        snds = inspect_sounds(index, args.query)
        if args.json:
            print(json.dumps(snds, indent=2))
        else:
            print(f"{BOLD}Minecraft SoundEvents ({len(snds)} found):{RESET}")
            for s in snds:
                print(f"  {CYAN}{s['constant']:<36}{RESET} -> {GREEN}{s['id']}{RESET}")

    elif cmd == "particles":
        parts = inspect_particles(index, args.query)
        if args.json:
            print(json.dumps(parts, indent=2))
        else:
            print(f"{BOLD}Minecraft ParticleTypes ({len(parts)} found):{RESET}")
            for p in parts:
                print(f"  {CYAN}{p['constant']:<28}{RESET} -> {GREEN}{p['id']:<30}{RESET} {DIM}({p['type']}){RESET}")

    elif cmd == "entities":
        ents = inspect_entities(index, args.query)
        if args.json:
            print(json.dumps(ents, indent=2))
        else:
            print(f"{BOLD}Minecraft EntityTypes ({len(ents)} found):{RESET}")
            for e in ents:
                print(f"  {CYAN}{e['constant']:<26}{RESET} -> {GREEN}{e['id']:<26}{RESET} {YELLOW}{e['class']:<20}{RESET} {DIM}[{e['category']}]{RESET}")

    elif cmd == "grep":
        hits = search_sources_grep(
            args.pattern,
            index,
            limit=args.limit,
            path_filter=args.path,
            ignore_case=args.ignore_case,
            include_workspace=args.workspace,
        )
        if args.json:
            print(json.dumps([{"file": c, "line": n, "code": s} for c, n, s in hits], indent=2))
        else:
            print(f"{BOLD}Found {len(hits)} match(es) for /{args.pattern}/:{RESET}")
            for cls, line_num, snippet in hits:
                print(f"  {CYAN}{cls}{RESET}:{YELLOW}{line_num}{RESET} -> {snippet}")

    elif cmd in ("usages", "references", "refs"):
        usages, err = analyze_usages(
            index,
            args.symbol,
            limit=args.limit,
            path_filter=args.path,
            explicit_class=args.class_name,
            descriptor=args.desc,
        )
        if err:
            return _command_error(err, args)
        if args.json:
            print(json.dumps(usages, indent=2))
        else:
            print(f"{BOLD}Found {len(usages)} reference(s) to '{args.symbol}':{RESET}")
            for u in usages:
                target_part = f" -> {u['target']}" if "target" in u else ""
                print(f"  {CYAN}{u['class']}{RESET}:{YELLOW}{u.get('line')}{RESET} -> {u['code']}{target_part}")

    elif cmd == "callers":
        data, err = analyze_callers(
            index,
            args.class_name,
            method_name=args.method_name,
            descriptor=args.desc,
            limit=args.limit,
            include_libraries=args.all_jars,
        )
        if err:
            return _command_error(err, args)
        if args.json:
            print(json.dumps(data, indent=2))
        else:
            print(f"{BOLD}Callers of {CYAN}{data['class']}{RESET} ({data['returned']} shown / {data['total']} total):")
            for m in data["methods"]:
                print(f"  Target: {m['flags']} {m['signature']}  {DIM}{m['descriptor']}{RESET}")
            for hit in data["callers"]:
                line_part = f":{hit['line']}" if hit.get("line") is not None else ""
                print(f"  {CYAN}{hit['class']}{RESET}.{hit['method']}{line_part} -> {hit['instruction']} {hit['target']}")

    elif cmd == "callees":
        data, err = analyze_callees(
            index,
            args.class_name,
            method_name=args.method_name,
            descriptor=args.desc,
            limit=args.limit,
            type_filter=args.type,
        )
        if err:
            return _command_error(err, args)
        if args.json:
            print(json.dumps(data, indent=2))
        else:
            print(f"{BOLD}Callees of {CYAN}{data['class']}{RESET} ({data['returned']} shown / {data['total']} total):")
            for m in data["methods"]:
                print(f"  Target: {m['flags']} {m['signature']}  {DIM}{m['descriptor']}{RESET}")
            for callee in data["callees"]:
                line_part = f" [line {callee['line']}]" if callee.get("line") is not None else ""
                print(f"  [{callee['type']}] {callee['instruction']} {callee['target']}{line_part}")

    elif cmd == "mixin-points":
        data, err = analyze_mixin_points(
            index,
            args.class_name,
            method_name=args.method_name,
            descriptor=args.desc,
            point_type=args.type,
            limit=args.limit,
        )
        if err:
            return _command_error(err, args)
        if args.json:
            print(json.dumps(data, indent=2))
        else:
            print(f"{BOLD}Mixin points for {CYAN}{data['class']}{RESET} ({data['returned']} shown / {data['total']} total):")
            for m in data["methods"]:
                print(f"  Target: {m['flags']} {m['signature']}  {DIM}{m['descriptor']}{RESET}")
            for point in data["points"]:
                line_part = f" line={point['line']}" if point.get("line") is not None else ""
                print(f"  [{point['type']}] ordinal={point['ordinal']} (type_ordinal={point['type_ordinal']}) offset={point['offset']}{line_part} -> {point['target']}")

    elif cmd == "overrides":
        data, err = analyze_overrides(index, args.class_name, args.method_name, args.desc, limit=args.limit)
        if err:
            return _command_error(err, args)
        if args.json:
            print(json.dumps(data, indent=2))
        else:
            print(f"{BOLD}Overrides of {CYAN}{data['class']}{RESET} ({data['returned']} shown / {data['total']} total):")
            for m in data["methods"]:
                print(f"  Target: {m['flags']} {m['signature']}  {DIM}{m['descriptor']}{RESET}")
            if data.get("note"):
                print(f"  {YELLOW}{data['note']}{RESET}")
            for item in data["overrides"]:
                print(f"  {CYAN}{item['class']}{RESET} -> {item['signature']} [{item['access']}]")

    elif cmd == "context":
        data, err = analyze_context(
            index,
            args.class_name,
            method_name=args.method_name,
            descriptor=args.desc,
            include_callers=args.callers,
            include_callees=args.callees,
            include_overrides=args.overrides,
            include_mixin_points=args.mixin_points,
            max_tokens=args.max_tokens,
            reference_limit=args.limit,
        )
        if err:
            return _command_error(err, args)
        if args.json:
            print(json.dumps(data, indent=2, ensure_ascii=False))
        else:
            print(format_context_text(data))

    elif cmd == "diff":
        old_filter = re.compile(args.class_filter, re.IGNORECASE) if args.class_filter else None
        old_jar, err = _resolve_diff_target_jar(args.old)
        if err:
            return _command_error(err, args)
        new_jar, err = _resolve_diff_target_jar(args.new)
        if err:
            return _command_error(err, args)
        old_api = mb.extract_jar_api(old_jar, include_all=args.all, class_filter=old_filter)
        new_api = mb.extract_jar_api(new_jar, include_all=args.all, class_filter=old_filter)
        diff = mb.diff_apis(old_api, new_api, limit=args.limit)
        result = {
            "old": {"path": str(old_jar), "classes": len(old_api), "minecraft_version": _detected_version_in_jar(old_jar) or _jar_file_version(old_jar)},
            "new": {"path": str(new_jar), "classes": len(new_api), "minecraft_version": _detected_version_in_jar(new_jar) or _jar_file_version(new_jar)},
            "filters": {"class": args.class_filter, "include_all": args.all, "limit": args.limit},
            **diff,
        }
        if args.json:
            print(json.dumps(result, indent=2, ensure_ascii=False))
        else:
            print(f"{BOLD}=== API Diff ==={RESET}")
            print(f"  Old: {CYAN}{result['old']['path']}{RESET} (MC {result['old']['minecraft_version']}, {result['old']['classes']} classes)")
            print(f"  New: {CYAN}{result['new']['path']}{RESET} (MC {result['new']['minecraft_version']}, {result['new']['classes']} classes)")
            summary = diff["summary"]
            print(
                f"  Summary: +{summary['classes_added']} / -{summary['classes_removed']} classes, "
                f"~{summary['classes_changed']} changed | methods +{summary['methods_added']} / -{summary['methods_removed']} / ~{summary['methods_changed']} | "
                f"fields +{summary['fields_added']} / -{summary['fields_removed']} / ~{summary['fields_changed']}"
            )
            for entry in diff["classes"]:
                change = entry["change"]
                color = GREEN if change == "added" else (RED if change == "removed" else YELLOW)
                print(f"\n{color}[{change.upper()}]{RESET} {CYAN}{entry['class']}{RESET}")
                for key, label in (("methods_added", "+method"), ("methods_removed", "-method"), ("fields_added", "+field"), ("fields_removed", "-field")):
                    for item in entry.get(key, [])[:10]:
                        print(f"  {label} {item}")
                    if len(entry.get(key, [])) > 10:
                        print(f"  {DIM}... ({len(entry[key]) - 10} more {key}){RESET}")
                for changed in entry.get("methods_changed", [])[:10]:
                    print(f"  ~method {changed['method']} ({', '.join(changed['changes'])})")
                for changed in entry.get("fields_changed", [])[:10]:
                    print(f"  ~field {changed['field']} ({', '.join(changed['changes'])})")
                if len(entry.get("methods_added", [])) > 10 or len(entry.get("methods_removed", [])) > 10:
                    print(f"  {DIM}(use --json for the complete class diff){RESET}")
            if diff["truncated"]:
                print(f"\n{YELLOW}Showing {len(diff['classes'])} of {diff['total_class_changes']} changed classes (--limit).{RESET}")

    elif cmd == "doctor":
        report = run_doctor(index)
        if args.json:
            print(json.dumps(report, indent=2, ensure_ascii=False))
        else:
            print(f"{BOLD}=== mc_inspect Doctor ==={RESET}")
            badges = {"ok": f"{GREEN}[OK]{RESET}", "warn": f"{YELLOW}[WARN]{RESET}", "fail": f"{RED}[FAIL]{RESET}"}
            for check in report["checks"]:
                print(f"  {badges.get(check['status'], check['status'])} {check['name']:<18} {check['detail']}")
            s = report["summary"]
            print(f"\nSummary: {s['ok']} ok, {s['warn']} warn, {s['fail']} fail")
        return CLI_EXIT_OK if report["ok"] else CLI_EXIT_ERROR

    elif cmd == "classpath":
        cp = index.get_classpath()
        if args.json:
            print(json.dumps({"classpath": cp, "jars": [str(j) for j in index.all_jars]}, indent=2))
        else:
            print(f"{BOLD}Discovered Classpath Jars ({len(index.all_jars)}):{RESET}")
            for j in index.all_jars:
                print(f"  {j}")
            print(f"\n{BOLD}Full Classpath String:{RESET}\n{cp}")
    else:
        return _command_error(f"Unhandled command '{cmd}'.", args, CLI_EXIT_USAGE)
    return CLI_EXIT_OK


def build_parser() -> argparse.ArgumentParser:
    parser = ToolArgumentParser(
        description="mc_inspect - Multi-Platform Minecraft & Modding Toolkit & Class Inspector",
        formatter_class=argparse.RawDescriptionHelpFormatter,
    )
    parser.add_argument("--platform", help="Target platform (neoforge, fabric, forge, vanilla)")
    parser.add_argument("--sources", help="Path to custom sources.jar")
    parser.add_argument("--jar", help="Path to custom game/merged.jar")
    parser.add_argument("--refresh", action="store_true", help="Force rebuild of the persistent index cache")
    parser.add_argument("--json", action="store_true", help="Output results in JSON format")

    subparsers = parser.add_subparsers(dest="command", parser_class=ToolArgumentParser, help="Command to run")

    subparsers.add_parser("status", aliases=["platform"], help="Display environment, platform, cache, and MC version")
    subparsers.add_parser("shell", aliases=["repl", "-i"], help="Launch interactive REPL session")

    p_cache = subparsers.add_parser("cache", help="Inspect or clear persistent index cache")
    p_cache.add_argument("action", nargs="?", default="info", choices=["info", "clear"])

    p_search = subparsers.add_parser("search", aliases=["find", "-f"], help="Search classes across all jars")
    p_search.add_argument("query", help="Class substring or regex")
    p_search.add_argument("--limit", type=int, default=50)

    p_source = subparsers.add_parser("source", aliases=["-s"], help="View Java source from sources.jar")
    p_source.add_argument("class_name", help="Fully qualified or short class name (e.g. GameRenderer, PostChain)")
    p_source.add_argument("-m", "--method", help="Extract only this method declaration")
    p_source.add_argument("--overload", type=int, default=1, help="1-based overload index when multiple match")
    p_source.add_argument("--all-overloads", action="store_true", help="Show all matching method overloads")
    p_source.add_argument("-l", "--lines", help="Line range e.g. 1:40")

    p_disasm = subparsers.add_parser("disasm", aliases=["javap", "-d"], help="Disassemble bytecode via javap")
    p_disasm.add_argument("class_name", help="Class name")
    p_disasm.add_argument("-c", "--code", action="store_true", help="Print bytecode instructions")
    p_disasm.add_argument("-v", "--verbose", action="store_true", help="Verbose javap output")
    p_disasm.add_argument("-m", "--method", help="Filter javap output to this method")

    p_mixin = subparsers.add_parser("mixin-target", aliases=["mixin"], help="Emit Mixin descriptor targets from javap -s -p")
    p_mixin.add_argument("class_name", help="Class name")
    p_mixin.add_argument("-m", "--method", help="Optional method/field name filter")

    p_shaders = subparsers.add_parser("shaders", help="Inspect vanilla shaders in assets JAR")
    p_shaders.add_argument("query", nargs="?", default="", help="Optional shader path filter")
    p_shaders.add_argument("--type", default="all", choices=["all", "core", "post", "program", "include"])
    p_shaders.add_argument("--show", help="Dump full contents of a shader file")

    p_assets = subparsers.add_parser("assets", help="Search or dump vanilla assets/data files")
    p_assets.add_argument("query", nargs="?", default="", help="Regex filter on entry path")
    p_assets.add_argument("--show", help="Dump text contents of matching asset entry")
    p_assets.add_argument("--limit", type=int, default=80)

    p_info = subparsers.add_parser("info", help="Summary overview of a class")
    p_info.add_argument("class_name", help="Class name")

    p_tree = subparsers.add_parser("tree", help="View inheritance hierarchy tree")
    p_tree.add_argument("class_name", help="Class name")

    p_sub = subparsers.add_parser("subclasses", help="Find subclasses/implementors in sources.jar")
    p_sub.add_argument("class_name", help="Base class or interface name")
    p_sub.add_argument("--limit", type=int, default=50)

    p_methods = subparsers.add_parser("methods", aliases=["list-methods"], help="List declared methods")
    p_methods.add_argument("class_name", help="Class name")
    p_methods.add_argument("-q", "--filter", help="Method name filter")

    p_fields = subparsers.add_parser("fields", help="List declared fields and constants")
    p_fields.add_argument("class_name", help="Class name")
    p_fields.add_argument("-q", "--filter", help="Field name filter")

    p_effs = subparsers.add_parser("effects", help="Browse Minecraft MobEffects")
    p_effs.add_argument("query", nargs="?", default="", help="Optional filter")

    p_pots = subparsers.add_parser("potions", help="Browse Minecraft Potions")
    p_pots.add_argument("query", nargs="?", default="", help="Optional filter")

    p_snds = subparsers.add_parser("sounds", help="Browse Minecraft SoundEvents")
    p_snds.add_argument("query", nargs="?", default="", help="Optional filter")

    p_parts = subparsers.add_parser("particles", help="Browse Minecraft ParticleTypes")
    p_parts.add_argument("query", nargs="?", default="", help="Optional filter")

    p_ents = subparsers.add_parser("entities", help="Browse Minecraft EntityTypes")
    p_ents.add_argument("query", nargs="?", default="", help="Optional filter")

    p_caps = subparsers.add_parser("capabilities", aliases=["caps"], help="Browse platform capabilities")
    p_caps.add_argument("query", nargs="?", default="", help="Optional filter")

    p_events = subparsers.add_parser("events", help="Browse platform events")
    p_events.add_argument("query", nargs="?", default="", help="Optional filter")

    p_exts = subparsers.add_parser("extensions", help="Browse platform extension interfaces")
    p_exts.add_argument("query", nargs="?", default="", help="Optional filter")

    p_regs = subparsers.add_parser("registries", help="Browse BuiltInRegistries")
    p_regs.add_argument("query", nargs="?", default="", help="Optional filter")

    p_tags = subparsers.add_parser("tags", help="Browse Minecraft TagKeys")
    p_tags.add_argument("category", nargs="?", default="item", help="item, block, enchantment, entity, biome, fluid")

    p_comps = subparsers.add_parser("components", help="Browse DataComponents")
    p_comps.add_argument("query", nargs="?", default="", help="Optional filter")

    p_attrs = subparsers.add_parser("attributes", help="Browse Entity Attributes")
    p_attrs.add_argument("query", nargs="?", default="", help="Optional filter")

    p_props = subparsers.add_parser("properties", help="Browse BlockStateProperties")
    p_props.add_argument("query", nargs="?", default="", help="Optional filter")

    p_pkts = subparsers.add_parser("packets", help="Browse network protocol packets")
    p_pkts.add_argument("query", nargs="?", default="", help="Optional filter")

    p_grep = subparsers.add_parser("grep", help="Regex search across sources.jar (and optionally workspace)")
    p_grep.add_argument("pattern", help="Regex pattern")
    p_grep.add_argument("--path", help="Filter entries containing this substring")
    p_grep.add_argument("-i", "--ignore-case", action="store_true")
    p_grep.add_argument("--workspace", action="store_true", help="Also scan workspace Java files")
    p_grep.add_argument("--limit", type=int, default=40)

    p_usages = subparsers.add_parser(
        "usages", aliases=["references", "refs"],
        help="Find references (Class#member uses exact bytecode callers; bare symbol uses source search)",
    )
    p_usages.add_argument("symbol", help="Class#member, Class.member, or bare symbol (e.g. LivingEntity#hurt)")
    p_usages.add_argument("--class", dest="class_name", help="Explicit owner class for a member symbol")
    p_usages.add_argument("--desc", help="Exact JVM descriptor for member disambiguation")
    p_usages.add_argument("--path", help="Filter entries containing this substring (source-regex mode)")
    p_usages.add_argument("--limit", type=int, default=30)

    p_callers = subparsers.add_parser("callers", help="Find exact bytecode call sites of a method")
    p_callers.add_argument("class_name", help="Class name")
    p_callers.add_argument("method_name", nargs="?", help="Method name (omit for all methods in class)")
    p_callers.add_argument("--desc", help="Exact JVM method descriptor to select an overload")
    p_callers.add_argument("--all-jars", action="store_true", help="Scan library jars too (slower)")
    p_callers.add_argument("--limit", type=int, default=200)

    p_callees = subparsers.add_parser("callees", help="List bytecode member references from a method")
    p_callees.add_argument("class_name", help="Class name")
    p_callees.add_argument("method_name", nargs="?", help="Method name (omit for all methods in class)")
    p_callees.add_argument("--desc", help="Exact JVM method descriptor to select an overload")
    p_callees.add_argument("--type", default="ALL", type=str.upper, choices=["ALL", "INVOKE", "FIELD"],
                           help="Filter callee type: all, INVOKE, FIELD")
    p_callees.add_argument("--limit", type=int, default=200)

    p_mixin_points = subparsers.add_parser("mixin-points", help="List Mixin injection points (INVOKE, FIELD, NEW, RETURN) with ordinals")
    p_mixin_points.add_argument("class_name", help="Class name")
    p_mixin_points.add_argument("method_name", nargs="?", help="Method name (omit for all methods in class)")
    p_mixin_points.add_argument("--desc", help="Exact JVM method descriptor to select an overload")
    p_mixin_points.add_argument("--type", default="all", help="Filter: all, INVOKE, FIELD, NEW, RETURN")
    p_mixin_points.add_argument("--limit", type=int, default=200)

    p_overrides = subparsers.add_parser("overrides", help="Find descendant classes overriding a method")
    p_overrides.add_argument("class_name", help="Base class or interface name")
    p_overrides.add_argument("method_name", help="Method name")
    p_overrides.add_argument("--desc", help="Exact JVM method descriptor to select an overload")
    p_overrides.add_argument("--limit", type=int, default=200)

    p_context = subparsers.add_parser("context", help="Build a token-budgeted AI context bundle for a class/method")
    p_context.add_argument("class_name", help="Class name")
    p_context.add_argument("method_name", nargs="?", help="Optional method name")
    p_context.add_argument("--desc", help="Exact JVM method descriptor to select an overload")
    p_context.add_argument("--callers", action="store_true", help="Include exact callers")
    p_context.add_argument("--callees", action="store_true", help="Include callees")
    p_context.add_argument("--overrides", action="store_true", help="Include overriding subclasses")
    p_context.add_argument("--mixin-points", action="store_true", help="Include Mixin injection points and ordinals")
    p_context.add_argument("--max-tokens", type=int, default=8000, help="Approximate token budget for the bundle (default 8000)")
    p_context.add_argument("--limit", type=int, default=80, help="Max items per reference section before budget trimming")

    p_diff = subparsers.add_parser("diff", help="Compare API between two Minecraft versions (compiled/sibling JARs)")
    p_diff.add_argument("old", help="Old version JAR, sources JAR (with sibling merged JAR), or directory")
    p_diff.add_argument("new", help="New version JAR, sources JAR (with sibling merged JAR), or directory")
    p_diff.add_argument("--class", dest="class_filter", help="Regex filter on fully qualified class names")
    p_diff.add_argument("--all", action="store_true", help="Include private/package-private and synthetic members")
    p_diff.add_argument("--limit", type=int, default=100, help="Max changed classes to list (summary is always complete)")

    subparsers.add_parser("doctor", help="Diagnose JDK, Gradle, JARs, mappings, cache, and compatibility")
    subparsers.add_parser("classpath", help="Print resolved classpath")
    return parser


def main(argv: Optional[List[str]] = None) -> int:
    raw_argv = list(sys.argv[1:] if argv is None else argv)
    normalized = normalize_global_args(raw_argv)
    json_mode = "--json" in normalized
    command_token = first_command_token(normalized)
    if command_token and command_token not in VALID_COMMANDS:
        sugg = suggest_command(command_token)
        message = f"Unknown command '{command_token}'."
        if sugg:
            message += f" Did you mean: '{sugg}'?"
        return report_error(message, json_mode, CLI_EXIT_USAGE)

    parser = build_parser()
    try:
        args = parser.parse_args(normalized)
    except CLIExit as exc:
        if exc.message:
            stream = sys.stdout if exc.status == 0 else sys.stderr
            stream.write(exc.message)
        return exc.status
    except CLIUsageError as exc:
        return report_error(exc.message, json_mode, CLI_EXIT_USAGE, usage=exc.usage)

    if not args.command:
        parser.print_help()
        return CLI_EXIT_OK

    repo_root = get_repo_root()
    index = JarIndex(
        repo_root,
        platform_pref=args.platform,
        custom_sources=args.sources,
        custom_merged=args.jar,
        refresh_cache=args.refresh,
    )

    if args.command in ("shell", "repl", "-i"):
        run_repl(index)
        return CLI_EXIT_OK

    try:
        return execute_command(args, index)
    except re.error as exc:
        return report_error(f"Invalid regular expression: {exc}", bool(getattr(args, "json", False)), CLI_EXIT_USAGE)
    except (zipfile.BadZipFile, OSError) as exc:
        return report_error(f"I/O error: {exc}", bool(getattr(args, "json", False)), CLI_EXIT_ERROR)
    except Exception as exc:  # noqa: BLE001 - top-level CLI error boundary
        if os.environ.get("MC_DEBUG"):
            raise
        return report_error(f"{type(exc).__name__}: {exc}", bool(getattr(args, "json", False)), CLI_EXIT_ERROR)


if __name__ == "__main__":
    raise SystemExit(main())
