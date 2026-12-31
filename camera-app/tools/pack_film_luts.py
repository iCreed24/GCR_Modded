#!/usr/bin/env python3
"""Repack pinned G'MIC .cube exports and original GC models. Generate both catalogs.
Pass a checkout of YahiaAngelo/Film-Luts at the commit in NOTICE.txt.
No network access is required. --existing verifies shipped G’MIC and spectral assets.
Pass --spectral to reproduce spectral data from checksum-verified source .tab files.
Use --check to compare without writing.
"""
import argparse
import base64
import hashlib
import json
import math
from itertools import groupby
from film_models import bake
from daylight_luts import bake_daylight
import select_luts
import adapt_spectral_luts as spectral
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets/film_luts"
KOTLIN = ROOT / "app/src/main/java/com/simoneluconi/gccamera/camera/FilmLutCatalog.kt"
NATIVE = ROOT / "gccore/src/film_lut_catalog.h"
MANIFEST = Path(__file__).with_name("film_luts.tsv")
EDGE = 13
BYTES = EDGE**3 * 3
CHUNK = 6
LEGACY_COUNT = 59
LEGACY_SHA256 = "68f8201335bc527ba50791eb895c853434bad3f0bbf0bf3ffac5b81b3a6aa25d"

def manifest():
    rows = [line.split("\t") for line in MANIFEST.read_text().splitlines()
            if line and not line.startswith("#")]
    assert all(len(row) == 6 for row in rows)
    assert [int(row[0]) for row in rows] == list(range(5,5+len(rows)))
    assert len({r[1] for r in rows}) == len(rows)
    assert all(r[3] in ("neg","slide","xpro","bw","cine") for r in rows)
    return rows

