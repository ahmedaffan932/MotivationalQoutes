"""Draws the New Year card backgrounds (ny_bg_01 .. ny_bg_16) for the New Year section.

Run:  python -I tools/newyear/backgrounds.py <output folder> [numbers...]
Every picture is drawn from a fixed seed, so a run always gives the same files.
The middle band stays calm and dark: the wish is white, bold text across the centre of the card.
Needs Pillow and numpy. Uses the app's own font (res/font/raleway.ttf) for "2027".
"""
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 720, 1560          # the saved size (same shape as the app's 393 x 852 wallpapers)
S = 2                     # drawn at twice the size, then reduced, for smooth edges
SW, SH = W * S, H * S
FONT = os.path.join(os.path.dirname(__file__), '..', '..', 'app', 'src', 'main', 'res', 'font', 'raleway.ttf')

GOLD = (255, 205, 110)
PALE_GOLD = (255, 232, 170)
ROSE = (255, 170, 160)
WHITE = (255, 255, 255)
SILVER = (205, 222, 255)
PINK = (255, 120, 170)
CYAN = (120, 225, 255)
VIOLET = (190, 140, 255)
MINT = (140, 255, 200)


def hexrgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def gradient(stops):
    """A top-to-bottom gradient. stops: (position 0..1, '#rrggbb'), in order."""
    ys = np.linspace(0.0, 1.0, SH, dtype=np.float32)
    pos = np.array([p for p, _ in stops], dtype=np.float32)
    cols = np.array([hexrgb(c) for _, c in stops], dtype=np.float32)
    out = np.stack([np.interp(ys, pos, cols[:, i]) for i in range(3)], axis=1)
    return np.repeat(out[:, None, :], SW, axis=1)


def radial(cx, cy, radius, colour, strength):
    """A soft round glow, as a layer to add."""
    yy, xx = np.mgrid[0:SH, 0:SW].astype(np.float32)
    d = np.sqrt((xx - cx * SW) ** 2 + (yy - cy * SH) ** 2) / (radius * SW)
    a = np.clip(1.0 - d, 0.0, 1.0) ** 2 * strength
    return a[:, :, None] * np.array(colour, dtype=np.float32)[None, None, :]


def calm_mask(top=0.26, bottom=0.74, floor=0.10, soft=0.10):
    """1 at the top and bottom of the card, `floor` across the middle where the text sits."""
    ys = np.linspace(0.0, 1.0, SH, dtype=np.float32)
    up = np.clip((top - ys) / soft, 0.0, 1.0)
    down = np.clip((ys - bottom) / soft, 0.0, 1.0)
    edge = np.maximum(up, down)
    edge = edge * edge * (3 - 2 * edge)
    return (floor + (1.0 - floor) * edge)[:, None, None]


def blank():
    return Image.new('RGB', (SW, SH), (0, 0, 0))


def arr(img):
    return np.asarray(img, dtype=np.float32)


def blur(img, radius):
    return img.filter(ImageFilter.GaussianBlur(radius * S))


def glow(img, radii=((0, 1.0), (3, 0.9), (12, 0.6))):
    """The layer plus soft copies of itself, so bright strokes shine."""
    out = np.zeros((SH, SW, 3), dtype=np.float32)
    for r, k in radii:
        out += arr(img if r == 0 else blur(img, r)) * k
    return out


def scale(colour, k):
    return tuple(max(0, min(255, int(c * k))) for c in colour)


