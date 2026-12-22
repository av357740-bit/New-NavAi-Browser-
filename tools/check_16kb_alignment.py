#!/usr/bin/env python3
"""Verify 64-bit ELF shared libraries inside an APK are 16 KB page-size aligned.

Android 15/16 devices and Google Play (Feb 2027 deadline) require PT_LOAD segments
in 64-bit native libraries (arm64-v8a, x86_64) to have p_align >= 16384 (0x4000).
Zero external dependencies: parses ELF64 program headers directly with struct.
"""

import struct
import sys
import zipfile

PAGE_SIZE_16KB = 16384
PT_LOAD = 1
TARGET_ABIS = ("lib/arm64-v8a/", "lib/x86_64/")


def min_pt_load_align(elf_bytes: bytes) -> int | None:
    if len(elf_bytes) < 64 or elf_bytes[:4] != b"\x7fELF":
        return None
    ei_class = elf_bytes[4]
    ei_data = elf_bytes[5]
    if ei_class != 2:  # ELF64 only
        return None
    endian = "<" if ei_data == 1 else ">"
    e_phoff = struct.unpack_from(f"{endian}Q", elf_bytes, 32)[0]
    e_phentsize, e_phnum = struct.unpack_from(f"{endian}HH", elf_bytes, 54)
    min_align: int | None = None
    for i in range(e_phnum):
        off = e_phoff + i * e_phentsize
        if off + 56 > len(elf_bytes):
            break
        p_type = struct.unpack_from(f"{endian}I", elf_bytes, off)[0]
        if p_type != PT_LOAD:
            continue
        p_align = struct.unpack_from(f"{endian}Q", elf_bytes, off + 48)[0]
        min_align = p_align if min_align is None else min(min_align, p_align)
    return min_align


def check_apk(apk_path: str) -> int:
    checked = 0
    failures: list[tuple[str, int]] = []
    with zipfile.ZipFile(apk_path, "r") as zf:
        for name in sorted(zf.namelist()):
            if not name.endswith(".so") or not name.startswith(TARGET_ABIS):
                continue
            align = min_pt_load_align(zf.read(name))
            if align is None:
                continue
            checked += 1
            if align < PAGE_SIZE_16KB:
                failures.append((name, align))
    if failures:
        print(f"FAIL: {len(failures)}/{checked} 64-bit .so libs are NOT 16 KB aligned in {apk_path}:")
        for name, align in failures:
            print(f"  - {name}: p_align={align} (need >= {PAGE_SIZE_16KB})")
        return 1
    print(f"OK: all {checked} 64-bit .so libs are 16 KB aligned in {apk_path}.")
    return 0


def main() -> int:
    if len(sys.argv) < 2:
        print("Usage: check_16kb_alignment.py <path-to-apk> [...]", file=sys.stderr)
        return 2
    rc = 0
    for apk in sys.argv[1:]:
        rc = max(rc, check_apk(apk))
    return rc


if __name__ == "__main__":
    raise SystemExit(main())
