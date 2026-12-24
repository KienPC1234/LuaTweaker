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
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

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

CACHE_VERSION = 4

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
    "shaders", "assets", "cache", "classpath", "status", "platform", "shell", "repl",
]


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

    def _discover_all(self) -> None:
        pref_lower = (self.platform_pref or "").lower()
        target_mc_ver = get_project_mc_version(self.repo_root)
        gradle_home = Path(os.environ.get("GRADLE_USER_HOME", os.path.expanduser("~/.gradle")))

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
            for jar in neoform_dir.glob("sourcesAndCompiled*_output.jar"):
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
            # Keep any other candidate (e.g. NeoForge patch-only sibling) as extra fallback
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
        if self.sources_jar and self.sources_jar.exists():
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
            try:
                with zipfile.ZipFile(self.merged_jar, "r") as z:
                    for entry in z.namelist():
                        if entry.endswith(".class"):
                            cls = entry[:-6].replace("/", ".")
                            simple = cls.split(".")[-1]
                            m.setdefault(simple.lower(), []).append(cls)
            except (zipfile.BadZipFile, OSError):
                pass
        self._merged_simple_map = m
        return m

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

def run_javap(class_name: str, index: JarIndex, verbose: bool = False, bytecode: bool = False, signatures: bool = False) -> str:
    resolved = index.resolve_class(class_name)
    cp = index.get_classpath()

    cmd = ["javap"]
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
        proc = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, check=False)
        if proc.returncode == 0:
            return proc.stdout
        return f"javap error (exit {proc.returncode}):\n{proc.stderr.strip()}"
    except FileNotFoundError:
        return "Error: 'javap' command not found in PATH. Ensure JDK 21 is installed and available."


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
# Interactive REPL Shell & Command Dispatcher
# -----------------------------------------------------------------------------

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


