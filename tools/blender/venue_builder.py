"""
Padunada venue builder for Blender (5.x).

Builds the fixed part of every venue family (surrounding city, plaza, architecture, stands
structure, trees, cars), bakes ambient occlusion into vertex colors with Cycles and exports a
compact binary mesh (`<FAMILY>.pvm`) that the app's OpenGL renderer loads. Seats, zones, stage
and crowd stay procedural in the app because they depend on each concert's data.

Run (from the project root):
  blender --background --factory-startup --python tools/blender/venue_builder.py -- \
      --out app/src/main/assets/venues --blend tools/blender/out [--families STADIUM,CLUB_INTIMATE]

Coordinates: everything is generated in APP coordinates (meters, y up, stage toward -z, default
camera at +z). Blender objects use (x, -z, y) so the scene looks right when opened in Blender.

File format (little endian, whole file gzip-compressed):
  b"PVM1", u32 version(1), u32 vertexCount, f32 min[3], f32 scale[3],
  vertexCount x { u16 x, u16 y, u16 z, u8 r, u8 g, u8 b, u8 flags }   # flags: mat(3 bits) | emissive(5 bits) << 3
  u32 chunkCount, chunkCount x { u32 vertexBase, u32 triCount, u16 idx[triCount*3] }
Colors are sRGB (base color x baked AO). Normals are computed per triangle by the loader.
"""
import argparse
import gzip
import math
import os
import random
import struct
import sys
import time

import bpy
import numpy as np

# ------------------------------------------------------------------ constants (mirror VenueLayout.kt)
FAMILIES = [
    "STADIUM", "INDOOR_ARENA", "HALL_CONVENTION", "THEATER_AUDITORIUM", "BALLROOM_HOTEL", "CLUB_INTIMATE",
    "OPEN_FIELD", "PLAZA_PUBLIC", "AMPHITHEATER_SLOPE", "MULTI_STAGE", "COASTAL_BEACH_CLUB", "MALL_ATRIUM",
]
PLAN = {
    "STADIUM": (96, 66), "INDOOR_ARENA": (46, 34), "HALL_CONVENTION": (80, 58), "THEATER_AUDITORIUM": (30, 34),
    "BALLROOM_HOTEL": (36, 26), "CLUB_INTIMATE": (22, 18), "OPEN_FIELD": (110, 84), "PLAZA_PUBLIC": (90, 66),
    "AMPHITHEATER_SLOPE": (64, 56), "MULTI_STAGE": (150, 110), "COASTAL_BEACH_CLUB": (64, 46), "MALL_ATRIUM": (34, 28),
}
# rx, rz, y, rows, dr, dy
TIERS = {
    "STADIUM": [(60, 45, 1.2, 16, 0.85, 0.5), (77, 62, 13.0, 14, 0.85, 0.66)],
    "INDOOR_ARENA": [(29, 22, 1.0, 13, 0.85, 0.45), (42, 35, 9.5, 11, 0.85, 0.62)],
}
ROOM_HEIGHT = {"THEATER_AUDITORIUM": 13.0, "HALL_CONVENTION": 14.0, "BALLROOM_HOTEL": 8.0, "CLUB_INTIMATE": 6.0}
FORMAT_VERSION = 1

MATTE, ROUGH, GRASS, GLOSSY, GLASS, WATER, FOLIAGE = range(7)


def hx(v):
    return ((v >> 16 & 255) / 255.0, (v >> 8 & 255) / 255.0, (v & 255) / 255.0)


def mul(c, k):
    return (c[0] * k, c[1] * k, c[2] * k)


def mix(a, b, t):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)


PAL = {
    "sand": hx(0xE9DFCB), "pave": hx(0xCFC8B9), "pave2": hx(0xD9D2C2), "grass": hx(0x8FBC66), "grass_dark": hx(0x7FAF58),
    "city_grass": hx(0x98AE78), "road": hx(0x8E8C88), "road_line": hx(0xF6F2E6), "curb": hx(0xCFC8B8),
    "water": hx(0x6FA7AE), "water_deep": hx(0x4F8E98), "pool": hx(0x5BC0C8), "trunk": hx(0x7A5A3A),
    "wall": hx(0xF1EBE0), "roof": hx(0x0B3D3B), "roof_light": hx(0x7FB3B8), "concrete": hx(0xC8CDCB),
    "concrete_dark": hx(0xA3ABA9), "facade": hx(0xF4F1EA), "steel": hx(0x9AA3A2), "charcoal": hx(0x1F1D2B),
    "orange": hx(0xFF7A00), "teal": hx(0x0B3D3B), "teal_light": hx(0x7FB3B8), "cream": hx(0xFFF8EF),
    "maroon": hx(0x6B2E33), "carpet": hx(0x8A3A3F), "wood": hx(0xC79A63), "gold": hx(0xC9A45C), "glass": hx(0x7FA6AD),
    "lamp": hx(0xFFE2A8), "track": hx(0xA8443B), "brick": hx(0x9C5B45), "dark_floor": hx(0x24222B),
}
# Kota bergaya peta isometrik: dinding hangat berwarna, atap kontras (bukan menara abu-abu seragam).
CITY_WALLS = [hx(0xF1EBE0), hx(0xF2D6C4), hx(0xF5E3B5), hx(0xE9C9B4), hx(0xCFE0EA), hx(0xDCE8E4), hx(0xF4C7A1),
              hx(0xE8B4A0), hx(0xBFD8C9), hx(0xF7E9D0), hx(0xD9C7E6), hx(0xF0D27A)]
CITY_ROOFS = [hx(0x0B3D3B), hx(0x7FB3B8), hx(0xC86B4A), hx(0xE07A2E), hx(0x5F8F86), hx(0xB9523F), hx(0x3E5C76),
              hx(0xD9A441)]
CAR_COLORS = [hx(0xF4F1EA), hx(0x2B2A33), hx(0xB33A3A), hx(0x3E5C76), hx(0x9AA3A2), hx(0xE0B84E), hx(0x4F8E98)]


def leaf(rnd):
    return mix(mix(hx(0x5E9F4D), hx(0x3F7F3A), rnd.random()), hx(0x9BC36A), rnd.random() * 0.3)


