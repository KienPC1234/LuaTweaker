#!/usr/bin/env python3
"""Unit/CLI tests for mc_inspect.py and mc_bytecode.py (fixture JDK classes, no MC runtime)."""

from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import mc_bytecode as mb
import mc_inspect as mi


JAVA_V1 = {
    "fixture/Animal.java": """package fixture;
public class Animal {
    public int age;
    public boolean hurt(String source, float amount) {
        if (age > 0) {
            return false;
        }
        if (isInvulnerable(source)) {
            return false;
        }
        return applyDamage(amount);
    }
    public boolean isInvulnerable(String source) { return false; }
    public boolean applyDamage(float amount) { return true; }
    public Zombie spawn() { return new Zombie(); }
}
""",
    "fixture/Hittable.java": """package fixture;
public interface Hittable {
    boolean hurt(String source, float amount);
}
""",
    "fixture/Zombie.java": """package fixture;
public class Zombie extends Animal implements Hittable {
    @Override
    public boolean hurt(String source, float amount) {
        return super.hurt(source, amount);
    }
}
""",
    "fixture/Caller.java": """package fixture;
public class Caller {
    public boolean callAnimal(Animal animal) { return animal.hurt("src", 1.0f); }
    public boolean callZombie() { return new Zombie().hurt("src", 2.0f); }
    public boolean callIface(Hittable hittable) { return hittable.hurt("src", 3.0f); }
}
""",
}

JAVA_V2 = {
    "fixture/Animal.java": """package fixture;
public class Animal {
    public int age;
    public boolean hurt(String source, float amount) {
        return isInvulnerable(source);
    }
    public boolean isInvulnerable(String source) { return false; }
    public int heal(int amount) { return age + amount; }
}
""",
    "fixture/Hittable.java": """package fixture;
public interface Hittable {
    boolean hurt(String source, float amount);
}
""",
    "fixture/Zombie.java": """package fixture;
public class Zombie extends Animal implements Hittable {
    @Override
    public boolean hurt(String source, float amount) {
        return super.hurt(source, amount);
    }
}
""",
    "fixture/Caller.java": """package fixture;
public class Caller {
    public boolean callAnimal(Animal animal) { return animal.hurt("src", 1.0f); }
}
""",
}


def _jar_directory(src_files: dict[str, str], dest_dir: Path, jar_path: Path) -> None:
    src_dir = dest_dir / "src"
    classes_dir = dest_dir / "classes"
    src_dir.mkdir(parents=True, exist_ok=True)
    classes_dir.mkdir(parents=True, exist_ok=True)
    java_files = []
    for rel, content in src_files.items():
        path = src_dir / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        java_files.append(str(path))
    javac = shutil.which("javac")
    if not javac:
        raise unittest.SkipTest("javac not available for fixture compilation")
    proc = subprocess.run(
        [javac, "-d", str(classes_dir), *java_files],
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
        check=False,
    )
    if proc.returncode != 0:
        raise RuntimeError(f"javac failed: {proc.stdout}\n{proc.stderr}")
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED) as z:
        for cls_file in classes_dir.rglob("*.class"):
            z.write(cls_file, cls_file.relative_to(classes_dir).as_posix())


def _sources_jar(src_files: dict[str, str], jar_path: Path) -> None:
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED) as z:
        for rel, content in src_files.items():
            z.writestr(rel, content)


