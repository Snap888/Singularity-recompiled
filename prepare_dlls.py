import glob, os, shutil, sys, subprocess, concurrent.futures as cf

BASE = r"c:\Users\cosmo\Documents\Antigravity\singularity_android\base"
WORK = r"c:\Users\cosmo\Documents\Antigravity\singularity_android\work"
GAME_BIN = r"d:\Games\Singularity\Binaries"
LLVM_BIN = r"C:\Users\cosmo\AppData\Local\Microsoft\WinGet\Packages\MartinStorsjo.LLVM-MinGW.UCRT_Microsoft.Winget.Source_8wekyb3d8bbwe\llvm-mingw-20261020-ucrt-x86_64\bin"

sys.path.insert(0, os.path.join(BASE, "pc", "tools"))
from pe32 import PE32
from rebase_pe import rebase

vc90 = sorted(glob.glob(r"C:\Windows\WinSxS\x86_microsoft.vc90.crt_*"))[-1]
vc80 = sorted(glob.glob(r"C:\Windows\WinSxS\x86_microsoft.vc80.crt_*"))[-1]
physx_common = r"C:\Program Files (x86)\NVIDIA Corporation\PhysX\Common"
physx_283 = r"C:\Program Files (x86)\NVIDIA Corporation\PhysX\Engine\v2.8.3"

deps_dir = os.path.join(WORK, "pc-deps")
rebased_dir = os.path.join(deps_dir, "rebased")
recomp_dir = os.path.join(WORK, "pc-recomp")
os.makedirs(rebased_dir, exist_ok=True)
os.makedirs(recomp_dir, exist_ok=True)

import struct
def img_size(path):
    d = open(path, "rb").read()
    pe_off = struct.unpack_from("<I", d, 0x3C)[0]
    return struct.unpack_from("<I", d, pe_off + 24 + 56)[0]

# Check bases of CRTs first
for tag, p in [("msvcr90", os.path.join(vc90, "msvcr90.dll")),
               ("msvcp90", os.path.join(vc90, "msvcp90.dll")),
               ("msvcr80", os.path.join(vc80, "msvcr80.dll"))]:
    pe = PE32(open(p, "rb").read())
    print(f"CRT {tag}: base=0x{pe.image_base:08x} size=0x{img_size(p):x}")

# Rebase ALL DLLs to non-overlapping fixed bases so there are zero address collisions!
DLL_PLAN = [
    ("msvcr90", os.path.join(vc90, "msvcr90.dll"), 0x78520000, False),  # keep native base if non-overlapping
    ("msvcp90", os.path.join(vc90, "msvcp90.dll"), 0x78480000, False),
    ("msvcr80", os.path.join(vc80, "msvcr80.dll"), 0x78130000, False),
    ("physxloader", os.path.join(physx_common, "PhysXLoader.dll"), 0x20000000, True),
    ("physxcore", os.path.join(physx_283, "PhysXCore.dll"), 0x21000000, True),
    ("physxcooking", os.path.join(physx_283, "PhysXCooking.dll"), 0x22000000, True),
    ("nxcooking", os.path.join(GAME_BIN, "NxCooking.dll"), 0x23000000, True),
    ("physxextensions", os.path.join(GAME_BIN, "PhysXExtensions.dll"), 0x24000000, True),
    ("ogg", os.path.join(GAME_BIN, "ogg.dll"), 0x26000000, True),
    ("vorbis", os.path.join(GAME_BIN, "vorbis.dll"), 0x27000000, True),
    ("vorbisfile", os.path.join(GAME_BIN, "vorbisfile.dll"), 0x28000000, True),
    ("binkw32", os.path.join(GAME_BIN, "binkw32.dll"), 0x2B000000, True),
]

jobs = []
ranges = []
for tag, src, base, do_rebase in DLL_PLAN:
    fname = os.path.basename(src)
    if do_rebase:
        dst = os.path.join(rebased_dir, fname)
        rebase(src, dst, base)
    else:
        dst = os.path.join(deps_dir, fname)
        shutil.copyfile(src, dst)
    pe = PE32(open(dst, "rb").read())
    ranges.append((pe.image_base, pe.image_base + img_size(dst), tag))
    out_dir = os.path.join(recomp_dir, tag)
    os.makedirs(out_dir, exist_ok=True)
    jobs.append((tag, dst, out_dir))

# Verify no overlaps
ranges.sort()
for i in range(len(ranges) - 1):
    if ranges[i][1] > ranges[i+1][0]:
        raise RuntimeError(f"OVERLAP: {ranges[i]} vs {ranges[i+1]}")
print("All 12 DLL address ranges verified non-overlapping!")

def run_cat(item):
    tag, dst, out_dir = item
    r = subprocess.run(
        [sys.executable, "-I", os.path.join(BASE, "pc", "tools", "catalog.py"),
         dst, "--llvm", LLVM_BIN, "--out", out_dir],
        capture_output=True, text=True
    )
    if r.returncode != 0:
        return tag, f"FAIL: {r.stderr}"
    import json
    s = json.load(open(os.path.join(out_dir, "summary.json")))
    return tag, f"OK funcs={s['functions_reachable']} cov={s['coverage_of_non_padding']}% ({s['seconds']}s)"

with cf.ThreadPoolExecutor(8) as ex:
    for tag, msg in ex.map(run_cat, jobs):
        print(f"  {tag:16s}: {msg}")