def firework(d, rng, cx, cy, radius, colour, rays=64, core=WHITE):
    """One burst: rays that droop a little and end in a dot."""
    cx, cy, radius = cx * SW, cy * SH, radius * SW
    for i in range(rays):
        ang = 2 * math.pi * i / rays + rng.uniform(-0.05, 0.05)
        reach = radius * rng.uniform(0.62, 1.0)
        start = radius * rng.uniform(0.10, 0.22)
        steps = 14
        prev = None
        for s in range(steps + 1):
            t = s / steps
            r = start + (reach - start) * t
            x = cx + math.cos(ang) * r
            y = cy + math.sin(ang) * r + (t * t) * radius * 0.16   # gravity
            if prev is not None:
                k = 0.35 + 0.65 * t
                d.line([prev, (x, y)], fill=scale(colour, k), width=max(1, int(S * (1.0 + 1.6 * t))))
            prev = (x, y)
        tip = S * rng.uniform(1.6, 3.2)
        d.ellipse([prev[0] - tip, prev[1] - tip, prev[0] + tip, prev[1] + tip], fill=scale(core, 0.95))
    for _ in range(rays // 2):                                   # sparks between the rays
        ang = rng.uniform(0, 2 * math.pi)
        r = radius * rng.uniform(0.25, 1.05)
        x, y = cx + math.cos(ang) * r, cy + math.sin(ang) * r + radius * 0.08
        p = S * rng.uniform(0.6, 1.6)
        d.ellipse([x - p, y - p, x + p, y + p], fill=scale(colour, rng.uniform(0.5, 1.0)))


def fireworks_layer(rng, bursts):
    img = blank()
    d = ImageDraw.Draw(img)
    for cx, cy, radius, colour, rays in bursts:
        firework(d, rng, cx, cy, radius, colour, rays)
    return glow(img, ((0, 1.0), (2, 0.9), (9, 0.75), (30, 0.45)))


def bokeh_layer(rng, count, colours, y_range=(0.0, 1.0), size=(0.03, 0.13), strength=(0.10, 0.34)):
    out = np.zeros((SH, SW, 3), dtype=np.float32)
    for soft in (2.0, 5.0):
        img = blank()
        d = ImageDraw.Draw(img)
        for _ in range(count // 2):
            r = rng.uniform(*size) * SW
            x = rng.uniform(-0.05, 1.05) * SW
            y = rng.uniform(*y_range) * SH
            k = rng.uniform(*strength)
            c = rng.choice(colours)
            d.ellipse([x - r, y - r, x + r, y + r], fill=scale(c, k), outline=scale(c, min(1.0, k * 1.7)),
                      width=max(1, int(S * 1.5)))
        out += arr(blur(img, soft))
    return out


def stars_layer(rng, count, colour=WHITE, y_range=(0.0, 1.0), sparkles=10):
    img = blank()
    d = ImageDraw.Draw(img)
    for _ in range(count):
        x, y = rng.uniform(0, SW), rng.uniform(*y_range) * SH
        r = S * rng.uniform(0.4, 1.5)
        d.ellipse([x - r, y - r, x + r, y + r], fill=scale(colour, rng.uniform(0.35, 1.0)))
    for _ in range(sparkles):
        x, y = rng.uniform(0.05, 0.95) * SW, rng.uniform(*y_range) * SH
        arm = S * rng.uniform(7, 18)
        k = rng.uniform(0.7, 1.0)
        d.line([(x - arm, y), (x + arm, y)], fill=scale(colour, k), width=S)
        d.line([(x, y - arm), (x, y + arm)], fill=scale(colour, k), width=S)
        d.ellipse([x - S * 2, y - S * 2, x + S * 2, y + S * 2], fill=WHITE)
    return glow(img, ((0, 1.0), (1.5, 0.9), (6, 0.5)))


def confetti(base, rng, count, colours, y_range=(0.0, 1.0), size=(7, 20)):
    """Paper pieces, laid over the picture (not added like light)."""
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8)).convert('RGBA')
    for depth, share, soft in ((0.55, 0.45, 2.2), (1.0, 0.55, 0.0)):
        layer = Image.new('RGBA', (SW, SH), (0, 0, 0, 0))
        d = ImageDraw.Draw(layer)
        for _ in range(int(count * share)):
            x = rng.uniform(0, SW)
            y = rng.uniform(*y_range) * SH
            if abs((y / SH) - 0.5) < 0.215:                # none across the text
                continue
            w = S * rng.uniform(*size) * depth
            h = w * rng.uniform(0.35, 0.75)
            ang = rng.uniform(0, math.pi)
            c = rng.choice(colours)
            a = int(255 * depth * rng.uniform(0.75, 1.0))
            if rng.random() < 0.25:
                d.ellipse([x - h, y - h, x + h, y + h], fill=c + (a,))
            else:
                ca, sa = math.cos(ang), math.sin(ang)
                pts = [(x + px * ca - py * sa, y + px * sa + py * ca)
                       for px, py in ((-w, -h), (w, -h), (w, h), (-w, h))]
                d.polygon(pts, fill=c + (a,))
        if soft:
            layer = blur(layer, soft)
        img = Image.alpha_composite(img, layer)
    return arr(img.convert('RGB'))


