#!/usr/bin/env python3
"""
mc_bytecode.py - Pure-Python JVM class-file parser and bytecode analysis helpers.

Used by mc_inspect.py for exact bytecode-level queries:
- Method callers / callees (constant-pool + instruction resolution)
- Mixin injection points with ordinals (INVOKE, FIELD, NEW, RETURN)
- Class hierarchy / override discovery
- API extraction and cross-version API diff
"""

from __future__ import annotations

import bisect
import struct
import zipfile
from collections import defaultdict
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Sequence, Set, Tuple


class ClassFormatError(Exception):
    """Raised when a .class file cannot be parsed."""


# JVM access flags
ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_PROTECTED = 0x0004
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_SUPER = 0x0020
ACC_SYNCHRONIZED = 0x0020
ACC_BRIDGE = 0x0040
ACC_VARARGS = 0x0080
ACC_NATIVE = 0x0100
ACC_INTERFACE = 0x0200
ACC_ABSTRACT = 0x0400
ACC_SYNTHETIC = 0x1000
ACC_ANNOTATION = 0x2000
ACC_ENUM = 0x4000

API_TRACKED_FLAGS = (
    ("public", ACC_PUBLIC),
    ("protected", ACC_PROTECTED),
    ("private", ACC_PRIVATE),
    ("static", ACC_STATIC),
    ("final", ACC_FINAL),
    ("abstract", ACC_ABSTRACT),
    ("synthetic", ACC_SYNTHETIC),
    ("bridge", ACC_BRIDGE),
    ("interface", ACC_INTERFACE),
    ("enum", ACC_ENUM),
)

INVOKE_OPCODES = {0xB6, 0xB7, 0xB8, 0xB9}
FIELD_OPCODES = {0xB2, 0xB3, 0xB4, 0xB5}
RETURN_OPCODES = {0xAC, 0xAD, 0xAE, 0xAF, 0xB0, 0xB1}
BRANCH16_OPCODES = set(range(0x99, 0xA9)) | {0xC6, 0xC7}

# -----------------------------------------------------------------------------
# JVM Opcode Tables
# -----------------------------------------------------------------------------

OPCODE_NAMES: List[str] = [f"op_{i:02x}" for i in range(256)]
_OPCODE_NAME_MAP = {
    0x00: "nop", 0x01: "aconst_null",
    0x02: "iconst_m1", 0x03: "iconst_0", 0x04: "iconst_1", 0x05: "iconst_2",
    0x06: "iconst_3", 0x07: "iconst_4", 0x08: "iconst_5",
    0x09: "lconst_0", 0x0A: "lconst_1", 0x0B: "fconst_0", 0x0C: "fconst_1",
    0x0D: "fconst_2", 0x0E: "dconst_0", 0x0F: "dconst_1",
    0x10: "bipush", 0x11: "sipush", 0x12: "ldc", 0x13: "ldc_w", 0x14: "ldc2_w",
    0x15: "iload", 0x16: "lload", 0x17: "fload", 0x18: "dload", 0x19: "aload",
    0x1A: "iload_0", 0x1B: "iload_1", 0x1C: "iload_2", 0x1D: "iload_3",
    0x1E: "lload_0", 0x1F: "lload_1", 0x20: "lload_2", 0x21: "lload_3",
    0x22: "fload_0", 0x23: "fload_1", 0x24: "fload_2", 0x25: "fload_3",
    0x26: "dload_0", 0x27: "dload_1", 0x28: "dload_2", 0x29: "dload_3",
    0x2A: "aload_0", 0x2B: "aload_1", 0x2C: "aload_2", 0x2D: "aload_3",
    0x2E: "iaload", 0x2F: "laload", 0x30: "faload", 0x31: "daload",
    0x32: "aaload", 0x33: "baload", 0x34: "caload", 0x35: "saload",
    0x36: "istore", 0x37: "lstore", 0x38: "fstore", 0x39: "dstore", 0x3A: "astore",
    0x3B: "istore_0", 0x3C: "istore_1", 0x3D: "istore_2", 0x3E: "istore_3",
    0x3F: "lstore_0", 0x40: "lstore_1", 0x41: "lstore_2", 0x42: "lstore_3",
    0x43: "fstore_0", 0x44: "fstore_1", 0x45: "fstore_2", 0x46: "fstore_3",
    0x47: "dstore_0", 0x48: "dstore_1", 0x49: "dstore_2", 0x4A: "dstore_3",
    0x4B: "astore_0", 0x4C: "astore_1", 0x4D: "astore_2", 0x4E: "astore_3",
    0x4F: "iastore", 0x50: "lastore", 0x51: "fastore", 0x52: "dastore",
    0x53: "aastore", 0x54: "bastore", 0x55: "castore", 0x56: "sastore",
    0x57: "pop", 0x58: "pop2", 0x59: "dup", 0x5A: "dup_x1", 0x5B: "dup_x2",
    0x5C: "dup2", 0x5D: "dup2_x1", 0x5E: "dup2_x2", 0x5F: "swap",
    0x60: "iadd", 0x61: "ladd", 0x62: "fadd", 0x63: "dadd",
    0x64: "isub", 0x65: "lsub", 0x66: "fsub", 0x67: "dsub",
    0x68: "imul", 0x69: "lmul", 0x6A: "fmul", 0x6B: "dmul",
    0x6C: "idiv", 0x6D: "ldiv", 0x6E: "fdiv", 0x6F: "ddiv",
    0x70: "irem", 0x71: "lrem", 0x72: "frem", 0x73: "drem",
    0x74: "ineg", 0x75: "lneg", 0x76: "fneg", 0x77: "dneg",
    0x78: "ishl", 0x79: "lshl", 0x7A: "ishr", 0x7B: "lshr",
    0x7C: "iushr", 0x7D: "lushr", 0x7E: "iand", 0x7F: "land",
    0x80: "ior", 0x81: "lor", 0x82: "ixor", 0x83: "lxor", 0x84: "iinc",
    0x85: "i2l", 0x86: "i2f", 0x87: "i2d", 0x88: "l2i", 0x89: "l2f",
    0x8A: "l2d", 0x8B: "f2i", 0x8C: "f2l", 0x8D: "f2d",
    0x8E: "d2i", 0x8F: "d2l", 0x90: "d2f",
    0x91: "i2b", 0x92: "i2c", 0x93: "i2s",
    0x94: "lcmp", 0x95: "fcmpl", 0x96: "fcmpg", 0x97: "dcmpl", 0x98: "dcmpg",
    0x99: "ifeq", 0x9A: "ifne", 0x9B: "iflt", 0x9C: "ifge", 0x9D: "ifgt", 0x9E: "ifle",
    0x9F: "if_icmpeq", 0xA0: "if_icmpne", 0xA1: "if_icmplt", 0xA2: "if_icmpge",
    0xA3: "if_icmpgt", 0xA4: "if_icmple", 0xA5: "if_acmpeq", 0xA6: "if_acmpne",
    0xA7: "goto", 0xA8: "jsr", 0xA9: "ret", 0xAA: "tableswitch", 0xAB: "lookupswitch",
    0xAC: "ireturn", 0xAD: "lreturn", 0xAE: "freturn", 0xAF: "dreturn",
    0xB0: "areturn", 0xB1: "return",
    0xB2: "getstatic", 0xB3: "putstatic", 0xB4: "getfield", 0xB5: "putfield",
    0xB6: "invokevirtual", 0xB7: "invokespecial", 0xB8: "invokestatic",
    0xB9: "invokeinterface", 0xBA: "invokedynamic",
    0xBB: "new", 0xBC: "newarray", 0xBD: "anewarray", 0xBE: "arraylength",
    0xBF: "athrow", 0xC0: "checkcast", 0xC1: "instanceof",
    0xC2: "monitorenter", 0xC3: "monitorexit", 0xC4: "wide",
    0xC5: "multianewarray", 0xC6: "ifnull", 0xC7: "ifnonnull",
    0xC8: "goto_w", 0xC9: "jsr_w",
}
for _op, _name in _OPCODE_NAME_MAP.items():
    OPCODE_NAMES[_op] = _name

