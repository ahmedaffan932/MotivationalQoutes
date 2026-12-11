#!/usr/bin/env python3
"""Builds hosting/public: the privacy policy, a home page, one page for every quote, and the file that
lets Android open shared links in the app.

    python3 tools/site/build_site.py                # for dailyquotes-f83a0.web.app
    python3 tools/site/build_site.py example.org    # for another domain

Run it again after the library changes, then publish from the hosting folder:

    firebase deploy --only hosting

og.jpg (the picture chat apps show next to a link) comes from tools/store/build_store.py.
"""
import datetime
import html
import json
import os
import shutil
import sqlite3
import sys
import urllib.parse

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
PUBLIC = os.path.join(ROOT, "hosting", "public")
LIBRARY = os.path.join(ROOT, "app", "src", "main", "assets", "databases", "quotes.db")
ICON = os.path.join(ROOT, "app", "src", "main", "ic_launcher-playstore.png")

HOST = sys.argv[1] if len(sys.argv) > 1 else "dailyquotes-f83a0.web.app"
NAME = "Motivation Quotes & Status"
APP = "com.quotes.motivation.quotesforyou.quotesandstatus"
# Play Console, App signing, Digital Asset Links JSON. Changes only if the app signing key is upgraded.
FINGERPRINT = ("A0:C2:A3:6F:1C:16:7B:71:74:9B:66:E1:0B:21:5F:C9:"
               "46:86:37:A0:1C:2D:19:D1:20:BA:3B:57:D0:6E:D2:B5")
ALPHABET = "0123456789abcdefghjkmnpqrstvwxyz"  # keep in step with QuoteIds.kt

MARK = ('<svg class="mark" viewBox="0 0 54 54" aria-hidden="true"><path d="M4.5,34.5c0,-13 6.5,-21.5 18,-25.5l2,4.6c-6.6,2.8 '
        '-10,6.8 -10.2,11.2c0.9,-0.4 2,-0.6 3.1,-0.6c5.2,0 9,3.8 9,9.2c0,5.6 -4.2,9.6 -9.9,9.6c-7.2,0 -12,-4.6 -12,-8.5z'
        'M27.5,34.5c0,-13 6.5,-21.5 18,-25.5l2,4.6c-6.6,2.8 -10,6.8 -10.2,11.2c0.9,-0.4 2,-0.6 3.1,-0.6c5.2,0 9,3.8 9,9.2'
        'c0,5.6 -4.2,9.6 -9.9,9.6c-7.2,0 -12,-4.6 -12,-8.5z"/></svg>')


def encode(number):
    out = ""
    for _ in range(8):
        out = ALPHABET[number & 31] + out
        number >>= 5
    return out


def e(text):
    return html.escape(text, quote=True)


def short(text, limit):
    return text if len(text) <= limit else text[:limit - 1].rsplit(" ", 1)[0].rstrip(",;:") + "…"


def store(content):
    referrer = f"utm_source=share&utm_medium=web&utm_content={content}"
    return f"https://play.google.com/store/apps/details?id={APP}&referrer=" + urllib.parse.quote(referrer, safe="")


def button(content):
    return f'<a id="open" class="button" data-app="{APP}" href="{e(store(content))}">Get the app on Google Play</a>'


def page(path, title, description, body, css, index=True, social=None):
    head = [
        '<meta charset="utf-8">', '<meta name="viewport" content="width=device-width,initial-scale=1">',
        f"<title>{e(title)}</title>", f'<meta name="description" content="{e(description)}">',
        f'<link rel="canonical" href="https://{HOST}{path}">',
        '<link rel="icon" href="/favicon.png">', '<link rel="stylesheet" href="/site.css">',
        '<meta name="theme-color" content="#212121">', f'<meta property="og:site_name" content="{e(NAME)}">',
        f'<meta property="og:title" content="{e(social or title)}">', f'<meta property="og:description" content="{e(description)}">',
        f'<meta property="og:url" content="https://{HOST}{path}">', f'<meta property="og:image" content="https://{HOST}/og.jpg">',
        '<meta property="og:image:width" content="1200">', '<meta property="og:image:height" content="630">',
        '<meta name="twitter:card" content="summary_large_image">',
    ]
    if not index:
        head.append('<meta name="robots" content="noindex">')
    if 'id="open"' in body:
        head.append('<script src="/open.js" defer></script>')
    foot = '<footer class="foot">' + e(NAME) + (' · <a href="/privacy">Privacy policy</a>' if path != "/privacy" else ' · <a href="/">Home</a>') + "</footer>"
    return f'<!doctype html>\n<html lang="en">\n<head>\n{chr(10).join(head)}\n</head>\n<body class="{css}">\n<main>\n{body}\n</main>\n{foot}\n</body>\n</html>\n'


