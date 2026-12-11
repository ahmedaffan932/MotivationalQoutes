#!/usr/bin/env python3
"""Builds app/src/main/assets/databases/quotes.db from tools/quotes/source/archive.zip.

    python3 tools/quotes/build_quotes.py            # build
    python3 tools/quotes/build_quotes.py --report   # build and print what was dropped and why

Needs Python 3.9+ and nothing else. The table definitions are read from the schema Room exports
to app/schemas, so after changing Quote.kt compile once, then run this script.
"""
import argparse
import collections
import glob
import hashlib
import html
import json
import os
import random
import re
import sqlite3
import statistics
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
SOURCE = os.path.join(HERE, "source", "archive.zip")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "databases", "quotes.db")
SCHEMAS = os.path.join(ROOT, "app", "schemas", "com.example.motivational.qoutes.data.QuoteDatabase")
WORDS = os.path.join(HERE, "wordlists.json")
DAILY_POOL = os.path.join(HERE, "daily_pool.txt")
MISATTRIBUTED = os.path.join(HERE, "misattributed.txt")
AFFIRMATIONS = os.path.join(HERE, "affirmations.txt")

MAX_LENGTH = 600          # longer rows are passages, not quotes
DAILY_MAX_LENGTH = 180
DAILY_MIN_LENGTH = 25
FEED_MAX_LENGTH = 180
FEED_MIN_LENGTH = 28
FEED_PER_AUTHOR = 15      # a few people wrote thousands of these; the most popular ones are enough
SPAM_MIN_QUOTES = 15      # an author needs this many rows before tag stuffing is judged
SPAM_MEDIAN_TAGS = 24
MIN_KEY = 8               # keep in step with QuoteIds.kt

LIBRARY_SIZE = 10_000     # quality over quantity: see choose()
AMBER_MAX_LENGTH = 200
AMBER_PER_AUTHOR = 15
TOPIC_MIN = 120           # a topic below this is filled up first, where there is anything to fill it with

# Green is out of copyright or our own. Amber is short, modern and credited. The rest stays out.
RIGHTS_UNKNOWN, RIGHTS_PUBLIC_DOMAIN, RIGHTS_OWN = 0, 1, 2
FEED_NO, FEED_YES, FEED_REVIEWED = 0, 1, 2


# --- ids: keep in step with QuoteIds.kt -----------------------------------------------------

def key_of(text):
    out = []
    for c in text:
        if "a" <= c <= "z" or "0" <= c <= "9":
            out.append(c)
        elif "A" <= c <= "Z":
            out.append(c.lower())
    return "".join(out)


def id_of(text):
    key = key_of(text)
    source = key if len(key) >= MIN_KEY else text.strip()
    return int.from_bytes(hashlib.sha256(source.encode("utf-8")).digest()[:5], "big")


def code_of(quote_id):
    """The eight characters used in links and in the .txt lists here (QuoteIds.encode)."""
    out = ""
    for _ in range(8):
        out = "0123456789abcdefghjkmnpqrstvwxyz"[quote_id & 31] + out
        quote_id >>= 5
    return out


# --- cleaning -------------------------------------------------------------------------------

JOINED_SENTENCE = re.compile(r"([a-z)][.,;:!?…]+[\"”’']?)([\"“‘]?[A-Z])")
JOINED_WORDS = re.compile(r"\b([a-z]{3,}|[A-Z][a-z]{3,})([A-Z][a-z]+|I(?=[ ']))")
CAMEL_OK = re.compile(r"^(Mc|Mac|De|Di|La|Le|Van|You|Play|Linked|Face|Joy|Hog|Tele|Power|Star|Net|Pay|Door|Grand)[A-Z]")
WRAPPING = [("“", "”"), ("\"", "\""), ("‘", "’"), ("«", "»")]


def fix_joined(match):
    return match.group(0) if CAMEL_OK.match(match.group(0)) else f"{match.group(1)} {match.group(2)}"


