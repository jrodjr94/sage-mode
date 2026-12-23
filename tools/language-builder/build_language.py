"""
Sage Mode language builder.

Builds two small files that let Sage Aldric understand words he has no pattern for:

  src/main/resources/com/sagemode/language.bin.gz   word vectors: a list of numbers per word that
                                                    captures its meaning ("creature" is close to "monster")
  src/main/resources/com/sagemode/synonyms.json.gz  synonyms per word ("obtain" -> "get", "acquire", ...)

Sources (downloaded once, then cached in tools/language-builder/.cache):
  - GloVe word vectors, 50 dimensions, trained on Wikipedia + Gigaword (Stanford NLP).
    Licence: Public Domain Dedication and License (PDDL).
  - Open English WordNet 2024 (based on Princeton WordNet). Licence: CC BY 4.0.

Run from the repository root (needs only Python 3, no extra packages):

    py tools/language-builder/build_language.py
"""

import argparse
import gzip
import json
import math
import re
import struct
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CACHE = Path(__file__).resolve().parent / ".cache"
OUT_DIR = ROOT / "src" / "main" / "resources" / "com" / "sagemode"

GLOVE_URL = "https://github.com/RaRe-Technologies/gensim-data/releases/download/glove-wiki-gigaword-50/glove-wiki-gigaword-50.gz"
WORDNET_URL = "https://github.com/globalwordnet/english-wordnet/releases/download/2024-edition/english-wordnet-2024.xml.gz"
USER_AGENT = "SageModeLanguageBuilder/0.1 (RuneLite plugin; https://github.com/jrodjr94/sage-mode)"

VOCAB_SIZE = 40000        # most common words to keep (GloVe lists words from most to least common)
MAX_SYNONYMS = 6          # synonyms kept per word
MIN_SYNONYM_SIMILARITY = 0.35  # drop WordNet senses that the vectors say are unrelated

WORD = re.compile(r"^[a-z][a-z']*$")


def download(url, name):
    CACHE.mkdir(exist_ok=True)
    path = CACHE / name
    if path.exists() and path.stat().st_size > 0:
        print(f"Using cached {name}")
        return path
    print(f"Downloading {name} ...")
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=120) as response, open(path, "wb") as out:
        total = int(response.headers.get("Content-Length") or 0)
        done = 0
        while True:
            chunk = response.read(1 << 20)
            if not chunk:
                break
            out.write(chunk)
            done += len(chunk)
            if total:
                print(f"  {done // 1_000_000} / {total // 1_000_000} MB", end="\r")
    print()
    return path


# ---------------------------------------------------------------- Word vectors

def load_vectors(path, vocab_size):
    """Reads GloVe (word2vec text format, gzipped) and keeps the most common plain words."""
    words, vectors = [], []
    with gzip.open(path, "rt", encoding="utf-8", errors="ignore") as f:
        header = f.readline().split()
        dims = int(header[1]) if len(header) == 2 else None
        for line in f:
            parts = line.rstrip().split(" ")
            word = parts[0]
            if not WORD.match(word):
                continue
            values = [float(x) for x in parts[1:]]
            if dims and len(values) != dims:
                continue
            norm = math.sqrt(sum(v * v for v in values)) or 1.0
            words.append(word)
            vectors.append([v / norm for v in values])  # unit length, so a dot product is the similarity
            if len(words) >= vocab_size:
                break
    return words, vectors


def write_vectors(words, vectors, path):
    """Compact binary: 'SGLV', count, dims, then per word: length byte, UTF-8 word, one signed byte per dimension."""
    dims = len(vectors[0])
    with gzip.open(path, "wb") as out:
        out.write(b"SGLV")
        out.write(struct.pack(">ii", len(words), dims))
        for word, vec in zip(words, vectors):
            encoded = word.encode("utf-8")[:255]
            out.write(struct.pack(">B", len(encoded)))
            out.write(encoded)
            out.write(bytes((max(-127, min(127, round(v * 127))) & 0xFF) for v in vec))


