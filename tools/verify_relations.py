"""Compare the Android matcher's SQL with raw CMUdict phones and packaged Kaikki cards.

Run :app:testDebugUnitTest --rerun-tasks first, then python -B tools/verify_relations.py.
The first check downloads only the pinned CMUdict text into the ignored build folder.
"""
import collections
import contextlib
import gzip
import hashlib
import json
import random
import re
import shutil
import sqlite3
import tempfile
import urllib.request
import zipfile
from card_blocks import card
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / "build/qa"
PLANS = ROOT / "app/build/qa/plans"
APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
CMU_HASH = "81917843c7f44ce2b094ac63873c2c7a4cf802040792c455ba3ca406891c3d22"
WORD = re.compile("[a-z]{1,256}")
VOWELS = set("AA AE AH AO AW AY EH ER EY IH IY OW OY UH UW".split())


def load_source(revision):
    path = WORK / "cmudict.dict"
    if not path.exists():
        url = "https://raw.githubusercontent.com/cmusphinx/cmudict/" + revision + "/cmudict.dict"
        with urllib.request.urlopen(url, timeout=40) as response:
            path.write_bytes(response.read())
    assert hashlib.sha256(path.read_bytes()).hexdigest() == CMU_HASH
    entries = collections.defaultdict(set)
    for line in path.read_text(encoding="utf8").splitlines():
        fields = line.partition("#")[0].split()
        if len(fields) < 2:
            continue
        name = fields[0].partition("(")[0].lower()
        if not WORD.fullmatch(name):
            continue
        phones = tuple(re.sub("[012]$", "", p) for p in fields[1:])
        consonants = tuple(p for p in phones if p not in VOWELS)
        vowel_indices = [i for i, p in enumerate(phones) if p in VOWELS]
        stressed = [i for i in vowel_indices if fields[i+1][-1] in "12"]
        tail = phones[(stressed or vowel_indices)[-1]:] if vowel_indices else ()
        entries[name].add((phones, tail, consonants))
    return entries


def check(db, entries):
    rng = random.Random(154109)
    plans = {p.stem: p.read_text(encoding="utf8") for p in PLANS.glob("*.sql")}
    assert len(plans) == 7, "Run :app:testDebugUnitTest --rerun-tasks first"
    words = {w: tier for w, tier in db.execute("SELECT word,pop*3+tier FROM words")}
    checks = collections.Counter()

    def compare(mode, source, expected):
        args = (source,) if mode == "DICTIONARY" else (source, source)
        actual = [w for w, in db.execute(plans[mode], args)]
        expected = sorted({w for w in expected if w in words and (w != source or mode == "DICTIONARY")},
                          key=lambda w: (words[w], w))
        if actual != expected:
            raise AssertionError((mode, source, "expected", expected[:16], "actual", actual[:16]))
        checks[mode] += 1
        return actual

    pool = sorted(entries.keys() & words.keys())
    probes = {"rat", "arty", "ratty", "rut", "write", "right", "wrote", "cat", "bat", "hat",
              "flower", "flour", "lead", "read", "wind", "sea", "see", "a", "eye", "xyzxyzxyz"}
    for mode, index in [("CONSONANT", 2), ("RHYME", 1), ("HOMOPHONE", 0)]:
        groups = collections.defaultdict(list)
        for word, variants in entries.items():
            for entry in variants:
                if entry[index]:
                    groups[entry[index]].append((word, entry[0]))
        for word in sorted(probes | set(rng.sample(pool, 2000))):
            matches = (other for entry in entries.get(word, ()) for other, code in groups.get(entry[index], ())
                       if mode != "RHYME" or code != entry[0])
            rows = compare(mode, word, matches)
            if word == "rat":
                print(mode, word, len(rows), "arty present:", "arty" in rows, "sample:", rows[:15])
        del groups

    # Enumerate substitutions of exactly one phone, independent of SQL's difference count.
    phones = collections.defaultdict(set)
    for word, variants in entries.items():
        for code, _, _ in variants:
            phones[code].add(word)
    alphabet = {p for code in phones for p in code}
    for word in sorted(probes | set(rng.sample(pool, 160))):
        targets = set()
        for code, _, _ in entries.get(word, ()):
            for i, p in enumerate(code):
                for replacement in alphabet - {p}:
                    targets.update(phones.get(code[:i]+(replacement,)+code[i+1:], ()))
        compare("SOUND", word, targets)
    del phones
    for word in sorted(probes | set(rng.sample(sorted(words), 2000))):
        compare("DICTIONARY", word, [word])

    # Build independent bidirectional word sets from card data, without reading the links table.
    relations = [collections.defaultdict(set) for _ in range(2)]
    for word, blob in db.execute("SELECT word,data FROM details JOIN words USING(id) ORDER BY id"):
        for entry in card(db, blob):
            for i, field in enumerate(("synonyms", "antonyms")):
                for value in (w for sense in entry["senses"] for w in sense.get(field, ())):
                    other = value.lower()
                    if WORD.fullmatch(other):
                        relations[i][word].add(other)
                        relations[i][other].add(word)
    for i, mode in enumerate(("SYNONYM", "ANTONYM")):
        links = relations[i]
        cases = rng.sample(sorted(links), min(2000, len(links)))
        for word in sorted(probes | set(cases)):
            compare(mode, word, links.get(word, ()))
    print(dict(checks), "total comparisons:", sum(checks.values()))


if __name__ == "__main__":
    WORK.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=WORK) as scratch, zipfile.ZipFile(APK) as apk:
        meta = json.loads(apk.read("assets/lexicon.meta"))
        database = Path(scratch) / "test.db"
        with database.open("wb") as output:
            for part in range(meta["chunks"]):
                with apk.open("assets/lexicon.%03d.ldat" % part) as stream, gzip.GzipFile(fileobj=stream) as raw:
                    shutil.copyfileobj(raw, output)
        with contextlib.closing(sqlite3.connect(database.as_uri()+"?mode=ro", uri=True)) as db:
            check(db, load_source(meta["cmudict"]))
