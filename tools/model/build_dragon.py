"""Generates the Age of Dragons GeckoLib dragon: geometry, animations and the five tier textures.

This script is the single source of truth for the model's shape. It writes:
  src/main/resources/assets/age_of_dragons/geo/entity/dragon.geo.json            (Bedrock geometry, box UV)
  src/main/resources/assets/age_of_dragons/animations/entity/dragon.animation.json
  src/main/resources/assets/age_of_dragons/textures/entity/dragon/tier_{1..5}.png
  src/main/resources/assets/age_of_dragons/textures/item/dragon_scale.png

Then tools/blockbench/build_bbmodel.mjs loads these into Blockbench (GeckoLib plugin) and saves
blockbench/dragon.bbmodel, which you can open in Blockbench to keep editing by hand.

Coordinates are Bedrock geometry pixels (16 = one block). The dragon faces -Z (north in Blockbench);
+X is the dragon's left side. Usage: python3 tools/model/build_dragon.py
"""
import json
import pathlib
import random

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/age_of_dragons"
TEX_SIZE = 128

# --------------------------------------------------------------------------------------------- geometry
# Each bone: name, parent, pivot, optional rest rotation, cubes. Each cube: origin, size, material, uv key.
# Cubes sharing a uv key share texture space (used for left/right copies).

BONES = []


def bone(name, parent, pivot, cubes=(), rotation=None):
    BONES.append({"name": name, "parent": parent, "pivot": pivot, "rotation": rotation, "cubes": list(cubes)})


def cube(origin, size, material, key=None, inflate=0.0):
    return {"origin": origin, "size": size, "material": material, "key": key, "inflate": inflate}


def mirror_x(origin, size):
    """Mirror a cube across x = 0."""
    return [-(origin[0] + size[0]), origin[1], origin[2]]


bone("root", None, [0, 0, 0])

# Body: 12 wide, 10 tall, 22 long; belly at y = 9.
bone("body", "root", [0, 14, 0], [
    cube([-6, 9, -11], [12, 10, 22], "body"),
    cube([-5, 8, -9], [10, 2, 14], "belly"),
])
bone("spikes", "body", [0, 19, 0], [
    cube([-1, 19, z], [2, 3, 3], "horn", key="spike") for z in (-9, -4, 1, 6)
])

# Neck (two segments) and head, reaching forward (-Z) and up.
bone("neck1", "body", [0, 15, -10], [cube([-3.5, 13, -18], [7, 7, 9], "body")], rotation=[-20, 0, 0])
bone("neck1_spike", "neck1", [0, 20, -14], [cube([-1, 20, -15], [2, 2, 3], "horn", key="spike")])
bone("neck2", "neck1", [0, 16.5, -17], [cube([-3, 14, -25], [6, 6, 9], "body")], rotation=[-15, 0, 0])
bone("neck2_spike", "neck2", [0, 20, -21], [cube([-1, 20, -22], [2, 2, 3], "horn", key="spike")])
bone("head", "neck2", [0, 17, -24], [
    cube([-4, 14, -31], [8, 7, 8], "head"),
    cube([-3, 15, -38], [6, 4, 7], "snout"),
], rotation=[30, 0, 0])
bone("horn_left", "head", [2.5, 20, -26], [cube([1.5, 19.5, -27], [2, 2, 8], "horn", key="horn")], rotation=[-25, 15, 0])
bone("horn_right", "head", [-2.5, 20, -26], [cube(mirror_x([1.5, 19.5, -27], [2, 2, 8]), [2, 2, 8], "horn", key="horn")],
     rotation=[-25, -15, 0])
bone("jaw", "head", [0, 15, -30], [
    cube([-2.5, 13, -37], [5, 2, 8], "jaw"),
    cube([-2.5, 15, -37], [5, 1, 1], "tooth", key="teeth"),
])