# ------------------------------------------------------------------ geometry accumulator
class Geo:
    """Vertices (app coords) with per-vertex base color/material/emissive and convex faces."""

    def __init__(self):
        self.V, self.C, self.M, self.E = [], [], [], []
        self.F = []          # list of vertex index lists
        self.prim = []       # first vertex of the primitive owning each face (for uint16 chunking)
        self._prim_start = 0

    def begin(self):
        self._prim_start = len(self.V)

    def vert(self, p, color, mat, em):
        self.V.append((float(p[0]), float(p[1]), float(p[2])))
        self.C.append(color)
        self.M.append(mat)
        self.E.append(em)
        return len(self.V) - 1

    def face(self, idx):
        self.F.append(idx)
        self.prim.append(self._prim_start)

    # --- primitives -------------------------------------------------------------------------
    def quad(self, a, b, c, d, color, mat=MATTE, em=0.0, top=None, cell=None):
        """Quad a-b-c-d (CCW from the front); a,b bottom color, c,d `top`. Optional grid subdivision."""
        self.begin()
        top = top or color
        a, b, c, d = map(np.asarray, (a, b, c, d))
        nu = nv = 1
        if cell:
            nu = max(1, min(64, int(math.ceil(np.linalg.norm(b - a) / cell))))
            nv = max(1, min(64, int(math.ceil(np.linalg.norm(d - a) / cell))))
        base = len(self.V)
        for j in range(nv + 1):
            t = j / nv
            left = a + (d - a) * t
            right = b + (c - b) * t
            col = mix(color, top, t)
            for i in range(nu + 1):
                self.vert(left + (right - left) * (i / nu), col, mat, em)
        for j in range(nv):
            for i in range(nu):
                k = base + j * (nu + 1) + i
                self.face([k, k + 1, k + nu + 2, k + nu + 1])

    def flat(self, x0, z0, x1, z1, y, color, mat=MATTE, em=0.0, cell=None):
        self.quad((x0, y, z1), (x1, y, z1), (x1, y, z0), (x0, y, z0), color, mat, em, cell=cell)

    def box(self, x0, y0, z0, x1, y1, z1, color, top=None, mat=MATTE, em=0.0, ao=0.18, cell=None, bottom=False):
        top = top or color
        lo = mul(color, 1.0 - ao)
        self.quad((x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0), top, mat, em, cell=cell)
        self.quad((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1), lo, mat, em, top=color, cell=cell)
        self.quad((x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0), lo, mat, em, top=color, cell=cell)
        self.quad((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0), lo, mat, em, top=color, cell=cell)
        self.quad((x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1), lo, mat, em, top=color, cell=cell)
        if bottom:
            self.quad((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), lo, mat, em)

    def obox(self, cx, cz, yaw, hw, hd, y0, y1, color, top=None, mat=MATTE, em=0.0):
        c, s = math.cos(yaw), math.sin(yaw)

        def p(lx, y, lz):
            return (cx + c * lx + s * lz, y, cz - s * lx + c * lz)

        top = top or color
        lo = mul(color, 0.82)
        self.quad(p(-hw, y1, hd), p(hw, y1, hd), p(hw, y1, -hd), p(-hw, y1, -hd), top, mat, em)
        self.quad(p(-hw, y0, hd), p(hw, y0, hd), p(hw, y1, hd), p(-hw, y1, hd), lo, mat, em, top=color)
        self.quad(p(hw, y0, -hd), p(-hw, y0, -hd), p(-hw, y1, -hd), p(hw, y1, -hd), lo, mat, em, top=color)
        self.quad(p(-hw, y0, -hd), p(-hw, y0, hd), p(-hw, y1, hd), p(-hw, y1, -hd), lo, mat, em, top=color)
        self.quad(p(hw, y0, hd), p(hw, y0, -hd), p(hw, y1, -hd), p(hw, y1, hd), lo, mat, em, top=color)

    def cyl(self, cx, cz, r, y0, y1, sides, color, top=None, rtop=None, mat=MATTE, em=0.0, cap=True):
        self.begin()
        rtop = r if rtop is None else rtop
        top = top or color
        base = len(self.V)
        for i in range(sides):
            a = 2 * math.pi * i / sides
            self.vert((cx + math.cos(a) * r, y0, cz + math.sin(a) * r), mul(color, 0.85), mat, em)
            self.vert((cx + math.cos(a) * rtop, y1, cz + math.sin(a) * rtop), color, mat, em)
        for i in range(sides):
            j = (i + 1) % sides
            b0, t0, b1, t1 = base + 2 * i, base + 2 * i + 1, base + 2 * j, base + 2 * j + 1
            self.face([b1, b0, t0, t1])
        if cap and rtop > 0.001:
            ring = [self.vert((cx + math.cos(2 * math.pi * i / sides) * rtop, y1, cz + math.sin(2 * math.pi * i / sides) * rtop), top, mat, em)
                    for i in range(sides)]
            self.face(list(reversed(ring)))

    def cone(self, cx, cz, r, y0, y1, sides, color, mat=MATTE, em=0.0):
        self.begin()
        apex = self.vert((cx, y1, cz), color, mat, em)
        ring = [self.vert((cx + math.cos(2 * math.pi * i / sides) * r, y0, cz + math.sin(2 * math.pi * i / sides) * r),
                          mul(color, 0.8), mat, em) for i in range(sides)]
        for i in range(sides):
            self.face([ring[(i + 1) % sides], ring[i], apex])

    def sphere(self, cx, cy, cz, rx, ry, rz, stacks, slices, color, mat=MATTE, em=0.0):
        self.begin()
        base = len(self.V)
        for i in range(stacks + 1):
            v = math.pi * i / stacks
            for j in range(slices):
                u = 2 * math.pi * j / slices
                shade = 0.82 + 0.18 * (1 - i / stacks)
                self.vert((cx + rx * math.sin(v) * math.cos(u), cy + ry * math.cos(v), cz + rz * math.sin(v) * math.sin(u)),
                          mul(color, shade), mat, em)
        for i in range(stacks):
            for j in range(slices):
                a = base + i * slices + j
                b = base + (i + 1) * slices + j
                c = base + (i + 1) * slices + (j + 1) % slices
                d = base + i * slices + (j + 1) % slices
                self.face([a, d, c, b])

    def ellipse_band(self, rx1, rz1, y1, rx2, rz2, y2, a0, a1, seg, color, color2=None, mat=MATTE, em=0.0,
                     cx=0.0, cz=0.0, radial=1):
        """Band between ring (rx1,rz1,y1) and (rx2,rz2,y2); faces up / toward the center like the Kotlin version."""
        self.begin()
        color2 = color2 or color
        base = len(self.V)
        for k in range(radial + 1):
            t = k / radial
            rx, rz, y = rx1 + (rx2 - rx1) * t, rz1 + (rz2 - rz1) * t, y1 + (y2 - y1) * t
            col = mix(color, color2, t)
            for i in range(seg + 1):
                a = a0 + (a1 - a0) * i / seg
                self.vert((cx + rx * math.cos(a), y, cz + rz * math.sin(a)), col, mat, em)
        p0 = np.array(self.V[base])
        p1 = np.array(self.V[base + 1])
        q0 = np.array(self.V[base + seg + 1])
        n = np.cross(p1 - p0, q0 - p0)
        to_center = np.array([cx - p0[0], 0.0, cz - p0[2]])
        keep = n[1] > 0 or (abs(n[1]) < 1e-3 and np.dot(n, to_center) > 0)
        for k in range(radial):
            for i in range(seg):
                p0, p1 = base + k * (seg + 1) + i, base + k * (seg + 1) + i + 1
                q0, q1 = p0 + seg + 1, p1 + seg + 1
                self.face([p0, p1, q1, q0] if keep else [p1, p0, q0, q1])

    def ellipse_disk(self, cx, cz, rx, rz, y, seg, color, mat=MATTE, em=0.0):
        self.begin()
        c = self.vert((cx, y, cz), color, mat, em)
        ring = [self.vert((cx + rx * math.cos(2 * math.pi * i / seg), y, cz + rz * math.sin(2 * math.pi * i / seg)), color, mat, em)
                for i in range(seg)]
        for i in range(seg):
            self.face([c, ring[(i + 1) % seg], ring[i]])

    def prism(self, pts, y0, y1, color, top=None, mat=MATTE, em=0.0):
        """Vertical extrusion of a convex CCW (seen from above, +y) polygon given as (x, z)."""
        top = top or color
        self.begin()
        ring = [self.vert((x, y1, z), top, mat, em) for (x, z) in pts]
        self.face(list(reversed(ring)))
        n = len(pts)
        for i in range(n):
            (xa, za), (xb, zb) = pts[i], pts[(i + 1) % n]
            self.quad((xb, y0, zb), (xa, y0, za), (xa, y1, za), (xb, y1, zb), mul(color, 0.82), mat, em, top=color)


# ------------------------------------------------------------------ shared props
def tree_round(g, rnd, x, z, s=1.0):
    g.cyl(x, z, 0.2 * s, 0, 2.4 * s, 6, PAL["trunk"], rtop=0.14 * s)
    col = leaf(rnd)
    g.sphere(x, 3.6 * s, z, 2.1 * s, 1.8 * s, 2.1 * s, 5, 8, col, FOLIAGE)
    g.sphere(x + 0.9 * s, 3.0 * s, z + 0.4 * s, 1.3 * s, 1.1 * s, 1.3 * s, 4, 7, mul(col, 0.95), FOLIAGE)


def tree_cone(g, rnd, x, z, s=1.0):
    g.cyl(x, z, 0.18 * s, 0, 2.0 * s, 6, PAL["trunk"])
    col = mul(leaf(rnd), 0.9)
    g.cone(x, z, 1.7 * s, 1.4 * s, 4.3 * s, 9, col, FOLIAGE)
    g.cone(x, z, 1.25 * s, 3.0 * s, 5.6 * s, 9, col, FOLIAGE)


def tree(g, rnd, x, z, s=1.0, lod=0):
    if lod:
        # Pohon jauh: satu tajuk sederhana.
        g.cyl(x, z, 0.2 * s, 0, 2.4 * s, 4, PAL["trunk"], cap=False)
        g.sphere(x, 3.6 * s, z, 2.1 * s, 1.8 * s, 2.1 * s, 3, 6, leaf(rnd), FOLIAGE)
        return
    (tree_round if rnd.random() < 0.6 else tree_cone)(g, rnd, x, z, s)


def palm(g, rnd, x, z, s=1.0):
    g.cyl(x, z, 0.17 * s, 0, 6.2 * s, 6, PAL["trunk"], rtop=0.11 * s)
    col = leaf(rnd)
    top = (x, 6.3 * s, z)
    for k in range(7):
        a = 2 * math.pi * k / 7 + rnd.random() * 0.3
        tip = (x + math.cos(a) * 2.6 * s, 5.4 * s, z + math.sin(a) * 2.6 * s)
        side = (-math.sin(a) * 0.45 * s, 0.0, math.cos(a) * 0.45 * s)
        g.quad((top[0] - side[0], top[1], top[2] - side[2]), (top[0] + side[0], top[1], top[2] + side[2]),
               (tip[0] + side[0] * 0.3, tip[1], tip[2] + side[2] * 0.3), (tip[0] - side[0] * 0.3, tip[1], tip[2] - side[2] * 0.3),
               col, FOLIAGE)


def car(g, rnd, x, z, yaw):
    col = rnd.choice(CAR_COLORS)
    g.obox(x, z, yaw, 0.9, 2.1, 0.3, 0.95, col, mat=GLOSSY)
    g.obox(x, z, yaw, 0.8, 1.0, 0.95, 1.42, hx(0x33424A), mat=GLASS)
    c, s = math.cos(yaw), math.sin(yaw)
    for lx in (-0.85, 0.85):
        for lz in (-1.4, 1.4):
            g.obox(x + c * lx + s * lz, z - s * lx + c * lz, yaw, 0.12, 0.32, 0.0, 0.6, hx(0x1E1E22))


def street_lamp(g, x, z):
    g.cyl(x, z, 0.09, 0, 6.5, 6, PAL["steel"])
    g.box(x - 0.6, 6.4, z - 0.15, x + 0.6, 6.6, z + 0.15, PAL["steel"])
    g.box(x - 0.45, 6.25, z - 0.12, x + 0.45, 6.4, z + 0.12, PAL["lamp"], em=0.6)


def tent(g, x, z, color, s=1.0):
    for (dx, dz) in ((-2.5, -2.5), (2.5, 2.5), (-2.5, 2.5), (2.5, -2.5)):
        g.box(x + dx * s - 0.07, 0, z + dz * s - 0.07, x + dx * s + 0.07, 2.5 * s, z + dz * s + 0.07, PAL["steel"], ao=0)
    g.cone(x, z, 3.7 * s, 2.5 * s, 4.6 * s, 4, color)


