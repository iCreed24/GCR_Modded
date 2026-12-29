"""Read-only analysis of GC2 roll backup v2 original/developed JPEG pairs.

Dependencies: Pillow and NumPy. No extraction, camera connection or network.
Reports descriptive display-RGB measurements, not colorimetric calibration.
"""
import argparse
import hashlib
import io
import json
import re
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageOps

MAX_PHOTO = 32 * 1024 * 1024
MAX_MANIFEST = 128 * 1024
MAX_PIXELS = 32_000_000
MAX_SAMPLES = 1_000_000
ENTRY = re.compile(r"(negatives|developed)/[0-9]{2}\.jpg")
SHA = re.compile(r"[0-9a-f]{64}")
LUMA = np.array([.2126, .7152, .0722], dtype=np.float32)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, f"Duplicate manifest property: {key}")
        result[key] = value
    return result


def read_bounded(archive, entry, limit):
    require(0 < entry.file_size <= limit, "ZIP member exceeds size limit")
    with archive.open(entry) as stream:
        data = stream.read(limit + 1)
    require(len(data) == entry.file_size, "ZIP member size mismatch")
    return data


def jpeg_sample(data, stride, crop_date):
    with Image.open(io.BytesIO(data)) as image:
        require(image.format == "JPEG", "Expected JPEG, not another file format")
        require(0 < image.width * image.height <= MAX_PIXELS, "JPEG exceeds pixel limit")
        orientation = image.getexif().get(274, 1)
        require(orientation in range(1, 9), "Invalid EXIF orientation")
        require(not image.info.get("icc_profile"),
                "Embedded ICC profile: convert both sources to a verified common RGB space first")
        # Explicit display orientation; never resize/interpolate clipped pixels.
        with ImageOps.exif_transpose(image) as oriented:
            w, h = oriented.size
            with oriented.convert("RGB") as rgb:
                end = int(h * .85) if crop_date else h
                require(end > 0, "Image too small for date exclusion")
                sample = np.asarray(rgb)[0:end:stride, ::stride, :].copy()
        return (w, h), sample


def dimensions(data):
    with Image.open(io.BytesIO(data)) as im:
        require(im.format == "JPEG" and 0 < im.width * im.height <= MAX_PIXELS,
                "Invalid JPEG or pixel limit exceeded")
        return im.width, im.height


def rounded(value):
    return round(float(value), 3)


def describe(rgb, y):
    levels = np.percentile(y, [1, 5, 25, 50, 75, 95, 99])
    spread = rgb.max(axis=-1) - rgb.min(axis=-1)
    return {
        "luma_percentiles_8bit": dict(zip(["p01", "p05", "p25", "p50", "p75", "p95", "p99"],
                                          map(rounded, levels))),
        "any_channel_low_pct": rounded(100 * np.mean(rgb.min(axis=-1) <= 1)),
        "any_channel_high_pct": rounded(100 * np.mean(rgb.max(axis=-1) >= 254)),
        "all_channels_low_pct": rounded(100 * np.mean(rgb.max(axis=-1) <= 1)),
        "all_channels_high_pct": rounded(100 * np.mean(rgb.min(axis=-1) >= 254)),
        "channel_spread_p95_8bit": rounded(np.percentile(spread, 95)),
    }


def analyze_pair(original, developed, crop_date=False):
    w, h = dimensions(original)
    dimensions(developed)
    stride = max(1, int(np.ceil(np.sqrt(w * h / MAX_SAMPLES))))
    original_size, a = jpeg_sample(original, stride, crop_date)
    developed_size, b = jpeg_sample(developed, stride, crop_date)
    require(original_size == developed_size and a.shape == b.shape,
            "Paired images have different displayed dimensions")
    ya = a @ LUMA
    yb = b @ LUMA
    neutral = ((a.max(axis=-1) - a.min(axis=-1)) <= 12) & (ya >= 32) & (ya <= 223)
    neutral_report = {"count": int(neutral.sum())}
    if neutral_report["count"] >= 30:
        # Descriptive shifts of originally near-neutral pixels; not a known gray target.
        for name, img in (("original", a), ("developed", b)):
            vals = img[neutral].astype(np.int16)
            neutral_report[name + "_median_r_minus_g"] = rounded(np.median(vals[:, 0] - vals[:, 1]))
            neutral_report[name + "_median_b_minus_g"] = rounded(np.median(vals[:, 2] - vals[:, 1]))
    bins = []
    for lo in range(0, 256, 32):
        mask = (ya >= lo) & (ya < lo + 32)
        count = int(mask.sum())
        if count:
            bins.append({
                "original_luma_range": [lo, lo + 31], "count": count,
                "original_median": rounded(np.median(ya[mask])),
                "developed_median": rounded(np.median(yb[mask])),
                "median_shift": rounded(np.median(yb[mask] - ya[mask])),
            })
    return {
        "display_size": list(original_size), "sample_stride": stride,
        "sample_count": int(ya.size), "excluded_bottom_fraction": .15 if crop_date else 0,
        "original": describe(a, ya), "developed": describe(b, yb),
        "near_neutral_pixels": neutral_report, "tone_bins": bins,
        "median_absolute_rgb_delta_8bit": rounded(np.median(np.abs(a.astype(np.int16) - b))),
    }


