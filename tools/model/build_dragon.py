"""Generates the five Age of Dragons GeckoLib dragon models: geometry, textures, glow masks and shared animations.

Each tier has its own model so the tiers look different, not just bigger:
  1 Whelp           baby proportions: big head and eyes, stubby wings, horn nubs
  2 Drake           sleek: swept-back horns, ear fins, tail fin and spade
  3 Wyrm            muscular: four horns, cheek spikes, big dorsal spikes, spiked spade tail
  4 Elder Dragon    armored: six-horn crown, chin spikes, armor plates, four-fingered wings, bladed tail, scars
  5 Ancient Dragon  colossal: eight-horn crown and nose horn, neck frills, heavy plates, tattered wings, spiked club
                    tail, glowing veins

Models are built at 2x resolution (32 model pixels per block). The renderer draws them at half size, so they are
the same size in game as a vanilla-resolution model but with twice the detail. Wing membranes, fins and frills are
flat planes whose outlines come from transparent pixels (GeckoLib renders entities cutout and double-sided).

Writes (under src/main/resources/assets/age_of_dragons/):
  geo/entity/dragon_tier_N.geo.json
  textures/entity/dragon/tier_N.png and tier_N_glowmask.png  (glowing eyes, runes and veins)
  animations/entity/dragon.animation.json                    (shared by every tier: same core bone names)
  textures/item/dragon_scale.png

tools/blockbench/build_bbmodel.mjs then loads each tier into Blockbench (GeckoLib plugin) and saves
blockbench/dragon_tier_N.bbmodel for hand editing.

Coordinates are Bedrock geometry pixels. The dragon faces -Z (north in Blockbench); +X is its left side.
Usage: python3 tools/model/build_dragon.py
"""
import json
import math
import pathlib
import random

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/age_of_dragons"
RES = 2  # model pixels per vanilla pixel; DragonRenderer draws at 1 / RES

# How a plane's texture maps onto it (checked against Blockbench renders: tools/blockbench previews).
UP_FLIP_U = False    # 'up' face: texture u runs toward +X (Bedrock up/down face UVs are turned 180 degrees)
UP_FLIP_V = True     # 'up' face: texture v runs toward -Z
EAST_FLIP_U = False  # 'east' face: texture u runs toward +Z
# Bedrock rotations turn the opposite way to the right-hand rule in these coordinates:
# +X tips +Z-pointing parts up, +Y swings +Z toward +X (and +X toward -Z), +Z swings +X down.


# =============================================================================================== model building
class Cube:
    def __init__(self, origin, size, mat, key=None, rotation=None, pivot=None, plane=None):
        self.origin = [float(v) for v in origin]
        self.size = [int(round(v)) for v in size]
        self.mat = mat
        self.key = key
        self.rotation = rotation
        self.pivot = pivot
        self.plane = plane  # None, or {"axis": "y"|"x", "poly": [(a, b), ...]}


class Bone:
    def __init__(self, name, parent, pivot, rotation=None):
        self.name, self.parent, self.pivot, self.rotation = name, parent, [float(v) for v in pivot], rotation
        self.cubes = []

    def box(self, center_x, y0, center_z, w, h, d, mat, key=None, rotation=None, pivot=None):
        """Adds a box-UV cube centered on x/z, starting at y0."""
        w, h, d = (max(1, int(round(v))) for v in (w, h, d))
        self.cubes.append(Cube([center_x - w / 2, y0, center_z - d / 2], [w, h, d], mat, key, rotation, pivot))
        return self

    def plane_y(self, y, poly, mat, key, rotation=None, pivot=None):
        """Horizontal plane at height y whose outline is the polygon poly [(x, z), ...]."""
        xs, zs = [p[0] for p in poly], [p[1] for p in poly]
        x0, z0 = math.floor(min(xs)), math.floor(min(zs))
        w, d = math.ceil(max(xs)) - x0, math.ceil(max(zs)) - z0
        self.cubes.append(Cube([x0, y, z0], [w, 0, d], mat, key, rotation, pivot, {"axis": "y", "poly": poly}))

    def plane_x(self, x, poly, mat, key, rotation=None, pivot=None):
        """Vertical plane at x whose outline is the polygon poly [(z, y), ...]."""
        zs, ys = [p[0] for p in poly], [p[1] for p in poly]
        z0, y0 = math.floor(min(zs)), math.floor(min(ys))
        d, h = math.ceil(max(zs)) - z0, math.ceil(max(ys)) - y0
        self.cubes.append(Cube([x, y0, z0], [0, h, d], mat, key, rotation, pivot, {"axis": "x", "poly": poly}))


class Model:
    def __init__(self, tier):
        self.tier = tier
        self.bones = []
        self.uid = 0

    def bone(self, name, parent, pivot, rotation=None):
        b = Bone(name, parent, pivot, rotation)
        self.bones.append(b)
        return b

    def key(self, prefix):
        self.uid += 1
        return f"{prefix}#{self.uid}"


def mirror_rot(rot, s):
    return None if rot is None else [rot[0], rot[1] * s, rot[2] * s]


def spike(bone, x, y, z, size, lean, mat="spike", key=None, roll=0.0, heights=(1.0, 0.8, 0.6)):
    """A tapering spike standing on (x, y, z), leaning back by `lean` degrees (and sideways by `roll`)."""
    pivot = [x, y, z]
    rot = [-lean, 0, roll]
    widths = [size, max(1, size * 0.65), max(1, size * 0.35)]
    y0 = y
    for i, (w, hf) in enumerate(zip(widths, heights)):
        h = max(1, round(size * hf))
        bone.box(x, y0, z, w, h, w, (mat, i, 3), key=f"{key}_{i}" if key else None, rotation=rot, pivot=pivot)
        y0 += h


def horn(model, parent, name, base, yaw, pitch, segments, curve, s):
    """A curved horn built from chained bones. Unrotated it points straight back (+Z) from `base`."""
    x, y, z = base
    prev = parent
    for i, (w, length) in enumerate(segments):
        rot = [pitch if i == 0 else curve, (yaw * s) if i == 0 else 0, 0]
        b = model.bone(f"{name}_{i + 1}", prev, [x, y, z], rot)
        b.box(x, y - w / 2, z + length / 2 - 0.5, w, w, length + 1, ("horn", i, len(segments)), key=f"{name.rsplit('_', 1)[0]}_{i}")
        z += length
        prev = b.name


def bezier(p0, p1, p2, steps=8):
    pts = []
    for i in range(1, steps + 1):
        t = i / steps
        a = (1 - t) ** 2
        b = 2 * (1 - t) * t
        c = t * t
        pts.append((a * p0[0] + b * p1[0] + c * p2[0], a * p0[1] + b * p1[1] + c * p2[1]))
    return pts


def scallop(p_from, p_to, toward, depth):
    """Concave membrane edge from p_from to p_to, pulled toward `toward` by `depth`."""
    mid = ((p_from[0] + p_to[0]) / 2, (p_from[1] + p_to[1]) / 2)
    ctrl = (mid[0] + (toward[0] - mid[0]) * depth, mid[1] + (toward[1] - mid[1]) * depth)
    return bezier(p_from, ctrl, p_to)