OPCODE_LENGTHS: List[int] = [1] * 256
for _op in (0x10, 0x12, 0xA9, 0xBC):
    OPCODE_LENGTHS[_op] = 2
for _op in (0x11, 0x13, 0x14, 0x84):
    OPCODE_LENGTHS[_op] = 3
for _op in list(range(0x15, 0x1A)) + list(range(0x36, 0x3B)):
    OPCODE_LENGTHS[_op] = 2
for _op in list(range(0x99, 0xA9)) + list(range(0xB2, 0xB9)) + [0xBB, 0xBD, 0xC0, 0xC1, 0xC6, 0xC7]:
    OPCODE_LENGTHS[_op] = 3
OPCODE_LENGTHS[0xB9] = 5  # invokeinterface: index(2) + count(1) + zero(1)
OPCODE_LENGTHS[0xC5] = 4
OPCODE_LENGTHS[0xBA] = 5
OPCODE_LENGTHS[0xC8] = 5
OPCODE_LENGTHS[0xC9] = 5


# -----------------------------------------------------------------------------
# Descriptors & Access Flags
# -----------------------------------------------------------------------------

PRIMITIVE_TYPES = {
    "V": "void", "Z": "boolean", "B": "byte", "C": "char",
    "S": "short", "I": "int", "J": "long", "F": "float", "D": "double",
}


def _read_descriptor_type(desc: str, pos: int, simple: bool) -> Tuple[str, int]:
    dims = ""
    while pos < len(desc) and desc[pos] == "[":
        dims += "[]"
        pos += 1
    if pos >= len(desc):
        return "?", pos
    ch = desc[pos]
    if ch in PRIMITIVE_TYPES:
        return PRIMITIVE_TYPES[ch] + dims, pos + 1
    if ch == "L":
        end = desc.find(";", pos)
        if end == -1:
            return "?", len(desc)
        internal = desc[pos + 1:end]
        name = internal.split("/")[-1] if simple else internal.replace("/", ".")
        return name + dims, end + 1
    return "?", pos + 1


def describe_method_descriptor(desc: str, simple: bool = True) -> Tuple[List[str], str]:
    """Returns (parameter type names, return type name) for a method descriptor."""
    if not desc.startswith("("):
        return [], "?"
    pos = 1
    params: List[str] = []
    while pos < len(desc) and desc[pos] != ")":
        t, pos = _read_descriptor_type(desc, pos, simple)
        params.append(t)
    pos += 1
    ret, _ = _read_descriptor_type(desc, pos, simple)
    return params, ret


def format_method_signature(name: str, descriptor: str, simple: bool = True) -> str:
    params, ret = describe_method_descriptor(descriptor, simple=simple)
    return f"{name}({', '.join(params)}): {ret}"


def format_field_signature(name: str, descriptor: str, simple: bool = True) -> str:
    t, _ = _read_descriptor_type(descriptor, 0, simple)
    return f"{name}: {t}"


def method_parameter_descriptor(descriptor: str) -> str:
    """Returns '(params)' portion of a method descriptor, ignoring return type."""
    idx = descriptor.find(")")
    return descriptor[:idx + 1] if idx != -1 else descriptor


def access_flags_to_string(access: int) -> str:
    names = [name for name, bit in API_TRACKED_FLAGS if access & bit]
    if access & ACC_NATIVE:
        names.append("native")
    if access & ACC_SYNCHRONIZED:
        names.append("synchronized")
    if access & ACC_VARARGS:
        names.append("varargs")
    if access & ACC_ANNOTATION:
        names.append("annotation")
    return " ".join(names) if names else "package-private"


def changed_access_flags(old_access: int, new_access: int) -> List[str]:
    changes: List[str] = []
    for name, bit in API_TRACKED_FLAGS:
        old_has = bool(old_access & bit)
        new_has = bool(new_access & bit)
        if old_has != new_has:
            changes.append(f"{'+' if new_has else '-'}{name}")
    return changes


# -----------------------------------------------------------------------------
# Class-File Data Model & Parser
# -----------------------------------------------------------------------------

@dataclass
class MemberRef:
    owner: str
    name: str
    descriptor: str
    kind: str  # "method" or "field"
    is_interface: bool = False

    def target(self) -> str:
        if self.kind == "field":
            return f"L{self.owner};{self.name}:{self.descriptor}"
        return f"L{self.owner};{self.name}{self.descriptor}"


