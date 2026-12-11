#!/usr/bin/env python3
"""Builds the Play store pictures in store/en-US, and the website's og.jpg, from the art that StoreArtTest draws.

    STORE_ART=1 ./gradlew :app:testDebugUnitTest --tests '*StoreArtTest*' --rerun
    python3 tools/store/build_store.py

Needs Google Chrome and Pillow. Every screen, card and widget in the pictures is drawn by the app
itself; this script adds the caption, the phone with its clock, the "7 seconds" label and the background.
"""
import os
import shutil
import subprocess
import sys
import tempfile

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
ART = os.path.join(ROOT, "app", "build", "store")
OUT = os.path.join(ROOT, "store", "en-US")
FONT = os.path.join(ROOT, "app", "src", "main", "res", "font", "raleway.ttf")
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

# One long sweep of colour across all eight pictures, so they read as a set side by side.
SWEEP = ["#C2410C", "#BE185D", "#8B1A8B", "#5B21B6", "#2A3CB8", "#0F5E8C", "#2F3FA8", "#7A1FA2", "#B8174F"]

MARK = ("M4.5,34.5c0,-13 6.5,-21.5 18,-25.5l2,4.6c-6.6,2.8 -10,6.8 -10.2,11.2c0.9,-0.4 2,-0.6 3.1,-0.6"
        "c5.2,0 9,3.8 9,9.2c0,5.6 -4.2,9.6 -9.9,9.6c-7.2,0 -12,-4.6 -12,-8.5z"
        "M27.5,34.5c0,-13 6.5,-21.5 18,-25.5l2,4.6c-6.6,2.8 -10,6.8 -10.2,11.2c0.9,-0.4 2,-0.6 3.1,-0.6"
        "c5.2,0 9,3.8 9,9.2c0,5.6 -4.2,9.6 -9.9,9.6c-7.2,0 -12,-4.6 -12,-8.5z")


def art(name):
    path = os.path.join(ART, name + ".png")
    if not os.path.exists(path):
        sys.exit(f"missing {path}: run StoreArtTest first (see the top of this file)")
    return "file://" + path


CSS = """
@font-face { font-family: Raleway; src: url('file://%(font)s'); }
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body { width: %(w)dpx; height: %(h)dpx; overflow: hidden; }
body { position: relative; font-family: Raleway; color: #fff; background: %(bg)s; }
.mark { position: absolute; fill: #fff; opacity: .07; }
h1 { position: absolute; left: 70px; right: 70px; top: 92px; text-align: center; font-weight: 400;
     font-size: 100px; line-height: 1.06; letter-spacing: -1px; -webkit-text-stroke: 3.2px #fff;
     paint-order: stroke fill; font-feature-settings: 'lnum'; text-shadow: 0 4px 24px rgba(0,0,0,.18); }
.card { position: absolute; display: block; border-radius: 40px; box-shadow: 0 30px 70px rgba(0,0,0,.45), 0 4px 14px rgba(0,0,0,.25); }
.phone { position: absolute; background: #0b0b0d; border-radius: 92px; padding: 16px;
         box-shadow: 0 0 0 3px rgba(255,255,255,.26), 0 50px 110px rgba(0,0,0,.5); }
.screen { position: relative; overflow: hidden; border-radius: 78px; background: #212121; width: 100%%; height: 100%%; }
.screen img { display: block; width: 100%%; }
.bar { position: absolute; left: 0; right: 0; top: 0; height: 56px; padding: 0 42px; display: flex; align-items: center;
       justify-content: space-between; font-size: 27px; letter-spacing: .5px; -webkit-text-stroke: .6px #fff;
       font-feature-settings: 'lnum'; }
.hole { position: absolute; left: 50%%; top: 17px; width: 26px; height: 26px; margin-left: -13px; border-radius: 50%%; background: #000; }
.float { position: absolute; display: block; box-shadow: 0 34px 80px rgba(0,0,0,.5), 0 4px 16px rgba(0,0,0,.3); }
.widget { position: absolute; display: block; filter: drop-shadow(0 26px 40px rgba(0,0,0,.45)); }
.wall { position: absolute; transform-origin: 0 0; }
.wall div { position: absolute; display: flex; flex-direction: column; }
.wall img { display: block; width: 100%%; box-shadow: 0 18px 44px rgba(0,0,0,.35); }
"""