# Tail: four segments and a spade, getting thinner toward +Z.
tail_segments = [
    ("tail1", "body", [0, 15, 10], [-4, 11, 10], [8, 7, 10]),
    ("tail2", "tail1", [0, 14.5, 19], [-3, 12, 19], [6, 5, 10]),
    ("tail3", "tail2", [0, 14, 28], [-2, 12.5, 28], [4, 4, 10]),
    ("tail4", "tail3", [0, 14, 37], [-1.5, 13, 37], [3, 3, 9]),
]
for name, parent, pivot, origin, size in tail_segments:
    bone(name, parent, pivot, [cube(origin, size, "body")], rotation=[-8, 0, 0] if name == "tail1" else None)
bone("tail_spade", "tail4", [0, 14.5, 45], [cube([-3, 14, 44], [6, 1, 5], "horn")])

# Legs: thigh -> shin -> foot. Front legs at z = -6, back legs at z = 7.
def leg(side, front):
    sign = 1 if side == "left" else -1
    prefix = f"{'front' if front else 'back'}_{side}_leg"
    if front:
        thigh = ([4, 4, -8], [4, 8, 4], [6 * sign, 11, -6])
        shin = ([4.5, 1, -7.5], [3, 4, 3], [6 * sign, 5, -6])
        foot = ([4, 0, -10], [4, 1, 5])
    else:
        thigh = ([4, 5, 4], [5, 9, 6], [6.5 * sign, 13, 7])
        shin = ([5, 1, 5.5], [3, 5, 3], [6.5 * sign, 6, 7])
        foot = ([4.5, 0, 3], [4, 1, 5])

    def place(origin, size):
        return origin if sign == 1 else mirror_x(origin, size)

    kind = "front" if front else "back"
    bone(prefix, "body", thigh[2], [cube(place(*thigh[:2]), thigh[1], "body", key=f"{kind}_thigh")])
    bone(prefix + "_lower", prefix, shin[2], [
        cube(place(*shin[:2]), shin[1], "body", key=f"{kind}_shin"),
        cube(place(*foot), foot[1], "claw", key=f"{kind}_foot"),
    ])


for front in (True, False):
    for side in ("left", "right"):
        leg(side, front)

# Wings: arm + membrane, then a forearm segment with the outer membrane. Span 32 px per side at rest.
def wing(side):
    sign = 1 if side == "left" else -1

    def place(origin, size):
        return origin if sign == 1 else mirror_x(origin, size)

    bone(f"wing_{side}", "body", [6 * sign, 18, -6], [
        cube(place([5, 17, -7], [13, 2, 2]), [13, 2, 2], "horn", key="wing_arm"),
        cube(place([6, 17.5, -5], [12, 0, 14]), [12, 0, 14], "membrane", key="wing_inner"),
    ])
    bone(f"wing_{side}_tip", f"wing_{side}", [18 * sign, 18, -6], [
        cube(place([18, 17.25, -6.5], [14, 1.5, 1.5]), [14, 1.5, 1.5], "horn", key="wing_forearm"),
        cube(place([18, 17.5, -5], [14, 0, 12]), [14, 0, 12], "membrane", key="wing_outer"),
        cube(place([31, 17, -8], [3, 1, 3]), [3, 1, 3], "claw", key="wing_claw"),
    ])


wing("left")
wing("right")


# --------------------------------------------------------------------------------------------- UV packing
def box_uv_size(size):
    w, h, d = (max(0, int(round(s))) for s in size)
    # Zero-thickness planes still need a 1 px tall side strip so faces don't collapse.
    return 2 * (w + d), d + max(h, 0)


def pack_uvs():
    """Shelf-pack every distinct cube (by uv key) into the texture. Returns {key: (u, v)}."""
    entries = {}
    for b in BONES:
        for i, c in enumerate(b["cubes"]):
            key = c["key"] or f"{b['name']}#{i}"
            c["key"] = key
            entries.setdefault(key, (box_uv_size(c["size"]), c))
    order = sorted(entries.items(), key=lambda kv: (-kv[1][0][1], -kv[1][0][0]))
    uvs, x, y, row_h = {}, 0, 0, 0
    for key, ((w, h), _) in order:
        if x + w > TEX_SIZE:
            x, y, row_h = 0, y + row_h, 0
        if y + h > TEX_SIZE:
            raise SystemExit(f"texture {TEX_SIZE}px too small for the model's UVs")
        uvs[key] = (x, y)
        x += w
        row_h = max(row_h, h)
    return uvs, entries