@dataclass
class MemberInfo:
    name: str
    descriptor: str
    access: int
    is_method: bool
    code: bytes = b""
    max_stack: int = 0
    max_locals: int = 0
    line_numbers: List[Tuple[int, int]] = field(default_factory=list)

    def signature(self, simple: bool = True) -> str:
        if self.is_method:
            return format_method_signature(self.name, self.descriptor, simple=simple)
        return format_field_signature(self.name, self.descriptor, simple=simple)

    def flags_string(self) -> str:
        return access_flags_to_string(self.access)

    def is_public_or_protected(self) -> bool:
        return bool(self.access & (ACC_PUBLIC | ACC_PROTECTED))

    def is_synthetic(self) -> bool:
        return bool(self.access & ACC_SYNTHETIC) or self.is_bridge()

    def is_bridge(self) -> bool:
        return bool(self.access & ACC_BRIDGE)

    def line_for_offset(self, offset: int) -> Optional[int]:
        if not self.line_numbers:
            return None
        pcs = [entry[0] for entry in self.line_numbers]
        idx = bisect.bisect_right(pcs, offset) - 1
        if idx < 0:
            return None
        return self.line_numbers[idx][1]


@dataclass
class Instruction:
    offset: int
    opcode: int
    mnemonic: str
    cp_index: Optional[int] = None
    member_ref: Optional[MemberRef] = None
    class_ref: Optional[str] = None
    target_offset: Optional[int] = None
    line: Optional[int] = None
    operands: bytes = b""

    def to_dict(self) -> Dict[str, Any]:
        data: Dict[str, Any] = {
            "offset": self.offset,
            "opcode": self.opcode,
            "instruction": self.mnemonic,
        }
        if self.line is not None:
            data["line"] = self.line
        if self.member_ref is not None:
            data["owner"] = self.member_ref.owner
            data["name"] = self.member_ref.name
            data["desc"] = self.member_ref.descriptor
            data["target"] = self.member_ref.target()
        elif self.class_ref is not None:
            data["class"] = self.class_ref
        if self.target_offset is not None:
            data["branch_target"] = self.target_offset
        return data


@dataclass
class ClassFile:
    name: str  # internal name, e.g. net/minecraft/world/entity/LivingEntity
    access: int
    super_name: Optional[str]
    interfaces: List[str]
    methods: List[MemberInfo]
    fields: List[MemberInfo]
    cp: List[Any]
    bootstrap_methods: List[Tuple[int, List[int]]] = field(default_factory=list)
    member_refs_by_cp: Dict[int, MemberRef] = field(default_factory=dict)

    def dotted_name(self) -> str:
        return self.name.replace("/", ".")

    def simple_name(self) -> str:
        return self.name.split("/")[-1]

    def cp_utf8(self, idx: int) -> Optional[str]:
        if 0 < idx < len(self.cp):
            entry = self.cp[idx]
            if entry and entry[0] == "utf8":
                return entry[1]
            if entry and entry[0] == "string":
                return self.cp_utf8(entry[1])
        return None

    def cp_class_name(self, idx: int) -> Optional[str]:
        if 0 < idx < len(self.cp):
            entry = self.cp[idx]
            if entry and entry[0] == "class":
                return self.cp_utf8(entry[1])
        return None

    def cp_member_ref(self, idx: int) -> Optional[MemberRef]:
        return self.member_refs_by_cp.get(idx)

    def find_methods(
        self,
        name: Optional[str] = None,
        descriptor: Optional[str] = None,
        include_constructor: bool = True,
    ) -> List[MemberInfo]:
        results: List[MemberInfo] = []
        for method in self.methods:
            if name == "<init>" and method.name != "<init>":
                continue
            if name and name != "<init>" and method.name != name:
                continue
            if not include_constructor and method.name == "<init>":
                continue
            if descriptor and method.descriptor != descriptor:
                continue
            results.append(method)
        return results

    def find_fields(self, name: Optional[str] = None, descriptor: Optional[str] = None) -> List[MemberInfo]:
        results: List[MemberInfo] = []
        for fld in self.fields:
            if name and fld.name != name:
                continue
            if descriptor and fld.descriptor != descriptor:
                continue
            results.append(fld)
        return results


@dataclass
class ClassHeader:
    name: str
    access: int
    super_name: Optional[str]
    interfaces: List[str]


class _Reader:
    def __init__(self, data: bytes):
        self.data = data
        self.pos = 0

    def u1(self) -> int:
        value = self.data[self.pos]
        self.pos += 1
        return value

    def u2(self) -> int:
        value = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        return value

    def u4(self) -> int:
        value = struct.unpack_from(">I", self.data, self.pos)[0]
        self.pos += 4
        return value

    def take(self, size: int) -> bytes:
        value = self.data[self.pos:self.pos + size]
        self.pos += size
        return value

    def skip(self, size: int) -> None:
        self.pos += size


def _parse_constant_pool(reader: _Reader) -> List[Any]:
    cp_count = reader.u2()
    cp: List[Any] = [None] * cp_count
    i = 1
    while i < cp_count:
        tag = reader.u1()
        if tag == 1:
            length = reader.u2()
            raw = reader.take(length)
            cp[i] = ("utf8", raw.decode("utf-8", errors="replace"))
        elif tag == 3:
            cp[i] = ("int", reader.u4())
        elif tag == 4:
            cp[i] = ("float", reader.u4())
        elif tag == 5:
            cp[i] = ("long", reader.take(8))
            i += 1
        elif tag == 6:
            cp[i] = ("double", reader.take(8))
            i += 1
        elif tag == 7:
            cp[i] = ("class", reader.u2())
        elif tag == 8:
            cp[i] = ("string", reader.u2())
        elif tag == 9:
            cp[i] = ("fieldref", reader.u2(), reader.u2())
        elif tag == 10:
            cp[i] = ("methodref", reader.u2(), reader.u2())
        elif tag == 11:
            cp[i] = ("interfacemethodref", reader.u2(), reader.u2())
        elif tag == 12:
            cp[i] = ("nat", reader.u2(), reader.u2())
        elif tag == 15:
            cp[i] = ("methodhandle", reader.u1(), reader.u2())
        elif tag == 16:
            cp[i] = ("methodtype", reader.u2())
        elif tag == 17:
            cp[i] = ("dynamic", reader.u2(), reader.u2())
        elif tag == 18:
            cp[i] = ("invokedynamic", reader.u2(), reader.u2())
        elif tag in (19, 20):
            cp[i] = ("module_or_package", reader.u2())
        else:
            raise ClassFormatError(f"Unknown constant pool tag {tag} at index {i}")
        i += 1
    return cp


def _cp_utf8(cp: Sequence[Any], idx: int) -> Optional[str]:
    if 0 < idx < len(cp) and cp[idx] and cp[idx][0] == "utf8":
        return cp[idx][1]
    return None