def glitter_layer(rng, count, colours, bands):
    """Dense small sparkle dots, thick at the band's edge and thinning out. bands: (y0, y1)."""
    img = blank()
    d = ImageDraw.Draw(img)
    for y0, y1 in bands:
        for _ in range(count):
            t = rng.random() ** 2.2
            y = (y0 + (y1 - y0) * t) * SH
            x = rng.uniform(0, SW)
            r = S * rng.uniform(0.5, 2.4) * (1.0 - 0.5 * t)
            c = rng.choice(colours)
            d.ellipse([x - r, y - r, x + r, y + r], fill=scale(c, rng.uniform(0.35, 1.0)))
    return glow(img, ((0, 1.0), (2, 0.8), (10, 0.5)))


def string_lights(rng, rows, colours):
    img = blank()
    d = ImageDraw.Draw(img)
    for y0, sag, bulbs in rows:
        pts = []
        for i in range(81):
            t = i / 80
            x = (t * 1.2 - 0.1) * SW
            y = (y0 + sag * 4 * t * (1 - t)) * SH
            pts.append((x, y))
        d.line(pts, fill=(70, 60, 50), width=S)
        for b in range(bulbs):
            t = (b + 0.5) / bulbs
            x = (t * 1.2 - 0.1) * SW
            y = (y0 + sag * 4 * t * (1 - t)) * SH + S * 9
            r = S * rng.uniform(5.0, 7.5)
            c = colours[b % len(colours)]
            d.ellipse([x - r, y - r, x + r, y + r * 1.25], fill=c)
    return glow(img, ((0, 1.0), (4, 0.9), (16, 0.8), (40, 0.4)))


def text_layer(text, cy, height, colour, strength, outline=False, tracking=0.0):
    """Big letters, centred at cy (0..1); height is the letter height as a share of the width."""
    img = blank()
    d = ImageDraw.Draw(img)
    size = int(height * SW)
    font = ImageFont.truetype(FONT, size)
    try:
        font.set_variation_by_axes([800])
    except Exception:
        pass
    widths = [d.textlength(ch, font=font) for ch in text]
    gap = tracking * size
    total = sum(widths) + gap * (len(text) - 1)
    x = (SW - total) / 2
    for ch, wch in zip(text, widths):
        box = d.textbbox((0, 0), ch, font=font)
        y = cy * SH - (box[1] + box[3]) / 2
        if outline:
            d.text((x, y), ch, font=font, fill=(0, 0, 0), stroke_width=int(S * 2.2), stroke_fill=scale(colour, strength))
        else:
            d.text((x, y), ch, font=font, fill=scale(colour, strength))
        x += wch + gap
    return glow(img, ((0, 1.0), (5, 0.45), (22, 0.3)))


def clock_layer(cx, cy, radius, colour):
    img = blank()
    d = ImageDraw.Draw(img)
    cx, cy, r = cx * SW, cy * SH, radius * SW
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=scale(colour, 0.9), width=S * 3)
    d.ellipse([cx - r * 0.93, cy - r * 0.93, cx + r * 0.93, cy + r * 0.93], outline=scale(colour, 0.4), width=S)
    for i in range(60):
        a = 2 * math.pi * i / 60
        inner = 0.80 if i % 5 == 0 else 0.87
        d.line([(cx + math.sin(a) * r * inner, cy - math.cos(a) * r * inner),
                (cx + math.sin(a) * r * 0.90, cy - math.cos(a) * r * 0.90)],
               fill=scale(colour, 0.95 if i % 5 == 0 else 0.5), width=S * (3 if i % 5 == 0 else 1))
    for ang, length, width in ((-0.035, 0.52, 5), (-0.10, 0.72, 3)):   # a breath before midnight
        a = 2 * math.pi * ang
        d.line([(cx, cy), (cx + math.sin(a) * r * length, cy - math.cos(a) * r * length)],
               fill=scale(colour, 1.0), width=S * width)
    d.ellipse([cx - S * 6, cy - S * 6, cx + S * 6, cy + S * 6], fill=scale(colour, 1.0))
    return glow(img, ((0, 1.0), (3, 0.6), (18, 0.45)))