def clean_text(text, author, joined):
    text = html.unescape(text)
    text = text.replace(" ", " ").replace("​", "").replace("﻿", "")
    text = re.sub(r"<[^>]{1,20}>", " ", text)
    text = re.sub(r"\s+", " ", text).strip()
    # "― Author" or "- Author" left on the end of the quote itself.
    if author:
        text = re.sub(r"\s*[-–—―~]+\s*" + re.escape(author) + r"\s*\.?\s*$", "", text, flags=re.I)
    for left, right in WRAPPING:
        inner = text[1:-1]
        if len(text) > 2 and text[0] == left and text[-1] == right and left not in inner and right not in inner:
            text = inner.strip()
    # Line breaks were lost when the file was made: "mountains.When I open".
    text = JOINED_SENTENCE.sub(r"\1 \2", text)
    text = JOINED_WORDS.sub(fix_joined, text)
    text = re.sub(r"([a-z]),([a-z])", r"\1, \2", text)
    text = re.sub(r"\b[a-z]{5,}\b", lambda m: joined.get(m.group(0), m.group(0)), text)
    text = re.sub(r"\s+([.,;:!?])(?=\s|$)", r"\1", text)
    text = re.sub(r"\.\s\.\s\.", "...", text)
    text = re.sub(r"\s+", " ", text).strip(" -–—―~")
    return text


def split_author(raw, aliases):
    """'Rainbow Rowell,  Eleanor & Park' -> author and work. The two spaces are the separator."""
    raw = html.unescape(raw).replace(" ", " ")
    author, _, work = raw.partition(",  ")
    author = re.sub(r"\s+", " ", author).strip(" ,-–—")
    work = re.sub(r"\s+", " ", work).strip(" ,")
    author = aliases.get(author, author)
    if author.lower() in {"anonymous", "unknown", "unknown author", "author unknown", "n/a", "me", "myself", "various"}:
        author = ""
    return author, work


def slug(text):
    return re.sub(r"-+", "-", re.sub(r"[^a-z0-9]+", "-", text.lower())).strip("-")


# --- decisions ------------------------------------------------------------------------------

def word_pattern(words):
    return re.compile(r"(?<![a-z])(?:" + "|".join(words) + r")(?![a-z])", re.I)


def read_codes(path):
    with open(path, encoding="utf-8") as f:
        return {line.split()[0] for line in f if line.strip() and not line.startswith("#")}


class Rules:
    def __init__(self):
        with open(WORDS, encoding="utf-8") as f:
            d = json.load(f)
        self.profane = word_pattern(d["profane"])
        self.age_rated = word_pattern(d["age_rated"])
        self.age_rated_title = word_pattern(d["age_rated"] + d["age_rated_titles"])
        self.not_daily = word_pattern(d["not_daily"])
        self.not_feed = word_pattern(d["not_feed"])
        self.english = set(d["english"])
        self.other = set(d["other_languages"])
        self.aliases = d["author_aliases"]
        self.pd_authors = {slug(a) for a in d["public_domain_authors"]}
        self.pd_works = {slug(a): {slug(w) for w in works} for a, works in d["public_domain_works"].items()}
        self.topics = d["topics"]                  # slug -> list of tags
        self.categories = d["category_to_topic"]   # category in the source -> slug
        self.daily_topics = set(d["daily_topics"])
        self.never_daily_topics = set(d["never_daily_topics"])
        self.tag_topics = collections.defaultdict(list)
        self.daily_pool = read_codes(DAILY_POOL)
        self.misattributed = read_codes(MISATTRIBUTED)
        self.joined = {k: v for k, v in d["joined_words"].items()}
        for topic, tags in self.topics.items():
            for tag in tags:
                self.tag_topics[tag].append(topic)

    def is_english(self, text):
        letters = [c for c in text if c.isalpha()]
        if not letters or sum(c < "ɐ" for c in letters) / len(letters) < 0.9:
            return False
        words = re.findall(r"[a-zà-ÿ']+", text.lower())
        english = sum(w in self.english for w in words)
        other = sum(w in self.other for w in words)
        if other > english:
            return False
        return english > 0 or len(words) < 9

    def rights(self, author, work):
        a = slug(author)
        if a in self.pd_authors:
            return RIGHTS_PUBLIC_DOMAIN
        works = self.pd_works.get(a)
        if works and slug(work) in works:
            return RIGHTS_PUBLIC_DOMAIN
        return RIGHTS_UNKNOWN


# Capitals are fine at the start of a sentence and in these words; anything else is somebody's name.
CAPITALS_OK = {"God", "Lord", "Nature", "Life", "Love", "Truth", "Heaven", "Earth", "Universe", "Time", "He", "Him", "His"}
NOT_FEED_START = re.compile(r"(?:And|But|Or|So|Because|Then|Yes|No|Well|Oh|Ah|Look|Listen|Hey|Yeah|Okay|He was|He is|They|It was|This is|That's|That is|These|Those|We were)\b")