def _resolve_member_refs(cp: Sequence[Any]) -> Dict[int, MemberRef]:
    refs: Dict[int, MemberRef] = {}
    for idx, entry in enumerate(cp):
        if not entry or entry[0] not in ("fieldref", "methodref", "interfacemethodref"):
            continue
        class_idx, nat_idx = entry[1], entry[2]
        owner = None
        if 0 < class_idx < len(cp) and cp[class_idx] and cp[class_idx][0] == "class":
            owner = _cp_utf8(cp, cp[class_idx][1])
        if owner is None or not (0 < nat_idx < len(cp)) or not cp[nat_idx] or cp[nat_idx][0] != "nat":
            continue
        nat = cp[nat_idx]
        name = _cp_utf8(cp, nat[1])
        desc = _cp_utf8(cp, nat[2])
        if name is None or desc is None:
            continue
        kind = "field" if entry[0] == "fieldref" else "method"
        refs[idx] = MemberRef(owner=owner, name=name, descriptor=desc, kind=kind, is_interface=entry[0] == "interfacemethodref")
    return refs


def _parse_attributes(reader: _Reader, cp: Sequence[Any]) -> Dict[str, bytes]:
    attrs: Dict[str, bytes] = {}
    count = reader.u2()
    for _ in range(count):
        name_idx = reader.u2()
        length = reader.u4()
        name = _cp_utf8(cp, name_idx)
        info = reader.take(length)
        if name:
            attrs[name] = info
    return attrs


def _parse_code_attribute(info: bytes, cp: Sequence[Any]) -> Tuple[int, int, bytes, List[Tuple[int, int]]]:
    r = _Reader(info)
    max_stack = r.u2()
    max_locals = r.u2()
    code_length = r.u4()
    code = r.take(code_length)
    exception_table_length = r.u2()
    r.skip(exception_table_length * 8)
    nested = _parse_attributes(r, cp)
    line_numbers: List[Tuple[int, int]] = []
    line_info = nested.get("LineNumberTable")
    if line_info:
        lr = _Reader(line_info)
        count = lr.u2()
        for _ in range(count):
            start_pc = lr.u2()
            line_number = lr.u2()
            line_numbers.append((start_pc, line_number))
        line_numbers.sort()
    return max_stack, max_locals, code, line_numbers


def _parse_members(reader: _Reader, cp: Sequence[Any], is_method: bool) -> List[MemberInfo]:
    count = reader.u2()
    members: List[MemberInfo] = []
    for _ in range(count):
        access = reader.u2()
        name_idx = reader.u2()
        desc_idx = reader.u2()
        name = _cp_utf8(cp, name_idx) or "?"
        descriptor = _cp_utf8(cp, desc_idx) or "?"
        attrs = _parse_attributes(reader, cp)
        code = b""
        max_stack = 0
        max_locals = 0
        line_numbers: List[Tuple[int, int]] = []
        if is_method and "Code" in attrs:
            max_stack, max_locals, code, line_numbers = _parse_code_attribute(attrs["Code"], cp)
        members.append(MemberInfo(
            name=name,
            descriptor=descriptor,
            access=access,
            is_method=is_method,
            code=code,
            max_stack=max_stack,
            max_locals=max_locals,
            line_numbers=line_numbers,
        ))
    return members


def _parse_bootstrap_methods(info: bytes) -> List[Tuple[int, List[int]]]:
    r = _Reader(info)
    count = r.u2()
    methods: List[Tuple[int, List[int]]] = []
    for _ in range(count):
        method_ref = r.u2()
        num_args = r.u2()
        args = [r.u2() for _ in range(num_args)]
        methods.append((method_ref, args))
    return methods


def parse_class_bytes(raw: bytes) -> ClassFile:
    try:
        r = _Reader(raw)
        magic = r.u4()
        if magic != 0xCAFEBABE:
            raise ClassFormatError("Invalid class magic")
        r.u2()  # minor
        r.u2()  # major
        cp = _parse_constant_pool(r)
        access = r.u2()
        this_idx = r.u2()
        super_idx = r.u2()
        name = _cp_utf8(cp, cp[this_idx][1]) if 0 < this_idx < len(cp) and cp[this_idx] and cp[this_idx][0] == "class" else None
        if not name:
            raise ClassFormatError("Missing this_class name")
        super_name = None
        if super_idx and 0 < super_idx < len(cp) and cp[super_idx] and cp[super_idx][0] == "class":
            super_name = _cp_utf8(cp, cp[super_idx][1])
        interface_count = r.u2()
        interfaces: List[str] = []
        for _ in range(interface_count):
            iface_idx = r.u2()
            if 0 < iface_idx < len(cp) and cp[iface_idx] and cp[iface_idx][0] == "class":
                iface_name = _cp_utf8(cp, cp[iface_idx][1])
                if iface_name:
                    interfaces.append(iface_name)
        fields = _parse_members(r, cp, is_method=False)
        methods = _parse_members(r, cp, is_method=True)
        class_attrs = _parse_attributes(r, cp)
        bootstrap_methods = _parse_bootstrap_methods(class_attrs["BootstrapMethods"]) if "BootstrapMethods" in class_attrs else []
        return ClassFile(
            name=name,
            access=access,
            super_name=super_name,
            interfaces=interfaces,
            methods=methods,
            fields=fields,
            cp=cp,
            bootstrap_methods=bootstrap_methods,
            member_refs_by_cp=_resolve_member_refs(cp),
        )
    except (IndexError, struct.error, UnicodeError) as exc:
        raise ClassFormatError(f"Truncated or malformed class file: {exc}") from exc


def parse_class_header(raw: bytes) -> ClassHeader:
    """Parses only the class header (name, access, super, interfaces)."""
    try:
        r = _Reader(raw)
        magic = r.u4()
        if magic != 0xCAFEBABE:
            raise ClassFormatError("Invalid class magic")
        r.u2()
        r.u2()
        cp = _parse_constant_pool(r)
        access = r.u2()
        this_idx = r.u2()
        super_idx = r.u2()
        name = _cp_utf8(cp, cp[this_idx][1]) if 0 < this_idx < len(cp) and cp[this_idx] and cp[this_idx][0] == "class" else None
        if not name:
            raise ClassFormatError("Missing this_class name")
        super_name = None
        if super_idx and 0 < super_idx < len(cp) and cp[super_idx] and cp[super_idx][0] == "class":
            super_name = _cp_utf8(cp, cp[super_idx][1])
        interface_count = r.u2()
        interfaces: List[str] = []
        for _ in range(interface_count):
            iface_idx = r.u2()
            if 0 < iface_idx < len(cp) and cp[iface_idx] and cp[iface_idx][0] == "class":
                iface_name = _cp_utf8(cp, cp[iface_idx][1])
                if iface_name:
                    interfaces.append(iface_name)
        return ClassHeader(name=name, access=access, super_name=super_name, interfaces=interfaces)
    except (IndexError, struct.error, UnicodeError) as exc:
        raise ClassFormatError(f"Truncated or malformed class file: {exc}") from exc