# ------------------------------------------------------------------ city & site
class Rect:
    def __init__(self, x0, z0, x1, z1):
        self.x0, self.z0, self.x1, self.z1 = x0, z0, x1, z1

    def expand(self, m):
        return Rect(self.x0 - m, self.z0 - m, self.x1 + m, self.z1 + m)

    @property
    def w(self):
        return self.x1 - self.x0

    @property
    def d(self):
        return self.z1 - self.z0

    def inside(self, x, z, m=0.0):
        return self.x0 - m <= x <= self.x1 + m and self.z0 - m <= z <= self.z1 + m

    def overlaps(self, o):
        return self.x0 < o.x1 and o.x0 < self.x1 and self.z0 < o.z1 and o.z0 < self.z1


def footprint(fam):
    if fam in TIERS:
        rx, rz, y, rows, dr, dy = TIERS[fam][-1]
        rxt, rzt = rx + rows * dr, rz + rows * dr
        return Rect(-rxt - 8, -rzt - 8, rxt + 8, rzt + 8)
    w, d = PLAN[fam]
    return Rect(-w / 2 - 4, -d / 2 - 10, w / 2 + 4, d / 2 + 4)


def building(g, rnd, x0, z0, x1, z1, h, detail=True):
    wall = rnd.choice(CITY_WALLS)
    roof = rnd.choice(CITY_ROOFS)
    g.flat(x0 - 2.5, z0 - 2.5, x1 + 2.5, z1 + 2.5, 0.005, PAL["pave"])
    kind = rnd.random()
    if kind < 0.18 and h < 14:
        # Rumah/ruko beratap pelana.
        g.box(x0, 0, z0, x1, h, z1, wall, mat=ROUGH, ao=0.22)
        ridge = h + min(x1 - x0, z1 - z0) * 0.35
        zc = (z0 + z1) / 2
        g.quad((x0, h, z1), (x1, h, z1), (x1, ridge, zc), (x0, ridge, zc), roof, ROUGH)
        g.quad((x1, h, z0), (x0, h, z0), (x0, ridge, zc), (x1, ridge, zc), mul(roof, 0.85), ROUGH)
        g.quad((x0, h, z0), (x0, h, z1), (x0, ridge, zc), (x0, ridge, zc), wall, ROUGH)
        g.quad((x1, h, z1), (x1, h, z0), (x1, ridge, zc), (x1, ridge, zc), wall, ROUGH)
    else:
        g.box(x0, 0, z0, x1, h, z1, wall, top=mix(roof, wall, 0.35), mat=ROUGH, ao=0.22)
        if h > 20 and rnd.random() < 0.5:
            # Menara bertingkat mundur.
            inset = min(x1 - x0, z1 - z0) * 0.2
            h2 = h + 6 + rnd.random() * 14
            g.box(x0 + inset, h, z0 + inset, x1 - inset, h2, z1 - inset, wall, top=roof, mat=ROUGH)
            h_top = h2
        else:
            h_top = h
            # Parapet.
            g.box(x0, h, z0, x1, h + 0.6, z0 + 0.3, mul(wall, 0.92))
            g.box(x0, h, z1 - 0.3, x1, h + 0.6, z1, mul(wall, 0.92))
        # Pita jendela kaca per lantai di keempat sisi.
        y = 3.0 if detail else h
        while y < h - 1.4:
            for (ax, az, bx, bz, off) in ((x0, z1, x1, z1, (0, 0.04)), (x1, z0, x0, z0, (0, -0.04)),
                                          (x1, z1, x1, z0, (0.04, 0)), (x0, z0, x0, z1, (-0.04, 0))):
                ox, oz = off
                g.quad((ax + ox, y, az + oz), (bx + ox, y, bz + oz), (bx + ox, y + 1.5, bz + oz), (ax + ox, y + 1.5, az + oz),
                       PAL["glass"], GLASS)
            y += 3.3
        if not detail:
            return
        g.box(x0 + 1.5, h_top, z0 + 1.5, x0 + 4, h_top + 1.2, z0 + 3.5, PAL["steel"])
        if x1 - x0 > 14:
            g.cyl(x1 - 4, z1 - 4, 1.4, h_top, h_top + 2.6, 10, PAL["concrete"])


def road(g, x0, z0, x1, z1, horizontal):
    g.flat(x0, z0, x1, z1, 0.03, PAL["road"], ROUGH, cell=6.0)
    if horizontal:
        zc = (z0 + z1) / 2
        x = x0 + 2
        while x < x1 - 4:
            g.flat(x, zc - 0.12, x + 3, zc + 0.12, 0.04, PAL["road_line"])
            x += 7
    else:
        xc = (x0 + x1) / 2
        z = z0 + 2
        while z < z1 - 4:
            g.flat(xc - 0.12, z, xc + 0.12, z + 3, 0.04, PAL["road_line"])
            z += 7


def environment(g, fam, rnd):
    fp = footprint(fam)
    span = max(fp.w, fp.d)
    coastal = fam == "COASTAL_BEACH_CLUB"
    green = fam in ("OPEN_FIELD", "MULTI_STAGE", "AMPHITHEATER_SLOPE")
    bowl = fam in TIERS
    site = fp.expand(14 if bowl else 10)
    road_w = 10.0
    r = site.expand(4)
    road_outer = r.expand(road_w + 3.5)
    reach = span * 2.4       # the app draws the infinite ground beyond this radius

    # Tanah dekat (berpetak untuk AO), trotoar, kavling.
    ground = PAL["sand"] if coastal else PAL["city_grass"]
    g.flat(-reach, -reach, reach, reach, -0.03, ground, MATTE if coastal else GRASS, cell=max(6.0, span / 18))
    if coastal:
        g.flat(-reach, -reach, reach, fp.z0 - 14, -0.01, PAL["water_deep"], WATER, cell=12.0)
        g.flat(-reach, fp.z0 - 14, reach, fp.z0 - 9, 0.0, PAL["water"], WATER, cell=6.0)
    else:
        g.flat(road_outer.x0, road_outer.z0, road_outer.x1, road_outer.z1, -0.015, PAL["pave"], ROUGH, cell=4.0)
    g.flat(site.x0, site.z0, site.x1, site.z1, 0.02, PAL["grass"] if green else PAL["pave2"], GRASS if green else ROUGH, cell=4.0)

    # Jalan keliling kavling + trotoar + jalan raya keluar kota (kesan peta isometrik).
    road(g, r.x0 - road_w, r.z1, r.x1 + road_w, r.z1 + road_w, True)
    road(g, r.x0 - road_w, r.z0 - road_w, r.x1 + road_w, r.z0, True)
    road(g, r.x0 - road_w, r.z0, r.x0, r.z1, False)
    road(g, r.x1, r.z0, r.x1 + road_w, r.z1, False)
    if not coastal:
        road(g, -road_w / 2, r.z1 + road_w, road_w / 2, reach, False)      # jalan utama ke kamera
        road(g, r.x1 + road_w, -road_w / 2, reach, road_w / 2, True)       # jalan ke timur
        road(g, -reach, -road_w / 2, r.x0 - road_w, road_w / 2, True)      # jalan ke barat
    for x in np.arange(r.x0, r.x1, 18.0):
        street_lamp(g, x, r.z1 + road_w + 1.2)
        street_lamp(g, x, r.z0 - road_w - 1.2)

    # Parkiran (sisi kamera) berisi mobil.
    lot = Rect(fp.x0 + fp.w * 0.08, site.z1 - 2 - min(26, span * 0.22), fp.x0 + fp.w * 0.55, site.z1 - 2)
    if not bowl:
        # Venue persegi menempati seluruh tapaknya: parkiran di luar tapak, satu baris.
        lot = Rect(lot.x0, fp.z1 + 1.0, lot.x1, site.z1 - 0.5)
    two_rows = lot.d >= 11
    if lot.d >= 6 and not coastal:
        g.flat(lot.x0, lot.z0, lot.x1, lot.z1, 0.04, hx(0xA5A39E), ROUGH, cell=4.0)
        x = lot.x0 + 1.6
        while x < lot.x1 - 1.6:
            g.flat(x - 0.06, lot.z1 - 5.6, x + 0.06, lot.z1 - 1, 0.05, PAL["road_line"])
            if two_rows:
                g.flat(x - 0.06, lot.z0 + 1, x + 0.06, lot.z0 + 5.6, 0.05, PAL["road_line"])
                if rnd.random() < 0.7:
                    car(g, rnd, x + 1.25, lot.z0 + 3.3, 0.0)
            if rnd.random() < 0.7:
                car(g, rnd, x + 1.25, lot.z1 - 3.3, math.pi)
            x += 2.6
    # Mobil di jalan.
    for _ in range(10 if not coastal else 4):
        t = rnd.random()
        car(g, rnd, r.x0 + (r.x1 - r.x0) * t, r.z1 + road_w * (0.28 if rnd.random() < 0.5 else 0.72), math.pi / 2)

    # Taman sudut berpohon.
    core = fp.expand(-min(fp.w, fp.d) * 0.2) if bowl else fp.expand(-2)
    if not green and not coastal:
        lw, ld = site.w * 0.2, site.d * 0.2
        for (cx, cz) in ((site.x0, site.z0), (site.x1 - lw, site.z0), (site.x0, site.z1 - ld), (site.x1 - lw, site.z1 - ld)):
            lawn = Rect(cx + 1.5, cz + 1.5, cx + lw - 1.5, cz + ld - 1.5)
            if lawn.w < 4 or lawn.d < 4 or lawn.overlaps(lot.expand(1)) or lawn.overlaps(core):
                continue
            g.flat(lawn.x0, lawn.z0, lawn.x1, lawn.z1, 0.03, PAL["grass"], GRASS, cell=2.5)
            g.box(lawn.x0 - 0.25, 0.02, lawn.z0 - 0.25, lawn.x1 + 0.25, 0.14, lawn.z0, PAL["concrete"], ao=0)
            g.box(lawn.x0 - 0.25, 0.02, lawn.z1, lawn.x1 + 0.25, 0.14, lawn.z1 + 0.25, PAL["concrete"], ao=0)
            for _ in range(int(max(2, min(12, lawn.w * lawn.d / 36)))):
                tree(g, rnd, lawn.x0 + 1.5 + (lawn.w - 3) * rnd.random(), lawn.z0 + 1.5 + (lawn.d - 3) * rnd.random(),
                     0.7 + rnd.random() * 0.6)

    # Deretan pohon di tepi kavling dan seberang jalan.
    def edge_points(rect, inset, count):
        for _ in range(count):
            t, side = rnd.random(), rnd.randrange(4)
            if side == 0:
                yield rect.x0 + rect.w * t, rect.z1 - inset
            elif side == 1:
                yield rect.x0 + rect.w * t, rect.z0 + inset
            elif side == 2:
                yield rect.x0 + inset, rect.z0 + rect.d * t
            else:
                yield rect.x1 - inset, rect.z0 + rect.d * t

    for (x, z) in edge_points(site, 3.0, 70 if green else 48):
        if lot.inside(x, z, 2) or core.inside(x, z, 1):
            continue
        (palm if coastal else tree)(g, rnd, x, z, 0.8 + rnd.random() * 0.6)
    for (x, z) in edge_points(r, -(road_w + 3), 60):
        if coastal and z < fp.z0:
            continue
        if abs(x) < road_w and z > r.z1:
            continue
        tree(g, rnd, x, z, 0.9 + rnd.random() * 0.5, lod=1)

    # Blok-blok kota di luar jalan keliling: grid jalan kecil dengan gedung beragam.
    block = 34.0
    city = road_outer.expand(4)
    lim = min(reach - 10, span * 1.9)
    zx = np.arange(-lim, lim, block)
    for bx in zx:
        for bz in zx:
            cx0, cz0, cx1, cz1 = bx + 3, bz + 3, bx + block - 3, bz + block - 3
            if Rect(cx0, cz0, cx1, cz1).overlaps(city):
                continue
            if coastal and cz1 > fp.z0 - 16 and cz0 < fp.z0 - 4:
                continue
            if coastal and cz0 < fp.z0 - 9:
                continue  # laut
            if not coastal and abs((cx0 + cx1) / 2) < road_w and cz0 > r.z1:
                continue  # jalan utama
            dist = math.hypot((cx0 + cx1) / 2, (cz0 + cz1) / 2)
            if dist > lim:
                continue
            roll = rnd.random()
            if roll < 0.22:
                # Taman kota.
                g.flat(cx0, cz0, cx1, cz1, 0.02, PAL["grass"], GRASS, cell=6.0)
                for _ in range(4):
                    tree(g, rnd, cx0 + 2 + (cx1 - cx0 - 4) * rnd.random(), cz0 + 2 + (cz1 - cz0 - 4) * rnd.random(), 1.0, lod=1)
                continue
            near = 1.0 - min(1.0, dist / lim)
            # 1–4 gedung per blok, makin tinggi di dekat venue besar.
            splits = rnd.choice((1, 2, 2, 4))
            sub = []
            if splits == 1:
                sub = [(cx0, cz0, cx1, cz1)]
            elif splits == 2:
                mx = (cx0 + cx1) / 2
                sub = [(cx0, cz0, mx - 1.5, cz1), (mx + 1.5, cz0, cx1, cz1)]
            else:
                mx, mz = (cx0 + cx1) / 2, (cz0 + cz1) / 2
                sub = [(cx0, cz0, mx - 1.5, mz - 1.5), (mx + 1.5, cz0, cx1, mz - 1.5),
                       (cx0, mz + 1.5, mx - 1.5, cz1), (mx + 1.5, mz + 1.5, cx1, cz1)]
            for (a0, b0, a1, b1) in sub:
                inset = rnd.random() * 2.5
                tall = rnd.random() < 0.12
                h = 5 + rnd.random() * (9 + (30 if tall else 10) * near * (1.0 if bowl else 0.7))
                building(g, rnd, a0 + inset, b0 + inset, a1 - inset, b1 - inset, h, detail=dist < span * 1.05)
    return fp, site, lot


