"""Original display-RGB artistic models for six GC Camera stocks.

No external table or film measurement is used. Tone knots and color
coefficients are authored for this app; they are independent of the M-Film
RAW lab model. Grain/spatial effects remain in the runtime renderer.
"""
from itertools import product

# x at uniformly spaced 0, 1/6, ... 1. Tone curves preserve monotonicity.
# Each color recipe: tone, saturation, shadow RGB bias, highlight RGB bias,
# (red, green, blue) selective saturation multipliers.
COLOR = {
    "superia400": ((.025,.13,.29,.49,.69,.87,.98), 1.06,
                   (-.014,.017,.018), (.015,.008,-.025), (1.05,1.12,.92)),
    "velvia50": ((.0,.076,.215,.47,.76,.94,1.), 1.31,
                 (-.012,-.008,.008), (.018,.006,-.012), (1.12,1.08,1.16)),
    "cinestill800t": ((.025,.135,.275,.455,.655,.83,.96), .89,
                    (-.024,.012,.044), (.035,.009,-.026), (1.08,.84,.90)),
    "cinestill400t": ((.035,.145,.30,.49,.68,.86,.97), .94,
                    (-.022,.006,.030), (.024,.016,-.016), (1.04,.91,.92)),
}
# Mix display channels to mimic filter response artistically, not measured
# spectral sensitivity. Keep true neutral RGB output for every input.
MONO = {
    "hp5": ((.018,.13,.29,.485,.69,.86,.985), (.34,.48,.18)),
    "trix400": ((.005,.09,.24,.49,.74,.92,.99), (.42,.43,.15)),
}
MODELS = [
    ("superia400","Fujicolor Superia 400","neg"),
    ("velvia50","Fujichrome Velvia 50","slide"),
    ("hp5","Ilford HP5 Plus 400","bw"),
    ("trix400","Kodak Tri-X 400","bw"),
    ("cinestill800t","CineStill 800T","cine"),
    ("cinestill400t","CineStill 400T","cine"),
]

def clip(v):
    return min(1., max(0., v))

def curve(x, knots):
    q=clip(x)*6
    i=min(int(q),5)
    return knots[i]+(q-i)*(knots[i+1]-knots[i])

def grade(key, rgb):
    if key in MONO:
        knots, weights=MONO[key]
        return (curve(sum(a*b for a,b in zip(rgb,weights)),knots),)*3
    knots, sat, shadow, highlight, selective=COLOR[key]
    rgb=tuple(curve(x,knots) for x in rgb)
    y=sum(a*b for a,b in zip(rgb,(.2126,.7152,.0722)))
    # Soft chroma restraint near the ends helps preserve usable highlights.
    chroma=max(rgb)-min(rgb)
    strength=sat*(.82+.18*min(1.,4*y*(1-y)))
    # Channel dominance provides a smooth hue-local saturation change.
    pick=[max(0.,v-y) for v in rgb]
    total=sum(pick)
    local=(sum(a*b for a,b in zip(pick,selective))/total) if total>1e-9 else 1.
    strength*=1. + (local-1.)*chroma
    return tuple(clip(y+(v-y)*strength+s*(1-y)**2+h*y*y)
                 for v,s,h in zip(rgb,shadow,highlight))

def bake(key, edge=13):
    result=bytearray()
    # .cube ordering, red changes fastest.
    for b,g,r in product(range(edge),repeat=3):
        result.extend(int(clip(v)*255+.5) for v in grade(key,(r/(edge-1),g/(edge-1),b/(edge-1))))
    return bytes(result)