# -----------------------------------------------------------------------------
# Bytecode Decoding
# -----------------------------------------------------------------------------

def _u2_at(code: bytes, pos: int) -> int:
    return struct.unpack_from(">H", code, pos)[0]


def _s2_at(code: bytes, pos: int) -> int:
    return struct.unpack_from(">h", code, pos)[0]


def _s4_at(code: bytes, pos: int) -> int:
    return struct.unpack_from(">i", code, pos)[0]


def decode_method_instructions(cls: ClassFile, method: MemberInfo) -> List[Instruction]:
    code = method.code
    if not code:
        return []
    instructions: List[Instruction] = []
    pc = 0
    length_code = len(code)
    while pc < length_code:
        op = code[pc]
        mnemonic = OPCODE_NAMES[op] if op < len(OPCODE_NAMES) else f"op_{op:02x}"
        cp_index: Optional[int] = None
        member_ref: Optional[MemberRef] = None
        class_ref: Optional[str] = None
        target_offset: Optional[int] = None

        if op == 0xAA:  # tableswitch
            pad = (4 - ((pc + 1) % 4)) % 4
            base = pc + 1 + pad
            default_off = _s4_at(code, base)
            low = _s4_at(code, base + 4)
            high = _s4_at(code, base + 8)
            size = 1 + pad + 12 + 4 * max(0, high - low + 1)
            target_offset = pc + default_off
        elif op == 0xAB:  # lookupswitch
            pad = (4 - ((pc + 1) % 4)) % 4
            base = pc + 1 + pad
            default_off = _s4_at(code, base)
            npairs = _s4_at(code, base + 4)
            size = 1 + pad + 8 + 8 * max(0, npairs)
            target_offset = pc + default_off
        elif op == 0xC4:  # wide
            inner_op = code[pc + 1] if pc + 1 < length_code else 0
            size = 6 if inner_op == 0x84 else 4
        else:
            size = OPCODE_LENGTHS[op] if op < len(OPCODE_LENGTHS) else 1

        if pc + size > length_code:
            break

        if op in INVOKE_OPCODES or op in FIELD_OPCODES:
            cp_index = _u2_at(code, pc + 1)
            member_ref = cls.cp_member_ref(cp_index)
        elif op == 0xBA:
            cp_index = _u2_at(code, pc + 1)
        elif op in (0x12, 0x13):
            cp_index = code[pc + 1] if op == 0x12 and pc + 1 < length_code else _u2_at(code, pc + 1)
            if 0 < cp_index < len(cls.cp):
                entry = cls.cp[cp_index]
                if entry and entry[0] == "class":
                    class_ref = cls.cp_utf8(entry[1])
        elif op in (0xBB, 0xBD, 0xC0, 0xC1, 0xC5):
            cp_index = _u2_at(code, pc + 1)
            class_ref = cls.cp_class_name(cp_index)
        elif op in BRANCH16_OPCODES:
            target_offset = pc + _s2_at(code, pc + 1)
        elif op in (0xC8, 0xC9):
            target_offset = pc + _s4_at(code, pc + 1)

        instructions.append(Instruction(
            offset=pc,
            opcode=op,
            mnemonic=mnemonic,
            cp_index=cp_index,
            member_ref=member_ref,
            class_ref=class_ref,
            target_offset=target_offset,
            line=method.line_for_offset(pc),
            operands=code[pc + 1:pc + size],
        ))
        pc += size
    return instructions


# -----------------------------------------------------------------------------
# Jar / Class Loading
# -----------------------------------------------------------------------------

def _iter_class_entries_in_jar(jar_path: Path) -> Iterable[Tuple[str, bytes]]:
    try:
        with zipfile.ZipFile(jar_path, "r") as z:
            for entry in z.namelist():
                if not entry.endswith(".class") or entry.startswith("META-INF/versions/"):
                    continue
                if entry.endswith("module-info.class") or entry.endswith("package-info.class"):
                    continue
                try:
                    yield entry, z.read(entry)
                except (KeyError, OSError):
                    continue
    except (zipfile.BadZipFile, OSError):
        return


def class_entry_name(internal_name: str) -> str:
    return internal_name.replace(".", "/") + ".class"


class ClassCache:
    """Small in-process cache for parsed classes keyed by (jar, entry)."""

    def __init__(self, max_entries: int = 4096):
        self.max_entries = max_entries
        self._cache: Dict[Tuple[str, str], ClassFile] = {}

    def get(self, jar_path: Path, entry: str, raw: Optional[bytes] = None) -> Optional[ClassFile]:
        key = (str(jar_path), entry)
        cached = self._cache.get(key)
        if cached is not None:
            return cached
        if raw is None:
            try:
                with zipfile.ZipFile(jar_path, "r") as z:
                    raw = z.read(entry)
            except (zipfile.BadZipFile, KeyError, OSError):
                return None
        try:
            cls = parse_class_bytes(raw)
        except ClassFormatError:
            return None
        if len(self._cache) >= self.max_entries:
            self._cache.clear()
        self._cache[key] = cls
        return cls


def find_class_in_jars(jars: Sequence[Path], internal_name: str) -> Optional[Tuple[Path, str]]:
    entry = class_entry_name(internal_name)
    for jar in jars:
        if not jar.is_file():
            continue
        try:
            with zipfile.ZipFile(jar, "r") as z:
                if entry in z.namelist():
                    return jar, entry
        except (zipfile.BadZipFile, OSError):
            continue
    return None


def load_class_from_jars(
    jars: Sequence[Path],
    internal_name: str,
    cache: Optional[ClassCache] = None,
) -> Optional[ClassFile]:
    found = find_class_in_jars(jars, internal_name)
    if not found:
        return None
    jar, entry = found
    if cache is not None:
        return cache.get(jar, entry)
    raw = None
    try:
        with zipfile.ZipFile(jar, "r") as z:
            raw = z.read(entry)
    except (zipfile.BadZipFile, KeyError, OSError):
        return None
    try:
        return parse_class_bytes(raw)
    except ClassFormatError:
        return None