# ------------------------------------------------------------------ venue families
def interior_room(g, room, height, inner, floor, front_low, floor_mat=MATTE):
    t = 1.2
    g.flat(room.x0, room.z0, room.x1, room.z1, 0.05, floor, floor_mat, cell=1.5)
    g.box(room.x0 - t, 0, room.z0 - t, room.x1 + t, height, room.z0, PAL["facade"], top=PAL["concrete_dark"], cell=2.0)
    g.box(room.x0 - t, 0, room.z0, room.x0, height, room.z1, PAL["facade"], top=PAL["concrete_dark"], cell=2.0)
    g.box(room.x1, 0, room.z0, room.x1 + t, height, room.z1, PAL["facade"], top=PAL["concrete_dark"], cell=2.0)
    g.box(room.x0 - t, 0, room.z1, room.x1 + t, front_low, room.z1 + t, PAL["facade"], top=PAL["concrete_dark"], cell=2.0)
    g.quad((room.x0 + 0.01, 0, room.z1), (room.x0 + 0.01, 0, room.z0), (room.x0 + 0.01, height, room.z0), (room.x0 + 0.01, height, room.z1),
           mul(inner, 0.8), top=inner, cell=1.5)
    g.quad((room.x1 - 0.01, 0, room.z0), (room.x1 - 0.01, 0, room.z1), (room.x1 - 0.01, height, room.z1), (room.x1 - 0.01, height, room.z0),
           mul(inner, 0.8), top=inner, cell=1.5)
    g.quad((room.x0, 0, room.z0 + 0.01), (room.x1, 0, room.z0 + 0.01), (room.x1, height, room.z0 + 0.01), (room.x0, height, room.z0 + 0.01),
           mul(inner, 0.8), top=inner, cell=1.5)
    # Pilaster luar.
    x = room.x0
    while x <= room.x1:
        g.box(x - 0.4, 0, room.z0 - t - 0.5, x + 0.4, height + 0.4, room.z0 - t, mul(PAL["facade"], 0.95))
        x += 6
    z = room.z0
    while z <= room.z1:
        g.box(room.x0 - t - 0.5, 0, z - 0.4, room.x0 - t, height + 0.4, z + 0.4, mul(PAL["facade"], 0.95))
        g.box(room.x1 + t, 0, z - 0.4, room.x1 + t + 0.5, height + 0.4, z + 0.4, mul(PAL["facade"], 0.95))
        z += 6


def stage_rect(fam):
    w, d = PLAN[fam]
    return Rect((0.28 - 0.5) * w, (0.08 - 0.5) * d, (0.72 - 0.5) * w, (0.20 - 0.5) * d)


def fence(g, r):
    def run(x0, z0, x1, z1):
        n = max(1, int(math.hypot(x1 - x0, z1 - z0) / 3))
        for i in range(n + 1):
            x, z = x0 + (x1 - x0) * i / n, z0 + (z1 - z0) * i / n
            g.box(x - 0.06, 0, z - 0.06, x + 0.06, 2.1, z + 0.06, PAL["steel"], ao=0)
        g.quad((x0, 0.2, z0), (x1, 0.2, z1), (x1, 2.0, z1), (x0, 2.0, z0), hx(0x5F7F7D), cell=3.0)

    run(r.x0, r.z1, r.x1, r.z1)
    run(r.x1, r.z0, r.x1, r.z1)
    run(r.x0, r.z0, r.x0, r.z1)