def analyze_archive(path):
    with zipfile.ZipFile(path) as archive:
        entries = archive.infolist()
        require(1 <= len(entries) <= 73, "Not a bounded GC2 roll backup")
        names = {}
        for entry in entries:
            require(entry.filename not in names, "Duplicate ZIP entry")
            require(entry.filename == "manifest.json" or ENTRY.fullmatch(entry.filename),
                    "Unexpected ZIP entry; no extraction performed")
            require(not entry.is_dir() and 0 < entry.file_size <=
                    (MAX_MANIFEST if entry.filename == "manifest.json" else MAX_PHOTO),
                    "ZIP member exceeds size limit")
            names[entry.filename] = entry
        require("manifest.json" in names, "Missing manifest")
        manifest = json.loads(read_bounded(archive, names.pop("manifest.json"), MAX_MANIFEST),
                              object_pairs_hook=unique_object)
        require(isinstance(manifest, dict) and manifest.get("format") == "gc2-roll-backup-2",
                "Expected a GC2 v2 backup (with SHA-256 manifest)")
        frames = manifest.get("frames")
        require(isinstance(frames, list) and 1 <= len(frames) <= 36, "Invalid frame count")
        seen_ids = set()
        results = []
        missing = []
        for i, frame in enumerate(frames, 1):
            require(isinstance(frame, dict) and type(frame.get("frame")) is int and frame["frame"] == i,
                    "Frame order mismatch")
            identity = frame.get("captureId")
            require(isinstance(identity, str) and identity and identity not in seen_ids,
                    "Missing or duplicate capture identity")
            seen_ids.add(identity)
            pair = {}
            for field, directory in (("negative", "negatives"), ("developed", "developed")):
                filename = frame.get(field)
                size = frame.get(field + "Bytes")
                digest = frame.get(field + "Sha256")
                if filename is None:
                    require(size == 0 and digest is None, "Invalid missing-photo metadata")
                    continue
                require(filename == f"{directory}/{i:02d}.jpg" and filename in names,
                        "Manifest image path mismatch")
                entry = names.pop(filename)
                require(type(size) is int and size == entry.file_size and
                        isinstance(digest, str) and SHA.fullmatch(digest), "Missing size/hash")
                data = read_bounded(archive, entry, MAX_PHOTO)
                require(hashlib.sha256(data).hexdigest() == digest, "Image SHA-256 mismatch")
                pair[field] = data
            require(pair, "Frame contains no photos")
            if len(pair) != 2:
                missing.append({"frame": i, "missing": "negative" if "negative" not in pair else "developed"})
                continue
            results.append({"frame": i, **analyze_pair(pair["negative"], pair["developed"],
                                                        frame.get("imprintDate") is not None)})
        require(not names, "Unreferenced ZIP files")
        return {
            "report": "gc2-paired-display-rgb-v1",
            "stock": manifest.get("stock"),
            "frame_count": len(frames),
            "paired_count": len(results),
            "unpaired": missing,
            "frames": results,
            "note": "Descriptive display-RGB shifts on the same exposure, not measured film or sensor accuracy. "
                    "Percentages are sampled; JPEG compression, grain and date crop affect statistics. "
                    "SHA-256 verifies consistency with the supplied manifest, not authenticity or backup restorability. "
                    "No preview pixels or ground-truth color target are present.",
        }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--output", type=Path, help="New JSON file (never overwrites an existing file)")
    args = parser.parse_args()
    try:
        result = analyze_archive(args.archive)
        if not result["paired_count"]:
            print("No paired originals and developed photographs; retain negatives and finish development.", file=sys.stderr)
            return 2
        report = json.dumps(result, indent=2, ensure_ascii=False, allow_nan=False) + "\n"
        if args.output:
            with args.output.open("x", encoding="utf-8") as stream:
                stream.write(report)
            print(f"Analyzed {result['paired_count']} pairs: {args.output}")
        else:
            print(report, end="")
        return 0
    except (ValueError, OSError, TypeError, zipfile.BadZipFile, RuntimeError, Image.DecompressionBombError) as exc:
        print(f"Analysis failed: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