class BytecodeTestBase(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.tmp = tempfile.TemporaryDirectory(prefix="mc_inspect_test_")
        root = Path(cls.tmp.name)
        cls.root = root
        cls.v1_classes = root / "v1-classes.jar"
        cls.v2_classes = root / "v2-classes.jar"
        cls.v1_sources = root / "v1-sources.jar"
        cls.v2_sources = root / "v2-sources.jar"
        _jar_directory(JAVA_V1, root / "v1", cls.v1_classes)
        _jar_directory(JAVA_V2, root / "v2", cls.v2_classes)
        _sources_jar(JAVA_V1, cls.v1_sources)
        _sources_jar(JAVA_V2, cls.v2_sources)

    @classmethod
    def tearDownClass(cls) -> None:
        cls.tmp.cleanup()

    def _load_animal(self) -> mb.ClassFile:
        cls = mb.load_class_from_jars([self.v1_classes], "fixture/Animal")
        self.assertIsNotNone(cls)
        return cls


class ClassFileParserTests(BytecodeTestBase):
    def test_parse_methods_fields_and_descriptors(self) -> None:
        animal = self._load_animal()
        self.assertEqual(animal.dotted_name(), "fixture.Animal")
        self.assertEqual(animal.super_name, "java/lang/Object")
        method = animal.find_methods("hurt")
        self.assertEqual(len(method), 1)
        self.assertEqual(method[0].descriptor, "(Ljava/lang/String;F)Z")
        self.assertEqual(method[0].signature(), "hurt(String, float): boolean")
        self.assertEqual(animal.find_methods("isInvulnerable")[0].descriptor, "(Ljava/lang/String;)Z")
        fields = animal.find_fields("age")
        self.assertEqual(len(fields), 1)
        self.assertEqual(fields[0].descriptor, "I")

    def test_decode_instructions_handles_invokeinterface(self) -> None:
        caller = mb.load_class_from_jars([self.v1_classes], "fixture/Caller")
        self.assertIsNotNone(caller)
        method = caller.find_methods("callIface")[0]
        instructions = mb.decode_method_instructions(caller, method)
        self.assertTrue(any(i.opcode == 0xB9 and i.mnemonic == "invokeinterface" for i in instructions))
        self.assertTrue(any(i.line is not None for i in instructions))
        # The instruction after invokeinterface must still be decoded cleanly.
        self.assertTrue(any(i.mnemonic == "ireturn" for i in instructions))


class BytecodeAnalysisTests(BytecodeTestBase):
    def test_callers_are_exact_to_owner_and_descriptor(self) -> None:
        animal_callers = mb.scan_callers(
            [self.v1_classes], "fixture/Animal", [("hurt", "(Ljava/lang/String;F)Z")]
        )
        self.assertEqual(animal_callers["total"], 2)
        self.assertEqual(animal_callers["callers"][0]["class"], "fixture.Caller")
        self.assertEqual(animal_callers["callers"][0]["method"], "callAnimal")
        self.assertEqual(animal_callers["callers"][1]["class"], "fixture.Zombie")
        self.assertEqual(animal_callers["callers"][1]["method"], "hurt")

        zombie_callers = mb.scan_callers(
            [self.v1_classes], "fixture/Zombie", [("hurt", "(Ljava/lang/String;F)Z")]
        )
        self.assertEqual(zombie_callers["total"], 1)
        self.assertEqual(zombie_callers["callers"][0]["method"], "callZombie")

        iface_callers = mb.scan_callers(
            [self.v1_classes], "fixture/Hittable", [("hurt", "(Ljava/lang/String;F)Z")]
        )
        self.assertEqual(iface_callers["total"], 1)
        self.assertEqual(iface_callers["callers"][0]["method"], "callIface")
        self.assertEqual(iface_callers["callers"][0]["instruction"], "invokeinterface")

    def test_callees_for_method(self) -> None:
        animal = self._load_animal()
        hurt = animal.find_methods("hurt")
        callees = mb.collect_callees(animal, hurt)
        targets = {c["target"] for c in callees}
        self.assertIn("Lfixture/Animal;isInvulnerable(Ljava/lang/String;)Z", targets)
        self.assertIn("Lfixture/Animal;applyDamage(F)Z", targets)
        field_targets = {c["target"] for c in callees if c["type"] == "FIELD"}
        self.assertIn("Lfixture/Animal;age:I", field_targets)

    def test_mixin_points_have_invoke_field_new_return_ordinals(self) -> None:
        animal = self._load_animal()
        points = mb.collect_mixin_points(animal, animal.find_methods("hurt"))
        invoke_points = [p for p in points if p["type"] == "INVOKE"]
        self.assertEqual([p["target"] for p in invoke_points], [
            "Lfixture/Animal;isInvulnerable(Ljava/lang/String;)Z",
            "Lfixture/Animal;applyDamage(F)Z",
        ])
        self.assertEqual([p["ordinal"] for p in invoke_points], [0, 0])
        self.assertEqual([p["type_ordinal"] for p in invoke_points], [0, 1])
        field_points = [p for p in points if p["type"] == "FIELD"]
        self.assertEqual(field_points[0]["target"], "Lfixture/Animal;age:I")
        return_points = [p for p in points if p["type"] == "RETURN"]
        self.assertEqual([p["ordinal"] for p in return_points], [0, 1, 2])

        spawn_points = mb.collect_mixin_points(animal, animal.find_methods("spawn"))
        new_points = [p for p in spawn_points if p["type"] == "NEW"]
        self.assertEqual(len(new_points), 1)
        self.assertEqual(new_points[0]["target"], "Lfixture/Zombie;<init>()V")
        self.assertEqual(new_points[0]["ordinal"], 0)

    def test_overrides_finds_descendant_implementation(self) -> None:
        hierarchy = mb.build_hierarchy([self.v1_classes])
        result = mb.find_overrides(
            [self.v1_classes],
            "fixture/Animal",
            [("hurt", "(Ljava/lang/String;F)Z")],
            hierarchy=hierarchy,
        )
        classes = [o["class"] for o in result["overrides"]]
        self.assertEqual(classes, ["fixture.Zombie"])
        iface_result = mb.find_overrides(
            [self.v1_classes],
            "fixture/Hittable",
            [("hurt", "(Ljava/lang/String;F)Z")],
            hierarchy=hierarchy,
        )
        self.assertIn("fixture.Zombie", [o["class"] for o in iface_result["overrides"]])

    def test_api_diff(self) -> None:
        old_api = mb.extract_jar_api(self.v1_classes)
        new_api = mb.extract_jar_api(self.v2_classes)
        diff = mb.diff_apis(old_api, new_api)
        summary = diff["summary"]
        self.assertGreaterEqual(summary["classes_changed"], 1)
        self.assertGreater(summary["methods_added"], 0)
        self.assertGreater(summary["methods_removed"], 0)
        changed = next(c for c in diff["classes"] if c["class"] == "fixture.Animal")
        self.assertTrue(any("heal" in m for m in changed["methods_added"]))
        self.assertTrue(any("applyDamage" in m for m in changed["methods_removed"]))


class CliBehaviorTests(BytecodeTestBase):
    def _run_cli(self, args: list[str], stdin: str | None = None) -> subprocess.CompletedProcess[str]:
        cmd = [sys.executable, str(TOOLS_DIR / "mc_inspect.py"), *args]
        return subprocess.run(
            cmd,
            input=stdin,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            check=False,
            timeout=60,
        )

    def _fixture_globals(self) -> list[str]:
        return ["--sources", str(self.v1_sources), "--jar", str(self.v1_classes)]

    def test_global_args_normalization_and_shell_detection(self) -> None:
        normalized = mi.normalize_global_args(["--platform", "fabric", "shell", "--json"])
        self.assertEqual(normalized[:4], ["--platform", "fabric", "--json", "shell"])
        self.assertEqual(mi.first_command_token(normalized), "shell")

    def test_search_help_shows_help_without_unknown_suggestion(self) -> None:
        proc = self._run_cli(["search", "--help"])
        self.assertEqual(proc.returncode, 0)
        self.assertIn("usage:", proc.stdout.lower())
        self.assertNotIn("Did you mean", proc.stdout + proc.stderr)

    def test_usage_errors_return_nonzero_and_json_error(self) -> None:
        proc = self._run_cli(["search"])
        self.assertEqual(proc.returncode, 2)
        proc_json = self._run_cli(["--json", "search"])
        self.assertEqual(proc_json.returncode, 2)
        payload = json.loads(proc_json.stdout)
        self.assertIn("error", payload)
        self.assertEqual(payload["exit_code"], 2)

    def test_unknown_command_suggestion_nonzero(self) -> None:
        proc = self._run_cli(["sorce", "Animal"])
        self.assertEqual(proc.returncode, 2)
        self.assertIn("Did you mean: 'source'", proc.stderr)

    def test_platform_option_before_shell_opens_repl(self) -> None:
        proc = self._run_cli([*self._fixture_globals(), "--platform", "fabric", "shell"], stdin="exit\n")
        self.assertEqual(proc.returncode, 0)
        self.assertIn("Inspection REPL", proc.stdout)
        self.assertIn("Bye!", proc.stdout)

    def test_usages_qualified_is_exact_and_bare_is_source_regex(self) -> None:
        proc = self._run_cli([
            *self._fixture_globals(), "--json", "usages", "Animal#hurt",
        ])
        self.assertEqual(proc.returncode, 0, proc.stderr + proc.stdout)
        data = json.loads(proc.stdout)
        methods = [item["method"] for item in data]
        self.assertIn("callAnimal", methods)
        self.assertNotIn("callZombie", methods)
        self.assertNotIn("callIface", methods)

        proc_bare = self._run_cli([
            *self._fixture_globals(), "--json", "usages", "applyDamage",
        ])
        self.assertEqual(proc_bare.returncode, 0, proc_bare.stderr + proc_bare.stdout)
        bare = json.loads(proc_bare.stdout)
        self.assertTrue(any(item["class"] == "fixture.Animal" for item in bare))

    def test_context_command_respects_budget_and_includes_sections(self) -> None:
        proc = self._run_cli([
            *self._fixture_globals(), "--json", "context", "Animal", "hurt",
            "--callers", "--callees", "--overrides", "--mixin-points",
            "--max-tokens", "4000",
        ])
        self.assertEqual(proc.returncode, 0, proc.stderr + proc.stdout)
        data = json.loads(proc.stdout)
        self.assertEqual(data["class"], "fixture.Animal")
        self.assertTrue(data["source"]["available"])
        self.assertIn("hurt", data["source"]["code"])
        self.assertEqual(data["hierarchy"]["super"], "java.lang.Object")
        self.assertIn("callers", data)
        self.assertIn("callees", data)
        self.assertIn("overrides", data)
        self.assertIn("mixin_points", data)
        self.assertTrue(data["matching_methods"])
        self.assertLessEqual(data["estimated_tokens"], 4000)
        self.assertTrue(data["budget_ok"])

    def test_fit_context_trims_largest_sections(self) -> None:
        ctx = {
            "class": "fixture.Animal",
            "methods": [f"public m{i}(): void" for i in range(200)],
            "source": {"available": True, "code": "\n".join(f"line {i}" for i in range(400))},
            "callers": [{"class": "fixture.Caller", "method": "m", "line": i, "target": "x" * 40} for i in range(50)],
            "counts": {"methods_total": 200, "callers_total": 50},
        }
        fitted = mi.fit_context_to_budget(dict(ctx), 800)
        self.assertTrue(fitted["truncated"])
        self.assertIn("methods", fitted["truncated_sections"])
        self.assertLessEqual(fitted["estimated_tokens"], 800)
        self.assertTrue(fitted["budget_ok"])
        self.assertIn("source", fitted["truncated_sections"])

    def test_diff_cli_reports_api_changes(self) -> None:
        proc = self._run_cli(["--json", "diff", str(self.v1_classes), str(self.v2_classes)])
        self.assertEqual(proc.returncode, 0, proc.stderr + proc.stdout)
        data = json.loads(proc.stdout)
        self.assertGreaterEqual(data["summary"]["classes_changed"], 1)
        animal = next(c for c in data["classes"] if c["class"] == "fixture.Animal")
        self.assertTrue(any("heal" in m for m in animal["methods_added"]))

    def test_missing_source_returns_nonzero(self) -> None:
        proc = self._run_cli([*self._fixture_globals(), "--json", "source", "NoSuchClass"])
        self.assertEqual(proc.returncode, 1)
        payload = json.loads(proc.stdout)
        self.assertIn("error", payload)

    def test_javap_timeout_is_reported(self) -> None:
        fake_index = mock.Mock()
        fake_index.resolve_class.return_value = "fixture.Animal"
        fake_index.get_classpath.return_value = ""
        with mock.patch.object(mi.subprocess, "run", side_effect=subprocess.TimeoutExpired(["javap"], 1)):
            output = mi.run_javap("Animal", fake_index)
        self.assertTrue(output.startswith("Error:"))
        self.assertIn("timed out", output)


if __name__ == "__main__":
    unittest.main()