# =============================================================================================== tier designs
DESIGNS = {
    1: dict(
        name="whelp", chest=(22, 20, 20), hips=(20, 18, 18), leg_h=13,
        neck=[(13, 13, 7), (12, 12, 7)], neck_rest=(-15, -10), head_rest=20,
        skull=(17, 15, 15), snout=(12, 8, 9), eye=4,
        horns=[dict(at=(5, 0.9, 0.75), yaw=12, pitch=45, segs=[(3, 3), (2, 2)], curve=10)],
        brow=False, cheek=0, chin=0, nose_horn=False, ear_fins=False, neck_frill=False,
        spike=2, neck_spikes=1, tail_spikes=1,
        tail=[(14, 12, 12), (11, 9, 12), (8, 7, 12), (5, 5, 11)], tail_tip="nub", tail_fin=False,
        front=dict(upper=(7, 12, 8), lower=(6, 10, 6), toe=4), back=dict(upper=(9, 13, 11), lower=(6, 9, 6), toe=4),
        wing=dict(arm=12, fore=12, fingers=[(12, 16), (42, 15), (72, 12)], thick=3, trail=0.3),
        armor=0, tattered=False, scars=False,
    ),
    2: dict(
        name="drake", chest=(22, 20, 22), hips=(20, 18, 24), leg_h=17,
        neck=[(12, 12, 13), (11, 11, 13)], neck_rest=(-20, -15), head_rest=30,
        skull=(13, 11, 14), snout=(10, 7, 16), eye=3,
        horns=[dict(at=(4, 0.9, 0.85), yaw=10, pitch=22, segs=[(3, 6), (3, 5), (2, 5), (1, 4)], curve=6)],
        brow=True, cheek=0, chin=0, nose_horn=False, ear_fins=True, neck_frill=False,
        spike=3, neck_spikes=2, tail_spikes=2,
        tail=[(14, 12, 18), (11, 9, 18), (8, 7, 18), (5, 5, 18)], tail_tip="spade", tail_fin=True,
        front=dict(upper=(7, 14, 8), lower=(6, 12, 6), toe=5), back=dict(upper=(9, 15, 12), lower=(6, 11, 6), toe=5),
        wing=dict(arm=20, fore=22, fingers=[(12, 34), (40, 31), (68, 25)], thick=3, trail=0.32),
        armor=0, tattered=False, scars=False,
    ),
    3: dict(
        name="wyrm", chest=(24, 22, 22), hips=(22, 20, 22), leg_h=19,
        neck=[(14, 14, 14), (12, 12, 14)], neck_rest=(-20, -15), head_rest=30,
        skull=(14, 12, 15), snout=(11, 8, 17), eye=3,
        horns=[dict(at=(5, 0.95, 0.8), yaw=14, pitch=30, segs=[(4, 7), (3, 6), (3, 5), (2, 4), (1, 3)], curve=10),
               dict(at=(7, 0.55, 0.95), yaw=38, pitch=4, segs=[(2, 4), (2, 3), (1, 3)], curve=-6)],
        brow=True, cheek=2, chin=0, nose_horn=False, ear_fins=False, neck_frill=False,
        spike=4, neck_spikes=2, tail_spikes=3,
        tail=[(16, 14, 20), (12, 11, 20), (9, 8, 20), (6, 6, 20)], tail_tip="spade_spikes", tail_fin=False,
        front=dict(upper=(8, 15, 9), lower=(7, 13, 7), toe=5), back=dict(upper=(10, 16, 13), lower=(7, 12, 7), toe=5),
        wing=dict(arm=22, fore=24, fingers=[(12, 40), (38, 37), (64, 30)], thick=4, trail=0.32),
        armor=0, tattered=False, scars=False,
    ),
    4: dict(
        name="elder", chest=(26, 24, 24), hips=(24, 22, 24), leg_h=20,
        neck=[(15, 15, 16), (13, 13, 16)], neck_rest=(-22, -16), head_rest=33,
        skull=(15, 13, 16), snout=(12, 9, 18), eye=3,
        horns=[dict(at=(5, 0.95, 0.8), yaw=16, pitch=26, segs=[(5, 8), (4, 7), (3, 6), (2, 5), (1, 4)], curve=12),
               dict(at=(7, 0.75, 0.9), yaw=34, pitch=12, segs=[(3, 6), (2, 5), (1, 4)], curve=6),
               dict(at=(8, 0.4, 0.95), yaw=58, pitch=-8, segs=[(3, 5), (2, 4), (1, 3)], curve=-8)],
        brow=True, cheek=2, chin=3, nose_horn=False, ear_fins=False, neck_frill=False,
        spike=5, neck_spikes=3, tail_spikes=3,
        tail=[(18, 15, 22), (13, 12, 22), (10, 9, 22), (7, 7, 22)], tail_tip="blade", tail_fin=False,
        front=dict(upper=(9, 16, 10), lower=(8, 13, 8), toe=6), back=dict(upper=(11, 17, 14), lower=(8, 12, 8), toe=6),
        wing=dict(arm=24, fore=26, fingers=[(10, 44), (31, 41), (52, 36), (74, 28)], thick=4, trail=0.3),
        armor=1, tattered=False, scars=True,
    ),
    5: dict(
        name="ancient", chest=(28, 26, 26), hips=(24, 22, 26), leg_h=21,
        neck=[(16, 16, 18), (14, 14, 18)], neck_rest=(-25, -20), head_rest=40,
        skull=(16, 14, 17), snout=(13, 10, 19), eye=3,
        horns=[dict(at=(5, 0.95, 0.78), yaw=16, pitch=30, segs=[(6, 9), (5, 8), (4, 7), (3, 6), (2, 5), (1, 4)], curve=13),
               dict(at=(7, 0.8, 0.88), yaw=30, pitch=14, segs=[(4, 7), (3, 6), (2, 5), (1, 3)], curve=8),
               dict(at=(8, 0.5, 0.92), yaw=48, pitch=-2, segs=[(3, 6), (2, 5), (1, 4)], curve=-10),
               dict(at=(8, 0.2, 0.98), yaw=64, pitch=-14, segs=[(3, 5), (2, 4), (1, 3)], curve=-8)],
        brow=True, cheek=3, chin=4, nose_horn=True, ear_fins=False, neck_frill=True,
        spike=6, neck_spikes=3, tail_spikes=3,
        tail=[(18, 16, 24), (14, 12, 24), (11, 9, 24), (8, 7, 24)], tail_tip="club", tail_fin=False,
        front=dict(upper=(10, 17, 11), lower=(9, 14, 9), toe=7), back=dict(upper=(12, 18, 15), lower=(9, 13, 9), toe=7),
        wing=dict(arm=24, fore=26, fingers=[(10, 44), (30, 42), (50, 37), (72, 29)], thick=5, trail=0.3),
        armor=2, tattered=True, scars=True,
    ),
}