def print_table(raw):
    # Locked v1 print transform. Equal-channel lift in encoded RGB.
    # Integer luma and half-up rounding keep regeneration platform independent.
    anchors = [(0, 0), (14, 0), (32, 6), (60, 14), (110, 14),
               (160, 20), (204, 24), (255, 0)]
    out = bytearray()
    for i in range(0, len(raw), 3):
        r, g, b = raw[i:i+3]
        y = 2126*r + 7152*g + 722*b
        for (x0, a), (x1, b1) in zip(anchors, anchors[1:]):
            if y <= 10000*x1:
                span = (x1-x0)*10000
                lift = a + ((y-10000*x0)*(b1-a) + span//2)//span
                lift = min(lift, max(0, 247-max(r,g,b)))
                out.extend((r+lift, g+lift, b+lift))
                break
    return bytes(out)


def pack_one(root, row, spectral_tables=None, packed=None):
    _, key, _, kind, path, digest = row
    if path.startswith("select:"):
        source = path.removeprefix("select:")
        parent = select_luts.PROFILES[source][0]
        result = select_luts.bake_select(source, packed[parent])
        if hashlib.sha256(result).hexdigest() != digest:
            raise ValueError("unexpected Select checksum: " + key)
        return result
    if path.startswith("daylight:"):
        source = path.removeprefix("daylight:")
        result = bake_daylight(source, packed[source+"print"])
        if hashlib.sha256(result).hexdigest() != digest:
            raise ValueError("unexpected daylight checksum: " + key)
        return result
    if path.startswith("print:"):
        result = print_table(packed[path.removeprefix("print:")])
        if len(result) != BYTES or hashlib.sha256(result).hexdigest() != digest:
            raise ValueError("unexpected print checksum: " + key)
        return result
    if path.startswith("model:"):
        result = bake(path.removeprefix("model:"))
        if hashlib.sha256(result).hexdigest() != digest or len(result) != BYTES:
            raise ValueError("unexpected original model checksum: " + key)
        if kind == "bw" and any(result[i]!=result[i+1] or result[i]!=result[i+2] for i in range(0,len(result),3)):
            raise ValueError("non-monochrome model: " + key)
        return result
    if path.startswith("spectral:"):
        name=path.removeprefix("spectral:")+".tab"
        if spectral_tables is not None:
            result=spectral.bake(spectral_tables[name])
        elif packed is not None and key in packed:
            result=packed[key]
        else:
            raise ValueError("provide --spectral directory for "+key+" or --existing")
        if len(result)!=BYTES or hashlib.sha256(result).hexdigest()!=digest:
            raise ValueError("unexpected adapted spectral checksum: "+key)
        return result
    raw = (root / "luts" / (path + ".cube")).read_bytes()
    if hashlib.sha256(raw).hexdigest() != digest:
        raise ValueError("unexpected source checksum: " + path)
    values = bytearray()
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
            raise ValueError("unsupported LUT value: " + key)
        if kind == "bw" and len(set(rgb)) != 1:
            raise ValueError("non-monochrome LUT: " + key)
        values.extend(int(v * 255 + 0.5) for v in rgb)
    if (headers.get("LUT_3D_SIZE") != [str(EDGE)] or
        list(map(float, headers.get("DOMAIN_MIN", []))) != [0,0,0] or
        list(map(float, headers.get("DOMAIN_MAX", []))) != [1,1,1] or
        len(values) != BYTES):
        raise ValueError("unexpected cube geometry: " + key)
    return bytes(values)

def asset_chunks(rows):
    # Do not change historic chunk names or bytes when appending sources.
    for _, group in groupby(rows, lambda r: r[4].split(":")[0] if ":" in r[4] else "gmic"):
        group = list(group)
        for i in range(0,len(group),CHUNK):
            chunk=group[i:i+CHUNK]
            yield ("stocks.b64" if chunk[0][0]=="5" else f"stocks-{chunk[0][0]}-{chunk[-1][0]}.b64"),len(chunk)

def asset_names(rows):
    return [name for name,_ in asset_chunks(rows)]

def metadata(rows, data):
    assert len(data) == len(rows)*BYTES
    mono = [int(r[0]) for r in rows if r[3]=="bw"]
    models = [int(r[0]) for r in rows if r[4].startswith("model:")]
    spectral_bases = [int(r[0]) for r in rows if r[4].startswith("spectral:")]
    daylight_bases = [int(r[0]) for r in rows if r[4].startswith("daylight:")]
    print_bases = [int(r[0]) for r in rows if r[4].startswith("print:")]
    def strings(xs):
        return ",\n        ".join(json.dumps(x,ensure_ascii=False) for x in xs)
    kt = f"""package com.simoneluconi.gccamera.camera

// Generated by tools/pack_film_luts.py from tools/film_luts.tsv.
// Stable recipe base IDs: append only, never reorder.
object FilmLutCatalog {{
    val keys = listOf(
        {strings([r[1] for r in rows])}
    )
    val labels = listOf(
        {strings([r[2] for r in rows])}
    )
    val assetNames = listOf(
        {strings(asset_names(rows))}
    )
    const val FIRST = 5
    const val LAST = {rows[-1][0]}
    const val COUNT = LAST-FIRST+1
    const val BYTES = COUNT * 13 * 13 * 13 * 3
    const val SHA256 = "{hashlib.sha256(data).hexdigest()}"
    private val monoBases = setOf({", ".join(map(str,mono))})
    private val originalModels = setOf({", ".join(map(str,models))})
    private val spectralModels = setOf({", ".join(map(str,spectral_bases))})
    fun isSelect(base: Int) = base in 101..104
    private val daylightModels = setOf({", ".join(map(str,daylight_bases))})
    fun isDaylight(base: Int) = base in daylightModels
    private val printModels = setOf({", ".join(map(str,print_bases))})
    fun isPrint(base: Int) = base in printModels
    @Volatile var ready = true
        internal set
    fun isLut(base: Int) = base in FIRST..LAST
    fun isModel(base: Int) = base in originalModels
    fun isSpectral(base: Int) = base in spectralModels
    fun badge(base: Int) = when {{
        isSelect(base) -> "SELECT"
        isDaylight(base) -> "GC DAY"
        isPrint(base) -> "GC PRINT"
        isSpectral(base) -> "SPECTRAL"
        isModel(base) -> "MODEL"
        isLut(base) -> "LUT"
        else -> "RECIPE"
    }}
    fun attribution(base: Int) = when {{
        isSelect(base) -> "Select · Andrea Volpato / M-Film / GC · CC BY-SA 4.0"
        isDaylight(base) -> "Daylight · Andrea Volpato / M-Film / GC · CC BY-SA 4.0"
        isPrint(base) -> "GC Print trial · Andrea Volpato / M-Film / GC · CC BY-SA 4.0"
        isSpectral(base) -> "Spectral model · Andrea Volpato · CC BY-SA 4.0"
        isModel(base) -> "GC original RGB model · artistic, not calibrated"
        isLut(base) -> "G’MIC LUT · Pat David · CC BY-SA 4.0 · patdavid.net"
        else -> "GC original recipe · artistic, not calibrated"
    }}
    fun isMono(base: Int) = base in 1..2 || base in monoBases
    fun baseFor(key: String): Int? = keys.indexOf(key).takeIf {{ it >= 0 }}?.plus(FIRST)
    fun label(base: Int): String? = labels.getOrNull(base-FIRST)
}}
"""
    native = f"""#pragma once
// Generated by tools/pack_film_luts.py from tools/film_luts.tsv.
// Stable recipe base IDs: append only, never reorder.
namespace gccore::detail {{
constexpr int LUT_FIRST=5, LUT_LAST={rows[-1][0]}, LUT_COUNT=LUT_LAST-LUT_FIRST+1;
constexpr bool selectBase(int base) {{ return base>=101 && base<=104; }}
constexpr bool monoBase(int base) {{
    switch(base) {{
        case 1: case 2: {" ".join(f"case {i}:" for i in mono)} return true;
        default: return false;
    }}
}}
}}
"""
    return {KOTLIN:kt.encode(),NATIVE:native.encode()}

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("collection",type=Path,nargs="?")
    parser.add_argument("--existing",action="store_true",help="Verify and reuse the immutable 59 installed G’MIC tables")
    parser.add_argument("--spectral",type=Path,help="verified M-Film ml-dev/films/spektra directory")
    parser.add_argument("--check",action="store_true")
    args=parser.parse_args()
    rows=manifest()
    spectral_tables=spectral.read_verified(args.spectral, Path(__file__).with_name("spectral_sources.sha256")) if args.spectral else None
    packed={}
    if args.existing and spectral_tables is None:
        spectral_rows=[r for r in rows if r[4].startswith("spectral:")]
        offset=0
        for name,count in asset_chunks(spectral_rows):
            chunk=base64.b64decode((ASSETS/name).read_bytes())
            if len(chunk)!=count*BYTES:
                raise ValueError("invalid packed spectral chunk: "+name)
            for i in range(count):
                packed[spectral_rows[offset+i][1]]=chunk[i*BYTES:(i+1)*BYTES]
            offset+=count
    if args.existing:
        legacy = rows[:LEGACY_COUNT]
        prefix=b"".join(base64.b64decode((ASSETS/name).read_bytes()) for name in asset_names(legacy))
        if len(prefix)!=LEGACY_COUNT*BYTES or hashlib.sha256(prefix).hexdigest()!=LEGACY_SHA256:
            raise ValueError("legacy LUT assets do not match v1.11.2")
    else:
        if args.collection is None:
            parser.error("provide the pinned Film-Luts checkout or --existing")
        prefix = b""
    chunks = [prefix]
    for row in rows[len(prefix)//BYTES:]:
        table = pack_one(args.collection, row, spectral_tables, packed)
        packed[row[1]] = table
        chunks.append(table)
    data = b"".join(chunks)
    if hashlib.sha256(data[:79*BYTES]).hexdigest() != "5c03a94949eff484dfa3015a0e2d15e88b9b19ddc6f5214481bbb8ccff5c1397":
        raise ValueError("RC2 original stock tables changed")
    if hashlib.sha256(data[:93*BYTES]).hexdigest() != "b492ee7f669f4b29468099156f272e1da90b418b2f2fdf2c010d9f6d5b0d4900":
        raise ValueError("RC5 stock tables changed")
    if hashlib.sha256(data[:96*BYTES]).hexdigest() != "7daa9f968e465dfa373cfa6517aa6566ffbd025deb4f98812897f958b242d6f4":
        raise ValueError("alpha1 stock tables changed")
    outputs=metadata(rows,data)
    offset=0
    for name,count in asset_chunks(rows):
        end=offset+count*BYTES
        outputs[ASSETS/name]=base64.encodebytes(data[offset:end])
        offset=end
    assert offset==len(data)
    for p,content in outputs.items():
        if args.check:
            assert p.read_bytes()==content, f"outdated: {p}"
        else:
            p.write_bytes(content)

if __name__ == "__main__":
    main()