def write(path, text):
    full = os.path.join(PUBLIC, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", encoding="utf-8") as f:
        f.write(text)


def quote_page(code, text, author, work, rights):
    size = "short" if len(text) <= 90 else "medium" if len(text) <= 200 else "long"
    credit = f"<footer>— {e(author)}" + (f"<cite>{e(work)}</cite>" if work else "") + "</footer>" if author else ""
    body = (f'{MARK}\n<blockquote class="{size}"><p>{e(text)}</p>{credit}</blockquote>\n{button("q_" + code)}\n'
            f'<p class="note">Send it as a card from {e(NAME)}: 30 designs, sized for status and stories.</p>')
    title = f"“{short(text, 60)}”" + (f" — {author}" if author else "")
    # Short modern quotes are shown to the people they were sent to, not offered to search engines.
    return page(f"/q/{code}", title, f"A quote shared from {NAME}.", body, "color", index=rights != 0,
                social=f"“{short(text, 180)}”" + (f" — {author}" if author else ""))


def main():
    og = os.path.join(PUBLIC, "og.jpg")
    if not os.path.exists(og):
        sys.exit("hosting/public/og.jpg is missing: run tools/store/build_store.py og first")
    shutil.rmtree(os.path.join(PUBLIC, "q"), ignore_errors=True)

    today = datetime.date.today()
    with open(os.path.join(HERE, "privacy.html"), encoding="utf-8") as f:
        policy = f.read().replace("{date}", f"{today:%B} {today.day}, {today.year}")
    write("privacy.html", page("/privacy", f"Privacy Policy — {NAME}", f"What {NAME} does with information.", policy, "text"))
    write("index.html", page("/", NAME, "Motivational quotes as share-ready cards for status, stories and wallpapers.", (
        f'<img class="icon" src="/icon.png" width="88" height="88" alt="">\n<h1>{e(NAME)}</h1>\n'
        f'<p class="lead">10,000 quotes, 30 card designs and a new quote every morning.</p>\n{button("own")}\n'
        f'<img src="/og.jpg" width="1200" height="630" alt="Quotes made to be shared: cards in different designs">'), "color hero"))
    write("q/index.html", page("/q", NAME, f"A quote shared from {NAME}.", (
        f'{MARK}\n<blockquote class="short"><p>This quote is waiting in the app.</p></blockquote>\n{button("own")}'), "color", index=False))
    write("404.html", page("/404", f"Not found — {NAME}", "This page does not exist.", (
        f'{MARK}\n<blockquote class="short"><p>There is nothing here.</p></blockquote>\n<p class="note"><a href="/">Go to the home page</a></p>'), "color", index=False))
    write(".well-known/assetlinks.json", json.dumps([{
        "relation": ["delegate_permission/common.handle_all_urls"],
        "target": {"namespace": "android_app", "package_name": APP, "sha256_cert_fingerprints": [FINGERPRINT]},
    }], indent=2) + "\n")
    write("robots.txt", "User-agent: *\nAllow: /\n")
    for name in ("site.css", "open.js"):
        shutil.copyfile(os.path.join(HERE, name), os.path.join(PUBLIC, name))
    icon = Image.open(ICON)
    icon.resize((96, 96), Image.LANCZOS).save(os.path.join(PUBLIC, "favicon.png"), optimize=True)
    icon.resize((264, 264), Image.LANCZOS).save(os.path.join(PUBLIC, "icon.png"), optimize=True)

    rows = sqlite3.connect(LIBRARY).execute("SELECT id, text, author, work, rights FROM quotes").fetchall()
    for number, text, author, work, rights in rows:
        code = encode(number)
        write(f"q/{code}.html", quote_page(code, text, author, work, rights))
    size = sum(os.path.getsize(os.path.join(d, f)) for d, _, names in os.walk(PUBLIC) for f in names)
    print(f"{len(rows)} quote pages for https://{HOST}, {size / 1e6:.1f} MB in {sum(len(n) for _, _, n in os.walk(PUBLIC))} files")


if __name__ == "__main__":
    main()