def suits_feed(rules, text, author):
    """Good enough to be someone's first quote of the day without a person having read it first:
    one complete, general thought, not a piece of an interview or a story."""
    if not author or not FEED_MIN_LENGTH <= len(text) <= FEED_MAX_LENGTH:
        return False
    if not text[0].isupper() or text[-1] not in ".!" or text.isupper():
        return False
    if re.search(r"[\d\[\](){}/*_\"“”:;?]|\.\.\.|…|--| - |–|—", text):
        return False
    if NOT_FEED_START.match(text) or rules.not_daily.search(text) or rules.not_feed.search(text):
        return False
    for sentence in re.split(r"(?<=[.!])\s+", text):
        if len(sentence.split()) < 3 or not sentence[0].isupper():
            return False
        if any(w[0].isupper() and w.strip(",.!'’") not in CAPITALS_OK for w in sentence.split()[1:]):
            return False
    return True


STORY = re.compile(
    r"\b(?:he|she|they) (?:said|says|asked|replied|whispered|looked|turned|smiled|laughed|had|was|were)\b"
    r"|\bI (?:was|had|felt|looked|turned|said|thought|knew|wanted|could|couldn't|didn't)\b", re.I)


def is_amber(q):
    """Short, whole and not a piece of somebody's story or dialogue."""
    text = q["text"]
    if len(text) > AMBER_MAX_LENGTH or len(text) < 25:
        return False
    if re.search(r"[\"“”]|\.\.\.|…", text) or not text[0].isupper() or text[-1] not in ".!?":
        return False
    return not STORY.search(text)


def choose(quotes):
    """Everything green, everything fit for the home feed, the well-known words that were pinned on the
    wrong person, then the most popular amber ones, with a limit per author and thin topics first. Returns what to ship, still in order of popularity."""
    kept = [q for q in quotes if q["rights"] != RIGHTS_UNKNOWN or q["feed"] or q.get("famous")]
    chosen = {q["id"] for q in kept}
    topics = collections.Counter(t for q in kept for t in q["topics"])
    authors = collections.Counter(q["author"] for q in kept if q["rights"] == RIGHTS_UNKNOWN)
    amber = [q for q in quotes if q["id"] not in chosen and q["topics"] and is_amber(q)]

    def take(q):
        chosen.add(q["id"])
        topics.update(q["topics"])
        authors[q["author"]] += 1

    for thin in (True, False):
        for q in amber:
            if len(chosen) >= LIBRARY_SIZE:
                break
            if q["id"] in chosen or (q["author"] and authors[q["author"]] >= AMBER_PER_AUTHOR):
                continue
            if not thin or any(topics[t] < TOPIC_MIN for t in q["topics"]):
                take(q)
    return [q for q in quotes if q["id"] in chosen]


def affirmations():
    with open(AFFIRMATIONS, encoding="utf-8") as f:
        lines = [line.strip() for line in f if line.strip() and not line.startswith("#")]
    return [dict(id=id_of(t), text=t, author="", work="", topics=["affirmations"], popularity=0.0,
                 rights=RIGHTS_OWN, candidate=False, daily_ok=False, feed=FEED_YES) for t in lines]


def author_is_wrong(author, tags):
    """The source tags quotes that were pinned on the wrong person."""
    me = slug(author)
    for tag in tags:
        if tag in {"misattributed", "misattribution", "misattributions", "wrongly-attributed"}:
            return True
        m = re.match(r"^mis-?attributed-(?:to-)?(.+)$", tag)
        if m and (slug(m.group(1)) in me or me in slug(m.group(1)) or me.split("-")[-1] in m.group(1).split("-")):
            return True
    return False


