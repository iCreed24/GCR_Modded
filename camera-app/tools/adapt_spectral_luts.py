#!/usr/bin/env python3
"""Offline experimental converter for M-Film 33^3 Cineon-in RGB tables.

Not an inverse of the GC2 ISP tone mapping: assumed standard display sRGB
inverse transfer only, no scene exposure recovery, no additional EV. Output
is a 13^3 display-RGB approximation, not a sensor-calibrated model.
All input files must match the pinned upstream size and SHA-256.
"""
import argparse
import hashlib
import itertools
import math
from pathlib import Path

EDGE = 33
TARGET = 13
BLACK = 10 ** ((95-685)/300)

def cineon(display):
    lin = display/12.92 if display<=.04045 else ((display+.055)/1.055)**2.4
    return (685+300*math.log10(BLACK+(1-BLACK)*lin))/1023

def sample(table, rgb):
    p=[max(0.,min(1.,v))*(EDGE-1) for v in rgb]
    i=[min(int(x),EDGE-2) for x in p]
    f=[x-y for x,y in zip(p,i)]
    # Trilinear interpolation of upstream table, R changes fastest.
    out=[0.,0.,0.]
    for dr,dg,db in itertools.product((0,1),repeat=3):
        weight=math.prod(v if d else 1-v for v,d in zip(f,(dr,dg,db)))
        offset=3*((i[2]+db)*EDGE*EDGE+(i[1]+dg)*EDGE+i[0]+dr)
        for c in range(3):
            out[c]+=weight*table[offset+c]
    return tuple(out)

def bake(table):
    if len(table)!=EDGE**3*3:
        raise ValueError("unexpected input dimensions")
    result=bytearray()
    coords=[cineon(i/(TARGET-1)) for i in range(TARGET)]
    for b,g,r in itertools.product(coords,repeat=3):
        result.extend(max(0,min(255,int(v+.5))) for v in sample(table,(r,g,b)))
    return bytes(result)

def read_verified(source, manifest):
    checked={}
    for line in manifest.read_text().splitlines():
        if not line or line.startswith("#"):
            continue
        digest,name=line.split()
        data=(source/name).read_bytes()
        if len(data)!=EDGE**3*3 or hashlib.sha256(data).hexdigest()!=digest:
            raise ValueError("source size/checksum mismatch: "+name)
        checked[name]=data
    if len(checked)!=14:
        raise ValueError("expected 14 source tables")
    return checked

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source",type=Path,help="pinned checkout's ml-dev/films/spektra directory")
    parser.add_argument("output",type=Path,help="evaluation directory, outside APK assets")
    args=parser.parse_args()
    files=read_verified(args.source,Path(__file__).with_name("spectral_sources.sha256"))
    # Complete verification before writing anything.
    notices={name:(args.source/name).read_bytes() for name in ("SPEKTRAFILM_LICENSE.txt","CHANGELOG.txt")}
    results={name:bake(data) for name,data in files.items()}
    args.output.mkdir(parents=True,exist_ok=True)
    for name,data in results.items():
        p=args.output/(Path(name).stem+".rgb")
        p.write_bytes(data)
        print(p.name,hashlib.sha256(data).hexdigest())
    # Keep upstream notice and changelog with derived data.
    for name in ("SPEKTRAFILM_LICENSE.txt","CHANGELOG.txt"):
        (args.output/("UPSTREAM_"+name)).write_bytes(notices[name])
    (args.output/"GC_CHANGELOG.txt").write_text(
        "Derived from spektrafilm by Andrea Volpato, https://github.com/andreavolpato/spektrafilm, "
        "licensed CC BY-SA 4.0. Modified by the M-Film project and GC Camera Films. "
        "GC adaptation: approximate sRGB inverse transfer to Cineon, trilinear resample 33^3 to 13^3, "
        "round to RGB8. No actual sensor calibration or exposure recovery.\n")
if __name__=="__main__":
    main()