def build(tier):
    D = DESIGNS[tier]
    m = Model(tier)
    cw, ch, cd = D["chest"]
    hw, hh, hd = D["hips"]
    L = D["leg_h"]
    chest_front, chest_back = -cd + 2, 2
    hips_back = 2 + hd
    top = L + ch

    m.bone("root", None, [0, 0, 0])

    # ---------------------------------------------------------------- body
    body = m.bone("body", "root", [0, L + ch / 2, 0])
    body.box(0, L, (chest_front + chest_back) / 2, cw, ch, cd, "body")
    body.box(0, L + 1, (chest_back + hips_back) / 2, hw, hh, hd, "body")
    body.box(0, L + 2, chest_front - 1.5, cw - 4, ch - 5, 3, "body")                 # rounded breast
    body.box(0, L - 1, (chest_front + hips_back) / 2 + 1, cw - 8, 2, cd + hd - 8, "belly")  # belly bulge
    for s in (1, -1):                                                                # shoulder muscles
        body.box(s * (cw / 2 - 4), top - 1, chest_front + 7, 8, 3, 11, "body", key="shoulder")
        body.box(s * (hw / 2 - 3), L + hh - 1, hips_back - 9, 7, 3, 10, "body", key="haunch")
    # dorsal spikes along the back
    z = chest_front + 4
    i = 0
    while z < hips_back - 3:
        y = top if z < chest_back else L + 1 + hh
        size = D["spike"] + (1 if i % 2 == 0 and tier >= 3 else 0)
        spike(body, 0, y - 1, z, size, 28, key=f"dspike{size}")
        z += max(5, D["spike"] + 3)
        i += 1
    # armor plates
    if D["armor"]:
        for s in (1, -1):
            body.box(s * (cw / 2 - 2), top - 4, chest_front + 7, 6, 8, 14, "plate", key="pauldron",
                     rotation=[0, 0, 18 * s], pivot=[s * (cw / 2 - 2), top - 4, chest_front + 7])
            spike(body, s * (cw / 2 + 1), top + 2, chest_front + 7, 3 + D["armor"], 10, mat="spike", key="pspike",
                  roll=35 * s)
            for k in range(3):
                body.box(s * 5, (top if k < 2 else L + hh + 1) - 1, chest_front + 6 + k * 9, 6, 2, 7, "plate", key="backplate")
        for k in range(4):
            body.box(0, L - 2, chest_front + 4 + k * 7, cw - 6, 2, 6, "plate", key="chestplate")

    # ---------------------------------------------------------------- neck & head
    (n1w, n1h, n1l), (n2w, n2h, n2l) = D["neck"]
    p1 = [0, L + ch * 0.72, chest_front + 4]
    neck1 = m.bone("neck1", "body", p1, [D["neck_rest"][0], 0, 0])
    neck1.box(0, p1[1] - n1h / 2, p1[2] - n1l / 2 + 2, n1w, n1h, n1l + 4, "body")
    neck1.box(0, p1[1] - n1h / 2 - 1, p1[2] - n1l / 2 + 1, n1w - 5, 1, n1l, "belly", key="neckbelly")
    p2 = [0, p1[1], p1[2] - n1l]
    neck2 = m.bone("neck2", "neck1", p2, [D["neck_rest"][1], 0, 0])
    neck2.box(0, p2[1] - n2h / 2, p2[2] - n2l / 2 + 2, n2w, n2h, n2l + 4, "body")
    neck2.box(0, p2[1] - n2h / 2 - 1, p2[2] - n2l / 2 + 1, n2w - 5, 1, n2l, "belly", key="neckbelly2")
    for bone, (w, h, l), p in ((neck1, D["neck"][0], p1), (neck2, D["neck"][1], p2)):
        for k in range(D["neck_spikes"]):
            spike(bone, 0, p[1] + h / 2 - 1, p[2] - l * (k + 0.5) / D["neck_spikes"], max(2, D["spike"] - 1), 30,
                  key=f"nspike{D['spike']}")

    sw, sh, sd = D["skull"]
    nw, nh, nd = D["snout"]
    ph = [0, p2[1], p2[2] - n2l + 2]
    # "head" has no rest rotation: GeckoLib overwrites it every frame to turn toward where the dragon looks.
    # "skull" carries the rest pose (levelling the head against the raised neck) and the head animations.
    m.bone("head", "neck2", ph)
    head = m.bone("skull", "head", ph, [D["head_rest"], 0, 0])
    skull_bottom = ph[1] - sh / 2
    skull_front = ph[2] - sd + 3
    head.box(0, skull_bottom, ph[2] - sd / 2 + 3, sw, sh, sd, "skull")
    # snout in two tapering steps: a broad muzzle and a narrower, lower nose
    snout_bottom = skull_bottom + 1
    base_d = round(nd * 0.55)
    tip_d = nd - base_d
    snout_front = skull_front - nd
    head.box(0, snout_bottom, skull_front - base_d / 2, nw, nh, base_d, "snout")
    head.box(0, snout_bottom, skull_front - base_d - tip_d / 2, nw - 2, nh - 1, tip_d, "snout", key="snouttip")
    head.box(0, snout_bottom + nh, skull_front - base_d / 2 + 1, max(2, nw - 6), 1, base_d + 2, "skullpart", key="noseridge")
    for s in (1, -1):
        head.box(s * (nw / 2 - 2.5), snout_bottom + nh - 1, snout_front + 2, 2, 2, 3, "skullpart", key="nostril")
        # cheekbones / jaw muscles behind the mouth
        head.box(s * (sw / 2 + 0.5), skull_bottom + 1, skull_front + sd * 0.55, 2, max(3, sh // 2 - 1), max(4, sd // 3),
                 "skullpart", key="cheekbone")
        # upper teeth hang outside the lower jaw
        for k, tz in enumerate(range(int(snout_front) + 2, int(skull_front) + 2, 3)):
            fang = k == 0
            inset = 1 if tz < skull_front - base_d else 0
            head.box(s * (nw / 2 - 1 - inset), snout_bottom - (3 if fang else 2), tz, 1, 3 if fang else 2, 1, "tooth",
                     key="fang" if fang else "tooth")
        if D["brow"]:
            head.box(s * (sw / 2 - 2.5), skull_bottom + sh - 1, skull_front + 3, 4, 3, 7, "skullpart", key="brow",
                     rotation=[0, 0, -12 * s], pivot=[s * (sw / 2 - 2.5), skull_bottom + sh, skull_front + 3])
        for k in range(D["cheek"]):
            cz = skull_front + sd * (0.45 + 0.2 * k)
            cy = skull_bottom + 3 + k * 2
            cheek = m.bone(f"cheek_{'left' if s > 0 else 'right'}_{k + 1}", "skull", [s * (sw / 2), cy, cz],
                           [10, 40 * s, 0])
            cheek.box(s * (sw / 2), cy - 1, cz + 3, 2, 2, 7, ("horn", 1, 3), key="cheekspike")
    # eyes are painted on the skull; whelps get big eyes
    # jaw: broad back, narrower front, tongue and lower teeth inside
    jw, jd = nw - 2, nd + sd - 5
    pj = [0, snout_bottom, skull_front + sd - 4]
    jaw = m.bone("jaw", "skull", pj)
    jaw_front = pj[2] - jd
    jb = round(jd * 0.6)
    jaw.box(0, snout_bottom - 4, pj[2] - jb / 2, jw, 4, jb, "jaw")
    jaw.box(0, snout_bottom - 3, jaw_front + (jd - jb) / 2, jw - 2, 3, jd - jb, "jaw", key="jawtip")
    jaw.box(0, snout_bottom - 1.5, pj[2] - jd / 2 - 1, jw - 5, 1, jd - 4, "tongue")
    for s in (1, -1):
        for tz in range(int(snout_front) + 2, int(skull_front), 3):
            jaw.box(s * (jw / 2 - 2), snout_bottom, tz, 1, 2, 1, "tooth", key="ltooth")
    for k in range(D["chin"]):
        cx = (k - (D["chin"] - 1) / 2) * 3
        chin = m.bone(f"chin_spike_{k + 1}", "jaw", [cx, snout_bottom - 4, skull_front + 2 + k % 2 * 3], [-35, 0, 0])
        chin.box(cx, snout_bottom - 5, skull_front + 5 + k % 2 * 3, 2, 2, 6, ("horn", 1, 3), key="chinspike")
    # flame anchor: the fire jet (DragonFlameLayer) pours out of here, along -Z
    m.bone("mouth", "skull", [0, snout_bottom + nh * 0.35, snout_front])
    # horns
    for hi, spec in enumerate(D["horns"]):
        hx, hyf, hzf = spec["at"]
        for s in (1, -1):
            base = (s * min(hx, sw / 2 - 1), skull_bottom + sh * hyf, skull_front + sd * hzf - 2)
            horn(m, "skull", f"horn_{hi + 1}_{'left' if s > 0 else 'right'}", base, spec["yaw"], spec["pitch"],
                 spec["segs"], spec["curve"], s)
    if D["nose_horn"]:
        nb = m.bone("nose_horn", "skull", [0, snout_bottom + nh, snout_front + 4], [70, 0, 0])
        nb.box(0, snout_bottom + nh - 1.5, snout_front + 6, 4, 4, 5, ("horn", 0, 3), key="nosehorn0")
        nb.box(0, snout_bottom + nh - 1, snout_front + 10, 2, 2, 4, ("horn", 2, 3), key="nosehorn1")
    if D["ear_fins"]:
        for s in (1, -1):
            fx = s * (sw / 2 - 1)
            fz, fy = skull_front + sd - 2, skull_bottom + sh - 2
            poly = [(fz - 1, fy), (fz + 12, fy + 8), (fz + 9, fy + 4), (fz + 14, fy + 3), (fz + 9, fy + 1),
                    (fz + 12, fy - 3), (fz + 1, fy - 3)]
            head.plane_x(fx, poly, "fin", f"earfin_{s}", rotation=[0, 28 * s, 0], pivot=[fx, fy, fz])
    if D["neck_frill"]:
        for s in (1, -1):
            fx = s * (sw / 2)
            fz, fy = skull_front + sd - 3, skull_bottom + sh / 2
            poly = [(fz, fy - 4), (fz + 5, fy - 9), (fz + 9, fy - 6), (fz + 15, fy - 8), (fz + 15, fy - 2),
                    (fz + 21, fy + 1), (fz + 15, fy + 5), (fz + 18, fy + 11), (fz + 10, fy + 9), (fz + 7, fy + 15),
                    (fz + 3, fy + 8), (fz, fy + 5)]
            head.plane_x(fx, poly, "fin", f"frill_{s}", rotation=[0, 55 * s, 0], pivot=[fx, fy, fz])

    # ---------------------------------------------------------------- tail
    parent, z, y = "body", hips_back - 3, L + 1 + hh * 0.62
    for i, (w, h, l) in enumerate(D["tail"]):
        b = m.bone(f"tail{i + 1}", parent, [0, y, z], [-8, 0, 0] if i == 0 else None)
        b.box(0, y - h / 2, z + l / 2, w, h, l + 2, "body")
        b.box(0, y - h / 2 - 1, z + l / 2, max(2, w - 5), 1, l, "belly", key=f"tailbelly{i}")
        for k in range(D["tail_spikes"]):
            ssize = max(1, D["spike"] - 1 - i)
            spike(b, 0, y + h / 2 - 1, z + l * (k + 0.5) / D["tail_spikes"], ssize, 35, key=f"tspike{ssize}")
        if D["tail_fin"] and i >= 1:
            ft = y + h / 2 - 1
            poly = [(z, ft), (z + l * 0.3, ft + 5 - i), (z + l * 0.55, ft + 3 - i * 0.5), (z + l * 0.8, ft + 5 - i),
                    (z + l, ft)]
            b.plane_x(0, poly, "fin", f"tailfin{i}")
        parent, z, y = b.name, z + l, y - 0.5
    tip = m.bone("tail_tip", parent, [0, y, z])
    kind = D["tail_tip"]
    if kind == "nub":
        tip.box(0, y - 2, z + 2, 4, 4, 5, "body", key="tipnub")
    elif kind in ("spade", "spade_spikes"):
        sw2 = 14 if kind == "spade" else 16
        poly = [(0, z - 1), (sw2 / 2, z + 6), (sw2 / 2 - 2, z + 10), (0, z + 16), (-sw2 / 2 + 2, z + 10), (-sw2 / 2, z + 6)]
        tip.plane_y(y, poly, "fin", "spade")
        tip.box(0, y - 1, z + 6, 2, 2, 12, ("horn", 0, 2), key="spadebone")
        if kind == "spade_spikes":
            for s in (1, -1):
                spike(tip, s * 3, y, z + 3, 3, 40, key="spadespike", roll=30 * s)
    elif kind == "blade":
        tip.box(0, y - 2, z + 4, 5, 5, 9, "plate", key="bladehilt")
        for s in (1, -1):
            blade = m.bone(f"tail_blade_{'left' if s > 0 else 'right'}", "tail_tip", [s * 2, y, z + 4], [0, 50 * s, 0])
            blade.box(s * 2, y - 1, z + 12, 3, 2, 14, ("horn", 0, 2), key="blade0")
            blade.box(s * 2, y - 0.5, z + 21, 2, 1, 6, ("horn", 1, 2), key="blade1")
        spike(tip, 0, y + 2, z + 5, 5, 45, key="bladespike")
        tip.box(0, y - 1, z + 13, 2, 2, 10, ("horn", 1, 2), key="bladeend")
    elif kind == "club":
        tip.box(0, y - 4, z + 6, 10, 8, 12, "plate", key="club")
        tip.box(0, y - 3, z + 13, 7, 6, 4, "plate", key="clubend")
        for ang in range(0, 360, 60):
            r = math.radians(ang)
            spike(tip, math.cos(r) * 4.5, y - 0.5 + math.sin(r) * 3.5, z + 7, 4, 15, key="clubspike",
                  roll=-ang + 90)

    # ---------------------------------------------------------------- legs
    for front in (True, False):
        spec = D["front"] if front else D["back"]
        uw, uh, ud = spec["upper"]
        lw, lh, ld = spec["lower"]
        kind = "front" if front else "back"
        for s in (1, -1):
            side = "left" if s > 0 else "right"
            prefix = f"{kind}_{side}_leg"
            if front:
                hx, hz = s * (cw / 2 - 2), chest_front + 7
            else:
                hx, hz = s * (hw / 2 - 2), hips_back - 8
            hy = L + (8 if front else 10)
            upper = m.bone(prefix, "body", [hx, hy, hz])
            # muscle mass at the top (shoulder / haunch), then the upper arm or thigh
            upper.box(hx, L + uh - 3 - round(uh * 0.45), hz + (0 if front else 1), uw + 2, round(uh * 0.45), ud + (2 if front else 4),
                      "body", key=f"{kind}_muscle")
            upper.box(hx, L - 3, hz, uw, uh, ud, "body", key=f"{kind}_upper")
            ky = L - 2
            lower = m.bone(prefix + "_lower", prefix, [hx, ky, hz])
            if front:
                fz = hz
                lower.box(hx, 6, fz, lw, ky - 6 + 1, ld, "body", key="front_forearm")
                lower.box(hx, 2.5, fz, lw - 1, 4, ld - 1, "body", key="front_wrist")
            else:
                # digitigrade: shin angles back to the hock, the long ankle angles forward to the foot
                ang = 22
                rad = math.radians(ang)
                shin_len = ky * 0.55
                hock_y = ky - shin_len * math.cos(rad)
                hock_z = hz + shin_len * math.sin(rad)
                lower.box(hx, ky - shin_len, hz, lw, shin_len + 1, ld, "body", key="back_shin",
                          rotation=[ang, 0, 0], pivot=[hx, ky, hz])
                ank_len = (hock_y - 2) / math.cos(rad)
                lower.box(hx, hock_y - ank_len, hock_z, lw - 1, ank_len + 1, ld - 1, "body", key="back_ankle",
                          rotation=[-ang, 0, 0], pivot=[hx, hock_y, hock_z])
                fz = hock_z - ank_len * math.sin(rad)
                lower.box(hx, hock_y - 2, hock_z, lw - 2, 3, ld, "claw", key="back_hockspur")
            # foot: palm, three toes with claws, a dewclaw at the back
            lower.box(hx, 0, fz - 1, lw + 1, 3, ld + 1, "body", key=f"{kind}_palm")
            for t in (-1, 0, 1):
                tx = hx + t * (lw / 2 - 0.5)
                tl = spec["toe"] - (1 if t else 0)
                lower.box(tx, 0, fz - ld / 2 - tl / 2, 2, 2, tl, "body", key=f"{kind}_toe{tl}")
                lower.box(tx, 0, fz - ld / 2 - tl - 1, 2, 2, 2, "claw", key="claw")
            lower.box(hx, 1, fz + ld / 2 + 1, 2, 2, 2, "claw", key="claw")

    # ---------------------------------------------------------------- wings
    W = D["wing"]
    for s in (1, -1):
        side = "left" if s > 0 else "right"
        sx, sy, sz = s * (cw / 2 - 3), top - 2, chest_front + 9
        ex = sx + s * W["arm"]
        wx = ex + s * W["fore"]
        t = W["thick"]
        wing = m.bone(f"wing_{side}", "body", [sx, sy, sz])
        wing.box((sx + ex) / 2, sy - t / 2, sz, abs(ex - sx) + 2, t, t, "wingbone", key="wingarm")
        wing.box(sx + s * 3, sy - t / 2 - 1, sz, 7, t + 2, t + 2, "body", key="wingshoulder")
        tipb = m.bone(f"wing_{side}_tip", f"wing_{side}", [ex, sy, sz])
        tipb.box((ex + wx) / 2, sy - (t - 1) / 2, sz, abs(wx - ex) + 2, t - 1, t - 1, "wingbone", key="wingfore")
        tipb.box(wx, sy - t / 2, sz, t + 1, t + 1, t + 1, "wingbone", key="wrist")
        # thumb claw at the wrist, pointing forward
        tipb.box(wx, sy - 1, sz - t / 2 - 2, 2, 2, 4, "wingbone", key="thumb")
        tipb.box(wx, sy - 1, sz - t / 2 - 5, 2, 2, 3, "claw", key="thumbclaw")
        tips = []
        for fi, (ang, length) in enumerate(W["fingers"]):
            fb = m.bone(f"wing_{side}_finger{fi + 1}", f"wing_{side}_tip", [wx, sy, sz], [0, -ang * s, 0])
            ft = max(1, t - 2)
            fb.box(wx + s * length * 0.3, sy - ft / 2, sz, length * 0.6 + 1, ft, ft, "wingbone", key=f"finger{fi}a")
            fb.box(wx + s * length * 0.8, sy - 0.5, sz, length * 0.4, 1, 1, "wingbone", key=f"finger{fi}b")
            r = math.radians(ang)
            tips.append((wx + s * length * math.cos(r), sz + length * math.sin(r)))
        # membranes: inner (shoulder -> elbow, on the arm) and outer (elbow -> finger tips, on the forearm)
        trail_elbow = (ex, sz + W["arm"] * 0.75 + 6)
        body_trail = (sx - s * 1, hips_back - 8)
        inner = [(sx - s * 1, sz - 1.5), (ex, sz - 1.5), trail_elbow]
        inner += scallop(trail_elbow, body_trail, (sx, sz), W["trail"] * 0.6)
        wing.plane_y(sy, inner, "membrane", f"membrane_inner_{side}")
        outer = [(ex, sz - 1.5), (wx, sz - 1.5), tips[0]]
        for a, b in zip(tips, tips[1:]):
            outer += scallop(a, b, (wx, sz), W["trail"])
        outer += scallop(tips[-1], trail_elbow, (wx, sz), W["trail"] * 0.8)
        tipb.plane_y(sy, outer, "membrane", f"membrane_outer_{side}")
    return m


# =============================================================================================== UV layout
def box_uv_size(size):
    w, h, d = size
    return 2 * (w + d), d + h


def plane_uv_size(cube):
    w, h, d = cube.size
    return (w, d) if cube.plane["axis"] == "y" else (d, h)


def layout(model):
    """Assigns texture space. Box-UV cubes with the same key share space. Returns (entries, uvs, tex_w, tex_h)."""
    entries = {}
    for b in model.bones:
        for c in b.cubes:
            if c.key is None:
                c.key = model.key(b.name)
            if c.key not in entries:
                size = plane_uv_size(c) if c.plane else box_uv_size(c.size)
                entries[c.key] = (size, c)
    order = sorted(entries.items(), key=lambda kv: (-kv[1][0][1], -kv[1][0][0]))
    for tex_w, tex_h in ((256, 256), (512, 256), (512, 512), (1024, 512)):
        uvs, x, y, row_h, ok = {}, 0, 0, 0, True
        for key, ((w, h), _) in order:
            w, h = w + 1, h + 1  # 1px gutter between islands
            if x + w > tex_w:
                x, y, row_h = 0, y + row_h, 0
            if y + h > tex_h:
                ok = False
                break
            uvs[key] = (x, y)
            x += w
            row_h = max(row_h, h)
        if ok:
            return entries, uvs, tex_w, tex_h
    raise SystemExit("model too big for a 1024x512 texture")


def geometry_json(model, uvs, tex_w, tex_h):
    bones = []
    for b in model.bones:
        out = {"name": b.name, "pivot": b.pivot}
        if b.parent:
            out["parent"] = b.parent
        if b.rotation and any(b.rotation):
            out["rotation"] = b.rotation
        if b.cubes:
            out["cubes"] = []
            for c in b.cubes:
                cj = {"origin": c.origin, "size": c.size}
                u, v = uvs[c.key]
                if c.plane:
                    pw, ph = plane_uv_size(c)
                    face = "up" if c.plane["axis"] == "y" else "east"
                    cj["uv"] = {face: {"uv": [u, v], "uv_size": [pw, ph]}}
                else:
                    cj["uv"] = [u, v]
                if c.rotation and any(c.rotation):
                    cj["pivot"] = c.pivot
                    cj["rotation"] = c.rotation
                out["cubes"].append(cj)
        bones.append(out)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.dragon_tier_{model.tier}",
                "texture_width": tex_w,
                "texture_height": tex_h,
                "visible_bounds_width": 10,
                "visible_bounds_height": 6,
                "visible_bounds_offset": [0, 2, 0],
            },
            "bones": bones,
        }],
    }