def build():
    rules = Rules()
    with zipfile.ZipFile(SOURCE) as z:
        rows = json.loads(z.read("quotes.json").decode("utf-8"))

    dropped = collections.Counter()
    samples = collections.defaultdict(list)

    def drop(why, text):
        dropped[why] += 1
        samples[why].append(text[:110])

    # 1. One entry per distinct wording.
    groups = collections.OrderedDict()
    for row in rows:
        groups.setdefault(key_of(row["Quote"]) or row["Quote"].strip(), []).append(row)
    dropped["repeat of another row"] = len(rows) - len(groups)

    # 2. Authors who stuff tags.
    tag_counts = collections.defaultdict(list)
    for group in groups.values():
        author, _ = split_author(group[0]["Author"], rules.aliases)
        tag_counts[author].append(len({t.strip().lower() for r in group for t in r["Tags"]}))
    spam = {a for a, n in tag_counts.items()
            if a and len(n) >= SPAM_MIN_QUOTES and statistics.median(n) >= SPAM_MEDIAN_TAGS}
    author_totals = {a: len(n) for a, n in tag_counts.items()}

    quotes, seen = [], {}
    for key, group in groups.items():
        group.sort(key=lambda r: -r["Popularity"])
        raw = group[0]["Quote"]
        tags = {t.strip().lower() for r in group for t in r["Tags"] if t.strip()}

        names = [split_author(r["Author"], rules.aliases) for r in group]
        author, work = max(names, key=lambda n: (author_totals.get(n[0], 0), len(n[1])))
        text = clean_text(raw, author, rules.joined)

        if author in spam:
            drop("spam-tagged author", f"{author}: {text}")
            continue
        if len(key_of(raw)) < MIN_KEY or len(text) < 12:
            drop("too short, or not in Latin script", text)
            continue
        if len(text) > MAX_LENGTH:
            drop("longer than %d characters" % MAX_LENGTH, text)
            continue
        if re.search(r"https?:|www\.|\.com\b|#\w", text):
            drop("link or hashtag", text)
            continue
        if "''" in text or text.count("\"") % 2 and text.count("\"") > 2:
            drop("broken dialogue", text)
            continue
        if not rules.is_english(text):
            drop("not English", text)
            continue
        if rules.profane.search(text):
            drop("profanity", text)
            continue
        if rules.age_rated.search(text):
            drop("would need an older age rating", text)
            continue

        code = code_of(id_of(raw))
        wrong = author_is_wrong(author, tags) or code in rules.misattributed
        if wrong:
            author = work = ""

        topics = collections.Counter()
        for r in group:
            t = rules.categories.get(r["Category"].strip().lower())
            if t:
                topics[t] += 2
        for tag in tags:
            for t in rules.tag_topics.get(tag, ()):
                topics[t] += 1
        ordered = [t for t, _ in sorted(topics.items(), key=lambda kv: (-kv[1], kv[0]))][:6]

        rights = rules.rights(author, work)
        if rules.age_rated_title.search(work):
            work = ""  # the words stay, the book's title is not shown
        unsourced = wrong or "attributed-no-source" in tags
        candidate = (
            rights == RIGHTS_PUBLIC_DOMAIN
            and not unsourced
            and DAILY_MIN_LENGTH <= len(text) <= DAILY_MAX_LENGTH
            and not rules.not_daily.search(text)
            and any(t in rules.daily_topics for t in ordered)
            and not any(t in rules.never_daily_topics for t in ordered)
            and text[0].isupper()
            and text[-1] in ".!?”’'\""
            and text.count("?") == 0
            and "..." not in text and "…" not in text
            and not re.search(r"[\"“”]", text)
        )

        quote_id = id_of(raw)
        if quote_id in seen:
            sys.exit(f"id collision: {raw!r} / {seen[quote_id]!r}")
        seen[quote_id] = raw
        quotes.append(dict(id=quote_id, text=text, author=author, work=work, topics=ordered,
                           popularity=float(group[0]["Popularity"]), rights=rights,
                           candidate=candidate, daily_ok=candidate and code in rules.daily_pool,
                           famous=code in rules.misattributed,
                           feed=FEED_YES if not unsourced and suits_feed(rules, text, author) else FEED_NO))

    for own in affirmations():
        if own["id"] in seen:
            sys.exit(f"affirmation is already a quote: {own['text']!r}")
        seen[own["id"]] = own["text"]
        quotes.append(own)

    # 3. Order by popularity, then give the daily pool a fixed shuffle with authors spread out.
    quotes.sort(key=lambda q: (-q["popularity"], q["id"]))
    pool = [q for q in quotes if q["daily_ok"]]
    random.Random(2026).shuffle(pool)
    spread, recent = [], collections.deque(maxlen=7)
    while pool:
        pick = next((q for q in pool if q["author"] not in recent), pool[0])
        pool.remove(pick)
        recent.append(pick["author"])
        spread.append(pick)
    per_author = collections.Counter()
    for q in quotes:  # most popular first
        if q["rights"] == RIGHTS_OWN:
            continue
        per_author[q["author"]] += q["feed"]
        if per_author[q["author"]] > FEED_PER_AUTHOR:
            q["feed"] = FEED_NO
    for position, q in enumerate(spread, 1):
        q["daily"] = position
        q["feed"] = FEED_REVIEWED

    shipped = choose(quotes)
    dropped["neither green nor good enough amber"] = len(quotes) - len(shipped)
    return shipped, dropped, samples, spam, len(rows)


