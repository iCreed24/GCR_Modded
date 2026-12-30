"""Host-only audit of shipped 13^3 LUTs and experimental Gold 200 print curve.

Requires NumPy. No network, APK asset changes, or photo writes. Measurements
use encoded RGB/luma proxies rather than linear light or colorimetry.
"""
import argparse
import base64
import hashlib
import json
import zipfile
from pathlib import Path

import numpy as np
import pack_film_luts as pack

EDGE = pack.EDGE
LUMA = np.array([.2126, .7152, .0722])
# Output-luma -> added code values. Intentionally preserve black and shoulder,
# lift dark/middle tones and bring white up without normalizing to 255.
GOLD_ANCHORS = ((0, 0), (14, 0), (32, 6), (60, 14), (110, 14),
                (160, 20), (204, 24), (255, 0))
HEADROOM = 8  # Reserve space for the existing stock's low grain.


def read_catalog():
    rows = pack.manifest()
    chunks = []
    for name, count in pack.asset_chunks(rows):
        data = base64.b64decode(b"".join((pack.ASSETS / name).read_bytes().split()), validate=True)
        if len(data) != count * pack.BYTES:
            raise ValueError("unexpected LUT chunk length: " + name)
        chunks.append(data)
    data = b"".join(chunks)
    legacy = data[:pack.LEGACY_COUNT * pack.BYTES]
    if hashlib.sha256(legacy).hexdigest() != pack.LEGACY_SHA256:
        raise ValueError("legacy packed LUT digest mismatch")
    result = {}
    for i, row in enumerate(rows):
        raw = data[i * pack.BYTES:(i + 1) * pack.BYTES]
        if i >= pack.LEGACY_COUNT and hashlib.sha256(raw).hexdigest() != row[-1]:
            raise ValueError("LUT digest mismatch: " + row[1])
        result[row[1]] = (row, np.frombuffer(raw, dtype=np.uint8).reshape(-1, 3))
    return result