def dispatch_command(cmd_args: List[str], index: JarIndex) -> None:
    parser = build_parser()
    try:
        args = parser.parse_args(cmd_args)
    except SystemExit:
        if cmd_args and not cmd_args[0].startswith("-"):
            sugg = suggest_command(cmd_args[0])
            if sugg:
                print(f"{YELLOW}Unknown command '{cmd_args[0]}'. Did you mean: '{sugg}'?{RESET}")
        return

    cmd = args.command
    if not cmd:
        parser.print_help()
        return

    if cmd in ("status", "platform"):
        mismatch = bool(
            index.sources_jar and index.merged_jar
            and index.sources_jar.parent != index.merged_jar.parent
        )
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
                print(f"  {YELLOW}WARNING: sources_jar and merged_jar are from different directories.{RESET}")

    elif cmd == "cache":
        action = args.action
        if action == "clear":
            cdir = get_cache_dir()
            removed = 0
            if cdir.is_dir():
                for f in cdir.glob("index_*.json"):
                    f.unlink(missing_ok=True)
                    removed += 1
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
            print(f"{RED}Error: Source not found for '{args.class_name}' ({resolved}) in sources.jar.{RESET}")
            return

        if args.method:
            blocks = extract_method_sources(src, args.method)
            if not blocks:
                print(f"{RED}Error: Method '{args.method}' not found in source for '{resolved}'.{RESET}")
                return
            if args.all_overloads:
                src = "\n\n// --- overload ---\n\n".join(blocks)
            else:
                idx = max(0, min(len(blocks) - 1, args.overload - 1))
                src = blocks[idx]
        elif args.lines:
            parts = args.lines.split(":")
            if len(parts) == 2 and parts[0].isdigit() and parts[1].isdigit():
                start, end = int(parts[0]), int(parts[1])
                src = "\n".join(src.splitlines()[max(0, start - 1):end])

        if args.json:
            print(json.dumps({"class": resolved, "source": src}, indent=2))
        else:
            print(highlight_java(src))

    elif cmd in ("disasm", "javap", "-d"):
        resolved = index.resolve_class(args.class_name)
        raw = run_javap(resolved, index, verbose=args.verbose, bytecode=args.code)
        if args.method and "error" not in raw.lower():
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
            out = "\n".join(filtered) if filtered else f"Method '{args.method}' not found in javap output."
        else:
            out = raw
        if args.json:
            print(json.dumps({"class": resolved, "output": out}, indent=2))
        else:
            print(out)

    elif cmd in ("mixin-target", "mixin"):
        targets = inspect_mixin_targets(args.class_name, index, args.method)
        if args.json:
            print(json.dumps(targets, indent=2))
        else:
            resolved = index.resolve_class(args.class_name)
            print(f"{BOLD}Mixin targets for {CYAN}{resolved}{RESET} ({len(targets)} found):")
            for t in targets:
                if "error" in t:
                    print(f"{RED}{t['error']}{RESET}")
                else:
                    print(f"  [{t['kind']}] {GREEN}{t['target']}{RESET}")
                    print(f"         {DIM}{t['signature']}{RESET}")

    elif cmd == "shaders":
        if args.show:
            entry, text = read_asset_text(index, args.show, default_prefix="assets/minecraft/shaders/")
            if text is None:
                print(f"{RED}Error: Shader '{args.show}' not found in assets JAR.{RESET}")
                return
            if args.json:
                print(json.dumps({"entry": entry, "content": text}, indent=2))
            else:
                print(f"{BOLD}=== {entry} ==={RESET}")
                print(text)
            return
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
                print(f"{RED}Error: Asset '{args.show}' not found in assets JAR.{RESET}")
                return
            if args.json:
                print(json.dumps({"entry": entry, "content": text}, indent=2))
            else:
                print(f"{BOLD}=== {entry} ==={RESET}")
                print(text)
            return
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
        usages = search_usages(args.symbol, index, args.limit, path_filter=args.path)
        if args.json:
            print(json.dumps([{"class": c, "line": n, "code": s} for c, n, s in usages], indent=2))
        else:
            print(f"{BOLD}Found {len(usages)} reference(s) to '{args.symbol}':{RESET}")
            for cls, line_num, snippet in usages:
                print(f"  {CYAN}{cls}{RESET}:{YELLOW}{line_num}{RESET} -> {snippet}")

    elif cmd == "classpath":
        cp = index.get_classpath()
        if args.json:
            print(json.dumps({"classpath": cp, "jars": [str(j) for j in index.all_jars]}, indent=2))
        else:
            print(f"{BOLD}Discovered Classpath Jars ({len(index.all_jars)}):{RESET}")
            for j in index.all_jars:
                print(f"  {j}")
            print(f"\n{BOLD}Full Classpath String:{RESET}\n{cp}")


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="mc_inspect - Multi-Platform Minecraft & Modding Toolkit & Class Inspector",
        formatter_class=argparse.RawDescriptionHelpFormatter,
    )
    parser.add_argument("--platform", help="Target platform (neoforge, fabric, forge, vanilla)")
    parser.add_argument("--sources", help="Path to custom sources.jar")
    parser.add_argument("--jar", help="Path to custom game/merged.jar")
    parser.add_argument("--refresh", action="store_true", help="Force rebuild of the persistent index cache")
    parser.add_argument("--json", action="store_true", help="Output results in JSON format")

    subparsers = parser.add_subparsers(dest="command", help="Command to run")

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

    p_usages = subparsers.add_parser("usages", aliases=["references", "refs"], help="Search symbol references in sources")
    p_usages.add_argument("symbol", help="Method, field, or class name")
    p_usages.add_argument("--path", help="Filter entries containing this substring")
    p_usages.add_argument("--limit", type=int, default=30)

    subparsers.add_parser("classpath", help="Print resolved classpath")
    return parser


def main() -> None:
    repo_root = get_repo_root()
    platform_pref = None
    custom_sources = None
    custom_merged = None
    refresh = "--refresh" in sys.argv

    for i, arg in enumerate(sys.argv):
        if arg == "--platform" and i + 1 < len(sys.argv):
            platform_pref = sys.argv[i + 1]
        elif arg == "--sources" and i + 1 < len(sys.argv):
            custom_sources = sys.argv[i + 1]
        elif arg == "--jar" and i + 1 < len(sys.argv):
            custom_merged = sys.argv[i + 1]

    index = JarIndex(
        repo_root,
        platform_pref=platform_pref,
        custom_sources=custom_sources,
        custom_merged=custom_merged,
        refresh_cache=refresh,
    )

    if len(sys.argv) > 1 and sys.argv[1] in ("shell", "repl", "-i"):
        run_repl(index)
        return

    dispatch_command(sys.argv[1:], index)


if __name__ == "__main__":
    main()