def bowl(g, fam, rnd):
    tiers = TIERS[fam]
    tau = 2 * math.pi
    seg = 160
    stadium = fam == "STADIUM"
    prev_top = 0.0
    for ti, (rx, rz, y, rows, dr, dy) in enumerate(tiers):
        g.ellipse_band(rx, rz, prev_top, rx, rz, y, 0, tau, seg, PAL["concrete_dark"], PAL["concrete"], radial=max(1, int((y - prev_top) / 1.5)))
        g.ellipse_band(rx - 0.05, rz - 0.05, y - 1.0, rx - 0.05, rz - 0.05, y - 0.1, 0, tau, seg,
                       PAL["orange"] if ti == 0 else PAL["teal_light"], PAL["cream"], em=0.85)
        for r in range(rows):
            h0, h1 = y + r * dy, y + (r + 1) * dy
            rx0, rz0 = rx + r * dr, rz + r * dr
            g.ellipse_band(rx0, rz0, h0, rx0, rz0, h1, 0, tau, seg, PAL["concrete_dark"])
            g.ellipse_band(rx0, rz0, h1, rx0 + dr, rz0 + dr, h1, 0, tau, seg, PAL["concrete"], mat=ROUGH)
        # Tangga lorong (aisle) radial: garis terang tiap sektor.
        naisle = 24 if stadium else 16
        for k in range(naisle):
            a = tau * (k + 0.5) / naisle
            ca, sa = math.cos(a), math.sin(a)
            tx, tz = -sa * 0.55, ca * 0.55          # lebar lorong (tegak lurus radial)
            x0, z0, y0 = rx * ca, rz * sa, y + dy + 0.03
            x1, z1, y1 = (rx + rows * dr) * ca, (rz + rows * dr) * sa, y + rows * dy + 0.03
            g.quad((x0 - tx, y0, z0 - tz), (x0 + tx, y0, z0 + tz), (x1 + tx, y1, z1 + tz), (x1 - tx, y1, z1 - tz), PAL["cream"])
        rxt, rzt, yt = rx + rows * dr, rz + rows * dr, y + rows * dy
        if ti < len(tiers) - 1:
            nrx, nrz = tiers[ti + 1][0], tiers[ti + 1][1]
            g.ellipse_band(rxt, rzt, yt, nrx, nrz, yt, 0, tau, seg, hx(0xD9DDDB), mat=ROUGH, radial=2)
            # Pintu vomitory gelap di selasar.
            for k in range(12):
                a = tau * (k + 0.25) / 12
                g.obox((nrx - 0.02) * math.cos(a), (nrz - 0.02) * math.sin(a), -a, 1.4, 0.05, yt, yt + 2.4, hx(0x3A3F44))
        prev_top = yt
    rx, rz, y, rows, dr, dy = tiers[-1]
    rxt, rzt, yt = rx + rows * dr, rz + rows * dr, y + rows * dy
    fr, fz, fh = rxt + 1.5, rzt + 1.5, yt + 3
    g.ellipse_band(rxt, rzt, yt, rxt, rzt, fh, 0, tau, seg, PAL["concrete"])
    g.ellipse_band(fr, fz, 0, fr, fz, fh, 0, tau, seg, mul(PAL["facade"], 0.86), PAL["facade"], radial=max(2, int(fh / 2.5)))
    g.ellipse_band(rxt, rzt, fh, fr, fz, fh, 0, tau, seg, PAL["concrete"])
    # Pita kaca di fasad (lobi) dan rusuk fasad.
    g.ellipse_band(fr + 0.05, fz + 0.05, 1.2, fr + 0.05, fz + 0.05, 4.2, 0, tau, seg, PAL["glass"], mat=GLASS)
    g.ellipse_band(fr + 0.06, fz + 0.06, fh * 0.55, fr + 0.06, fz + 0.06, fh * 0.55 + 1.2, 0, tau, seg,
                   PAL["teal"] if stadium else PAL["orange"], mul(PAL["teal"], 1.4) if stadium else PAL["orange"])
    ribs = 64 if stadium else 40
    for i in range(ribs):
        a = tau * i / ribs
        g.obox((fr + 0.6) * math.cos(a), (fz + 0.6) * math.sin(a), -a, 0.45, 0.6, 0, fh + 1, PAL["facade"])
    # Atap kanopi membran dengan rangka baja dan potongan tengah (gaya peta 3D).
    roof_h = fh + (6 if stadium else 4)
    inner = 0.78 if stadium else 0.74
    g.ellipse_band(fr + 1, fz + 1, roof_h - 1, fr * inner, fz * inner, roof_h + 1.5, 0, tau, seg, hx(0xF7F5EF), hx(0xE8E6DF), radial=4)
    g.ellipse_band(fr * inner, fz * inner, roof_h + 1.5, fr * inner, fz * inner, roof_h + 0.6, 0, tau, seg, PAL["steel"])
    for i in range(32 if stadium else 20):
        a = tau * i / (32 if stadium else 20)
        # Rusuk atap radial (sedikit di atas membran).
        x0, z0 = (fr + 1) * math.cos(a), (fz + 1) * math.sin(a)
        x1, z1 = fr * inner * math.cos(a), fz * inner * math.sin(a)
        n = 6
        for k in range(n):
            t0, t1 = k / n, (k + 1) / n
            ya, yb = roof_h - 1 + 2.5 * t0 + 0.15, roof_h - 1 + 2.5 * t1 + 0.15
            xa, za = x0 + (x1 - x0) * t0, z0 + (z1 - z0) * t0
            xb, zb = x0 + (x1 - x0) * t1, z0 + (z1 - z0) * t1
            g.obox((xa + xb) / 2, (za + zb) / 2, -a, (math.hypot(xb - xa, zb - za)) / 2, 0.18, (ya + yb) / 2 - 0.1, (ya + yb) / 2 + 0.1,
                   PAL["steel"])
    for i in range(16):
        a = tau * i / 16
        g.obox((fr + 0.8) * math.cos(a), (fz + 0.8) * math.sin(a), -a, 0.5, 0.5, 0, roof_h, PAL["steel"])
    if stadium:
        for i in range(10):
            a = tau * (i + 0.5) / 10
            g.obox(fr * inner * math.cos(a), fz * inner * math.sin(a), -a, 2.4, 0.3, roof_h + 1.2, roof_h + 2.4, hx(0xFFF6D8), em=1.0)
        # Menara lampu sorot di empat penjuru.
        for a in (0.7, math.pi - 0.7, math.pi + 0.7, -0.7):
            x, z = (fr + 9) * math.cos(a), (fz + 9) * math.sin(a)
            g.cyl(x, z, 0.8, 0, roof_h + 14, 8, PAL["steel"], rtop=0.5)
            g.obox(x, z, -a, 3.2, 0.5, roof_h + 12, roof_h + 16, PAL["steel"])
            g.obox(x - math.cos(a) * 0.6, z - math.sin(a) * 0.6, -a, 3.0, 0.1, roof_h + 12.3, roof_h + 15.7, hx(0xFFF6D8), em=1.0)
    # Gerbang masuk dengan kanopi di 4 sumbu.
    for a in (math.pi / 2, -math.pi / 2, 0.0, math.pi):
        x, z = (fr + 3) * math.cos(a), (fz + 3) * math.sin(a)
        g.obox(x, z, -a, 7, 2.5, 3.6, 4.0, PAL["orange"])
        for s in (-6, 6):
            g.obox(x - math.sin(a) * s, z + math.cos(a) * s, -a, 0.15, 0.15, 0, 3.6, PAL["steel"])


def field_stadium(g):
    rx, rz = TIERS["STADIUM"][0][0], TIERS["STADIUM"][0][1]
    g.ellipse_disk(0, 0, rx, rz, 0.03, 120, PAL["track"], ROUGH)
    for k in range(1, 6):
        g.ellipse_band(rx - 7 + k * 1.2, rz - 6 + k * 1.2, 0.035, rx - 7 + k * 1.2 + 0.08, rz - 6 + k * 1.2 + 0.08, 0.035, 0, 2 * math.pi, 120,
                       PAL["road_line"])
    g.ellipse_disk(0, 0, rx - 7, rz - 6, 0.04, 120, hx(0x6E9D5A), GRASS)
    f = Rect(-52, -35, 52, 35)
    for i in range(14):
        x0 = f.x0 + f.w * i / 14
        x1 = f.x0 + f.w * (i + 1) / 14
        g.flat(x0, f.z0, x1, f.z1, 0.05, PAL["grass"] if i % 2 == 0 else PAL["grass_dark"], GRASS, cell=3.0)
    w = 0.15
    fi = f.expand(-1)
    for (a, b, c, d) in ((fi.x0, fi.z0, fi.x1, fi.z0 + w), (fi.x0, fi.z1 - w, fi.x1, fi.z1), (fi.x0, fi.z0, fi.x0 + w, fi.z1),
                         (fi.x1 - w, fi.z0, fi.x1, fi.z1), (-0.08, fi.z0, 0.08, fi.z1)):
        g.flat(a, b, c, d, 0.06, PAL["road_line"])
    g.ellipse_band(9.0, 9.0, 0.06, 9.15, 9.15, 0.06, 0, 2 * math.pi, 48, PAL["road_line"])
    for sx in (-1, 1):
        # Kotak penalti dan gawang.
        xe = fi.x1 if sx > 0 else fi.x0
        x_in = xe - sx * 16.5
        a0, a1 = min(xe, x_in), max(xe, x_in)
        g.flat(a0, -20, a1, -20 + w, 0.06, PAL["road_line"])
        g.flat(a0, 20 - w, a1, 20, 0.06, PAL["road_line"])
        g.flat(x_in - w / 2, -20, x_in + w / 2, 20, 0.06, PAL["road_line"])
        g.box(xe - 0.1 * sx - 0.06, 0, -3.66, xe - 0.1 * sx + 0.06, 2.44, -3.5, PAL["cream"], ao=0)
        g.box(xe - 0.1 * sx - 0.06, 0, 3.5, xe - 0.1 * sx + 0.06, 2.44, 3.66, PAL["cream"], ao=0)
        g.box(xe - 0.1 * sx - 0.06, 2.3, -3.66, xe - 0.1 * sx + 0.06, 2.44, 3.66, PAL["cream"], ao=0)


def arena_floor(g):
    rx, rz = TIERS["INDOOR_ARENA"][0][0], TIERS["INDOOR_ARENA"][0][1]
    w, d = PLAN["INDOOR_ARENA"]
    g.ellipse_disk(0, 0, rx, rz, 0.03, 90, hx(0x3F4448), ROUGH)
    g.flat(-w / 2, -d / 2, w / 2, d / 2, 0.05, PAL["wood"], GLOSSY, cell=2.0)
    x = -w / 2
    while x < w / 2:
        g.flat(x, -d / 2, x + 0.05, d / 2, 0.06, mul(PAL["wood"], 0.85))
        x += 1.2
    # Garis lapangan basket samar.
    g.ellipse_band(3.6, 3.6, 0.065, 3.75, 3.75, 0.065, 0, 2 * math.pi, 40, PAL["cream"])
    g.flat(-0.07, -d / 2 + 2, 0.07, d / 2 - 2, 0.065, PAL["cream"])