UVS, UV_ENTRIES = pack_uvs()


def geometry_json():
    bones = []
    for b in BONES:
        out = {"name": b["name"], "pivot": b["pivot"]}
        if b["parent"]:
            out["parent"] = b["parent"]
        if b["rotation"]:
            out["rotation"] = b["rotation"]
        if b["cubes"]:
            out["cubes"] = []
            for c in b["cubes"]:
                cj = {"origin": c["origin"], "size": c["size"], "uv": list(UVS[c["key"]])}
                if c["inflate"]:
                    cj["inflate"] = c["inflate"]
                out["cubes"].append(cj)
        bones.append(out)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry.dragon",
                "texture_width": TEX_SIZE,
                "texture_height": TEX_SIZE,
                "visible_bounds_width": 6,
                "visible_bounds_height": 4,
                "visible_bounds_offset": [0, 1.5, 0],
            },
            "bones": bones,
        }],
    }


# --------------------------------------------------------------------------------------------- textures
PALETTES = {
    # tier: base, belly, membrane, horn, claw, eye
    1: dict(base=(70, 132, 60), belly=(204, 222, 128), membrane=(104, 150, 78), horn=(232, 222, 188), claw=(60, 56, 48), eye=(255, 214, 48)),
    2: dict(base=(44, 94, 160), belly=(162, 212, 240), membrane=(70, 120, 176), horn=(222, 232, 242), claw=(40, 44, 60), eye=(120, 255, 250)),
    3: dict(base=(150, 34, 28), belly=(240, 150, 60), membrane=(178, 66, 44), horn=(66, 44, 34), claw=(34, 24, 20), eye=(255, 205, 0)),
    4: dict(base=(46, 34, 66), belly=(124, 84, 164), membrane=(84, 54, 116), horn=(206, 176, 255), claw=(24, 18, 30), eye=(214, 104, 255)),
    5: dict(base=(186, 140, 34), belly=(255, 240, 170), membrane=(160, 104, 32), horn=(255, 250, 232), claw=(90, 60, 20), eye=(100, 222, 255)),
}


def shade(color, factor):
    return tuple(max(0, min(255, int(round(c * factor)))) for c in color)