def hills(base, colours, heights, rng):
    """Soft dark ridges along the bottom, for the sunrise cards."""
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(img)
    for colour, top in zip(colours, heights):
        phase = rng.uniform(0, 6.28)
        pts = [(0, SH)]
        for i in range(0, 101):
            t = i / 100
            y = top + 0.018 * math.sin(t * 5.2 + phase) + 0.010 * math.sin(t * 13.0 + phase * 2)
            pts.append((t * SW, y * SH))
        pts.append((SW, SH))
        d.polygon(pts, fill=hexrgb(colour))
    return arr(img)


def vignette(a, strength=0.38):
    yy, xx = np.mgrid[0:SH, 0:SW].astype(np.float32)
    d = np.sqrt(((xx - SW / 2) / (SW * 0.78)) ** 2 + ((yy - SH / 2) / (SH * 0.72)) ** 2)
    return a * (1.0 - strength * np.clip(d - 0.35, 0.0, 1.0) ** 1.5)[:, :, None]


def text_shade(a, amount=0.30):
    """A little extra darkness across the middle, so white text is always easy to read."""
    ys = np.linspace(0.0, 1.0, SH, dtype=np.float32)
    band = np.exp(-((ys - 0.5) / 0.20) ** 2) * amount
    return a * (1.0 - band)[:, None, None]


# --- the sixteen cards -------------------------------------------------------------------------

def bg01(rng):   # midnight blue, gold fireworks
    a = gradient([(0, '#050b24'), (0.45, '#0a1436'), (1, '#131c47')])
    a += radial(0.5, 1.02, 0.9, (60, 50, 120), 0.5)
    a += stars_layer(rng, 240, y_range=(0.0, 0.5), sparkles=6) * 0.7 * calm_mask(0.30, 0.9, 0.15)
    a += fireworks_layer(rng, [(0.30, 0.135, 0.30, GOLD, 70), (0.76, 0.095, 0.20, PALE_GOLD, 54),
                               (0.20, 0.885, 0.19, PALE_GOLD, 50), (0.74, 0.865, 0.27, GOLD, 66)]) * calm_mask()
    return a


def bg02(rng):   # navy, gold bokeh
    a = gradient([(0, '#07102c'), (0.5, '#0b1838'), (1, '#0a1230')])
    a += bokeh_layer(rng, 46, [GOLD, PALE_GOLD, (255, 180, 90)], y_range=(0.0, 0.30)) * calm_mask()
    a += bokeh_layer(rng, 54, [GOLD, PALE_GOLD, ROSE], y_range=(0.70, 1.02)) * calm_mask()
    a += stars_layer(rng, 70, PALE_GOLD, sparkles=12) * calm_mask(0.3, 0.7, 0.25)
    return a


def bg03(rng):   # black, gold confetti
    a = gradient([(0, '#0b0b0d'), (0.5, '#101014'), (1, '#0a0a0c')])
    a += radial(0.5, 0.0, 0.9, (120, 90, 30), 0.55)
    a = confetti(a, rng, 330, [GOLD, PALE_GOLD, (214, 160, 60), (255, 245, 215)])
    a += stars_layer(rng, 30, PALE_GOLD, sparkles=14) * calm_mask(0.3, 0.7, 0.2)
    return a


def bg04(rng):   # wine red, gold sparkle
    a = gradient([(0, '#2a0612'), (0.5, '#3d0a1c'), (1, '#24050f')])
    a += radial(0.5, 0.5, 0.95, (120, 20, 40), 0.35)
    a += glitter_layer(rng, 1500, [GOLD, PALE_GOLD], [(0.0, 0.30), (1.0, 0.70)])
    a += stars_layer(rng, 0, PALE_GOLD, sparkles=22) * calm_mask(0.32, 0.68, 0.3)
    return a