# =============================================================================================== textures
PALETTES = {
    1: dict(base=(84, 156, 66), dark=(44, 98, 44), belly=(218, 230, 146), membrane=(128, 182, 96),
            horn=(206, 194, 150), horn_tip=(248, 242, 216), claw=(52, 48, 40), eye=(255, 214, 40), pupil=(30, 20, 10),
            plate=(120, 150, 90), plate_edge=(190, 210, 150), fin=(150, 205, 110), glow=(255, 236, 120)),
    2: dict(base=(48, 108, 184), dark=(24, 58, 120), belly=(172, 216, 242), membrane=(84, 146, 206),
            horn=(176, 188, 206), horn_tip=(248, 250, 255), claw=(30, 34, 52), eye=(110, 255, 240), pupil=(10, 30, 40),
            plate=(70, 110, 160), plate_edge=(160, 200, 240), fin=(96, 206, 232), glow=(150, 255, 250)),
    3: dict(base=(168, 40, 30), dark=(92, 16, 14), belly=(244, 164, 72), membrane=(196, 74, 46),
            horn=(58, 40, 32), horn_tip=(226, 210, 180), claw=(28, 20, 18), eye=(255, 204, 0), pupil=(40, 10, 0),
            plate=(110, 30, 24), plate_edge=(230, 120, 60), fin=(250, 130, 50), glow=(255, 220, 80)),
    4: dict(base=(58, 42, 82), dark=(28, 20, 42), belly=(136, 96, 176), membrane=(96, 62, 132),
            horn=(150, 128, 196), horn_tip=(246, 238, 255), claw=(20, 16, 26), eye=(226, 112, 255), pupil=(30, 0, 40),
            plate=(74, 68, 96), plate_edge=(176, 156, 214), fin=(160, 110, 220), glow=(236, 150, 255),
            scar=(122, 98, 140)),
    5: dict(base=(200, 152, 42), dark=(126, 86, 18), belly=(255, 240, 178), membrane=(180, 114, 38),
            horn=(214, 200, 166), horn_tip=(255, 252, 242), claw=(84, 56, 18), eye=(120, 236, 255), pupil=(0, 40, 60),
            plate=(214, 172, 62), plate_edge=(255, 236, 150), fin=(236, 176, 72), glow=(130, 240, 255),
            scar=(150, 110, 40)),
}


