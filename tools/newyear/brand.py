"""Draws the New Year 2027 hero banner and the seasonal app icon.

Run:  python -I tools/newyear/brand.py <output folder>
Writes:
  ny_hero.webp                       the Home banner, 1080 x 540 (the text is drawn by the app)
  icon_1024.png, icon_512.png        the store icon
  ic_fg_<px>.png, ic_bg_<px>.png     the two layers of the adaptive launcher icon, per density
  ic_legacy_<px>.png, ic_round_<px>.png
"""
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(__file__))
import backgrounds as bg  # noqa: E402


def canvas(width, height, s=2):
    bg.W, bg.H, bg.S = width, height, s
    bg.SW, bg.SH = width * s, height * s


def to_image(a, size):
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).resize(size, Image.LANCZOS)


def hero(out):
    canvas(1080, 540)
    rng = random.Random(202701)
    a = bg.gradient([(0, '#060d2b'), (0.6, '#0c1946'), (1, '#18235c')])
    a += bg.radial(0.86, 0.30, 0.42, (70, 80, 190), 0.55)
    a += bg.stars_layer(rng, 150, sparkles=10) * 0.7
    a += bg.fireworks_layer(rng, [(0.845, 0.40, 0.150, bg.GOLD, 64), (0.660, 0.20, 0.075, bg.PALE_GOLD, 40),
                                  (0.955, 0.86, 0.085, bg.ROSE, 40)])
    a += bg.bokeh_layer(rng, 16, [bg.GOLD, bg.PALE_GOLD], y_range=(0.86, 1.05), size=(0.02, 0.05),
                        strength=(0.06, 0.16))
    # The left two thirds carry the title: shade them a little so white text stays clear.
    xs = np.linspace(0.0, 1.0, bg.SW, dtype=np.float32)
    shade = 1.0 - 0.35 * np.clip((0.62 - xs) / 0.30, 0.0, 1.0)
    a = a * shade[None, :, None]
    path = os.path.join(out, 'ny_hero.webp')
    to_image(a, (1080, 540)).save(path, 'WEBP', quality=86, method=6)
    print(path, os.path.getsize(path) // 1024, 'KB')


def gold_text(text, size, stroke):
    """White-gold letters with a top-to-bottom gold gradient, as an RGBA image cropped to the ink."""
    font = ImageFont.truetype(bg.FONT, size)
    probe = ImageDraw.Draw(Image.new('L', (10, 10)))
    box = probe.textbbox((0, 0), text, font=font, stroke_width=stroke)
    w, h = box[2] - box[0] + 8, box[3] - box[1] + 8
    mask = Image.new('L', (w, h), 0)
    ImageDraw.Draw(mask).text((4 - box[0], 4 - box[1]), text, font=font, fill=255, stroke_width=stroke, stroke_fill=255)
    ys = np.linspace(0.0, 1.0, h, dtype=np.float32)[:, None]
    top, mid, low = np.array([255, 244, 200.0]), np.array([255, 208, 110.0]), np.array([214, 150, 50.0])
    col = np.where(ys < 0.5, top + (mid - top) * (ys / 0.5), mid + (low - mid) * ((ys - 0.5) / 0.5))
    rgb = np.repeat(col[:, None, :], w, axis=1).astype(np.uint8)
    img = Image.fromarray(rgb, 'RGB').convert('RGBA')
    img.putalpha(mask)
    return img


def icon_layers(px):
    """The background and the foreground of the icon at px x px (drawn at twice the size)."""
    canvas(px, px)
    rng = random.Random(202702)
    a = bg.gradient([(0, '#0a1440'), (0.55, '#0c1a52'), (1, '#060b28')])
    a += bg.radial(0.5, 0.46, 0.62, (60, 80, 210), 0.60)
    back = np.clip(a, 0, 255)

    light = np.zeros_like(a)
    light += bg.fireworks_layer(rng, [(0.50, 0.335, 0.285, bg.GOLD, 56)]) * 0.95
    light += bg.stars_layer(rng, 26, bg.PALE_GOLD, y_range=(0.18, 0.86), sparkles=7) * 0.9
    # Keep the fireworks inside the adaptive icon's safe circle (the middle two thirds).
    yy, xx = np.mgrid[0:bg.SH, 0:bg.SW].astype(np.float32)
    d = np.sqrt((xx - bg.SW / 2) ** 2 + (yy - bg.SH / 2) ** 2) / (bg.SW / 2)
    light *= np.clip((0.70 - d) / 0.10, 0.0, 1.0)[:, :, None]

    fore = Image.new('RGBA', (bg.SW, bg.SH), (0, 0, 0, 0))
    alpha = np.clip(light.max(axis=2), 0, 255)
    glow = np.dstack([np.clip(light, 0, 255), alpha]).astype(np.uint8)
    fore = Image.alpha_composite(fore, Image.fromarray(glow, 'RGBA'))

    year = gold_text('2027', int(bg.SW * 0.215), int(bg.SW * 0.0105))
    shadow = Image.new('RGBA', year.size, (4, 8, 30, 0))
    shadow.putalpha(year.getchannel('A').point(lambda v: int(v * 0.75)))
    x = (bg.SW - year.size[0]) // 2
    y = int(bg.SH * 0.555) - year.size[1] // 2
    fore.alpha_composite(bg.blur(shadow, 5), (x, y + int(bg.SH * 0.012)))
    fore.alpha_composite(year, (x, y))

    words = gold_text('HAPPY NEW YEAR', int(bg.SW * 0.050), int(bg.SW * 0.0022))
    fore.alpha_composite(words, ((bg.SW - words.size[0]) // 2, int(bg.SH * 0.705) - words.size[1] // 2))
    return (Image.fromarray(back.astype(np.uint8)).resize((px, px), Image.LANCZOS),
            fore.resize((px, px), Image.LANCZOS))


def rounded(img, radius_share):
    s = img.size[0]
    mask = Image.new('L', (s * 4, s * 4), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, s * 4 - 1, s * 4 - 1], radius=int(s * 4 * radius_share), fill=255)
    out = img.convert('RGBA')
    out.putalpha(mask.resize((s, s), Image.LANCZOS))
    return out


def icons(out):
    back, fore = icon_layers(1024)
    # The store icon and the legacy icons show the middle 72 dp of the 108 dp layers, as a launcher does.
    full = Image.alpha_composite(back.convert('RGBA'), fore)
    crop = int(1024 * (1 - 72 / 108) / 2)
    flat = full.crop((crop, crop, 1024 - crop, 1024 - crop))
    flat.resize((1024, 1024), Image.LANCZOS).convert('RGB').save(os.path.join(out, 'icon_1024.png'))
    flat.resize((512, 512), Image.LANCZOS).convert('RGB').save(os.path.join(out, 'icon_512.png'))
    for name, layer in (('ic_fg', fore), ('ic_bg', back)):
        for px in (108, 162, 216, 324, 432):
            layer.resize((px, px), Image.LANCZOS).save(os.path.join(out, '%s_%d.png' % (name, px)))
    for px in (48, 72, 96, 144, 192):
        small = flat.resize((px, px), Image.LANCZOS)
        rounded(small, 0.22).save(os.path.join(out, 'ic_legacy_%d.png' % px))
        rounded(small, 0.5).save(os.path.join(out, 'ic_round_%d.png' % px))
    print('icons written')


def feature(out):
    """The Play feature graphic, 1024 x 500. Play may crop the edges: the words stay in the middle."""
    canvas(1024, 500)
    rng = random.Random(202703)
    a = bg.gradient([(0, '#050b28'), (0.6, '#0b1748'), (1, '#16215a')])
    a += bg.radial(0.5, 0.45, 0.60, (60, 80, 200), 0.45)
    a += bg.stars_layer(rng, 170, sparkles=12) * 0.7
    a += bg.fireworks_layer(rng, [(0.115, 0.30, 0.105, bg.GOLD, 60), (0.885, 0.27, 0.120, bg.PALE_GOLD, 64),
                                  (0.060, 0.80, 0.060, bg.ROSE, 40), (0.940, 0.78, 0.070, bg.CYAN, 44)])
    a += bg.bokeh_layer(rng, 14, [bg.GOLD, bg.PALE_GOLD], y_range=(0.90, 1.05), size=(0.015, 0.04),
                        strength=(0.05, 0.14))
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).convert('RGBA')

    def place(layer, cy):
        shadow = Image.new('RGBA', layer.size, (3, 6, 24, 0))
        shadow.putalpha(layer.getchannel('A').point(lambda v: int(v * 0.7)))
        x = (bg.SW - layer.size[0]) // 2
        y = int(bg.SH * cy) - layer.size[1] // 2
        img.alpha_composite(bg.blur(shadow, 4), (x, y + int(bg.SH * 0.012)))
        img.alpha_composite(layer, (x, y))

    place(gold_text('HAPPY NEW YEAR', int(bg.SW * 0.058), int(bg.SW * 0.0020)), 0.230)
    place(gold_text('2027', int(bg.SW * 0.185), int(bg.SW * 0.0070)), 0.520)
    words = gold_text('Wishes, quotes and status to share', int(bg.SW * 0.034), int(bg.SW * 0.0008))
    white = Image.new('RGBA', words.size, (255, 255, 255, 0))
    white.putalpha(words.getchannel('A'))
    place(white, 0.815)
    path = os.path.join(out, 'feature_1024x500.png')
    img.convert('RGB').resize((1024, 500), Image.LANCZOS).save(path)
    print(path, os.path.getsize(path) // 1024, 'KB')


if __name__ == '__main__':
    os.makedirs(sys.argv[1], exist_ok=True)
    hero(sys.argv[1])
    icons(sys.argv[1])
    feature(sys.argv[1])
