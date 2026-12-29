#!/usr/bin/env python3
"""Reproducibly pack the six pinned G'MIC .cube exports; no network needed.
Supply a directory with the original collection's luts/ tree. See NOTICE.txt.
"""
import argparse
import base64
import hashlib
import math
from pathlib import Path

# Order is the persisted FilmRecipe base ID (5 through 10).
SOURCES = [
    ("negative_new/kodak_portra_160", "dc7a832737c22ca0a2056cc244047e0e08872fa4143bd9c4bb0f60fc89748120"),
    ("negative_new/kodak_portra_800", "12372330c6dcf1f43475c700515be7817bbc89c7e5a5aa26ff8e8065e19e96aa"),
    ("colorslide/fuji_velvia_100_generic", "0a455565ce788143cdb1e6c214ed571fa557f31b052a711408fc60231ef36708"),
    ("colorslide/kodak_kodachrome_64", "6fce987295dac264a689a8ef1b1b3a407f26ffcb3f6d81a356ebc5d9c565d0b4"),
    ("bw/kodak_t-max_400", "3d5932c8bb4f277043cc25439de7e0c3a694df7a2b67ddaa411a3bc025af7c15"),
    ("bw/fuji_neopan_acros_100", "a2bad0a9abd1334695a5d63c4da5ba8ca0bc6ad2fe9f60719441095b1fd2509b"),
]

def pack(root):
    result = bytearray()
    for index, (path, digest) in enumerate(SOURCES):
        raw = (root / "luts" / (path + ".cube")).read_bytes()
        if hashlib.sha256(raw).hexdigest() != digest:
            raise ValueError("unexpected source checksum: " + path)
        rows = []
        headers = {}
        for line in raw.decode().splitlines():
            fields = line.strip().split()
            if not fields or fields[0].startswith("#") or fields[0] == "TITLE":
                continue
            if fields[0] in ("LUT_3D_SIZE", "DOMAIN_MIN", "DOMAIN_MAX"):
                headers[fields[0]] = fields[1:]
                continue
            rgb = [float(v) for v in fields]
            if len(rgb) != 3 or not all(math.isfinite(v) and 0 <= v <= 1 for v in rgb):
                raise ValueError("unsupported LUT value")
            if index >= 4 and len(set(rgb)) != 1:
                raise ValueError("non-monochrome LUT")
            rows.extend(int(v * 255 + 0.5) for v in rgb)
        if (headers.get("LUT_3D_SIZE") != ["13"] or
            list(map(float, headers.get("DOMAIN_MIN", []))) != [0,0,0] or
            list(map(float, headers.get("DOMAIN_MAX", []))) != [1,1,1] or
            len(rows) != 13**3 * 3):
            raise ValueError("unexpected cube geometry")
        result.extend(rows)
    return base64.encodebytes(result)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("collection", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.write_bytes(pack(args.collection))
