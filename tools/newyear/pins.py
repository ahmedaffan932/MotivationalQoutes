"""Draws ready-to-post pictures from the app's own wishes and backgrounds (for Pinterest, status, stories).

Run:  python -I tools/newyear/pins.py <out dir>

Reads app/src/main/assets/newyear_2027.json and app/src/main/res/drawable-nodpi/ny_bg_XX.webp, so every
picture is something the app itself can make. Two sizes per wish: 1000 x 1500 (pin) and 1080 x 1920 (story).
"""
import io
import json
import os
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(HERE, '..', '..', 'app', 'src', 'main')
FONT = os.path.join(APP, 'res', 'font', 'raleway.ttf')
FOOTER = 'Daily Motivation Quotes   |   free on Google Play'
# The first N texts of each group (N per group), best first as in the app.
PICKS = {'everyone': 4, 'family': 4, 'friends': 3, 'love': 3, 'status': 3, 'motivation': 3, 'funny': 2,
         'colleagues': 2, 'resolutions': 1, 'classic': 3}
SIZES = {'pin': (1000, 1500), 'story': (1080, 1920)}


def cover(img, size):
    w, h = size
    k = max(w / img.size[0], h / img.size[1])
    img = img.resize((round(img.size[0] * k) + 1, round(img.size[1] * k) + 1), Image.LANCZOS)
    x, y = (img.size[0] - w) // 2, (img.size[1] - h) // 2
    return img.crop((x, y, x + w, y + h))


def wrap(draw, text, font, limit, stroke):
    lines = []
    for part in text.split('\n'):
        line = ''
        for word in part.split(' '):
            trial = (line + ' ' + word).strip()
            if draw.textlength(trial, font=font) + stroke * 2 <= limit:
                line = trial
            else:
                lines.append(line)
                line = word
        lines.append(line)
    return lines


def picture(item, size):
    w, h = size
    name = 'ny_bg_%02d.webp' % (item['wall'] + 1)
    img = cover(Image.open(os.path.join(APP, 'res', 'drawable-nodpi', name)).convert('RGB'), size).convert('RGBA')
    text = item['Quote'] + ('\n\n- ' + item['Author'] if item['Author'] else '')
    limit, room = int(w * 0.80), int(h * 0.44)
    probe = ImageDraw.Draw(img)
    px = int(w * 0.066)
    while True:
        font = ImageFont.truetype(FONT, px)
        stroke = max(1, px // 34)
        lines = wrap(probe, text, font, limit, stroke)
        step = int(px * 1.36)
        if len(lines) * step <= room or px <= 26:
            break
        px -= 2
    layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
    shadow = Image.new('RGBA', img.size, (0, 0, 0, 0))
    d, ds = ImageDraw.Draw(layer), ImageDraw.Draw(shadow)
    y = (h - len(lines) * step) // 2
    for line in lines:
        x = (w - d.textlength(line, font=font)) // 2
        ds.text((x + 3, y + 4), line, font=font, fill=(0, 0, 0, 200), stroke_width=stroke + 2, stroke_fill=(0, 0, 0, 200))
        d.text((x, y), line, font=font, fill=(255, 255, 255, 255), stroke_width=stroke, stroke_fill=(255, 255, 255, 255))
        y += step
    small = ImageFont.truetype(FONT, int(w * 0.026))
    fx = (w - d.textlength(FOOTER, font=small)) // 2
    fy = int(h * 0.945)
    ds.text((fx + 2, fy + 2), FOOTER, font=small, fill=(0, 0, 0, 190), stroke_width=2, stroke_fill=(0, 0, 0, 190))
    d.text((fx, fy), FOOTER, font=small, fill=(255, 255, 255, 225))
    img.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(6)))
    img.alpha_composite(layer)
    return img.convert('RGB')


def main():
    out = sys.argv[1]
    seed = json.load(io.open(os.path.join(APP, 'assets', 'newyear_2027.json'), encoding='utf-8'))
    taken = {tag: 0 for tag in PICKS}
    count = 0
    for item in seed['items']:
        tag = item['Tags'][0]
        if taken[tag] >= PICKS[tag]:
            continue
        taken[tag] += 1
        for kind, size in SIZES.items():
            folder = os.path.join(out, kind)
            os.makedirs(folder, exist_ok=True)
            picture(item, size).save(os.path.join(folder, '%s_%02d.jpg' % (tag, taken[tag])), quality=90)
        count += 1
    print(count, 'wishes,', count * len(SIZES), 'pictures in', out)


if __name__ == '__main__':
    main()