def theater(g, room):
    fam = "THEATER_AUDITORIUM"
    interior_room(g, room, ROOM_HEIGHT[fam], PAL["maroon"], PAL["carpet"], 3.5, ROUGH)
    st = stage_rect(fam)
    g.box(room.x0, 0, room.z0 - 12, room.x1, 21, room.z0, PAL["facade"], top=PAL["concrete_dark"], cell=2.5)
    front = st.z1 + 0.3
    half = st.w / 2 + 1.2
    g.box(room.x0, 0, front, -half, 12.5, front + 0.8, PAL["maroon"], top=PAL["gold"], cell=1.5)
    g.box(half, 0, front, room.x1, 12.5, front + 0.8, PAL["maroon"], top=PAL["gold"], cell=1.5)
    g.box(-half, 9, front, half, 12.5, front + 0.8, PAL["maroon"], top=PAL["gold"], cell=1.5)
    g.box(-half - 0.4, 0, front + 0.8, -half, 9, front + 1.0, PAL["gold"])
    g.box(half, 0, front + 0.8, half + 0.4, 9, front + 1.0, PAL["gold"])
    # Tirai samping panggung.
    for sx in (-1, 1):
        x = sx * (half - 0.6)
        for k in range(5):
            g.box(x - 0.18 + sx * k * 0.25, 0, front - 0.3, x + 0.18 + sx * k * 0.25, 9, front, hx(0x7A2630))
    z = room.z0 + 6
    while z < room.z1 - 2:
        for x0 in (room.x0 + 0.5, room.x1 - 0.7):
            g.box(x0, 5, z, x0 + 0.2, 5.6, z + 0.5, PAL["lamp"], em=1.0)
        z += 5
    # Lobi masuk di depan (sisi kamera) dengan kanopi.
    g.box(room.x0 - 1.2, 0, room.z1 + 1.2, room.x1 + 1.2, 0.15, room.z1 + 7, PAL["pave2"], ao=0)
    g.box(-8, 4.2, room.z1 + 1.2, 8, 4.6, room.z1 + 6, PAL["teal"])
    for x in (-7.5, 7.5):
        g.cyl(x, room.z1 + 5.6, 0.18, 0, 4.2, 8, PAL["gold"])


def hall(g, room):
    fam = "HALL_CONVENTION"
    h = ROOM_HEIGHT[fam]
    interior_room(g, room, h, hx(0xD6D9D8), hx(0xBFC3C2), 4.0, ROUGH)
    x = room.x0
    while x <= room.x1:
        g.flat(x, room.z0, x + 0.06, room.z1, 0.07, hx(0xAEB2B1))
        x += 6
    z = room.z0 + 4
    while z < room.z1:
        g.box(room.x0 + 0.3, 0, z, room.x0 + 1.3, h, z + 1, PAL["concrete"])
        g.box(room.x1 - 1.3, 0, z, room.x1 - 0.3, h, z + 1, PAL["concrete"])
        # Rangka atap segitiga (truss) melintang.
        g.box(room.x0, h - 1.0, z + 0.3, room.x1, h - 0.6, z + 0.7, PAL["steel"], ao=0)
        g.box(room.x0, h + 0.55, z + 0.38, room.x1, h + 0.75, z + 0.62, PAL["steel"], ao=0)
        # Batang silang zig-zag antara dua pipa.
        n = int(room.w / 3) * 2
        t = 0.07
        for k in range(n):
            xa = room.x0 + room.w * k / n
            xb = room.x0 + room.w * (k + 1) / n
            ya, yb = (h - 0.6, h + 0.55) if k % 2 == 0 else (h + 0.55, h - 0.6)
            g.quad((xa - t, ya, z + 0.5), (xa + t, ya, z + 0.5), (xb + t, yb, z + 0.5), (xb - t, yb, z + 0.5), PAL["steel"])
        z += 9
    # Lampu industri gantung.
    for x in np.arange(room.x0 + 6, room.x1 - 4, 12):
        for z in np.arange(room.z0 + 8, room.z1 - 4, 12):
            # Kap logam gelap; hanya piringan di dalamnya yang menyala.
            g.box(x - 0.015, h - 2.4, z - 0.015, x + 0.015, h - 0.6, z + 0.015, PAL["charcoal"], ao=0)
            g.cyl(x, z, 0.15, h - 2.62, h - 2.4, 12, PAL["charcoal"])
            g.cyl(x, z, 0.44, h - 2.95, h - 2.62, 20, PAL["charcoal"], rtop=0.15, mat=GLOSSY, cap=False)
            g.cyl(x, z, 0.35, h - 2.92, h - 2.90, 20, PAL["lamp"], em=1.0)
    # Pintu gulung besar di sisi.
    for z in (room.z0 + 10, room.z1 - 16):
        g.box(room.x1 + 1.2, 0, z, room.x1 + 1.3, 6, z + 7, hx(0x6F7A7D))


def ballroom(g, room):
    fam = "BALLROOM_HOTEL"
    w, d = PLAN[fam]
    h = ROOM_HEIGHT[fam]
    interior_room(g, room, h, hx(0xEFE4D2), PAL["carpet"], 2.5, ROUGH)
    gx = room.x0
    odd = False
    while gx < room.x1:
        gz, o2 = room.z0, odd
        while gz < room.z1:
            if o2:
                g.flat(gx, gz, gx + 2, gz + 2, 0.07, PAL["maroon"])
            o2 = not o2
            gz += 2
        odd = not odd
        gx += 2
    for cx in (-w / 4, 0, w / 4):
        for cz in (-d / 6, d / 4):
            g.cyl(cx, cz, 1.1, 6.2, 6.9, 12, hx(0xFFE7B0), rtop=0.3, em=1.0)
            g.sphere(cx, 6.0, cz, 0.6, 0.5, 0.6, 4, 10, hx(0xFFF1CF), em=1.0)
    # Panel dinding & tirai.
    z = room.z0 + 3
    while z < room.z1 - 2:
        for x0 in (room.x0 + 0.02, room.x1 - 0.14):
            g.box(x0, 0.5, z, x0 + 0.12, h - 1, z + 2.2, hx(0xE6D3B6), top=PAL["gold"])
        z += 4
    # Menara hotel di belakang ballroom.
    g.box(room.x0 - 6, 0, room.z0 - 26, room.x1 + 6, 46, room.z0 - 4, hx(0xEFE6D6), top=PAL["teal"], mat=ROUGH, cell=3.0)
    y = 10.0
    while y < 45:
        g.quad((room.x0 - 6, y, room.z0 - 3.96), (room.x1 + 6, y, room.z0 - 3.96), (room.x1 + 6, y + 1.6, room.z0 - 3.96),
               (room.x0 - 6, y + 1.6, room.z0 - 3.96), PAL["glass"], GLASS)
        y += 3.3


def club(g, room):
    fam = "CLUB_INTIMATE"
    h = ROOM_HEIGHT[fam]
    interior_room(g, room, h, hx(0x2A2830), PAL["dark_floor"], 2.0)
    g.flat(room.x0 + 0.3, room.z0 + 0.3, room.x1 - 0.3, room.z1 - 0.3, 0.06, hx(0x2C2A33), GLOSSY, cell=1.2)
    for (y, c) in ((0.25, hx(0x48D1CC)), (4.6, hx(0xE0569B))):
        g.box(room.x0 + 0.25, y, room.z0, room.x0 + 0.4, y + 0.12, room.z1, c, em=1.0, ao=0)
        g.box(room.x1 - 0.4, y, room.z0, room.x1 - 0.25, y + 0.12, room.z1, c, em=1.0, ao=0)
        g.box(room.x0, y, room.z1 - 0.4, room.x1, y + 0.12, room.z1 - 0.25, c, em=1.0, ao=0)
    g.box(room.x1 - 3.5, 0, room.z0 + 10, room.x1 - 1.5, 1.1, room.z1 - 3, PAL["charcoal"], top=hx(0x5A3E2B))
    g.box(room.x1 - 0.6, 1.4, room.z0 + 10, room.x1 - 0.3, 2.6, room.z1 - 3, hx(0xFFC97A), em=1.0, ao=0)
    bz = room.z0 + 11
    while bz < room.z1 - 3.5:
        g.cyl(room.x1 - 4.3, bz, 0.05, 0, 0.75, 6, PAL["steel"])
        g.cyl(room.x1 - 4.3, bz, 0.22, 0.75, 0.82, 10, hx(0x3A3540))
        bz += 1.4
    # Fasad bata dengan papan neon (tanpa teks) di luar dinding samping.
    g.box(room.x0 - 1.2, 0, room.z0 - 1.2, room.x0 - 1.1, h, room.z1 + 1.2, PAL["brick"], cell=1.5)
    g.box(room.x0 - 1.4, 3.4, room.z1 - 5, room.x0 - 1.25, 4.4, room.z1 - 1.5, hx(0xE0569B), em=1.0)
    # Gedung tetangga deret toko.
    for k, (x0, x1) in enumerate(((room.x0 - 22, room.x0 - 3), (room.x1 + 3, room.x1 + 20))):
        g.box(x0, 0, room.z0 - 2, x1, 9 + 4 * k, room.z1 + 1, CITY_WALLS[k + 3], top=CITY_ROOFS[k + 2], mat=ROUGH, cell=2.0)