# ---------------------------------------------------------------- WordNet synonyms

def load_wordnet_synsets(path):
    """Returns a list of synsets (each a list of single-word lemmas) from Open English WordNet's XML."""
    import xml.etree.ElementTree as ET
    groups = {}
    with gzip.open(path, "rb") as f:
        for _, el in ET.iterparse(f, events=("end",)):  # ElementTree never fetches the DTD
            if el.tag == "LexicalEntry":
                lemma = el.find("Lemma")
                word = lemma.get("writtenForm", "").lower() if lemma is not None else ""
                if " " not in word and "_" not in word and WORD.match(word):
                    for sense in el.findall("Sense"):
                        groups.setdefault(sense.get("synset"), []).append(word)
                el.clear()
            elif el.tag == "Synset":
                el.clear()
    return [sorted(set(words)) for words in groups.values() if len(set(words)) > 1]


def build_synonyms(words, vectors, synsets):
    index = {w: i for i, w in enumerate(words)}
    candidates = {}
    for lemmas in synsets:
        known = [l for l in lemmas if l in index]
        for a in known:
            for b in known:
                if a != b:
                    candidates.setdefault(a, set()).add(b)

    synonyms = {}
    for word, others in candidates.items():
        va = vectors[index[word]]
        scored = []
        for other in others:
            vb = vectors[index[other]]
            similarity = sum(x * y for x, y in zip(va, vb))
            if similarity >= MIN_SYNONYM_SIMILARITY:
                scored.append((similarity, other))
        scored.sort(reverse=True)
        if scored:
            synonyms[word] = [w for _, w in scored[:MAX_SYNONYMS]]
    return synonyms


def main():
    parser = argparse.ArgumentParser(description="Build Sage Mode's word vectors and synonyms.")
    parser.add_argument("--vocab", type=int, default=VOCAB_SIZE, help="How many common words to keep")
    parser.add_argument("--glove", help="Use a local GloVe .gz file instead of downloading")
    parser.add_argument("--wordnet", help="Use a local Open English WordNet .xml.gz instead of downloading")
    parser.add_argument("--no-wordnet", action="store_true", help="Skip synonyms (vectors only)")
    parser.add_argument("--out", help="Write the files to this folder instead of the plugin's resources")
    args = parser.parse_args()
    out_dir = Path(args.out) if args.out else OUT_DIR

    glove = Path(args.glove) if args.glove else download(GLOVE_URL, "glove-wiki-gigaword-50.gz")
    print("Reading word vectors...")
    words, vectors = load_vectors(glove, args.vocab)
    print(f"  kept {len(words)} words, {len(vectors[0])} numbers each")

    out_dir.mkdir(parents=True, exist_ok=True)
    vectors_out = out_dir / "language.bin.gz"
    write_vectors(words, vectors, vectors_out)
    print(f"Wrote {vectors_out} ({vectors_out.stat().st_size / 1_000_000:.1f} MB)")

    if args.no_wordnet:
        return
    wordnet = Path(args.wordnet) if args.wordnet else download(WORDNET_URL, "english-wordnet-2024.xml.gz")
    print("Reading WordNet...")
    synsets = load_wordnet_synsets(wordnet)
    print(f"  {len(synsets)} groups of synonyms")
    synonyms = build_synonyms(words, vectors, synsets)
    synonyms_out = out_dir / "synonyms.json.gz"
    with gzip.open(synonyms_out, "wt", encoding="utf-8") as out:
        json.dump({
            "meta": {"source": "Open English WordNet 2024, filtered with GloVe (Stanford NLP)",
                     "license": "Open English WordNet: CC BY 4.0; GloVe: PDDL"},
            "synonyms": synonyms,
        }, out, separators=(",", ":"))
    print(f"Wrote {synonyms_out} ({synonyms_out.stat().st_size / 1_000_000:.1f} MB, {len(synonyms)} words)")


if __name__ == "__main__":
    main()
