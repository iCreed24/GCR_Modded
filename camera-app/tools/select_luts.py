"""GC Select. Bake display-referred response into existing RGB8 tables.
Derived tables retain the spektrafilm / M-Film CC BY-SA 4.0 terms.
"""
# Parent, shadow lift, midtone offset, shoulder compression, warm protection,
# green and blue separation, chroma reduction in the toe (percent).
PROFILES = {
    "gold200": ("gold200daylight", 3, 1, 9, 10, 5, 8, 25),
    "portra400": ("portra400daylight", 4, 2, 8, 15, 2, 3, 27),
    "c200": ("c200daylight", 2, -1, 10, 12, 9, 5, 23),
    "vision500t": ("vision500tprint", 5, 2, 12, 8, 3, 6, 40),
}


def ease(x, lo, hi):
    t = min(1., max(0., (x-lo)/(hi-lo)))
    return t*t*(3-2*t)


def knot(key, r, g, b):
    _, lift, mid, shoulder, protect, greens, blues, toe = PROFILES[key]
    y = (2126*r + 7152*g + 722*b)/10000
    low = 1-ease(y, 26, 108)
    high = ease(y, 156, 250)
    target = y + ease(y, 14, 55)*(low*lift + (1-low)*mid) - high*shoulder
    # Taper chroma at both extremes. Orange is a hue proxy, never a face detector.
    warm = ease(r-g, 0, 48)*ease(g-b, 0, 24)*(1-ease(r-b, 110, 180))
    leaf = ease(min(g-r, g-b), 0, 55)
    sky = ease(min(b-g, g-r), 0, 54)
    sat = 1-(toe*low + 26*high)/100
    sat *= 1+(1-low)*(1-high)*(greens*leaf + blues*sky - protect*warm)/100
    # Fade residual color in nearly white highlights, leaving tinted light intact.
    sat *= 1-.85*high*(1-ease(max(r,g,b)-min(r,g,b), 4, 32))
    # Compress the whole color vector when any channel runs out of room.
    for v in (r,g,b):
        if v > y:
            sat = min(sat, (244-target)/(v-y))
        elif v < y:
            sat = min(sat, (target-8)/(y-v))
    return tuple(int(target + (v-y)*sat + .5) for v in (r,g,b))


def bake_select(key, raw):
    if len(raw) != 13**3*3:
        raise ValueError("expected RGB8 13-cube")
    return bytes(v for i in range(0, len(raw), 3) for v in knot(key, *raw[i:i+3]))
