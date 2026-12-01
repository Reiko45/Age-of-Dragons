"""Writes data/age_of_dragons/structure/dragon_arena.nbt: a 15x10x15 GameTest arena with a stone floor.

Usage: python3 tools/gametest/make_arena.py
"""
import gzip
import pathlib
import struct

DATA_VERSION = 3955  # Minecraft 1.21.1
SIZE = (15, 10, 15)

TAG_END, TAG_INT, TAG_STRING, TAG_LIST, TAG_COMPOUND = 0, 3, 8, 9, 10


def _name(name):
    raw = name.encode("utf-8")
    return struct.pack(">H", len(raw)) + raw


def _payload(tag_type, value):
    if tag_type == TAG_INT:
        return struct.pack(">i", value)
    if tag_type == TAG_STRING:
        return _name(value)
    if tag_type == TAG_LIST:
        elem_type, items = value
        out = struct.pack(">bi", elem_type if items else TAG_END, len(items))
        return out + b"".join(_payload(elem_type, item) for item in items)
    if tag_type == TAG_COMPOUND:
        out = b""
        for key, (t, v) in value.items():
            out += struct.pack(">b", t) + _name(key) + _payload(t, v)
        return out + struct.pack(">b", TAG_END)
    raise ValueError(tag_type)


def build():
    sx, sy, sz = SIZE
    blocks = [
        {"pos": (TAG_LIST, (TAG_INT, [x, 0, z])), "state": (TAG_INT, 0)}
        for x in range(sx) for z in range(sz)
    ]
    root = {
        "DataVersion": (TAG_INT, DATA_VERSION),
        "size": (TAG_LIST, (TAG_INT, list(SIZE))),
        "palette": (TAG_LIST, (TAG_COMPOUND, [{"Name": (TAG_STRING, "minecraft:stone")}])),
        "blocks": (TAG_LIST, (TAG_COMPOUND, blocks)),
        "entities": (TAG_LIST, (TAG_COMPOUND, [])),
    }
    return struct.pack(">b", TAG_COMPOUND) + _name("") + _payload(TAG_COMPOUND, root)


if __name__ == "__main__":
    out = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/data/age_of_dragons/structure/dragon_arena.nbt"
    out.write_bytes(gzip.compress(build(), mtime=0))
    print(f"wrote {out}")
