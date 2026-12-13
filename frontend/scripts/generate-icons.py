"""Draws the app icon (a white drop with a pulse line on blue) and writes it as SVG and PNGs.

No dependencies beyond the Python standard library. Run from the frontend/ folder:

    python scripts/generate-icons.py

Outputs into public/: favicon.svg, icon-192.png, icon-512.png, icon-maskable-512.png,
apple-touch-icon.png.
"""

import math
import struct
import zlib
from pathlib import Path

BLUE = (0x1A, 0x5F, 0xB4)
WHITE = (0xFF, 0xFF, 0xFF)

# Geometry on a 0..1 square. The drop stays inside the central 80% circle so it survives
# Android's maskable-icon cropping.
APEX = (0.5, 0.17)
CENTER = (0.5, 0.6)
RADIUS = 0.22
PULSE = [(0.35, 0.62), (0.43, 0.62), (0.47, 0.52), (0.53, 0.72), (0.57, 0.62), (0.65, 0.62)]
PULSE_WIDTH = 0.04
CORNER = 0.2  # rounded corners for the regular ("any") icon


def tangent_points():
    ax, ay = APEX
    cx, cy = CENTER
    d = math.hypot(ax - cx, ay - cy)
    ux, uy = (ax - cx) / d, (ay - cy) / d
    t = math.acos(RADIUS / d)
    pts = []
    for s in (1, -1):
        c, sn = math.cos(s * t), math.sin(s * t)
        pts.append((cx + RADIUS * (ux * c - uy * sn), cy + RADIUS * (ux * sn + uy * c)))
    return pts


T1, T2 = tangent_points()


def in_triangle(p, a, b, c):
    def cross(o, q, r):
        return (q[0] - o[0]) * (r[1] - o[1]) - (q[1] - o[1]) * (r[0] - o[0])

    d1, d2, d3 = cross(a, b, p), cross(b, c, p), cross(c, a, p)
    return not ((d1 < 0 or d2 < 0 or d3 < 0) and (d1 > 0 or d2 > 0 or d3 > 0))


def in_drop(p):
    return math.hypot(p[0] - CENTER[0], p[1] - CENTER[1]) <= RADIUS or in_triangle(p, APEX, T1, T2)


def segment_distance(p, a, b):
    vx, vy = b[0] - a[0], b[1] - a[1]
    t = max(0.0, min(1.0, ((p[0] - a[0]) * vx + (p[1] - a[1]) * vy) / (vx * vx + vy * vy)))
    return math.hypot(p[0] - a[0] - t * vx, p[1] - a[1] - t * vy)


def on_pulse(p):
    return any(segment_distance(p, a, b) <= PULSE_WIDTH / 2 for a, b in zip(PULSE, PULSE[1:]))


def in_rounded_square(p, r):
    x = min(p[0], 1 - p[0])
    y = min(p[1], 1 - p[1])
    if x >= r or y >= r:
        return True
    return math.hypot(r - x, r - y) <= r


def sample(p, rounded):
    """Colour and alpha at one point."""
    if rounded and not in_rounded_square(p, CORNER):
        return (0, 0, 0), 0
    if in_drop(p) and not on_pulse(p):
        return WHITE, 255
    return BLUE, 255


def render_png(size, rounded, path, ss=3):
    rows = []
    for y in range(size):
        row = bytearray([0])  # filter: none
        for x in range(size):
            r = g = b = a = 0
            for sy in range(ss):
                for sx in range(ss):
                    p = ((x + (sx + 0.5) / ss) / size, (y + (sy + 0.5) / ss) / size)
                    (cr, cg, cb), ca = sample(p, rounded)
                    r += cr * ca
                    g += cg * ca
                    b += cb * ca
                    a += ca
            n = ss * ss
            if a:
                row += bytes((round(r / a), round(g / a), round(b / a), round(a / n)))
            else:
                row += bytes(4)
        rows.append(bytes(row))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(b"".join(rows), 9))
    png += chunk(b"IEND", b"")
    path.write_bytes(png)


def svg():
    s = 100

    def f(v):
        return f"{v * s:.2f}".rstrip("0").rstrip(".")

    hexc = lambda c: "#%02x%02x%02x" % c
    pulse = " ".join(f"{f(x)},{f(y)}" for x, y in PULSE)
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {s} {s}">'
        f'<rect width="{s}" height="{s}" rx="{f(CORNER)}" fill="{hexc(BLUE)}"/>'
        f'<path d="M{f(APEX[0])},{f(APEX[1])} L{f(T1[0])},{f(T1[1])} '
        f'A{f(RADIUS)},{f(RADIUS)} 0 1 1 {f(T2[0])},{f(T2[1])} Z" fill="{hexc(WHITE)}"/>'
        f'<polyline points="{pulse}" fill="none" stroke="{hexc(BLUE)}" stroke-width="{f(PULSE_WIDTH)}" '
        f'stroke-linecap="round" stroke-linejoin="round"/>'
        "</svg>\n"
    )


if __name__ == "__main__":
    out = Path(__file__).resolve().parent.parent / "public"
    (out / "favicon.svg").write_text(svg(), encoding="utf-8", newline="\n")
    render_png(192, True, out / "icon-192.png")
    render_png(512, True, out / "icon-512.png")
    render_png(512, False, out / "icon-maskable-512.png")
    render_png(180, False, out / "apple-touch-icon.png")
    print("icons written to", out)
