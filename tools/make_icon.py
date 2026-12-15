#!/usr/bin/env python3
"""Draws the PhoneVitals icon (phone outline + green pulse): launcher foreground/monochrome PNGs and store/icon-512.png.
    python3 tools/make_icon.py      (needs: pip install cairocffi)"""
import os, cairocffi as cairo

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BG = (0x0F / 255, 0x17 / 255, 0x2A / 255)
WHITE = (0.886, 0.910, 0.941)
GREEN = (0x22 / 255, 0xC5 / 255, 0x5E / 255)


def rounded(cr, x, y, w, h, r):
    cr.new_sub_path()
    cr.arc(x + w - r, y + r, r, -1.5708, 0); cr.arc(x + w - r, y + h - r, r, 0, 1.5708)
    cr.arc(x + r, y + h - r, r, 1.5708, 3.1416); cr.arc(x + r, y + r, r, 3.1416, 4.7124); cr.close_path()


def draw(cr, s, mono=False):
    """Draws on a 108-unit adaptive icon canvas scaled by s (units are dp)."""
    k = 72 / 130  # the design was made on a 130-unit tile = the 72 dp visible part
    def p(v): return (18 + v * k) * s
    cr.set_line_cap(cairo.LINE_CAP_ROUND); cr.set_line_join(cairo.LINE_JOIN_ROUND)
    # phone
    cr.set_source_rgb(*(WHITE if not mono else (1, 1, 1)))
    cr.set_line_width(4.4 * k * s)
    rounded(cr, p(40), p(18), 50 * k * s, 94 * k * s, 10 * k * s)
    cr.stroke()
    # speaker dot
    cr.arc(p(65), p(26), 2.2 * k * s, 0, 6.2832); cr.fill()
    # pulse
    cr.set_source_rgb(*(GREEN if not mono else (1, 1, 1)))
    cr.set_line_width(6 * k * s)
    pts = [(12, 68), (46, 68), (54, 50), (64, 88), (72, 56), (78, 68), (118, 68)]
    cr.move_to(p(pts[0][0]), p(pts[0][1]))
    for x, y in pts[1:]: cr.line_to(p(x), p(y))
    cr.stroke()


def png(path, px, bg=False, mono=False, full=False):
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, px, px)
    cr = cairo.Context(surf)
    if bg:
        cr.set_source_rgb(*BG); cr.paint()
    if full:  # store icon: the visible 72 dp fill the whole picture
        s = px / 72
        cr.translate(-18 * s, -18 * s)
        draw(cr, s)
    else:
        draw(cr, px / 108, mono)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    surf.write_to_png(path)


for name, px in [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]:
    d = os.path.join(HERE, f"app/src/main/res/mipmap-{name}")
    png(os.path.join(d, "ic_launcher_fg.png"), px)
    png(os.path.join(d, "ic_launcher_mono.png"), px, mono=True)
png(os.path.join(HERE, "store/icon-512.png"), 512, bg=True, full=True)
print("icons written")
