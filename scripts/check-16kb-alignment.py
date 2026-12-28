#!/usr/bin/env python3
"""Read the ELF program headers of every native library in an APK (or AAR) and judge Play's 16 KB rule.

Play's «App must support 16 KB memory page sizes» policy rejects an update that carries a 64-bit
shared library whose LOAD segments are not aligned to 16 KB (p_align < 0x4000). The version number of a
dependency is not the evidence; the bytes in the shipped file are.

Usage:
    python3 scripts/check-16kb-alignment.py path/to/app-debug.apk
    python3 scripts/check-16kb-alignment.py path/to/app-debug.apk --shipped-abi aarch64
    python3 scripts/check-16kb-alignment.py path/to/camera-core-1.4.2.aar

`--shipped-abi` judges only the 64-bit ABI the release build actually ships, and prints the others as
information (main, 28 Dec 2026). It exists because the debug APK carries every ABI so an x86_64 emulator can run it,
while the release ABI filter keeps x86_64 out of what is published - a gate that fails on a library nobody will
receive fails forever for a reason that is not real. The Play bundle is still checked with no filter: it is the
shipped artefact.

Exit status 0 when every judged 64-bit library is aligned, 1 when one is not, 2 when nothing was found to check.
"""

import struct
import sys
import zipfile

PT_LOAD = 1
PAGE_16K = 0x4000
MACHINE_NAMES = {0x03: "x86", 0x28: "arm", 0x3E: "x86_64", 0xB7: "aarch64"}


def load_alignments(blob):
    """(machine name, [p_align per PT_LOAD]) for one ELF file, or None if it is not an ELF."""
    if len(blob) < 64 or blob[:4] != b"\x7fELF":
        return None
    is64 = blob[4] == 2
    little = blob[5] == 1
    endian = "<" if little else ">"
    if is64:
        e_machine, = struct.unpack_from(endian + "H", blob, 18)
        e_phoff, = struct.unpack_from(endian + "Q", blob, 32)
        e_phentsize, e_phnum = struct.unpack_from(endian + "HH", blob, 54)
        ph_format, ph_size = endian + "IIQQQQQQ", 56
    else:
        e_machine, = struct.unpack_from(endian + "H", blob, 18)
        e_phoff, = struct.unpack_from(endian + "I", blob, 28)
        e_phentsize, e_phnum = struct.unpack_from(endian + "HH", blob, 42)
        ph_format, ph_size = endian + "IIIIIIII", 32
    if e_phoff == 0 or e_phnum == 0:
        return None
    aligns = []
    for i in range(e_phnum):
        off = e_phoff + i * e_phentsize
        if off + ph_size > len(blob):
            return None
        fields = struct.unpack_from(ph_format, blob, off)
        if fields[0] == PT_LOAD:
            # p_align is the last field of both layouts.
            aligns.append(fields[-1])
    return MACHINE_NAMES.get(e_machine, hex(e_machine)), aligns


def main(argv):
    rest = argv[1:]
    shipped = None
    positional = []
    i = 0
    while i < len(rest):
        if rest[i] == "--shipped-abi" and i + 1 < len(rest):
            shipped = rest[i + 1]
            i += 2
            continue
        positional.append(rest[i])
        i += 1
    if len(positional) != 1:
        print(__doc__.strip().splitlines()[0])
        return 2
    path = positional[0]
    checked = offending = malformed = 0
    with zipfile.ZipFile(path) as z:
        names = sorted(n for n in z.namelist() if n.endswith(".so") and ("lib/" in n or "jni/" in n))
        if not names:
            print("no native libraries in %s" % path)
            return 2
        for name in names:
            parsed = load_alignments(z.read(name))
            if parsed is None:
                print("%-60s not a complete ELF" % name)
                malformed += 1
                continue
            machine, aligns = parsed
            if not aligns:
                print("%-60s %-8s no PT_LOAD" % (name, machine))
                malformed += 1
                continue
            # Play's rule is about the 64-bit ABIs; 32-bit pages stay 4 KB by design.
            if machine not in ("aarch64", "x86_64"):
                print("%-60s %-8s 32-bit, not judged" % (name, machine))
                continue
            # With --shipped-abi, only the ABI the release ships is judged. The others are printed because a person
            # reading the log should still see them, and skipped because nobody receives them.
            if shipped is not None and machine != shipped:
                print("%-60s %-8s not shipped (release filter), not judged" % (name, machine))
                continue
            checked += 1
            lowest = min(aligns)
            ok = lowest >= PAGE_16K
            if not ok:
                offending += 1
            print("%-60s %-8s p_align min=0x%x (%s) %s" % (
                name, machine, lowest,
                "16 KB" if lowest >= PAGE_16K else "%d KB" % (lowest // 1024),
                "OK" if ok else "TOO SMALL",
            ))
    print("\n%d 64-bit libraries checked, %d below 16 KB" % (checked, offending))
    if malformed:
        print("%d native libraries could not be validated" % malformed)
        return 1
    return 0 if offending == 0 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