# -----------------------------------------------------------------------------
# Callers / Callees
# -----------------------------------------------------------------------------

def scan_callers(
    jars: Sequence[Path],
    target_owner_internal: str,
    target_methods: Sequence[Tuple[str, str]],
    target_fields: Sequence[Tuple[str, str]] = (),
    limit: int = 200,
    class_cache: Optional[ClassCache] = None,
) -> Dict[str, Any]:
    """Scans compiled jars for exact bytecode references to the given members.

    target_methods / target_fields are (name, descriptor) pairs owned by target_owner_internal.
    """
    method_set = set(target_methods)
    field_set = set(target_fields)
    owner_bytes = target_owner_internal.encode("utf-8")
    all_names = {name for name, _ in method_set} | {name for name, _ in field_set}
    name_bytes = [name.encode("utf-8") for name in all_names]
    hits: List[Dict[str, Any]] = []
    scanned_jars = 0
    scanned_classes = 0

    if not method_set and not field_set:
        return {"callers": [], "total": 0, "truncated": False, "scanned_classes": 0, "scanned_jars": 0}

    for jar in jars:
        if not jar.is_file():
            continue
        scanned_jars += 1
        for entry, raw in _iter_class_entries_in_jar(jar):
            scanned_classes += 1
            if owner_bytes not in raw:
                continue
            if name_bytes and not any(nb in raw for nb in name_bytes):
                continue
            if class_cache is not None:
                cls = class_cache.get(jar, entry, raw=raw)
            else:
                try:
                    cls = parse_class_bytes(raw)
                except ClassFormatError:
                    continue
            if cls is None:
                continue

            # Identify matching constant-pool indices and build fast code-byte patterns.
            invoke_indices: Set[int] = set()
            field_indices: Set[int] = set()
            for cp_idx, ref in cls.member_refs_by_cp.items():
                if ref.owner != target_owner_internal:
                    continue
                if ref.kind == "method" and (ref.name, ref.descriptor) in method_set:
                    invoke_indices.add(cp_idx)
                elif ref.kind == "field" and (ref.name, ref.descriptor) in field_set:
                    field_indices.add(cp_idx)
            if not invoke_indices and not field_indices:
                continue

            patterns: List[Tuple[bytes, str]] = []
            for idx in invoke_indices:
                idx_bytes = idx.to_bytes(2, "big")
                for op in INVOKE_OPCODES:
                    patterns.append((bytes([op]) + idx_bytes, "method"))
            for idx in field_indices:
                idx_bytes = idx.to_bytes(2, "big")
                for op in FIELD_OPCODES:
                    patterns.append((bytes([op]) + idx_bytes, "field"))

            for method in cls.methods:
                if not method.code:
                    continue
                code = method.code
                if not any(pat in code for pat, _ in patterns):
                    continue
                for instr in decode_method_instructions(cls, method):
                    ref = instr.member_ref
                    if ref is None or ref.owner != target_owner_internal:
                        continue
                    if ref.kind == "method" and (ref.name, ref.descriptor) in method_set:
                        hits.append({
                            "class": cls.dotted_name(),
                            "method": method.name,
                            "method_descriptor": method.descriptor,
                            "method_signature": method.signature(),
                            "line": instr.line,
                            "offset": instr.offset,
                            "instruction": instr.mnemonic,
                            "target": ref.target(),
                            "owner": ref.owner,
                            "name": ref.name,
                            "desc": ref.descriptor,
                            "kind": "method",
                        })
                    elif ref.kind == "field" and (ref.name, ref.descriptor) in field_set:
                        hits.append({
                            "class": cls.dotted_name(),
                            "method": method.name,
                            "method_descriptor": method.descriptor,
                            "method_signature": method.signature(),
                            "line": instr.line,
                            "offset": instr.offset,
                            "instruction": instr.mnemonic,
                            "target": ref.target(),
                            "owner": ref.owner,
                            "name": ref.name,
                            "desc": ref.descriptor,
                            "kind": "field",
                        })

    hits.sort(key=lambda h: (h["class"], h["method"], h["method_descriptor"], h["offset"]))
    total = len(hits)
    truncated = total > limit
    if truncated:
        hits = hits[:limit]
    return {
        "callers": hits,
        "total": total,
        "truncated": truncated,
        "scanned_classes": scanned_classes,
        "scanned_jars": scanned_jars,
    }


def collect_callees(cls: ClassFile, methods: Sequence[MemberInfo], limit: Optional[int] = None) -> List[Dict[str, Any]]:
    results: List[Dict[str, Any]] = []
    for method in methods:
        for instr in decode_method_instructions(cls, method):
            ref = instr.member_ref
            if ref is None:
                continue
            entry_type = "INVOKE" if ref.kind == "method" else "FIELD"
            results.append({
                "method": method.name,
                "method_descriptor": method.descriptor,
                "method_signature": method.signature(),
                "type": entry_type,
                "offset": instr.offset,
                "line": instr.line,
                "instruction": instr.mnemonic,
                "owner": ref.owner,
                "name": ref.name,
                "desc": ref.descriptor,
                "target": ref.target(),
            })
            if limit is not None and len(results) >= limit:
                return results
    return results


