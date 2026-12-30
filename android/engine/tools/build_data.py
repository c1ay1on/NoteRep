#!/usr/bin/env python3
"""Builds the compact data files bundled in engine/src/main/resources/noterep/.

Needs:  pip install wordfreq==3.1.1
        SCOWL lists (Debian/Ubuntu: apt install wamerican-large wbritish-large)
        sources downloaded by tools/fetch_sources.sh

Usage:  python3 -I build_data.py --sources DIR --out ../src/main/resources/noterep
"""
import argparse, collections, glob, itertools, os, re, struct
from wordfreq import top_n_list, zipf_frequency

VOCAB_SIZE = 60_000
MIN_BIGRAM = 2
TWO_LETTER = set("am an as at be by do go he hi if in is it me my no of oh ok on or so to up us we ah eh ha ma pa ox yo".split())
CONTRACTION_S = {"it's", "he's", "she's", "let's", "that's", "what's", "there's", "here's", "who's", "where's", "how's"}
WORD_RE = re.compile(r"[a-z]+(?:'[a-z]+)?")


def read_scowl(paths):
    lower, proper = set(), {}
    for p in paths:
        with open(p, encoding="latin-1") as f:
            for line in f:
                w = line.strip()
                if not w or not all(c.isascii() and (c.isalpha() or c == "'") for c in w):
                    continue
                if w.islower():
                    lower.add(w)
                elif w[0].isupper() and w[1:].islower():
                    proper[w.lower()] = w
                elif w.startswith("I'"):
                    lower.add(w.lower())
    return lower, proper


def sentences(path):
    raw = open(path, "rb").read()
    try:
        text = raw.decode("utf-8")
    except UnicodeDecodeError:
        text = raw.decode("latin-1")
    text = text.replace("\r", "")
    start = re.search(r"\*\*\* ?START OF.*?\*\*\*", text, re.S)
    if start:
        text = text[start.end():]
    end = re.search(r"\*\*\* ?END OF|End of (the )?Project Gutenberg", text)
    if end:
        text = text[:end.start()]
    text = text.replace("’", "'").replace("‘", "'")
    text = re.sub(r"\n\s*\n", " . ", text).replace("\n", " ")
    text = re.sub(r"\b(Mr|Mrs|Dr|St)\.", r"\1", text)
    for part in re.split(r"[.!?;:\"“”()\[\]]+|--|—", text):
        words = [w.strip("'") for w in WORD_RE.findall(part.lower())]
        if words:
            yield words