def write(quotes):
    newest = max(glob.glob(os.path.join(SCHEMAS, "*.json")),
                 key=lambda p: int(os.path.splitext(os.path.basename(p))[0]))
    with open(newest, encoding="utf-8") as f:
        schema = json.load(f)["database"]

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    if os.path.exists(OUT):
        os.remove(OUT)
    db = sqlite3.connect(OUT)
    db.execute("PRAGMA page_size=4096")
    db.execute("PRAGMA journal_mode=DELETE")
    for entity in schema["entities"]:
        name = entity["tableName"]
        db.execute(entity["createSql"].replace("${TABLE_NAME}", name))
        for index in entity.get("indices", []):
            db.execute(index["createSql"].replace("${TABLE_NAME}", name))
    for sql in schema["setupQueries"]:
        db.execute(sql)
    db.executemany(
        "INSERT INTO quotes(num,id,text,author,work,topics,popularity,daily,rights,feed) VALUES(?,?,?,?,?,?,?,?,?,?)",
        [(n, q["id"], q["text"], q["author"], q["work"], " ".join(q["topics"]),
          round(q["popularity"], 7), q.get("daily", 0), q["rights"], q["feed"]) for n, q in enumerate(quotes, 1)])
    db.execute("INSERT INTO quotes_fts(quotes_fts) VALUES('rebuild')")
    db.execute("INSERT INTO quotes_fts(quotes_fts) VALUES('optimize')")
    db.execute(f"PRAGMA user_version={schema['version']}")
    db.commit()
    db.execute("VACUUM")
    db.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--report", action="store_true")
    parser.add_argument("--candidates", action="store_true",
                        help="list quotes that pass the rules but are not in daily_pool.txt")
    args = parser.parse_args()
    quotes, dropped, samples, spam, total = build()
    write(quotes)

    topics = collections.Counter(t for q in quotes for t in q["topics"])
    daily = [q for q in quotes if q.get("daily")]
    print(f"{total} rows in, {len(quotes)} quotes out, {os.path.getsize(OUT) / 1e6:.1f} MB")
    print(f"daily pool {len(daily)}, public domain {sum(q['rights'] == 1 for q in quotes)}, "
          f"our own {sum(q['rights'] == 2 for q in quotes)}, "
          f"no author {sum(not q['author'] for q in quotes)}, no topic {sum(not q['topics'] for q in quotes)}")
    for why, n in dropped.most_common():
        print(f"  dropped {n:6}  {why}")
    print("  topics  " + ", ".join(f"{t} {n}" for t, n in topics.most_common()))
    feed = collections.Counter(t for q in quotes if q["feed"] for t in q["topics"])
    print(f"home feed {sum(q['feed'] > 0 for q in quotes)}: " + ", ".join(f"{t} {n}" for t, n in feed.most_common()))
    if args.candidates:
        for q in sorted(quotes, key=lambda q: (q["author"], q["text"])):
            if q["candidate"] and not q.get("daily"):
                print(f"{code_of(q['id'])} {q['text']} [{q['author']}]")
        return
    if args.report:
        print("\nspam-tagged authors:", ", ".join(sorted(spam)))
        rng = random.Random(1)
        for why, rows in samples.items():
            print(f"\n== {why}")
            for s in rng.sample(rows, min(12, len(rows))):
                print("   ", s)
        print("\n== home feed sample, not reviewed by a person")
        for q in rng.sample([q for q in quotes if q["feed"] == FEED_YES], 150):
            print(f"    {q['text']}  [{q['author']}] {q['topics'][:3]}")
        print("\n== daily pool sample")
        for q in rng.sample(daily, min(120, len(daily))):
            print(f"    {q['text']}  [{q['author']}] {q['topics'][:3]}")


if __name__ == "__main__":
    main()