ICONS = """<svg width="118" height="30" viewBox="0 0 118 30" fill="#fff">
<rect x="2" y="18" width="5" height="8" rx="1"/><rect x="10" y="13" width="5" height="13" rx="1"/><rect x="18" y="8" width="5" height="18" rx="1"/><rect x="26" y="3" width="5" height="23" rx="1"/>
<path d="M56 26 L42 11 A20 20 0 0 1 70 11 Z"/>
<rect x="82" y="5" width="30" height="20" rx="5" fill="none" stroke="#fff" stroke-width="3"/><rect x="86" y="9" width="20" height="12" rx="2"/><rect x="113" y="11" width="4" height="8" rx="2"/>
</svg>"""


def phone(inside, x, y, width, clock="9:00", extra=""):
    """A phone [width] wide whose screen has the shape of the art (1233 by 2673)."""
    height = round((width - 32) * 2673 / 1233) + 32
    return (f'<div class="phone" style="left:{x}px;top:{y}px;width:{width}px;height:{height}px">'
            f'<div class="screen">{inside}<div class="bar"><span>{clock}</span>{ICONS}</div><div class="hole"></div>{extra}</div></div>')


def image(name, cls, x, y, width, turn=0, radius=None, more=""):
    style = f"left:{x}px;top:{y}px;width:{width}px;"
    if turn:
        style += f"transform:rotate({turn}deg);"
    if radius is not None:
        style += f"border-radius:{radius}px;"
    return f'<img class="{cls}" src="{art(name)}" style="{style}{more}">'


def wall(x, y, column, gap, turn, radius, columns):
    """Cards in columns, all turned together. Each column is (offset downwards, names)."""
    out = f'<div class="wall" style="left:{x}px;top:{y}px;transform:rotate({turn}deg)">'
    for i, (down, names) in enumerate(columns):
        cards = "".join(f'<img src="{art(n)}" style="border-radius:{radius}px">' for n in names)
        out += f'<div style="left:{i * (column + gap)}px;top:{down}px;width:{column}px;gap:{gap}px">{cards}</div>'
    return out + "</div>"


def mark(x, y, size, turn=-6):
    return (f'<svg class="mark" style="left:{x}px;top:{y}px;transform:rotate({turn}deg)" width="{size}" height="{size}" '
            f'viewBox="0 0 54 54"><path d="{MARK}"/></svg>')


def shot(index, caption, body):
    """One screenshot. The big faint mark sits on the seam, so neighbours share it."""
    left, right = SWEEP[index], SWEEP[index + 1]
    seam = mark(1080 - 420, 1020, 840) + mark(-420, 1020, 840)
    return (f"linear-gradient(97deg, {left}, {right})", 1080, 1920, seam + f"<h1>{caption}</h1>" + body)


