"""Frames phone screenshots for the Play listing: a festive panel, a gold headline, the real screen below.

Run:  python -I tools/newyear/screens.py <shots dir> <out dir>

<shots dir> holds 01.png .. 06.png, taken from the real build (adb exec-out screencap -p). Each becomes a
1080 x 1920 picture. The screen is never redrawn or edited: it is only scaled and given round corners.
"""
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import backgrounds as bg  # noqa: E402
import brand  # noqa: E402

W, H = 1080, 1920
HEADLINES = {
    '01': ('Happy New Year 2027', 'Wishes and quotes to share'),
    '02': ('For the people you love', 'Family, friends, love and work'),
    '03': ('16 festive backgrounds', 'Tap a wish to change its look'),
    '04': ('Share it in seconds', 'WhatsApp, Instagram, Facebook and more'),
    '05': ('Start 2027 strong', 'New Year motivation and resolutions'),
    '06': ('48,000 quotes all year', '30 categories, favourites, daily quote'),
}
PANELS = {
    '01': [(0, '#050b28'), (0.6, '#0b1748'), (1, '#16215a')],
    '02': [(0, '#2a0714'), (0.6, '#4a0d22'), (1, '#6a1a30')],
    '03': [(0, '#07090f'), (0.6, '#141018'), (1, '#241a10')],
    '04': [(0, '#03211f'), (0.6, '#06373a'), (1, '#0a4c50')],
    '05': [(0, '#120a30'), (0.6, '#2a1260'), (1, '#4a1a78')],
    '06': [(0, '#050b28'), (0.6, '#101c52'), (1, '#1c2a6a')],
}


def panel(key):
    brand.canvas(W, H, 1)
    rng = random.Random(int(key) * 7919)
    a = bg.gradient(PANELS[key])
    a += bg.radial(0.5, 0.12, 0.55, (255, 200, 110), 0.16)
    a += bg.stars_layer(rng, 120, y_range=(0.0, 0.26), sparkles=8) * 0.7
    a += bg.fireworks_layer(rng, [(0.06, 0.022, 0.050, bg.GOLD, 36), (0.95, 0.026, 0.056, bg.PALE_GOLD, 40)]) * 0.6
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).convert('RGBA')


def centred(img, layer, top, shadow=True):
    x = (W - layer.size[0]) // 2
    if shadow:
        dark = Image.new('RGBA', layer.size, (0, 0, 0, 0))
        dark.putalpha(layer.getchannel('A').point(lambda v: int(v * 0.6)))
        img.alpha_composite(bg.blur(dark, 5), (x, top + 6))
    img.alpha_composite(layer, (x, top))


def fitted(text, size, stroke, limit):
    layer = brand.gold_text(text, size, stroke)
    while layer.size[0] > limit:
        size -= 2
        layer = brand.gold_text(text, size, stroke)
    return layer


def frame(shot_path, key):
    img = panel(key)
    head, sub = HEADLINES[key]
    title = fitted(head, 86, 2, W - 110)
    centred(img, title, 112)
    words = fitted(sub, 42, 0, W - 130)
    white = Image.new('RGBA', words.size, (255, 255, 255, 0))
    white.putalpha(words.getchannel('A').point(lambda v: int(v * 0.92)))
    centred(img, white, 112 + title.size[1] + 30)

    shot = Image.open(shot_path).convert('RGB')
    top = 330
    height = H - top + 40                     # the screen runs off the bottom edge
    width = round(height * shot.size[0] / shot.size[1])
    if width > W - 150:
        width = W - 150
        height = round(width * shot.size[1] / shot.size[0])
    shot = shot.resize((width, height), Image.LANCZOS).convert('RGBA')
    radius = 46
    mask = Image.new('L', (width, height), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, width - 1, height + radius), radius, fill=255)
    shot.putalpha(mask)
    x = (W - width) // 2
    border = 10
    body = Image.new('RGBA', (width + border * 2, height + border), (0, 0, 0, 0))
    ImageDraw.Draw(body).rounded_rectangle((0, 0, width + border * 2 - 1, height + border + radius),
                                           radius + border, fill=(12, 12, 16, 255),
                                           outline=(255, 214, 130, 150), width=2)
    shade = Image.new('RGBA', img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shade).rounded_rectangle((x - border, top - border + 14, x + width + border, H + 80),
                                            radius + border, fill=(0, 0, 0, 150))
    img.alpha_composite(bg.blur(shade, 22))
    img.alpha_composite(body, (x - border, top - border))
    img.alpha_composite(shot, (x, top))
    return img.convert('RGB')


def main():
    shots, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    for key in sorted(HEADLINES):
        src = os.path.join(shots, key + '.png')
        if not os.path.exists(src):
            print('missing', src)
            continue
        path = os.path.join(out, 'screenshot_%s.png' % key)
        frame(src, key).save(path, optimize=True)
        print(path, os.path.getsize(path) // 1024, 'KB')


if __name__ == '__main__':
    main()