def clamp(c):
    return tuple(max(0, min(255, int(round(v)))) for v in c)


def shade(color, f):
    return clamp(v * f for v in color)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return clamp(x + (y - x) * t for x, y in zip(a, b))


def box_faces(u, v, size):
    w, h, d = size
    return {
        "up": (u + d, v, w, d),
        "down": (u + d + w, v, w, d),
        "east": (u, v + d, d, h),
        "north": (u + d, v + d, w, h),
        "west": (u + d + w, v + d, d, h),
        "south": (u + 2 * d + w, v + d, w, h),
    }


class Painter:
    def __init__(self, tier, tex_w, tex_h):
        self.tier = tier
        self.pal = PALETTES[tier]
        self.img = Image.new("RGBA", (tex_w, tex_h), (0, 0, 0, 0))
        self.glow = Image.new("RGBA", (tex_w, tex_h), (0, 0, 0, 0))
        self.px = self.img.load()
        self.gx = self.glow.load()
        self.rng = random.Random(4242 + tier)

    def fill(self, rect, fn):
        x0, y0, w, h = rect
        for y in range(h):
            for x in range(w):
                c = fn(x, y, w, h)
                if c is not None:
                    self.px[x0 + x, y0 + y] = (c + (255,)) if len(c) == 3 else c

    def glow_px(self, x, y, color=None):
        self.gx[x, y] = (color or self.pal["glow"]) + (255,)

    # ------------------------------------------------------------------ materials
    def scales(self, x, y, base, strength=1.0):
        row = y // 3
        off = 2 if row % 2 else 0
        cx, cy = (x + off) % 4, y % 3
        f = 0.94 + self.rng.random() * 0.08
        if cy == 2 or (cy == 1 and cx == 0):
            f *= 1.0 - 0.22 * strength
        elif cy == 0 and cx in (1, 2):
            f *= 1.0 + 0.12 * strength
        return shade(base, f)

    def belly_plates(self, x, y, base, horizontal=True):
        k = (y if horizontal else x) % 4
        f = 0.8 if k == 3 else (1.06 if k == 0 else 0.97)
        return shade(base, f * (0.96 + self.rng.random() * 0.05))

    def side_color(self, y, h, belly=True):
        p = self.pal
        t = (y + 0.5) / max(h, 1)
        if t < 0.3:
            c = mix(p["dark"], p["base"], t / 0.3)
        else:
            c = p["base"]
        if belly and t > 0.72:
            c = mix(c, p["belly"], (t - 0.72) / 0.28 * 0.9)
        return c

    def paint_box(self, cube, rect_uv):
        p = self.pal
        faces = box_faces(*rect_uv, cube.size)
        mat = cube.mat
        name = mat[0] if isinstance(mat, tuple) else mat

        if name in ("body", "skull", "skullpart", "snout", "jaw"):
            self.fill(faces["up"], lambda x, y, w, h: self.scales(x, y, shade(p["dark"], 1.05)))
            if name == "snout":
                self.fill(faces["down"], lambda x, y, w, h: (96, 26, 30) if 0 < x < w - 1 else shade(p["base"], 0.8))
            else:
                self.fill(faces["down"], lambda x, y, w, h: self.belly_plates(x, y, p["belly"]))
            for f in ("east", "west", "north", "south"):
                self.fill(faces[f], lambda x, y, w, h: self.scales(x, y, self.side_color(y, h, name not in ("skull", "skullpart"))))
            if name == "jaw":
                self.fill(faces["up"], lambda x, y, w, h: (110, 30, 36) if 0 < x < w - 1 else shade(p["base"], 0.9))
            if name == "skull":
                self.paint_eyes(faces, cube.size)
            if name == "snout":
                # mouth line along the bottom of the snout sides
                for f in ("east", "west"):
                    fx, fy, fw, fh = faces[f]
                    for x in range(fw):
                        self.px[fx + x, fy + fh - 1] = (40, 18, 18, 255)
        elif name == "belly":
            for f, r in faces.items():
                self.fill(r, lambda x, y, w, h: self.belly_plates(x, y, p["belly"], horizontal=(f != "down")))
        elif name in ("horn", "spike"):
            idx, count = (mat[1], mat[2]) if isinstance(mat, tuple) else (0, 1)
            t = (idx + 0.5) / max(1, count)
            base_c = mix(p["horn"], p["horn_tip"], t) if name == "horn" else mix(p["dark"], p["horn_tip"], t * 0.9 + 0.1)
            for f, r in faces.items():
                self.fill(r, lambda x, y, w, h, base_c=base_c: shade(base_c, (0.86 if (x + y) % 5 == 0 else 1.0)
                                                                     * (0.92 + self.rng.random() * 0.1)))
        elif name == "claw":
            for f, r in faces.items():
                self.fill(r, lambda x, y, w, h: shade(p["claw"], 0.8 + self.rng.random() * 0.35))
        elif name == "tooth":
            for f, r in faces.items():
                self.fill(r, lambda x, y, w, h: shade((246, 240, 222), 0.9 + self.rng.random() * 0.1))
        elif name == "tongue":
            for f, r in faces.items():
                self.fill(r, lambda x, y, w, h: shade((200, 70, 90), 0.85 + self.rng.random() * 0.15))
        elif name == "wingbone":
            for f, r in faces.items():
                self.fill(r, lambda x, y, w, h: shade(mix(p["dark"], p["base"], 0.35), 0.9 + self.rng.random() * 0.12))
        elif name == "plate":
            for f, r in faces.items():
                def plate(x, y, w, h):
                    edge = x == 0 or y == 0 or x == w - 1 or y == h - 1
                    c = p["plate_edge"] if edge else mix(p["plate"], p["plate_edge"], 0.25 * (1 - y / max(h, 1)))
                    return shade(c, 0.93 + self.rng.random() * 0.08)
                self.fill(r, plate)
            if self.tier >= 4:
                self.paint_runes(faces["up"])

    def paint_eyes(self, faces, size):
        p = self.pal
        w, h, d = size
        e = 4 if self.tier == 1 else 3
        for face, flip in (("east", False), ("west", True)):
            fx, fy, fw, fh = faces[face]
            ex = fw - e - 2 if not flip else 2  # near the front of the skull
            ey = max(1, fh // 3 - 1)
            # brow shadow over the eye socket
            for x in range(-1, e + 1):
                self.px[fx + ex + x, fy + ey - 1] = shade(p["dark"], 0.7) + (255,)
            for y in range(e - 1 if self.tier > 1 else e):
                for x in range(e):
                    c = p["eye"]
                    if x == e // 2:
                        c = p["pupil"]
                    elif y == 0:
                        c = shade(p["eye"], 1.15)
                    self.px[fx + ex + x, fy + ey + y] = c + (255,)
                    if x != e // 2:
                        self.glow_px(fx + ex + x, fy + ey + y, shade(p["eye"], 1.1))
            if self.tier == 1:  # cute highlight
                self.px[fx + ex + (0 if not flip else e - 1), fy + ey] = (255, 255, 255, 255)

    def paint_runes(self, rect):
        x0, y0, w, h = rect
        if w < 4 or h < 4:
            return
        for y in range(1, h - 1, 3):
            for x in range(1, w - 1):
                if (x * 7 + y * 3 + self.tier) % 5 == 0:
                    self.glow_px(x0 + x, y0 + y)
                    self.px[x0 + x, y0 + y] = self.pal["glow"] + (255,)

    def paint_plane(self, cube, uv):
        p = self.pal
        poly = cube.plane["poly"]
        pw, ph = plane_uv_size(cube)
        ox, oy, oz = cube.origin
        w, h, d = cube.size
        # polygon -> texture pixel coordinates
        pts = []
        for a, b in poly:
            if cube.plane["axis"] == "y":
                tu = (ox + w - a) if UP_FLIP_U else (a - ox)
                tv = (oz + d - b) if UP_FLIP_V else (b - oz)
            else:
                tu = (oz + d - a) if EAST_FLIP_U else (a - oz)
                tv = oy + h - b
            pts.append((tu, tv))
        mask = Image.new("L", (pw, ph), 0)
        ImageDraw.Draw(mask).polygon(pts, fill=255)
        mk = mask.load()
        veins = Image.new("L", (pw, ph), 0)
        vd = ImageDraw.Draw(veins)
        name = cube.mat
        base = p["membrane"] if name == "membrane" else p["fin"]
        if name == "membrane" and len(pts) > 4:
            hub = pts[1]  # wrist (outer) or elbow (inner) on the leading edge
            for q in pts[3::4]:
                vd.line([hub, q], fill=255, width=1)
        vk = veins.load()
        rng = self.rng
        holes = []
        if name == "membrane" and DESIGNS[self.tier]["tattered"]:
            for _ in range(max(2, pw * ph // 900)):
                holes.append((rng.uniform(0, pw), rng.uniform(ph * 0.35, ph), rng.uniform(1.0, 2.6)))
        u0, v0 = uv
        for y in range(ph):
            for x in range(pw):
                if mk[x, y] < 128:
                    continue
                if any((x - hx) ** 2 + (y - hy) ** 2 < r * r for hx, hy, r in holes):
                    continue
                edge = any(0 <= x + dx < pw and 0 <= y + dy < ph and mk[x + dx, y + dy] < 128
                           for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                edge = edge or x in (0, pw - 1) or y in (0, ph - 1)
                # darker near the leading edge (top of the texture for wings), lighter toward the trailing edge
                t = y / max(ph - 1, 1)
                c = mix(shade(base, 0.72), shade(base, 1.08), t)
                c = shade(c, 0.95 + rng.random() * 0.07)
                if vk[x, y]:
                    c = shade(base, 0.6)
                    if self.tier == 5:
                        self.glow_px(u0 + x, v0 + y)
                if edge:
                    c = shade(base, 0.55)
                if name == "fin" and x % 4 == 0:
                    c = shade(c, 0.8)
                self.px[u0 + x, v0 + y] = c + (255,)

    def finish(self, body_faces):
        """Tier-specific overlays: scars (4-5) and glowing veins (5) on the big body faces."""
        rng = self.rng
        p = self.pal
        for rect in body_faces:
            x0, y0, w, h = rect
            if w < 8 or h < 8:
                continue
            if DESIGNS[self.tier]["scars"]:
                for _ in range(2):
                    sx, sy = rng.randrange(1, w - 1), rng.randrange(1, h - 1)
                    for k in range(rng.randrange(4, 9)):
                        x, y = sx + k, sy + k // 2
                        if 0 <= x < w and 0 <= y < h:
                            self.px[x0 + x, y0 + y] = p["scar"] + (255,)
            if self.tier == 5:
                x, y = rng.randrange(w), rng.randrange(h)
                for _ in range(w + h):
                    if 0 <= x < w and 0 <= y < h:
                        self.px[x0 + x, y0 + y] = p["glow"] + (255,)
                        self.glow_px(x0 + x, y0 + y)
                    x += rng.choice((1, 1, 0, -1))
                    y += rng.choice((1, 0, 0, -1))


def paint(model, entries, uvs, tex_w, tex_h):
    painter = Painter(model.tier, tex_w, tex_h)
    big_faces = []
    for key, ((w, h), cube) in entries.items():
        uv = uvs[key]
        if cube.plane:
            painter.paint_plane(cube, uv)
        else:
            painter.paint_box(cube, uv)
            if cube.mat == "body" and cube.size[0] >= 14:
                faces = box_faces(*uv, cube.size)
                big_faces += [faces["east"], faces["west"]]
    painter.finish(big_faces)
    return painter.img, painter.glow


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


# =============================================================================================== animations
# Shared by all tiers (same core bone names). Rotations are ADDED to each bone's rest rotation, so these are offsets
# from the rest pose. Positions are in model pixels (2x resolution).
# The tail (tail1-tail4) is NOT keyframed: DragonTailMotion animates it in code so it never visibly loops.
# Every sine in a looping animation must complete whole cycles within the loop (see check_loop_seams), or the
# animation jumps each time it restarts.
def wave(speed, amp, phase=0.0, offset=0.0):
    p = f" - {phase}" if phase else ""
    o = f"{offset} + " if offset else ""
    return f"{o}math.sin((query.anim_time{p}) * {speed}) * {amp}"


FOLD = {"wing_left": [0, -70, 50], "wing_left_tip": [0, 0, -160], "wing_right": [0, 70, -50], "wing_right_tip": [0, 0, 160]}


def folded_wings(breathe=0.0):
    bones = {name: {"rotation": list(rot)} for name, rot in FOLD.items()}
    if breathe:
        bones["wing_left"]["rotation"][2] = wave(90, breathe, offset=FOLD["wing_left"][2])
        bones["wing_right"]["rotation"][2] = wave(90, -breathe, offset=FOLD["wing_right"][2])
    return bones


def animations():
    anims = {}
    idle = folded_wings(breathe=2)
    idle.update({
        "neck1": {"rotation": [wave(90, 3), 0, 0]},
        "skull": {"rotation": [wave(90, -2, phase=0.3), wave(90, 6, phase=0.5), 0]},
        "body": {"position": [0, wave(90, 0.6), 0]},
    })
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
        "body": {"rotation": [0, wave(360, 3), 0], "position": [0, wave(720, 0.8), 0]},
        "neck1": {"rotation": [wave(720, 3), wave(360, -4), 0]},
    })
    anims["animation.dragon.walk"] = {"loop": True, "animation_length": 1.0, "bones": walk}

    tuck = {"front_left_leg": {"rotation": [-45, 0, 0]}, "front_right_leg": {"rotation": [-45, 0, 0]},
            "back_left_leg": {"rotation": [60, 0, 0]}, "back_right_leg": {"rotation": [60, 0, 0]}}
    fly = {
        "wing_left": {"rotation": [0, 0, wave(300, 40, offset=-5)]},
        "wing_right": {"rotation": [0, 0, wave(300, -40, offset=5)]},
        "wing_left_tip": {"rotation": [0, 0, wave(300, 25, phase=0.12)]},
        "wing_right_tip": {"rotation": [0, 0, wave(300, -25, phase=0.12)]},
        "body": {"position": [0, wave(300, 1.6, phase=0.1), 0]},
        "neck1": {"rotation": [15, 0, 0]},
        "skull": {"rotation": [-10, 0, 0]},
    }
    fly.update(tuck)
    anims["animation.dragon.fly"] = {"loop": True, "animation_length": 1.2, "bones": fly}

    hover = {
        "wing_left": {"rotation": [wave(400, 10), 0, wave(400, 50, offset=-10)]},
        "wing_right": {"rotation": [wave(400, 10), 0, wave(400, -50, offset=10)]},
        "wing_left_tip": {"rotation": [0, 0, wave(400, 30, phase=0.08)]},
        "wing_right_tip": {"rotation": [0, 0, wave(400, -30, phase=0.08)]},
        "body": {"rotation": [-18, 0, 0], "position": [0, wave(400, 2.0, phase=0.1), 0]},
        "neck1": {"rotation": [12, 0, 0]},
        "skull": {"rotation": [8, 0, 0]},
        "front_left_leg": {"rotation": [20, 0, 0]}, "front_right_leg": {"rotation": [20, 0, 0]},
        "back_left_leg": {"rotation": [25, 0, 0]}, "back_right_leg": {"rotation": [25, 0, 0]},
    }
    anims["animation.dragon.hover"] = {"loop": True, "animation_length": 0.9, "bones": hover}

    anims["animation.dragon.breath"] = {"loop": True, "animation_length": 1.0, "bones": {
        "neck1": {"rotation": [15, 0, 0]},
        "neck2": {"rotation": [5, 0, 0]},
        "skull": {"rotation": [wave(720, 2, offset=-18), 0, 0]},
        "jaw": {"rotation": [wave(1080, 4, offset=38), 0, 0]},
    }}

    anims["animation.dragon.bite"] = {"loop": False, "animation_length": 0.5, "bones": {
        "neck1": {"rotation": {"0.0": [0, 0, 0], "0.15": [-14, 0, 0], "0.3": [22, 0, 0], "0.5": [0, 0, 0]}},
        "skull": {"rotation": {"0.0": [0, 0, 0], "0.15": [-20, 0, 0], "0.3": [12, 0, 0], "0.5": [0, 0, 0]}},
        "jaw": {"rotation": {"0.0": [0, 0, 0], "0.15": [45, 0, 0], "0.25": [0, 0, 0], "0.5": [0, 0, 0]}},
    }}

    spread = {"wing_left": [0, 0, -20], "wing_right": [0, 0, 20], "wing_left_tip": [0, 0, 10], "wing_right_tip": [0, 0, -10]}
    roar = {
        "neck1": {"rotation": {"0.0": [0, 0, 0], "0.4": [-22, 0, 0], "1.6": [-22, 0, 0], "2.0": [0, 0, 0]}},
        "skull": {"rotation": {"0.0": [0, 0, 0], "0.4": [-35, 0, 0], "1.6": [-35, 0, 0], "2.0": [0, 0, 0]}},
        "jaw": {"rotation": {"0.0": [0, 0, 0], "0.4": [50, 0, 0], "1.6": [50, 0, 0], "2.0": [0, 0, 0]}},
    }
    for name, rot in spread.items():
        roar[name] = {"rotation": {"0.0": FOLD[name], "0.5": rot, "1.5": rot, "2.0": FOLD[name]}}
    anims["animation.dragon.roar"] = {"loop": False, "animation_length": 2.0, "bones": roar}
    return {"format_version": "1.8.0", "animations": anims}


def check_loop_seams(anims):
    """Fail if a looping animation's sine waves don't complete whole cycles in the loop (that makes it jump)."""
    import re
    problems = []
    for name, anim in anims["animations"].items():
        if not anim.get("loop"):
            continue
        length = anim["animation_length"]
        text = json.dumps(anim["bones"])
        for speed in re.findall(r"query\.anim_time[^)]*\) \* ([0-9.]+)\)", text):
            cycles = float(speed) * length / 360.0
            if abs(cycles - round(cycles)) > 1e-6:
                problems.append(f"{name}: speed {speed} gives {cycles:.3f} cycles per {length}s loop")
        if '"tail' in text:
            problems.append(f"{name}: animates the tail, which DragonTailMotion drives in code")
    if problems:
        raise SystemExit("animation loop seams:\n  " + "\n  ".join(problems))


# =============================================================================================== main
CORE_BONES = ["root", "body", "neck1", "neck2", "head", "skull", "mouth", "jaw", "tail1", "tail2", "tail3", "tail4",
              "wing_left", "wing_left_tip", "wing_right", "wing_right_tip"] + [
    f"{a}_{b}_leg{c}" for a in ("front", "back") for b in ("left", "right") for c in ("", "_lower")]


def main():
    for sub in ("geo/entity", "animations/entity", "textures/entity/dragon", "textures/item"):
        (ASSETS / sub).mkdir(parents=True, exist_ok=True)
    old = ASSETS / "geo/entity/dragon.geo.json"
    if old.exists():
        old.unlink()
    for tier in sorted(DESIGNS):
        model = build(tier)
        names = {b.name for b in model.bones}
        missing = [n for n in CORE_BONES if n not in names]
        assert not missing, f"tier {tier} is missing animated bones {missing}"
        assert len(names) == len(model.bones), f"tier {tier} has duplicate bone names"
        entries, uvs, tex_w, tex_h = layout(model)
        geo = geometry_json(model, uvs, tex_w, tex_h)
        (ASSETS / f"geo/entity/dragon_tier_{tier}.geo.json").write_text(json.dumps(geo, indent=1) + "\n")
        img, glow = paint(model, entries, uvs, tex_w, tex_h)
        img.save(ASSETS / f"textures/entity/dragon/tier_{tier}.png")
        glow.save(ASSETS / f"textures/entity/dragon/tier_{tier}_glowmask.png")
        cubes = sum(len(b.cubes) for b in model.bones)
        print(f"tier {tier} ({DESIGNS[tier]['name']}): {len(model.bones)} bones, {cubes} cubes, texture {tex_w}x{tex_h}")
    anims = animations()
    check_loop_seams(anims)
    (ASSETS / "animations/entity/dragon.animation.json").write_text(json.dumps(anims, indent=2) + "\n")
    paint_scale_item().save(ASSETS / "textures/item/dragon_scale.png")


if __name__ == "__main__":
    main()