def pages():
    W = 1080
    mid = lambda width: (W - width) // 2
    yield "1-quotes-made-to-be-shared", shot(
        0, "Quotes made<br>to be shared",
        wall(-8, 500, 474, 32, -6, 36, [
            (0, ["wall_stage", "wall_sunny", "wall_gold"]),
            (70, ["wall_cobalt", "wall_notebook", "wall_mint"]),
        ]))
    yield "2-pick-a-design", shot(
        1, "Pick a design,<br>then share",
        phone(f'<img src="{art("share")}">', mid(740), 388, 740))
    yield "3-cards-that-move", shot(
        2, "Cards<br>that move",
        image("frame_0", "card", 50, 430, 500)
        + image("frame_1", "card", 215, 560, 560)
        + image("frame_2", "card", 400, 700, 620)
        + '<div class="float" style="left:50px;top:1640px;width:610px;height:104px;border-radius:52px;background:#454545;'
          'display:flex;align-items:center;justify-content:center;font-size:36px;gap:22px">'
          '<svg width="30" height="34" viewBox="0 0 30 34" fill="#fff"><path d="M3 2 L28 17 L3 32 Z"/></svg>'
          'The words move in. 7 seconds.</div>')
    yield "4-only-your-topics", shot(
        3, "Only your<br>topics",
        phone(f'<img src="{art("topics")}">', mid(820), 400, 820))
    yield "5-a-new-quote-every-morning", shot(
        4, "A new quote<br>every morning",
        phone(f'<img src="{art("times")}">', mid(880), 620, 880, clock="8:00")
        + image("notification", "float", mid(1000), 396, 1000, radius=52))
    plain = '<div style="position:absolute;inset:0;background:linear-gradient(170deg,#10243f 0%,#1d3a5f 45%,#274b63 100%)"></div>'
    yield "6-on-your-home-screen", shot(
        5, "On your<br>home screen",
        phone(plain, mid(780), 400, 780)
        + image("widget_0", "widget", mid(970), 560, 970)
        + image("widget_2", "widget", mid(690), 1070, 690)
        + image("widget_3", "widget", mid(690), 1410, 690))
    yield "7-write-your-own", shot(
        6, "Write<br>your own",
        phone(f'<img src="{art("studio")}">', 56, 410, 720)
        + image("own", "card", 560, 740, 460, 5))
    yield "8-keep-your-streak", shot(
        7, "Keep your<br>streak",
        image("streak", "float", mid(980), 410, 980, radius=64)
        + image("week", "card", 590, 1400, 420, 5))

    yield "feature-graphic", (
        f"linear-gradient(105deg, {SWEEP[0]} 0%, {SWEEP[1]} 48%, {SWEEP[3]} 100%)", 1024, 500,
        mark(-150, 120, 620)
        + wall(514, -52, 232, 18, -6, 18, [
            (0, ["wall_stage", "wall_sunny"]),
            (-110, ["wall_mint", "wall_cobalt", "wall_notebook"]),
        ])
        + '<h1 style="left:60px;right:auto;top:128px;text-align:left;font-size:80px;line-height:1.02;-webkit-text-stroke-width:2.6px">'
          'Quotes<br>made to be<br>shared</h1>')


    yield "og", (  # the picture chat apps show next to a shared link
        f"linear-gradient(105deg, {SWEEP[0]} 0%, {SWEEP[1]} 48%, {SWEEP[3]} 100%)", 1200, 630,
        mark(-150, 180, 720)
        + wall(624, -40, 264, 20, -6, 20, [
            (0, ["wall_stage", "wall_sunny"]),
            (-124, ["wall_mint", "wall_cobalt", "wall_notebook"]),
        ])
        + '<h1 style="left:70px;right:auto;top:176px;text-align:left;font-size:92px;line-height:1.02;-webkit-text-stroke-width:3px">'
          'Quotes<br>made to be<br>shared</h1>')


def render(name, background, width, height, body, folder):
    page = os.path.join(folder, name + ".html")
    with open(page, "w", encoding="utf-8") as f:
        f.write(f"<!doctype html><meta charset=utf-8><style>{CSS % dict(font=FONT, w=width, h=height, bg=background)}</style>{body}")
    raw = os.path.join(folder, name + ".png")
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
                    "--allow-file-access-from-files", "--no-first-run", "--no-default-browser-check",
                    f"--user-data-dir={os.path.join(folder, 'profile')}", f"--window-size={width},{height}",
                    "--virtual-time-budget=4000", f"--screenshot={raw}", "file://" + page],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=120)
    picture = Image.open(raw).convert("RGB")  # Play wants 24 bits and no transparency
    if picture.size != (width, height):
        picture = picture.crop((0, 0, width, height))
    if name == "og":
        path = os.path.join(ROOT, "hosting", "public", "og.jpg")
        picture.save(path, quality=86, optimize=True)
    else:
        path = os.path.join(OUT, ("" if name.startswith("feature") else "phone-") + name + ".png")
        picture.save(path, optimize=True)
    print(f"{os.path.relpath(path, ROOT)}  {picture.size[0]}x{picture.size[1]}  {os.path.getsize(path) / 1e6:.2f} MB")


def main():
    os.makedirs(OUT, exist_ok=True)
    only = set(sys.argv[1:])
    folder = tempfile.mkdtemp()
    try:
        for name, (background, width, height, body) in pages():
            if not only or any(o in name for o in only):
                render(name, background, width, height, body, folder)
    finally:
        shutil.rmtree(folder, ignore_errors=True)


if __name__ == "__main__":
    main()