def collect_mixin_points(cls: ClassFile, methods: Sequence[MemberInfo]) -> List[Dict[str, Any]]:
    """Collects Mixin injection points with ordinal bookkeeping per target and per type."""
    points: List[Dict[str, Any]] = []
    for method in methods:
        instructions = decode_method_instructions(cls, method)
        target_counters: Dict[Tuple[str, str], int] = defaultdict(int)
        type_counters: Dict[str, int] = defaultdict(int)

        for idx, instr in enumerate(instructions):
            point_type: Optional[str] = None
            owner: Optional[str] = None
            name: Optional[str] = None
            desc: Optional[str] = None
            target: Optional[str] = None
            owner_descriptor: Optional[str] = None

            if instr.opcode in INVOKE_OPCODES and instr.member_ref is not None:
                ref = instr.member_ref
                point_type = "INVOKE"
                owner = ref.owner
                owner_descriptor = f"L{owner};"
                name = ref.name
                desc = ref.descriptor
                target = ref.target()
            elif instr.opcode in FIELD_OPCODES and instr.member_ref is not None:
                ref = instr.member_ref
                point_type = "FIELD"
                owner = ref.owner
                owner_descriptor = f"L{owner};"
                name = ref.name
                desc = ref.descriptor
                target = ref.target()
            elif instr.opcode == 0xBB and instr.class_ref is not None:
                point_type = "NEW"
                owner = instr.class_ref
                owner_descriptor = f"L{owner};"
                ctor_desc = None
                for ahead in instructions[idx + 1:idx + 12]:
                    if ahead.opcode == 0xB7 and ahead.member_ref is not None and ahead.member_ref.name == "<init>":
                        if ahead.member_ref.owner == owner:
                            ctor_desc = ahead.member_ref.descriptor
                            break
                if ctor_desc:
                    name = "<init>"
                    desc = ctor_desc
                    target = f"L{owner};<init>{ctor_desc}"
                else:
                    target = f"L{owner};"
            elif instr.opcode in RETURN_OPCODES:
                point_type = "RETURN"
                target = "RETURN"

            if point_type is None or target is None:
                continue

            target_key = (point_type, target)
            target_ordinal = target_counters[target_key]
            target_counters[target_key] += 1
            type_ordinal = type_counters[point_type]
            type_counters[point_type] += 1

            entry: Dict[str, Any] = {
                "method": method.name,
                "method_descriptor": method.descriptor,
                "method_signature": method.signature(),
                "type": point_type,
                "ordinal": target_ordinal,
                "type_ordinal": type_ordinal,
                "offset": instr.offset,
                "line": instr.line,
                "instruction": instr.mnemonic,
                "target": target,
            }
            if owner is not None:
                entry["owner"] = owner
                entry["owner_descriptor"] = owner_descriptor
            if name is not None:
                entry["name"] = name
            if desc is not None:
                entry["desc"] = desc
            points.append(entry)
    return points


# -----------------------------------------------------------------------------
# Hierarchy & Overrides
# -----------------------------------------------------------------------------

def build_hierarchy(jars: Sequence[Path]) -> Dict[str, Dict[str, Any]]:
    hierarchy: Dict[str, Dict[str, Any]] = {}
    for jar in jars:
        if not jar.is_file():
            continue
        for entry, raw in _iter_class_entries_in_jar(jar):
            try:
                header = parse_class_header(raw)
            except ClassFormatError:
                continue
            hierarchy[header.name] = {
                "access": header.access,
                "super": header.super_name,
                "interfaces": header.interfaces,
                "jar": str(jar),
                "entry": entry,
            }
    return hierarchy


def find_overrides(
    jars: Sequence[Path],
    target_owner_internal: str,
    target_methods: Sequence[Tuple[str, str]],
    hierarchy: Optional[Dict[str, Dict[str, Any]]] = None,
    class_cache: Optional[ClassCache] = None,
    limit: int = 200,
) -> Dict[str, Any]:
    """Finds descendant classes that declare an override for any target (name, descriptor)."""
    if hierarchy is None:
        hierarchy = build_hierarchy(jars)
    children: Dict[str, List[str]] = defaultdict(list)
    for name, info in hierarchy.items():
        sup = info.get("super")
        if sup:
            children[sup].append(name)
        for iface in info.get("interfaces", []):
            children[iface].append(name)

    descendants: List[str] = []
    seen: Set[str] = {target_owner_internal}
    queue = [target_owner_internal]
    while queue:
        current = queue.pop(0)
        for child in children.get(current, []):
            if child in seen:
                continue
            seen.add(child)
            descendants.append(child)
            queue.append(child)

    targets_by_params: Dict[Tuple[str, str], List[Tuple[str, str]]] = defaultdict(list)
    for name, desc in target_methods:
        targets_by_params[(name, method_parameter_descriptor(desc))].append((name, desc))

    # Group descendant loads by jar so each archive is opened once.
    by_jar: Dict[str, List[Tuple[str, str]]] = defaultdict(list)
    for desc_class in sorted(descendants):
        info = hierarchy.get(desc_class)
        if info and info.get("jar") and info.get("entry"):
            by_jar[info["jar"]].append((desc_class, info["entry"]))

    loaded: Dict[str, ClassFile] = {}
    for jar_str, items in by_jar.items():
        jar_path = Path(jar_str)
        try:
            with zipfile.ZipFile(jar_path, "r") as z:
                for desc_class, entry in items:
                    try:
                        raw = z.read(entry)
                    except (KeyError, OSError):
                        continue
                    if class_cache is not None:
                        cls = class_cache.get(jar_path, entry, raw=raw)
                    else:
                        try:
                            cls = parse_class_bytes(raw)
                        except ClassFormatError:
                            continue
                    if cls is not None:
                        loaded[desc_class] = cls
        except (zipfile.BadZipFile, OSError):
            continue

    results: List[Dict[str, Any]] = []
    total_matches = 0
    for desc_class in sorted(descendants):
        cls = loaded.get(desc_class)
        if cls is None:
            continue
        for method in cls.methods:
            if method.name.startswith("<") or method.access & (ACC_STATIC | ACC_PRIVATE):
                continue
            key = (method.name, method_parameter_descriptor(method.descriptor))
            if key not in targets_by_params:
                continue
            for target_name, target_desc in targets_by_params[key]:
                total_matches += 1
                if len(results) >= limit:
                    continue
                results.append({
                    "class": cls.dotted_name(),
                    "method": method.name,
                    "descriptor": method.descriptor,
                    "signature": method.signature(),
                    "access": access_flags_to_string(method.access),
                    "is_abstract": bool(method.access & ACC_ABSTRACT),
                    "target": f"L{target_owner_internal};{target_name}{target_desc}",
                    "target_method": target_name,
                    "target_descriptor": target_desc,
                })
    results.sort(key=lambda r: (r["class"], r["method"], r["descriptor"]))
    return {
        "overrides": results,
        "total": total_matches,
        "truncated": total_matches > len(results),
        "descendants_scanned": len(descendants),
    }


# -----------------------------------------------------------------------------
# API Extraction & Diff
# -----------------------------------------------------------------------------

def _is_visible(access: int, include_all: bool) -> bool:
    if include_all:
        return True
    if access & ACC_SYNTHETIC:
        return False
    return bool(access & (ACC_PUBLIC | ACC_PROTECTED))