def bg05(rng):   # emerald, gold stars
    a = gradient([(0, '#04231e'), (0.5, '#073229'), (1, '#031a17')])
    a += radial(0.5, 0.08, 0.8, (30, 140, 100), 0.35)
    a += stars_layer(rng, 260, PALE_GOLD, sparkles=26) * calm_mask(0.30, 0.70, 0.18)
    a += bokeh_layer(rng, 26, [GOLD, MINT], y_range=(0.78, 1.02), strength=(0.08, 0.22)) * calm_mask()
    return a


def bg06(rng):   # violet to magenta, fireworks
    a = gradient([(0, '#1a0b3a'), (0.5, '#3a1057'), (1, '#6a1558')])
    a += fireworks_layer(rng, [(0.26, 0.105, 0.24, PINK, 60), (0.70, 0.150, 0.30, PALE_GOLD, 70),
                               (0.28, 0.870, 0.26, VIOLET, 62), (0.80, 0.900, 0.18, CYAN, 48)]) * calm_mask()
    a += stars_layer(rng, 120, WHITE, sparkles=8) * 0.6 * calm_mask(0.3, 0.7, 0.2)
    return a


def bg07(rng):   # teal night, silver fireworks
    a = gradient([(0, '#031a26'), (0.5, '#062a3a'), (1, '#03161f')])
    a += fireworks_layer(rng, [(0.68, 0.125, 0.29, SILVER, 72), (0.22, 0.090, 0.17, CYAN, 46),
                               (0.30, 0.880, 0.25, WHITE, 64)]) * calm_mask()
    a += bokeh_layer(rng, 20, [SILVER, CYAN], y_range=(0.80, 1.02), strength=(0.06, 0.18)) * calm_mask()
    a += stars_layer(rng, 150, SILVER, y_range=(0.0, 1.0), sparkles=10) * 0.7 * calm_mask(0.3, 0.7, 0.2)
    return a


def bg08(rng):   # royal blue, big outlined 2027 near the top, below the screen's heading and groups
    a = gradient([(0, '#081a52'), (0.5, '#0b2468'), (1, '#07143f')])
    a += radial(0.5, 0.16, 0.8, (60, 110, 255), 0.35)
    a += text_layer('2027', 0.245, 0.230, PALE_GOLD, 1.0, outline=True, tracking=0.03)
    a += stars_layer(rng, 180, PALE_GOLD, sparkles=18) * calm_mask(0.30, 0.72, 0.15)
    a += bokeh_layer(rng, 30, [GOLD, SILVER], y_range=(0.80, 1.02), strength=(0.08, 0.24)) * calm_mask()
    return a


def bg09(rng):   # charcoal, rose-gold bokeh
    a = gradient([(0, '#1a1618'), (0.5, '#221b1e'), (1, '#161214')])
    rose_gold = [(255, 190, 170), (245, 160, 150), (255, 215, 190)]
    a += bokeh_layer(rng, 50, rose_gold, y_range=(0.0, 0.30)) * calm_mask()
    a += bokeh_layer(rng, 50, rose_gold, y_range=(0.70, 1.02)) * calm_mask()
    a += stars_layer(rng, 40, (255, 220, 205), sparkles=12) * calm_mask(0.3, 0.7, 0.25)
    return a


def bg10(rng):   # sunrise: a new day
    a = gradient([(0, '#1b1446'), (0.34, '#5a2a6e'), (0.62, '#c8556a'), (0.82, '#f39a55'), (1, '#f9c46b')])
    a += radial(0.5, 0.86, 0.55, (255, 225, 150), 0.75)
    a += stars_layer(rng, 110, WHITE, y_range=(0.0, 0.26), sparkles=5) * 0.6
    a = hills(a, ['#3a1b4f', '#26113a', '#160a26'], [0.865, 0.905, 0.945], rng)
    return a