def interpolate(table, rgb):
    """Match the scalar integer tetrahedral interpolation in film_lut.h."""
    if rgb.dtype != np.uint8 or rgb.shape[-1] != 3 or table.shape != (EDGE**3, 3):
        raise ValueError("expected RGB8 pixels and 13-cube")
    coords = (rgb.astype(np.int32) * (EDGE - 1) * 256 + 127) // 255
    index = np.minimum(coords // 256, EDGE - 2)
    fractions = coords - index * 256
    axes = np.array([1, EDGE, EDGE**2])
    order = np.argsort(-fractions, axis=-1, kind="stable")
    f = np.take_along_axis(fractions, order, -1)
    first = axes[order[..., 0]]
    second = axes[order[..., 1]]
    p = index @ axes
    a, d, c = np.moveaxis(f, -1, 0)
    result = (table[p] * (256 - a)[..., None] +
              table[p + first] * (a - d)[..., None] +
              table[p + first + second] * (d - c)[..., None] +
              table[p + axes.sum()] * c[..., None] + 128) >> 8
    return result.astype(np.uint8)


def luma(rgb):
    return rgb @ LUMA


def round2(v):
    return round(float(v), 2)


def diagnostics(table):
    ramp = interpolate(table, np.repeat(np.arange(256, dtype=np.uint8)[:, None], 3, axis=1))
    y = luma(ramp)
    nodes = table.astype(np.int16)
    return {
        "neutral_rgb_0_64_128_192_255": ramp[[0, 64, 128, 192, 255]].tolist(),
        "black_luma": round2(y[0]), "midtone_luma": round2(y[128]),
        "white_luma": round2(y[-1]),
        "neutral_luma_reversals_gt_1": int(np.sum(np.diff(y) < -1)),
        "neutral_max_channel_spread": int(np.max(ramp.max(1) - ramp.min(1))),
        "cube_channel_min": nodes.min(0).tolist(),
        "cube_channel_max": nodes.max(0).tolist(),
        "nodes_any_low_pct": round2(100 * np.mean(nodes.min(1) <= 1)),
        "nodes_any_high_pct": round2(100 * np.mean(nodes.max(1) >= 254)),
    }


def print_tone(rgb):
    """Add equal RGB code values, bounded by channel headroom.

    Equal additions preserve channel differences, not perceptual hue or
    saturation. No channel may be reduced, even if it exceeds headroom.
    """
    x, gains = zip(*GOLD_ANCHORS)
    delta = np.floor(np.interp(luma(rgb), x, gains) + .5).astype(np.int16)
    allowed = np.maximum(0, 255 - HEADROOM - rgb.max(axis=-1).astype(np.int16))
    return (rgb.astype(np.int16) + np.minimum(delta, allowed)[..., None]).astype(np.uint8)


def prototype(table):
    return print_tone(table)


def interpolation_error(original, adjusted):
    axis = np.round(np.linspace(0, 255, 33)).astype(np.uint8)
    grid = np.stack(np.meshgrid(axis, axis, axis, indexing="ij"), axis=-1).reshape(-1, 3)
    target = print_tone(interpolate(original, grid))
    observed = interpolate(adjusted, grid)
    error = np.abs(observed.astype(np.int16) - target)
    return {"sample_count": len(grid), "mae_code_values": round2(error.mean()),
            "p99_absolute_error": round2(np.percentile(error, 99)), "max_error": int(error.max())}


def audit():
    catalog = read_catalog()
    results = []
    for key, (row, table) in catalog.items():
        results.append({"base": int(row[0]), "key": key, "kind": row[3],
                        "source": row[4].split(":")[0] if ":" in row[4] else "gmic",
                        "packed_sha256": hashlib.sha256(table.tobytes()).hexdigest(),
                        **diagnostics(table)})
    original = catalog["gold200"][1]
    adjusted = prototype(original)
    return {"format": "gc2-lut-audit-1", "stocks": results,
            "experimental_gold_print": {
                "source_base": 74, "anchors_luma_delta": GOLD_ANCHORS, "headroom": HEADROOM,
                "sha256": hashlib.sha256(adjusted.tobytes()).hexdigest(),
                "metrics": diagnostics(adjusted),
                "interpolation_error": interpolation_error(original, adjusted),
                "note": "Experimental host-only baked curve; not a calibrated film match or shipped preset."}}


def evaluate_gold_roll(path):
    """Optional comparison using verified, unmodified Gold 200 roll negatives.

    Evaluate LUT-only RGB on original JPEG pixels (no grain, new encode or
    preview simulation). The existing measured grade is a sanity reference.
    No photo pixels or manifest identifiers are returned.
    """
    from analyze_roll_color import (analyze_archive, jpeg_sample, read_bounded,
                                    MAX_PHOTO, MAX_MANIFEST)
    result = []
    with path.open("rb") as stream:
        summary = analyze_archive(stream)
        if summary["stock"] != "Kodak Gold 200" or not summary["paired_count"]:
            raise ValueError("expected a paired Kodak Gold 200 backup")
        stream.seek(0)
        with zipfile.ZipFile(stream) as archive:
            manifest = json.loads(read_bounded(archive, archive.getinfo("manifest.json"), MAX_MANIFEST))
            recipe = "1,74,0,0,0,0,0,0,1,0"
            if (manifest.get("recipeId") != "stock:gold200" or manifest.get("recipe") != recipe
                    or any(f.get("recipe") != recipe or f.get("style") != 5
                           or f.get("imprintDate") is not None for f in manifest["frames"])):
                raise ValueError("expected unmodified Gold 200, grain 1, no date imprint")
            original = read_catalog()["gold200"][1]
            adjusted = prototype(original)
            def sample(frame, field):
                data = read_bounded(archive, archive.getinfo(frame[field]), MAX_PHOTO)
                if hashlib.sha256(data).hexdigest() != frame[field + "Sha256"]:
                    raise ValueError("image digest changed")
                size, rgb = jpeg_sample(data, 8, False)
                return size, rgb.reshape(-1, 3)
            def levels(rgb):
                return [round2(x) for x in np.percentile(luma(rgb), [5, 50, 95, 99])]
            for frame in manifest["frames"]:
                if frame["negative"] is None or frame["developed"] is None:
                    continue
                size, rgb = sample(frame, "negative")
                other_size, actual = sample(frame, "developed")
                if size != other_size or rgb.shape != actual.shape:
                    raise ValueError("mismatched oriented pair")
                baseline = interpolate(original, rgb)
                candidate = interpolate(adjusted, rgb)
                result.append({"frame": frame["frame"], "sample_count": len(rgb),
                               "measured_grade_p05_p50_p95_p99": levels(actual),
                               "baseline_lut_p05_p50_p95_p99": levels(baseline),
                               "prototype_lut_p05_p50_p95_p99": levels(candidate),
                               "baseline_vs_actual_mae": round2(
                                   np.abs(baseline.astype(np.int16) - actual).mean()),
                               "prototype_any_high_pct": round2(
                                   100 * np.mean(candidate.max(1) >= 254))})
    return {"frames": result, "note": "LUT-only prediction from original ISP JPEG, not device-rendered output."}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, help="new JSON report (no overwrite)")
    parser.add_argument("--gold-roll", type=Path, help="optional verified default Gold 200 backup")
    args = parser.parse_args()
    report = audit()
    if args.gold_roll:
        report["experimental_roll_evaluation"] = evaluate_gold_roll(args.gold_roll)
    result = json.dumps(report, indent=2) + "\n"
    if args.output:
        with args.output.open("x", encoding="utf-8") as f:
            f.write(result)
    else:
        print(result, end="")


if __name__ == "__main__":
    main()
