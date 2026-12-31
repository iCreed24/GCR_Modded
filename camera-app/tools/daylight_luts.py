"""GC Daylight 1. Fixed-point adjustments on the locked GC Print RGB8 knots.
All changes are baked offline. Derived LUT data remains CC BY-SA 4.0.
"""
# Encoded output luma, not exposure. Lift shadow detail more on Portra,
# ease the bright mids on C200, leave the Gold gray anchor alone.
ANCHORS = (0, 16, 48, 88, 128, 176, 208, 236, 255)
CURVES = {
    "gold200":   (0, 0, 5, 3, 0, 2, 6, 8, 0),
    "portra400": (0, 0, 9, 8, 5, 3, 4, 5, 0),
    "c200":      (0, 0, 4, 0,-6,-7,-4, 0, 0),
}


def tone(key, y):
    offsets = CURVES[key]
    for i, hi in enumerate(ANCHORS[1:]):
        if y <= hi:
            lo = ANCHORS[i]
            return offsets[i] + ((y-lo)*(offsets[i+1]-offsets[i]) + (hi-lo)//2)//(hi-lo)
    raise ValueError("luma outside RGB8")


def knot(key, r, g, b):
    y = (2126*r + 7152*g + 722*b + 5000)//10000
    # Continuous hue weights in [0,64]. Achromatic colors receive tone only.
    warm = max(0, min(64, r-g, 2*(g-b)))
    leaf = max(0, min(64, g-r, g-b))
    sky = max(0, min(64, b-g, g-r))
    if key == "gold200":
        # Keep the amber character. Add separation in blues and soften greens.
        delta = (2*warm + 3*leaf - 4*sky, 2*warm - 2*leaf, -2*warm + 2*leaf + 7*sky)
    elif key == "portra400":
        # Reduce red-orange chroma, especially in the darker midtones.
        delta = (-7*warm + 3*leaf, warm - 2*leaf, 9*warm + 4*leaf)
    elif key == "c200":
        # Move yellow greens toward cooler foliage and calm orange and cyan.
        delta = (-8*leaf - 5*warm, -3*sky, 8*leaf + 7*warm + 4*sky)
    else:
        raise ValueError("unknown daylight source")
    lift = tone(key, y)
    # Bound the common shift before channel clipping so saturated areas
    # retain hue and leave room for the stock grain.
    rgb = [v + (d+32)//64 for v, d in zip((r, g, b), delta)]
    lift = max(7-min(rgb), min(247-max(rgb), lift))
    return tuple(v+lift for v in rgb)


def bake_daylight(key, raw):
    if len(raw) != 13**3*3:
        raise ValueError("expected a 13-cube RGB8 source")
    return bytes(v for i in range(0, len(raw), 3) for v in knot(key, *raw[i:i+3]))