def mall(g, room, rnd):
    g.flat(room.x0, room.z0, room.x1, room.z1, 0.05, hx(0xEDE6DA), GLOSSY, cell=1.5)
    ring = room.expand(2)
    for level in (1, 2):
        y = level * 5.5
        g.box(ring.x0 - 6, y - 0.5, ring.z0, ring.x0, y, ring.z1, PAL["facade"], cell=2.0)
        g.box(ring.x1, y - 0.5, ring.z0, ring.x1 + 6, y, ring.z1, PAL["facade"], cell=2.0)
        g.box(ring.x0 - 6, y - 0.5, ring.z0 - 6, ring.x1 + 6, y, ring.z0, PAL["facade"], cell=2.0)
        g.box(ring.x0 - 0.1, y, ring.z0, ring.x0, y + 1.1, ring.z1, hx(0xBFE0E2), mat=GLASS)
        g.box(ring.x1, y, ring.z0, ring.x1 + 0.1, y + 1.1, ring.z1, hx(0xBFE0E2), mat=GLASS)
        z = ring.z0
        while z < ring.z1 - 4:
            c = rnd.choice((PAL["orange"], PAL["teal_light"], PAL["gold"], hx(0xB33A3A), hx(0x5F8F86)))
            g.box(ring.x0 - 6, y, z, ring.x0 - 5.5, y + 4.5, z + 5, mul(c, 0.9))
            g.box(ring.x1 + 5.5, y, z, ring.x1 + 6, y + 4.5, z + 5, mul(c, 0.9))
            z += 6
    # Lantai dasar: deret toko + eskalator.
    z = ring.z0
    while z < ring.z1 - 4:
        c = rnd.choice(CITY_WALLS)
        g.box(ring.x0 - 6, 0, z, ring.x0 - 5.5, 4.5, z + 5, c)
        g.box(ring.x1 + 5.5, 0, z, ring.x1 + 6, 4.5, z + 5, c)
        z += 6
    for sx in (-1, 1):
        x = sx * (room.w / 2 + 0.5)
        g.quad((x - 0.6, 0.05, room.z0 + 4), (x + 0.6, 0.05, room.z0 + 4), (x + 0.6, 5.5, room.z0 + 12), (x - 0.6, 5.5, room.z0 + 12),
               PAL["steel"], GLOSSY)
    g.box(room.x0 - 8, 0, room.z0 - 8, room.x1 + 8, 17, room.z0 - 6, PAL["facade"], cell=2.5)
    # Rangka skylight.
    for k in range(6):
        x = room.x0 - 2 + (room.w + 4) * k / 5
        g.box(x - 0.1, 16.2, room.z0 - 6, x + 0.1, 16.5, room.z1 + 2, PAL["steel"], ao=0)


def open_ground(g, fam, room, rnd):
    plaza = fam == "PLAZA_PUBLIC"
    g.flat(room.x0, room.z0, room.x1, room.z1, 0.04, hx(0x9A9B97) if plaza else PAL["grass"], ROUGH if plaza else GRASS, cell=3.0)
    if plaza:
        x = room.x0 + 2
        while x < room.x1:
            g.flat(x, room.z0 + 2, x + 0.12, room.z0 + 7, 0.05, PAL["road_line"])
            x += 2.6
        # Lampu taman gantung (festoon) melintang.
        for z in np.arange(room.z0 + 14, room.z1, 10):
            for x in (room.x0 - 1, room.x1 + 1):
                g.cyl(x, z, 0.08, 0, 5, 6, PAL["steel"])
            n = 24
            for k in range(n):
                x = room.x0 + room.w * (k + 0.5) / n
                sag = 4.6 - 0.8 * math.sin(math.pi * (k + 0.5) / n)
                g.sphere(x, sag, z, 0.12, 0.12, 0.12, 2, 4, PAL["lamp"], em=1.0)
    else:
        for i in range(0, 10, 2):
            g.flat(room.x0, room.z0 + room.d * i / 10, room.x1, room.z0 + room.d * (i + 1) / 10, 0.045, PAL["grass_dark"], GRASS, cell=3.0)
    fence(g, room.expand(3))
    foh_z = room.z1 - 6
    g.box(-3, 0, foh_z - 2.5, 3, 3.2, foh_z + 2.5, PAL["charcoal"], top=PAL["steel"])
    g.box(-3.4, 3.2, foh_z - 2.9, 3.4, 3.5, foh_z + 2.9, PAL["facade"])
    # Tenda makanan, toilet portabel, menara lampu.
    z = room.z0 + 14
    while z < room.z1 - 8:
        tent(g, room.x0 - 2, z, PAL["cream"] if rnd.random() < 0.5 else PAL["orange"])
        tent(g, room.x1 + 2, z, PAL["cream"] if rnd.random() < 0.5 else PAL["teal_light"])
        z += 12
    for k in range(6):
        x = room.x1 + 7
        g.box(x, 0, room.z1 - 20 + k * 1.6, x + 1.3, 2.4, room.z1 - 18.7 + k * 1.6, hx(0x4F8E98) if k % 2 else hx(0xE0B84E))
    for (x, z) in ((room.x0 + 4, room.z1 - 2), (room.x1 - 4, room.z1 - 2), (room.x0 + 4, room.z0 + 30), (room.x1 - 4, room.z0 + 30)):
        g.cyl(x, z, 0.25, 0, 12, 6, PAL["steel"])
        g.box(x - 1.2, 11.5, z - 0.3, x + 1.2, 12.6, z + 0.3, hx(0xFFF6D8), em=1.0)
    if fam == "MULTI_STAGE":
        g.flat(-1.5, room.z0, 1.5, room.z1, 0.05, hx(0xD8CBAE), ROUGH, cell=3.0)
        g.flat(room.x0, -1.5, room.x1, 1.5, 0.05, hx(0xD8CBAE), ROUGH, cell=3.0)
        for _ in range(20):
            x = room.x0 + room.w * rnd.random()
            z = room.z0 + 30 + (room.d - 30) * rnd.random()
            if abs(x) < 3 or abs(z) < 3:
                continue
            tree(g, rnd, x, z, 1.2)


def coastal(g, room, rnd):
    g.box(room.x0, 0, room.z0, room.x1, 0.5, room.z1, PAL["wood"], top=PAL["wood"], mat=GLOSSY, cell=1.5)
    x = room.x0
    while x < room.x1:
        g.flat(x, room.z0, x + 0.06, room.z1, 0.52, mul(PAL["wood"], 0.85))
        x += 0.9
    pool = Rect(room.x1 - 16, room.z1 - 16, room.x1 - 3, room.z1 - 4)
    g.flat(pool.x0, pool.z0, pool.x1, pool.z1, 0.53, PAL["pool"], WATER, cell=1.5)
    g.box(pool.x0 - 0.3, 0.5, pool.z0 - 0.3, pool.x1 + 0.3, 0.6, pool.z0, PAL["cream"], ao=0)
    for k in range(10):
        palm(g, rnd, room.x0 + room.w * k / 9, room.z0 - 3, 1.0 + rnd.random() * 0.3)
    # Payung & kursi santai di pasir, gubuk pantai.
    for k in range(8):
        x = room.x0 - 10 - (k % 2) * 6
        z = room.z0 + 4 + k * 5
        g.cyl(x, z, 0.05, 0, 2.4, 6, PAL["steel"])
        g.cone(x, z, 1.6, 2.2, 2.9, 8, PAL["orange"] if k % 2 else PAL["cream"])
        g.box(x + 0.8, 0, z - 0.4, x + 2.6, 0.35, z + 0.4, PAL["cream"])
    g.box(room.x1 + 6, 0, room.z0 + 6, room.x1 + 14, 3.2, room.z0 + 14, PAL["wood"], top=hx(0xC9A45C))
    # Tebing batu di belakang dek (sisi laut).
    for k in range(9):
        x = room.x0 - 20 + k * (room.w + 40) / 8
        g.sphere(x, -1.0, room.z0 - 10, 7 + rnd.random() * 3, 3.5, 4.5, 4, 8, hx(0xB8A88A), ROUGH)


def amphitheater(g, room, rnd):
    w, d = PLAN["AMPHITHEATER_SLOPE"]
    g.flat(room.x0, room.z0, room.x1, room.z1, 0.04, PAL["grass"], GRASS, cell=2.5)
    for k in range(8):
        rx, rz = w * 0.55 + k * 2.2, d * 0.55 + k * 2.2
        y = 0.4 + k * 0.9
        g.ellipse_band(rx, rz, y - 0.9 if k else 0.0, rx, rz, y, 0.15, math.pi - 0.15, 48, mul(PAL["concrete"], 0.85), cz=-d * 0.2)
        g.ellipse_band(rx, rz, y, rx + 2.2, rz + 2.2, y, 0.15, math.pi - 0.15, 48, mix(PAL["grass_dark"], PAL["concrete"], 0.4), cz=-d * 0.2)
    # Bukit di sekeliling dan cangkang panggung.
    for k in range(10):
        a = math.pi + 0.15 + k * (math.pi - 0.3) / 9
        x, z = math.cos(a) * w * 1.3, -d * 0.2 + math.sin(a) * d * 1.1
        g.sphere(x, -6, z, 26 + rnd.random() * 10, 18 + rnd.random() * 8, 20, 6, 10, mix(PAL["grass_dark"], hx(0x5E8F4D), rnd.random()), GRASS)
    st = stage_rect("AMPHITHEATER_SLOPE")
    g.ellipse_band(st.w * 0.75, st.d * 1.6, 0.0, st.w * 0.6, st.d * 1.2, 11, math.pi + 0.2, 2 * math.pi - 0.2, 32, PAL["facade"], hx(0xE8E6DF),
                   cz=st.z0 + 2, radial=6)
    for _ in range(40):
        a = math.pi * rnd.random()
        rr = 1.25 + rnd.random() * 0.4
        tree(g, rnd, math.cos(a) * w * 0.55 * rr, -d * 0.2 + math.sin(a) * d * 0.55 * rr + 6, 1.0 + rnd.random() * 0.5)