def templates(path):
    """Expands tools/child_templates.txt into (words, count) pairs."""
    slots = {}
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("slot "):
            _, name, *values = line.split()
            slots["{" + name + "}"] = values
            continue
        count, phrase = line.split("\t")
        choices = [slots.get(w, [w]) for w in phrase.split()]
        for words in itertools.product(*choices):
            yield list(words), int(count)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--sources", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--scowl", nargs="*", default=["/usr/share/dict/american-english-large",
                                                   "/usr/share/dict/british-english-large"])
    a = ap.parse_args()
    here = os.path.dirname(os.path.abspath(__file__))

    lower, proper = read_scowl(a.scowl)
    corpus = [s for p in sorted(glob.glob(os.path.join(a.sources, "books", "*.txt"))) for s in sentences(p)]
    story_counts = collections.Counter(w for s in corpus for w in s)

    kids = set()
    for line in open(os.path.join(here, "kids_words.txt"), encoding="utf-8"):
        if not line.startswith("#"):
            kids.update(line.split())
    extra = set()
    for line in open(os.path.join(here, "extra_words.txt"), encoding="utf-8"):
        if not line.startswith("#"):
            extra.update(line.split())
    offensive = {l.strip().lower() for l in open(os.path.join(a.sources, "offensive_en.txt"), encoding="utf-8")}

    def admit(w):
        """Returns flags for a word, or None if it is not treated as a real word."""
        if w in extra:
            return ""
        if not WORD_RE.fullmatch(w) or len(w) > 20:
            return None
        if len(w) == 1 and w not in ("a", "i"):
            return None
        if len(w) == 2 and w not in TWO_LETTER:
            return None
        if w.endswith("'s") and w not in CONTRACTION_S:
            return None
        if w in lower:
            return ""
        if w in proper and zipf_frequency(w, "en") >= 3.5:
            return "P"
        return None

    vocab = {}
    for w in sorted(kids) + sorted(extra) + top_n_list("en", 250_000):
        if w in vocab:
            continue
        flags = admit(w)
        if flags is None:
            continue
        vocab[w] = flags
        if len(vocab) >= VOCAB_SIZE:
            break

    story_top = {w for w, _ in story_counts.most_common(3000)}
    rows = []
    for w, flags in vocab.items():
        z = zipf_frequency(w, "en") or 2.0
        if w in extra:
            z = max(z, 3.5)
        if w in kids or w in extra:  # K: common for a child, so protected from "correction"
            flags += "K"
        elif w in story_top:
            flags += "S"
        if w in offensive:
            flags += "B"
        rows.append((w, int(round(z * 100)), flags))
    rows.sort(key=lambda r: (-r[1], r[0]))
    rows = [("<s>", 0, ""), ("</s>", 0, "")] + rows

    os.makedirs(a.out, exist_ok=True)
    with open(os.path.join(a.out, "words.tsv"), "w", encoding="ascii", newline="\n") as f:
        for w, z, flags in rows:
            f.write(f"{w}\t{z}\t{flags}\n")

    ids = {w: i for i, (w, _, _) in enumerate(rows)}
    pairs = collections.defaultdict(collections.Counter)
    for s in corpus:
        chain = ["<s>"] + s + ["</s>"]
        for p, w in zip(chain, chain[1:]):
            if p in ids and w in ids:
                pairs[ids[p]][ids[w]] += 1

    triples = collections.defaultdict(collections.Counter)
    for s in corpus:
        chain = ["<s>"] + s + ["</s>"]
        for x, y, w in zip(chain, chain[1:], chain[2:]):
            if x in ids and y in ids and w in ids:
                triples[(ids[x], ids[y])][ids[w]] += 1

    # Phrases are counted inside the sentence only: they say nothing about how sentences start or end.
    for words, count in templates(os.path.join(here, "child_templates.txt")):
        for p, w in zip(words, words[1:]):
            if p in ids and w in ids:
                pairs[ids[p]][ids[w]] += count
        for x, y, w in zip(words, words[1:], words[2:]):
            if x in ids and y in ids and w in ids:
                triples[(ids[x], ids[y])][ids[w]] += count

    kept = 0
    with open(os.path.join(a.out, "bigrams.bin"), "wb") as f:
        entries = []
        for p in sorted(pairs):
            keep = sorted((w, min(c, 65535)) for w, c in pairs[p].items() if c >= MIN_BIGRAM)
            if keep:
                entries.append((p, sum(pairs[p].values()), keep))
        f.write(struct.pack(">ii", 0x4E524247, len(entries)))
        for p, total, keep in entries:
            f.write(struct.pack(">iii", p, total, len(keep)))
            for w, c in keep:
                f.write(struct.pack(">iH", w, c))
            kept += len(keep)

    kept3 = 0
    with open(os.path.join(a.out, "trigrams.bin"), "wb") as f:
        entries = []
        for key in sorted(triples):
            keep = sorted((w, min(c, 65535)) for w, c in triples[key].items() if c >= MIN_BIGRAM)
            if keep:
                entries.append((key, sum(triples[key].values()), keep))
        f.write(struct.pack(">ii", 0x4E525447, len(entries)))
        for (x, y), total, keep in entries:
            f.write(struct.pack(">iiii", x, y, total, len(keep)))
            for w, c in keep:
                f.write(struct.pack(">iH", w, c))
            kept3 += len(keep)

    print(f"trigrams={kept3}")
    print(f"words={len(rows) - 2} sentences={len(corpus)} tokens={sum(map(len, corpus))} bigrams={kept}")


if __name__ == "__main__":
    main()