def mix(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def face_rects(u, v, size):
    w, h, d = (int(round(s)) for s in size)
    return {
        "up": (u + d, v, w, d),
        "down": (u + d + w, v, w, d),
        "east": (u, v + d, d, h),
        "north": (u + d, v + d, w, h),
        "west": (u + d + w, v + d, d, h),
        "south": (u + 2 * d + w, v + d, w, h),
    }


def paint_rect(img, rect, fn):
    x0, y0, w, h = rect
    for y in range(h):
        for x in range(w):
            px, py = x0 + x, y0 + y
            if 0 <= px < TEX_SIZE and 0 <= py < TEX_SIZE:
                img.putpixel((px, py), fn(x, y, w, h) + (255,))


def scale_pattern(base, rng, x, y, strength=1.0):
    """Overlapping-scale look: darker crescent at the bottom of each 2x2 scale, plus noise."""
    offset = (y // 2) % 2
    edge = (y % 2 == 1) and ((x + offset) % 2 == 0)
    f = 0.92 + rng.random() * 0.14
    if edge:
        f *= 1.0 - 0.22 * strength
    return shade(base, f)


def paint_texture(tier):
    pal = PALETTES[tier]
    rng = random.Random(1000 + tier)
    img = Image.new("RGBA", (TEX_SIZE, TEX_SIZE), (0, 0, 0, 0))
    for key, ((_, _), c) in UV_ENTRIES.items():
        u, v = UVS[key]
        rects = face_rects(u, v, c["size"])
        mat = c["material"]
        if mat in ("body", "head", "snout", "jaw"):
            dark = shade(pal["base"], 0.78)
            paint_rect(img, rects["up"], lambda x, y, w, h: scale_pattern(dark, rng, x, y))
            paint_rect(img, rects["down"], lambda x, y, w, h: shade(pal["belly"], 0.9 + rng.random() * 0.1)
                       if (y % 3) else shade(pal["belly"], 0.78))
            for side in ("east", "west", "north", "south"):
                # Sides blend from back color (top) to belly color (bottom rows).
                paint_rect(img, rects[side], lambda x, y, w, h: scale_pattern(
                    mix(pal["base"], pal["belly"], max(0.0, (y + 1) / max(h, 1) - 0.65) * 2.2), rng, x, y))
            if mat == "head":
                eye_glow = pal["eye"]
                w, h, d = (int(round(s)) for s in c["size"])
                ex, ey, _, _ = rects["east"]
                wx, wy, _, _ = rects["west"]
                for dx, dy, col in ((d - 3, 2, eye_glow), (d - 2, 2, shade(eye_glow, 0.7)), (d - 3, 1, shade(pal["base"], 0.5)),
                                    (d - 2, 1, shade(pal["base"], 0.5))):
                    img.putpixel((ex + dx, ey + dy), col + (255,))
                    img.putpixel((wx + (d - 1 - dx), wy + dy), col + (255,))
            if mat == "snout":
                nx, ny, nw, _ = rects["north"]
                for dx in (1, nw - 2):
                    img.putpixel((nx + dx, ny + 1), (20, 14, 12, 255))
            if mat == "jaw":
                paint_rect(img, rects["up"], lambda x, y, w, h: (150, 40, 50))  # inside of the mouth
        elif mat == "belly":
            for side, rect in rects.items():
                paint_rect(img, rect, lambda x, y, w, h: shade(pal["belly"], 0.95 if y % 3 else 0.8))
        elif mat == "membrane":
            # Wing membrane: translucent-looking color with darker veins.
            for side, rect in rects.items():
                paint_rect(img, rect, lambda x, y, w, h: shade(pal["membrane"], 0.62)
                           if (x % 5 == 0 or (x + y) % 11 == 0) else shade(pal["membrane"], 0.9 + rng.random() * 0.12))
        elif mat in ("horn", "tooth"):
            base = pal["horn"] if mat == "horn" else (245, 240, 225)
            for side, rect in rects.items():
                paint_rect(img, rect, lambda x, y, w, h: shade(base, 0.82 + rng.random() * 0.18))
        elif mat == "claw":
            for side, rect in rects.items():
                paint_rect(img, rect, lambda x, y, w, h: shade(pal["claw"], 0.85 + rng.random() * 0.3))
    return img


def paint_scale_item():
    """16x16 dragon scale item: a pointed scale shape with a highlight."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    base, dark, light = (52, 140, 74), (26, 80, 44), (150, 220, 140)
    for y in range(16):
        half = int(min(y + 1, 16 - y) * 0.55) if y < 13 else max(0, 15 - y)
        for x in range(8 - half, 8 + half):
            col = base
            if x == 8 - half or x == 8 + half - 1 or y == 15:
                col = dark
            elif x < 8 and y < 9 and (x + y) % 3 == 0:
                col = light
            img.putpixel((x, y), col + (255,))
    return img


# --------------------------------------------------------------------------------------------- animations
# Animation rotations are ADDED to each bone's rest rotation (neck1 -20, neck2 -15, head +30, tail1 -8), so the
# values below are offsets from the rest pose. Sign conventions as seen in Blockbench: +X rotation lifts parts that
# point toward +Z (tail) and lowers parts that point toward -Z (neck, jaw).
def wave(speed, amp, phase=0.0, offset=0.0):
    """Molang sine (degrees) on the animation clock."""
    p = f" - {phase}" if phase else ""
    o = f"{offset} + " if offset else ""
    return f"{o}math.sin((query.anim_time{p}) * {speed}) * {amp}"


# Wings folded against the flanks while on the ground.
FOLD = {"wing_left": [0, -40, 70], "wing_left_tip": [0, 0, -150], "wing_right": [0, 40, -70], "wing_right_tip": [0, 0, 150]}


def folded_wings(breathe=0.0):
    bones = {name: {"rotation": list(rot)} for name, rot in FOLD.items()}
    if breathe:
        bones["wing_left"]["rotation"][2] = wave(90, breathe, offset=FOLD["wing_left"][2])
        bones["wing_right"]["rotation"][2] = wave(90, -breathe, offset=FOLD["wing_right"][2])
    return bones


def tail_sway(speed, amp, pitch=0.0):
    return {name: {"rotation": [pitch, wave(speed, amp + 2 * i, phase=0.15 * i), 0]}
            for i, name in enumerate(["tail1", "tail2", "tail3", "tail4"])}


def animations():
    anims = {}

    idle = folded_wings(breathe=2)
    idle.update({
        "neck1": {"rotation": [wave(90, 3), 0, 0]},
        "head": {"rotation": [wave(90, -2, phase=0.3), wave(45, 6), 0]},
        "body": {"position": [0, wave(90, 0.3), 0]},
    })
    idle.update(tail_sway(60, 4))
    anims["animation.dragon.idle"] = {"loop": True, "animation_length": 4.0, "bones": idle}

    walk = folded_wings()
    walk.update({
        "front_left_leg": {"rotation": [wave(360, 28), 0, 0]},
        "front_right_leg": {"rotation": [wave(360, -28), 0, 0]},
        "back_left_leg": {"rotation": [wave(360, -26), 0, 0]},
        "back_right_leg": {"rotation": [wave(360, 26), 0, 0]},
        "front_left_leg_lower": {"rotation": [wave(360, 15, phase=0.12, offset=-8), 0, 0]},
        "front_right_leg_lower": {"rotation": [wave(360, -15, phase=0.12, offset=-8), 0, 0]},
        "back_left_leg_lower": {"rotation": [wave(360, -15, phase=0.12, offset=8), 0, 0]},
        "back_right_leg_lower": {"rotation": [wave(360, 15, phase=0.12, offset=8), 0, 0]},
        "body": {"rotation": [0, wave(360, 3), 0], "position": [0, wave(720, 0.4), 0]},
        "neck1": {"rotation": [wave(720, 3), wave(360, -4), 0]},
    })
    walk.update(tail_sway(360, 6))
    anims["animation.dragon.walk"] = {"loop": True, "animation_length": 1.0, "bones": walk}

    # Legs tucked in flight: front legs forward (-X), hind legs trailing back (+X).
    tuck = {"front_left_leg": {"rotation": [-45, 0, 0]}, "front_right_leg": {"rotation": [-45, 0, 0]},
            "back_left_leg": {"rotation": [60, 0, 0]}, "back_right_leg": {"rotation": [60, 0, 0]}}
    fly = {
        "wing_left": {"rotation": [0, 0, wave(300, 40, offset=-5)]},
        "wing_right": {"rotation": [0, 0, wave(300, -40, offset=5)]},
        "wing_left_tip": {"rotation": [0, 0, wave(300, 25, phase=0.12)]},
        "wing_right_tip": {"rotation": [0, 0, wave(300, -25, phase=0.12)]},
        "body": {"position": [0, wave(300, 0.8, phase=0.1), 0]},
        "neck1": {"rotation": [15, 0, 0]},   # stretch the neck out forward
        "head": {"rotation": [-10, 0, 0]},
    }
    fly.update(tuck)
    fly.update(tail_sway(150, 5, pitch=8))  # tail straight out behind
    anims["animation.dragon.fly"] = {"loop": True, "animation_length": 1.2, "bones": fly}

    hover = {
        "wing_left": {"rotation": [wave(400, 10), 0, wave(400, 50, offset=-10)]},
        "wing_right": {"rotation": [wave(400, 10), 0, wave(400, -50, offset=10)]},
        "wing_left_tip": {"rotation": [0, 0, wave(400, 30, phase=0.08)]},
        "wing_right_tip": {"rotation": [0, 0, wave(400, -30, phase=0.08)]},
        "body": {"rotation": [-18, 0, 0], "position": [0, wave(400, 1.0, phase=0.1), 0]},
        "neck1": {"rotation": [12, 0, 0]},
        "head": {"rotation": [8, 0, 0]},
        "front_left_leg": {"rotation": [20, 0, 0]}, "front_right_leg": {"rotation": [20, 0, 0]},
        "back_left_leg": {"rotation": [25, 0, 0]}, "back_right_leg": {"rotation": [25, 0, 0]},
    }
    hover.update(tail_sway(120, 6, pitch=-12))
    anims["animation.dragon.hover"] = {"loop": True, "animation_length": 0.9, "bones": hover}

    anims["animation.dragon.breath"] = {"loop": True, "animation_length": 1.0, "bones": {
        "neck1": {"rotation": [15, 0, 0]},
        "neck2": {"rotation": [5, 0, 0]},
        "head": {"rotation": [wave(720, 2, offset=-18), 0, 0]},
        "jaw": {"rotation": [wave(1080, 4, offset=38), 0, 0]},
    }}

    anims["animation.dragon.bite"] = {"loop": False, "animation_length": 0.5, "bones": {
        "neck1": {"rotation": {"0.0": [0, 0, 0], "0.15": [-14, 0, 0], "0.3": [22, 0, 0], "0.5": [0, 0, 0]}},
        "head": {"rotation": {"0.0": [0, 0, 0], "0.15": [-20, 0, 0], "0.3": [12, 0, 0], "0.5": [0, 0, 0]}},
        "jaw": {"rotation": {"0.0": [0, 0, 0], "0.15": [45, 0, 0], "0.25": [0, 0, 0], "0.5": [0, 0, 0]}},
    }}

    spread = {"wing_left": [0, 0, -20], "wing_right": [0, 0, 20], "wing_left_tip": [0, 0, 10], "wing_right_tip": [0, 0, -10]}
    roar = {
        "neck1": {"rotation": {"0.0": [0, 0, 0], "0.4": [-22, 0, 0], "1.6": [-22, 0, 0], "2.0": [0, 0, 0]}},
        "head": {"rotation": {"0.0": [0, 0, 0], "0.4": [-35, 0, 0], "1.6": [-35, 0, 0], "2.0": [0, 0, 0]}},
        "jaw": {"rotation": {"0.0": [0, 0, 0], "0.4": [50, 0, 0], "1.6": [50, 0, 0], "2.0": [0, 0, 0]}},
    }
    for name, rot in spread.items():
        roar[name] = {"rotation": {"0.0": FOLD[name], "0.5": rot, "1.5": rot, "2.0": FOLD[name]}}
    anims["animation.dragon.roar"] = {"loop": False, "animation_length": 2.0, "bones": roar}
    return {"format_version": "1.8.0", "animations": anims}


# --------------------------------------------------------------------------------------------- main
def main():
    (ASSETS / "geo/entity").mkdir(parents=True, exist_ok=True)
    (ASSETS / "animations/entity").mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/entity/dragon").mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/item").mkdir(parents=True, exist_ok=True)

    (ASSETS / "geo/entity/dragon.geo.json").write_text(json.dumps(geometry_json(), indent=2) + "\n")
    (ASSETS / "animations/entity/dragon.animation.json").write_text(json.dumps(animations(), indent=2) + "\n")
    for tier in PALETTES:
        paint_texture(tier).save(ASSETS / f"textures/entity/dragon/tier_{tier}.png")
    paint_scale_item().save(ASSETS / "textures/item/dragon_scale.png")
    used = max(v + box_uv_size(UV_ENTRIES[k][1]["size"])[1] for k, (u, v) in UVS.items())
    print(f"{len(BONES)} bones, {sum(len(b['cubes']) for b in BONES)} cubes, UV rows used: {used}/{TEX_SIZE}")


if __name__ == "__main__":
    main()