def extract_jar_api(
    jar_path: Path,
    include_all: bool = False,
    class_filter: Optional[Any] = None,
) -> Dict[str, Dict[str, Any]]:
    """Extracts a comparable API model (classes, methods, fields, access flags) from a compiled jar."""
    api: Dict[str, Dict[str, Any]] = {}
    for entry, raw in _iter_class_entries_in_jar(jar_path):
        try:
            cls = parse_class_bytes(raw)
        except ClassFormatError:
            continue
        dotted = cls.dotted_name()
        if class_filter is not None and not class_filter.search(dotted):
            continue
        if not _is_visible(cls.access, include_all):
            continue
        methods: Dict[str, Dict[str, Any]] = {}
        for method in cls.methods:
            if method.name == "<clinit>":
                continue
            if not _is_visible(method.access, include_all):
                continue
            key = method.name + method.descriptor
            methods[key] = {
                "name": method.name,
                "descriptor": method.descriptor,
                "access": method.access,
                "flags": access_flags_to_string(method.access),
                "signature": method.signature(),
            }
        fields: Dict[str, Dict[str, Any]] = {}
        for fld in cls.fields:
            if not _is_visible(fld.access, include_all):
                continue
            key = fld.name + ":" + fld.descriptor
            fields[key] = {
                "name": fld.name,
                "descriptor": fld.descriptor,
                "access": fld.access,
                "flags": access_flags_to_string(fld.access),
                "signature": fld.signature(),
            }
        api[cls.name] = {
            "class": dotted,
            "access": cls.access,
            "flags": access_flags_to_string(cls.access),
            "super": cls.super_name,
            "interfaces": list(cls.interfaces),
            "methods": methods,
            "fields": fields,
        }
    return api


def diff_apis(old_api: Dict[str, Dict[str, Any]], new_api: Dict[str, Dict[str, Any]], limit: int = 100) -> Dict[str, Any]:
    old_names = set(old_api)
    new_names = set(new_api)
    added_classes = sorted(new_names - old_names)
    removed_classes = sorted(old_names - new_names)
    common_classes = sorted(old_names & new_names)

    summary = {
        "classes_added": len(added_classes),
        "classes_removed": len(removed_classes),
        "classes_changed": 0,
        "methods_added": 0,
        "methods_removed": 0,
        "methods_changed": 0,
        "fields_added": 0,
        "fields_removed": 0,
        "fields_changed": 0,
    }
    changes: List[Dict[str, Any]] = []

    for name in added_classes:
        new_info = new_api[name]
        summary["methods_added"] += len(new_info["methods"])
        summary["fields_added"] += len(new_info["fields"])
        changes.append({
            "class": new_info["class"],
            "change": "added",
            "methods_added": [m["name"] + m["descriptor"] for m in sorted(new_info["methods"].values(), key=lambda x: (x["name"], x["descriptor"]))],
            "fields_added": [f["name"] + ":" + f["descriptor"] for f in sorted(new_info["fields"].values(), key=lambda x: (x["name"], x["descriptor"]))],
        })

    for name in removed_classes:
        old_info = old_api[name]
        summary["methods_removed"] += len(old_info["methods"])
        summary["fields_removed"] += len(old_info["fields"])
        changes.append({
            "class": old_info["class"],
            "change": "removed",
            "methods_removed": [m["name"] + m["descriptor"] for m in sorted(old_info["methods"].values(), key=lambda x: (x["name"], x["descriptor"]))],
            "fields_removed": [f["name"] + ":" + f["descriptor"] for f in sorted(old_info["fields"].values(), key=lambda x: (x["name"], x["descriptor"]))],
        })

    for name in common_classes:
        old_info = old_api[name]
        new_info = new_api[name]
        old_methods = old_info["methods"]
        new_methods = new_info["methods"]
        added_m = sorted(set(new_methods) - set(old_methods))
        removed_m = sorted(set(old_methods) - set(new_methods))
        changed_m = []
        for key in sorted(set(old_methods) & set(new_methods)):
            old_access = old_methods[key]["access"]
            new_access = new_methods[key]["access"]
            flag_changes = changed_access_flags(old_access, new_access)
            if flag_changes:
                changed_m.append({
                    "method": key,
                    "signature": new_methods[key]["signature"],
                    "changes": flag_changes,
                    "old_flags": old_methods[key]["flags"],
                    "new_flags": new_methods[key]["flags"],
                })

        old_fields = old_info["fields"]
        new_fields = new_info["fields"]
        added_f = sorted(set(new_fields) - set(old_fields))
        removed_f = sorted(set(old_fields) - set(new_fields))
        changed_f = []
        for key in sorted(set(old_fields) & set(new_fields)):
            flag_changes = changed_access_flags(old_fields[key]["access"], new_fields[key]["access"])
            if flag_changes:
                changed_f.append({
                    "field": key,
                    "signature": new_fields[key]["signature"],
                    "changes": flag_changes,
                    "old_flags": old_fields[key]["flags"],
                    "new_flags": new_fields[key]["flags"],
                })

        class_flag_changes = changed_access_flags(old_info["access"], new_info["access"])
        super_changed = old_info["super"] != new_info["super"]
        interfaces_added = sorted(set(new_info["interfaces"]) - set(old_info["interfaces"]))
        interfaces_removed = sorted(set(old_info["interfaces"]) - set(new_info["interfaces"]))

        if added_m or removed_m or changed_m or added_f or removed_f or changed_f or class_flag_changes or super_changed or interfaces_added or interfaces_removed:
            summary["classes_changed"] += 1
            summary["methods_added"] += len(added_m)
            summary["methods_removed"] += len(removed_m)
            summary["methods_changed"] += len(changed_m)
            summary["fields_added"] += len(added_f)
            summary["fields_removed"] += len(removed_f)
            summary["fields_changed"] += len(changed_f)
            entry: Dict[str, Any] = {"class": new_info["class"], "change": "changed"}
            if class_flag_changes:
                entry["class_flags_changed"] = class_flag_changes
            if super_changed:
                entry["super_changed"] = {"old": old_info["super"], "new": new_info["super"]}
            if interfaces_added:
                entry["interfaces_added"] = interfaces_added
            if interfaces_removed:
                entry["interfaces_removed"] = interfaces_removed
            if added_m:
                entry["methods_added"] = added_m
            if removed_m:
                entry["methods_removed"] = removed_m
            if changed_m:
                entry["methods_changed"] = changed_m
            if added_f:
                entry["fields_added"] = added_f
            if removed_f:
                entry["fields_removed"] = removed_f
            if changed_f:
                entry["fields_changed"] = changed_f
            changes.append(entry)

    total_changes = len(changes)
    truncated = total_changes > limit
    if truncated:
        changes = changes[:limit]
    return {
        "summary": summary,
        "classes": changes,
        "total_class_changes": total_changes,
        "truncated": truncated,
    }
