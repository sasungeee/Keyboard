"""Generate offline keyboard dictionaries from the wordfreq 3.1.1 data wheel."""
import argparse
import gzip
import hashlib
from pathlib import Path
import re
from zipfile import ZipFile

import msgpack

ROOT = Path(__file__).resolve().parents[1]
WHEEL_SHA256 = "4b1c6ecffc6198be3396d5cf871c4423ca71c907c231348d352dd54d62b97473"
ALPHABETS = {"en": "a-z", "ru": "а-яё", "uk": "а-щьюяіїєґ"}
LIMITS = {"en": 300_000, "ru": 500_000, "uk": 500_000}
HUNSPELL_SHA256 = "bf1e25cccec616b3fd64d3509184f654c55b789931c5166c9677ca6de42b491d"


def generate(wheel, hunspell, lang, alphabet):
    limit = LIMITS[lang]
    pattern = re.compile(f"[{alphabet}]+(?:'[{alphabet}]+)*")
    with wheel.open(f"wordfreq/data/large_{lang}.msgpack.gz") as source:
        with gzip.GzipFile(fileobj=source) as data:
            header, *bands = msgpack.unpack(data, raw=False)
    if header != {"format": "cB", "version": 1}:
        raise ValueError("Unexpected wordfreq data format")

    words = {}
    for band in bands:
        for token in band:
            word = token.replace("’", "'").replace("ʼ", "'")
            if len(word) <= 24 and pattern.fullmatch(word):
                words[word] = None
        if len(words) >= limit:
            break

    # Retain the conversational vocabulary, including infrequent alternate spellings.
    seed = (ROOT / "tools" / f"{lang}.txt").read_text(encoding="utf-8").split()
    ranked = list(words)
    merged = dict.fromkeys(ranked[:4000] + seed + ranked[4000:])
    if lang == "uk":
        # Prefer common corpus forms, then supplement across the whole alphabet.
        entries = hunspell.read("uk_UA.dic").decode("utf-8").splitlines()[1:]
        extra = {line.partition("/")[0].replace("’", "'") for line in entries}
        extra = {w for w in extra if len(w) <= 24 and pattern.fullmatch(w) and w not in merged}
        merged.update(dict.fromkeys(sorted(extra, key=lambda w: (len(w), w))))
    if len(merged) < limit:
        raise ValueError(f"Only {len(merged)} unique entries for {lang}")
    destination = ROOT / "assets" / f"{lang}.txt"
    destination.write_text("\n".join(list(merged)[:limit]) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("wheel", type=Path)
    parser.add_argument("hunspell", type=Path)
    args = parser.parse_args()
    wheel_path = args.wheel
    if hashlib.sha256(args.hunspell.read_bytes()).hexdigest() != HUNSPELL_SHA256:
        parser.error("Expected hunspell-uk_UA_6.8.0.zip")
    if hashlib.sha256(wheel_path.read_bytes()).hexdigest() != WHEEL_SHA256:
        parser.error("Expected the wordfreq 3.1.1 wheel from PyPI")
    with ZipFile(wheel_path) as wheel, ZipFile(args.hunspell) as hunspell:
        for lang, alphabet in ALPHABETS.items():
            generate(wheel, hunspell, lang, alphabet)