def bg11(rng):   # indigo, string lights
    a = gradient([(0, '#120f33'), (0.5, '#191546'), (1, '#0e0b2a')])
    warm = [(255, 200, 110), (255, 150, 120), (255, 235, 180), (150, 220, 255)]
    a += string_lights(rng, [(0.035, 0.050, 9), (0.105, 0.060, 8), (0.180, 0.045, 9)], warm)
    a += bokeh_layer(rng, 40, [GOLD, ROSE, SILVER], y_range=(0.76, 1.02), strength=(0.08, 0.26)) * calm_mask()
    return a


def bg12(rng):   # black and gold glitter, 2027 near the bottom, above the screen's buttons and the mark
    a = gradient([(0, '#0c0a06'), (0.5, '#121008'), (1, '#0a0805')])
    a += glitter_layer(rng, 2600, [GOLD, PALE_GOLD, (230, 170, 70)], [(0.0, 0.27)])
    a += glitter_layer(rng, 900, [GOLD, PALE_GOLD], [(1.0, 0.86)])
    a += text_layer('2027', 0.800, 0.190, GOLD, 1.0, tracking=0.06)
    return a


def bg13(rng):   # midnight, fireworks in many colours
    a = gradient([(0, '#04061a'), (0.5, '#080b26'), (1, '#0b0e30')])
    a += fireworks_layer(rng, [(0.24, 0.150, 0.25, PINK, 60), (0.66, 0.085, 0.22, CYAN, 56),
                               (0.84, 0.215, 0.14, GOLD, 40), (0.22, 0.850, 0.23, MINT, 56),
                               (0.70, 0.880, 0.28, GOLD, 68)]) * calm_mask()
    a += stars_layer(rng, 160, WHITE, sparkles=6) * 0.6 * calm_mask(0.3, 0.7, 0.2)
    return a


def bg14(rng):   # deep red, a gold clock just before midnight
    a = gradient([(0, '#22040a'), (0.5, '#330810'), (1, '#1c0308')])
    a += radial(0.5, 0.15, 0.7, (150, 40, 30), 0.40)
    a += clock_layer(0.5, 0.150, 0.185, GOLD)
    a += stars_layer(rng, 110, PALE_GOLD, sparkles=16) * calm_mask(0.30, 0.72, 0.15)
    a += glitter_layer(rng, 700, [GOLD, PALE_GOLD], [(1.0, 0.80)])
    return a


def bg15(rng):   # dark teal, confetti in colours
    a = gradient([(0, '#062528'), (0.5, '#08323a'), (1, '#041d20')])
    a += radial(0.5, 0.0, 0.9, (40, 150, 150), 0.30)
    a = confetti(a, rng, 300, [GOLD, (255, 120, 140), (120, 220, 255), (255, 245, 215), (170, 240, 160)])
    return a


def bg16(rng):   # plum to rose, soft bokeh and a quiet 2027
    a = gradient([(0, '#24103a'), (0.5, '#3d1648'), (1, '#5c1e4a')])
    a += text_layer('2027', 0.800, 0.180, (255, 215, 225), 0.85, outline=True, tracking=0.05)
    a += bokeh_layer(rng, 44, [(255, 190, 215), PALE_GOLD, VIOLET], y_range=(0.0, 0.28), strength=(0.08, 0.26)) * calm_mask()
    a += stars_layer(rng, 90, (255, 225, 235), sparkles=14) * calm_mask(0.3, 0.7, 0.2)
    return a


CARDS = [bg01, bg02, bg03, bg04, bg05, bg06, bg07, bg08, bg09, bg10, bg11, bg12, bg13, bg14, bg15, bg16]


def render(number):
    rng = random.Random(2027 * 100 + number)
    a = CARDS[number - 1](rng)
    a = text_shade(vignette(a))
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    return img.resize((W, H), Image.LANCZOS)


def main():
    out = sys.argv[1]
    numbers = [int(n) for n in sys.argv[2:]] or list(range(1, len(CARDS) + 1))
    os.makedirs(out, exist_ok=True)
    for n in numbers:
        path = os.path.join(out, 'ny_bg_%02d.webp' % n)
        render(n).save(path, 'WEBP', quality=84, method=6)
        print(path, os.path.getsize(path) // 1024, 'KB')


if __name__ == '__main__':
    main()