def build_family(fam):
    rnd = random.Random(sum(ord(c) * (i + 1) for i, c in enumerate(fam)))
    g = Geo()
    fp, site, lot = environment(g, fam, rnd)
    w, d = PLAN[fam]
    room = Rect(-w / 2 - 1.5, -d / 2 - 8, w / 2 + 1.5, d / 2 + 1.5)
    if fam == "STADIUM":
        field_stadium(g)
        bowl(g, fam, rnd)
    elif fam == "INDOOR_ARENA":
        arena_floor(g)
        bowl(g, fam, rnd)
    elif fam == "THEATER_AUDITORIUM":
        theater(g, room)
    elif fam == "HALL_CONVENTION":
        hall(g, room)
    elif fam == "BALLROOM_HOTEL":
        ballroom(g, room)
    elif fam == "CLUB_INTIMATE":
        club(g, room)
    elif fam == "MALL_ATRIUM":
        mall(g, room, rnd)
    elif fam in ("OPEN_FIELD", "PLAZA_PUBLIC", "MULTI_STAGE"):
        open_ground(g, fam, room, rnd)
    elif fam == "COASTAL_BEACH_CLUB":
        coastal(g, room, rnd)
    elif fam == "AMPHITHEATER_SLOPE":
        amphitheater(g, room, rnd)
    return g


# ------------------------------------------------------------------ Blender: mesh, AO bake, export
def to_blender(p):
    return (p[0], -p[2], p[1])


def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 24
    if scene.world is None:
        scene.world = bpy.data.worlds.new("World")
    scene.world.light_settings.distance = 7.0
    return scene


def make_object(g, fam):
    verts = np.array([to_blender(v) for v in g.V], dtype=np.float32)
    mesh = bpy.data.meshes.new(fam)
    mesh.from_pydata(verts.tolist(), [], g.F)
    mesh.update()
    base = mesh.color_attributes.new("base", "BYTE_COLOR", "POINT")
    cols = np.ones((len(g.V), 4), dtype=np.float32)
    cols[:, :3] = np.clip(np.array(g.C, dtype=np.float32), 0, 1)
    base.data.foreach_set("color_srgb", cols.ravel())
    ao = mesh.color_attributes.new("ao", "BYTE_COLOR", "POINT")
    mesh.color_attributes.active_color = ao
    obj = bpy.data.objects.new(fam, mesh)
    bpy.context.scene.collection.objects.link(obj)
    # Material untuk melihat hasil di Blender (base x AO); tidak dipakai aplikasi.
    mat = bpy.data.materials.new(fam + "_preview")
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    a1 = nt.nodes.new("ShaderNodeVertexColor")
    a1.layer_name = "base"
    a2 = nt.nodes.new("ShaderNodeVertexColor")
    a2.layer_name = "ao"
    m = nt.nodes.new("ShaderNodeMix")
    m.data_type = "RGBA"
    m.blend_type = "MULTIPLY"
    m.inputs[0].default_value = 1.0
    nt.links.new(a1.outputs["Color"], m.inputs[6])
    nt.links.new(a2.outputs["Color"], m.inputs[7])
    nt.links.new(m.outputs[2], bsdf.inputs["Base Color"])
    mesh.materials.append(mat)
    return obj


def decal_faces(g):
    """Permukaan datar rendah (tanah, jalan, marka, rumput, dek, kolam): tidak boleh menghalangi AO,
    karena lapisan-lapisan ini bertumpuk hanya beberapa cm dan akan saling menggelapkan."""
    V = np.asarray(g.V)
    flags = np.zeros(len(g.F), dtype=bool)
    for i, f in enumerate(g.F):
        ys = V[f, 1]
        if ys.max() < 1.0 and ys.max() - ys.min() < 1e-3:
            flags[i] = True
    return flags


def bake_ao(obj, g):
    """AO: Cycles untuk geometri padat (tanpa lapisan datar), raycast BVH untuk lapisan datar."""
    from mathutils import Vector
    from mathutils.bvhtree import BVHTree

    decal = decal_faces(g)
    solid_faces = [f for f, d in zip(g.F, decal) if not d]
    verts_b = [to_blender(v) for v in g.V]

    # Objek khusus bake: semua vertex, hanya sisi padat.
    mesh = bpy.data.meshes.new("bake_solid")
    mesh.from_pydata(verts_b, [], solid_faces)
    mesh.update()
    attr = mesh.color_attributes.new("ao", "BYTE_COLOR", "POINT")
    mesh.color_attributes.active_color = attr
    bake_obj = bpy.data.objects.new("bake_solid", mesh)
    bpy.context.scene.collection.objects.link(bake_obj)
    bpy.ops.object.select_all(action="DESELECT")
    bake_obj.select_set(True)
    bpy.context.view_layer.objects.active = bake_obj
    obj.hide_render = True
    t0 = time.time()
    bpy.ops.object.bake(type="AO", target="VERTEX_COLORS", use_clear=True)
    data = np.empty(len(g.V) * 4, dtype=np.float32)
    attr.data.foreach_get("color", data)
    ao = data.reshape(-1, 4)[:, 0].astype(np.float64)
    print(f"  Cycles AO {time.time() - t0:.1f}s")

    # Vertex lapisan datar: raycast setengah bola ke geometri padat.
    t0 = time.time()
    in_solid = np.zeros(len(g.V), dtype=bool)
    for f in solid_faces:
        in_solid[f] = True
    decal_v = np.where(~in_solid)[0]
    bvh = BVHTree.FromPolygons(verts_b, solid_faces)
    rng = np.random.default_rng(7)
    n_rays, dist = 14, 7.0
    u1, u2 = rng.random(n_rays), rng.random(n_rays)
    dirs = [Vector((math.cos(2 * math.pi * b) * math.sqrt(a), math.sin(2 * math.pi * b) * math.sqrt(a), math.sqrt(1 - a))) for a, b in zip(u1, u2)]
    for vi in decal_v:
        o = Vector(verts_b[vi]) + Vector((0, 0, 0.02))
        hits = 0
        for d in dirs:
            if bvh.ray_cast(o, d, dist)[0] is not None:
                hits += 1
        ao[vi] = 1.0 - hits / n_rays
    print(f"  Decal AO {time.time() - t0:.1f}s for {len(decal_v)} verts")

    obj.hide_render = False
    bpy.data.objects.remove(bake_obj)
    # Tulis ke atribut objek utama agar terlihat di Blender.
    cols = np.ones((len(g.V), 4), dtype=np.float32)
    cols[:, 0] = cols[:, 1] = cols[:, 2] = ao
    obj.data.color_attributes["ao"].data.foreach_set("color", cols.ravel())
    # AO lembut: jangan sampai hitam pekat (renderer juga punya bayangan matahari).
    return 0.38 + 0.62 * np.clip(ao, 0, 1) ** 0.85


def export_pvm(g, ao, path):
    V = np.array(g.V, dtype=np.float64)
    lo = V.min(axis=0)
    span = np.maximum(V.max(axis=0) - lo, 1e-6)
    q = np.round((V - lo) / span * 65535).astype(np.uint16)
    col = np.clip(np.array(g.C, dtype=np.float64) * ao[:, None], 0, 1)
    rgb = np.round(col * 255).astype(np.uint8)
    em = np.round(np.clip(np.array(g.E, dtype=np.float64), 0, 1) * 31).astype(np.uint8)
    flags = (np.array(g.M, dtype=np.uint8) & 7) | (em << 3)
    vert = np.zeros(len(V), dtype=[("p", "<u2", 3), ("c", "u1", 3), ("f", "u1")])
    vert["p"], vert["c"], vert["f"] = q, rgb, flags

    # Segitiga (fan) dikelompokkan per primitif agar indeks muat di uint16.
    chunks = []
    base, tris = None, []
    for face, start in zip(g.F, g.prim):
        if base is None:
            base = start
        if max(face) - base > 65534:
            chunks.append((base, tris))
            base, tris = start, []
        for k in range(1, len(face) - 1):
            tris.append((face[0] - base, face[k] - base, face[k + 1] - base))
    if tris:
        chunks.append((base, tris))

    raw = bytearray()
    raw += b"PVM1" + struct.pack("<II", FORMAT_VERSION, len(V)) + struct.pack("<6f", *lo, *span)
    raw += vert.tobytes()
    raw += struct.pack("<I", len(chunks))
    ntri = 0
    for base, t in chunks:
        arr = np.array(t, dtype=np.int64)
        assert arr.min() >= 0 and arr.max() <= 65535, "indeks di luar rentang uint16"
        raw += struct.pack("<II", base, len(t)) + arr.astype("<u2").tobytes()
        ntri += len(t)
    with gzip.open(path, "wb", compresslevel=9) as f:
        f.write(raw)
    return ntri


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--blend", default=None)
    ap.add_argument("--families", default=",".join(FAMILIES))
    ap.add_argument("--no-bake", action="store_true")
    a = ap.parse_args(argv)
    os.makedirs(a.out, exist_ok=True)
    if a.blend:
        os.makedirs(a.blend, exist_ok=True)
    for fam in a.families.split(","):
        fam = fam.strip()
        t0 = time.time()
        reset_scene()
        g = build_family(fam)
        obj = make_object(g, fam)
        ao = np.ones(len(g.V)) if a.no_bake else bake_ao(obj, g)
        if a.blend:
            bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(os.path.join(a.blend, fam + ".blend")))
        path = os.path.join(a.out, fam + ".pvm")
        ntri = export_pvm(g, ao, path)
        print(f"[{fam}] verts={len(g.V)} tris={ntri} size={os.path.getsize(path) / 1024:.0f}KB time={time.time() - t0:.1f}s")


if __name__ == "__main__":
    main()
