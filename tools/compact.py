"""Compress neighbouring dictionary entries together. Run after the schema 2 build.
Build dependencies: python -m pip install --target build/qa/freqtools wordfreq==3.1.1 msgpack --no-deps
"""
import gzip
from sentences import usable
import hashlib
import json
import re
import sqlite3
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / "build/lexicon"
ASSETS = ROOT / "app/src/main/assets"
TOOLS = ROOT / "build/qa/freqtools"


def popularity():
    sys.path.insert(0, str(TOOLS))
    import msgpack
    data = (TOOLS / "wordfreq/data/large_en.msgpack.gz").read_bytes()
    buckets = msgpack.unpackb(gzip.decompress(data), raw=False)
    assert buckets[0]["format"] == "cB"
    ranks = {}
    for i, bucket in enumerate(buckets[1:]):
        for word in bucket:
            if re.fullmatch('[a-z]+', word):
                ranks[word] = i
        if len(ranks) >= 150000:
            break
    assert ranks["the"] < ranks["earth"]
    info = next(TOOLS.glob("wordfreq-3.1.1.dist-info/METADATA")).read_text(encoding="utf8")
    note = ("Word frequencies adapted from wordfreq 3.1.1 by Robyn Speer and contributors.\n"
            "https://github.com/rspeer/wordfreq\nEnglish frequency bands filtered to Letterly vocabulary. "
            "Distributed under CC BY-SA 4.0. https://creativecommons.org/licenses/by-sa/4.0/\n\n")
    (ASSETS / "Frequency.txt").write_text(note + info[info.index("## License"):], encoding="utf8")
    return ranks, hashlib.sha256(data).hexdigest()


def usage(db, info):
    """Only verbatim context here. Never attach unrelated corpus text to a sense."""
    import bz2
    import urllib.request
    single, phrases = set(), {}
    for word, in db.execute("SELECT word FROM main.words UNION ALL SELECT word FROM original.extra"):
        if " " in word:
            phrases.setdefault(word.split(" ", 1)[0], set()).add(word)
        else:
            single.add(word)
    db.execute("""CREATE TABLE usage(word TEXT PRIMARY KEY, example TEXT NOT NULL,
        source_id INTEGER NOT NULL, credit TEXT NOT NULL, kind TEXT NOT NULL) WITHOUT ROWID""")
    token = re.compile(r"[\w]+(?:[-'’][\w]+)*")
    examples = {}

    def offer(text, source_id, credit, kind, penalty):
        if not 20 <= len(text) <= 165 or text[-1] not in ".?!" or not usable(text):
            return
        tokens = token.findall(text)
        if not 6 <= len(tokens) <= 27 or not text[0].isupper():
            return
        if any(x in text for x in ('"', '(', ')', '|', '  ', ':', '“', '”')):
            return
        score = penalty + abs(len(text)-60) + (25 if "Tom" in tokens or "Mary" in tokens else 0)
        def keep(word):
            if word not in examples or score < examples[word][0]:
                examples[word] = (score, text, source_id, credit, kind)
        for i, word in enumerate(tokens):
            if word in single and not (i == 0 and word.lower() in single):
                keep(word)
            if word in phrases:
                for n in range(2, min(len(tokens)-i, 8)+1):
                    phrase = " ".join(tokens[i:i+n])
                    if phrase in phrases[word] and re.search(r"(?<![\w\u2019'-])"+re.escape(phrase)+r"(?![\w\u2019'-])",text):
                        keep(phrase)

    import tarfile
    tags = WORK / "tags.tar.bz2"
    info["tagSource"] = "https://downloads.tatoeba.org/exports/tags.tar.bz2"
    if not tags.exists():
        urllib.request.urlretrieve(info["tagSource"], tags)
    info["tagHash"] = hashlib.sha256(tags.read_bytes()).hexdigest()
    flagged = set()
    with tarfile.open(tags, "r:bz2") as archive:
        for row in archive.extractfile("tags.csv"):
            number, _, tag = row.partition(b"\t")
            if re.search(rb"^@|vulgar|offensive|unnatural|incorrect|ungrammatical|needs checking|profanity|typo|incomplete sentence", tag.lower()):
                flagged.add(number)
    base = "https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences_"
    for suffix, name, kind, key in [
        ("CC0", "english-cc0", "cc0", "example"),
        ("detailed", "eng-detailed", "by", "attributed")
    ]:
        url = base + suffix + ".tsv.bz2"
        path = WORK / (name+".tsv.bz2")
        if not path.exists():
            urllib.request.urlretrieve(url, path)
        info[key+"Source"] = url
        info[key+"Hash"] = hashlib.sha256(path.read_bytes()).hexdigest()
        with bz2.open(path, "rt", encoding="utf8") as lines:
            for row in lines:
                number, language, text, *fields = row.rstrip("\r\n").split("\t")
                author = fields[0] if kind == "by" else ""
                if language != "eng" or number.encode() in flagged or (kind == "by" and author in ("", r"\N", "unknown")):
                    continue
                offer(text, int(number), author, kind, 0 if kind == "cc0" else 12)
        print(kind, len(examples), flush=True)

    # A single writer, bounded batches and no full text held in memory.
    sys.path.insert(0, str(ROOT / "build/qa/corpus-tools"))
    import duckdb
    snapshot = WORK / "simple.parquet"
    url = "https://huggingface.co/datasets/wikimedia/wikipedia/resolve/main/20231101.simple/train-00000-of-00001.parquet"
    if not snapshot.exists():
        urllib.request.urlretrieve(url, snapshot)
    with snapshot.open("rb") as f:
        snapshot_hash = hashlib.sha256()
        while chunk := f.read(1024 * 1024):
            snapshot_hash.update(chunk)
        digest = snapshot_hash.hexdigest()
    if digest != "31bded16768a47c286becd292079122f5d7d4397a17b87d4250a00ccd581e6f0":
        raise ValueError("Unexpected Simple English Wikipedia snapshot")
    info.update(wikipediaSource=url, wikipediaHash=digest)
    articles = duckdb.connect(config={"threads":1, "memory_limit":"256MB"})
    rows = articles.execute("SELECT id,title,text FROM read_parquet(?)", [str(snapshot)])
    boundary = re.compile(r"(?<=[.!?]) +(?=[A-Z])")
    verb = re.compile(r"\b(?:is|was|are|were|will|may|can|did|could|would|has|had|have|became|made|used|[a-z]{3,}ed)\b")
    while batch := rows.fetchmany(256):
        for page_id, title, body in batch:
            for paragraph in body.splitlines():
                if len(paragraph) < 30 or not paragraph.endswith((".", "!", "?")):
                    continue
                for sentence in boundary.split(paragraph):
                    if 30 <= len(sentence) <= 165 and verb.search(sentence):
                        offer(sentence, int(page_id), title, "simple", 150)
    articles.close()
    print("With Simple English Wikipedia",len(examples),flush=True)

    # Only examples, never fragments from other definitions.
    for word, payload in db.execute("""SELECT word,data FROM original.details JOIN original.words USING(id)
                                      UNION ALL SELECT word,data FROM original.extra"""):
        for entry in json.loads(zlib.decompress(payload)):
            if entry.get("source"):
                continue
            for sense in entry["senses"]:
                if sense.get("example"):
                    offer(sense["example"], 0, entry.get("sourceTitle",word), "wiki", 100)
    db.executemany("INSERT INTO usage VALUES(?,?,?,?,?)", ((k,*v[1:]) for k,v in examples.items()))
    info.update(usageWords=len(examples), usageSources=dict(db.execute(
        "SELECT kind,count(*) FROM usage GROUP BY kind")))
    print("Word-level context", info["usageSources"], flush=True)


def pack(path, info):
    ranks, source = popularity()
    dest = WORK / "compact.sqlite"
    dest.unlink(missing_ok=True)
    db = sqlite3.connect(dest)
    db.execute("ATTACH DATABASE ? AS original", (str(path),))
    assert db.execute("PRAGMA original.user_version").fetchone() == (2,)
    db.create_function("popularity", 1, lambda w: ranks.get(w, 999))
    db.executescript("""
        PRAGMA journal_mode=OFF;
        PRAGMA synchronous=OFF;
        PRAGMA user_version=3;
        CREATE TABLE words(id INTEGER PRIMARY KEY,word TEXT NOT NULL UNIQUE,size INTEGER,tier INTEGER,
            bits INTEGER,signature TEXT,pop INTEGER);
        INSERT INTO words SELECT *,popularity(word) FROM original.words;
        CREATE INDEX length_idx ON words(size,word);
        CREATE INDEX tier_idx ON words(tier,pop,word);
        CREATE INDEX anagram_idx ON words(signature);
        CREATE TABLE details(id INTEGER PRIMARY KEY,data INTEGER NOT NULL);
        CREATE TABLE extra(word TEXT PRIMARY KEY, folded TEXT NOT NULL,data INTEGER NOT NULL) WITHOUT ROWID;
        CREATE TABLE blocks(id INTEGER PRIMARY KEY,payload BLOB NOT NULL);
    """)
    for kind in ("table", "index"):
        for sql, in db.execute("SELECT sql FROM original.sqlite_master WHERE type=? AND tbl_name IN ('positions','sounds','links') AND sql IS NOT NULL",(kind,)).fetchall():
            db.execute(sql)
        if kind == "table":
            for name in ("positions","sounds","links"):
                db.execute(f"INSERT INTO {name} SELECT * FROM original.{name}")
    usage(db,info)
    db.execute("CREATE TABLE variants(form TEXT, base TEXT, PRIMARY KEY(form,base)) WITHOUT ROWID")
    block = []
    number = 0
    def flush():
        nonlocal number
        db.execute("INSERT INTO blocks VALUES(?,?)", (number,zlib.compress(b"\0".join(block),6)))
        number += 1
        block.clear()
    for table,fields in [("details","id"),("extra","word,folded")]:
        for *key, payload in db.execute(f"SELECT {fields},data FROM original.{table} ORDER BY 1"):
            index = number*128+len(block)
            block.append(zlib.decompress(payload))
            db.execute(f"INSERT INTO {table} VALUES("+",".join(["?"]*(len(key)+1))+")", (*key,index))
            if len(block) == 128:
                flush()
        print(table,number,flush=True)
    if block:
        flush()
    db.execute("CREATE INDEX extra_lookup ON extra(folded)")
    for word, payload in db.execute("SELECT word,data FROM original.details JOIN original.words USING(id) WHERE tier=0"):
        for entry in json.loads(zlib.decompress(payload)):
            for form in entry.get("forms",[]):
                if word!=form and re.fullmatch("[a-z]+",form):
                    db.execute("INSERT OR IGNORE INTO variants VALUES(?,?)",(form,word))
    add_search_indexes(db)
    from discovery import add_discovery
    add_discovery(db, WORK, ranks, info)
    db.commit()
    assert db.execute("PRAGMA main.integrity_check").fetchone()[0] == "ok"
    assert db.execute("SELECT max(length(payload)) FROM blocks").fetchone()[0] < 1000000
    db.close()
    publish(dest,info,source)


def add_search_indexes(db):
    # Stream ranked matches from the index, including unrestricted pattern searches.
    db.execute("CREATE INDEX IF NOT EXISTS length_rank_idx ON words(size,pop,tier,word)")
    db.execute("CREATE INDEX IF NOT EXISTS rank_idx ON words(pop,tier,word)")


def publish(dest,info,source):
    digest = hashlib.sha256()
    chunks = 0
    with dest.open("rb") as stream:
        while data := stream.read(32*1024*1024):
            digest.update(data)
            (WORK / ("lexicon.%03d.ldat" % chunks)).write_bytes(gzip.compress(data,6,mtime=0))
            chunks += 1
    for n in range(chunks):
        name = "lexicon.%03d.ldat" % n
        (WORK/name).replace(ASSETS/name)
    for obsolete in ASSETS.glob("lexicon.*.ldat"):
        if int(obsolete.name.split(".")[1]) >= chunks:
            obsolete.unlink()
    info.update(schema=5, wordfreq="3.1.1", frequencyHash=source, bytes=dest.stat().st_size,
                sha256=digest.hexdigest(),chunks=chunks)
    (ASSETS/"lexicon.meta").write_text(json.dumps(info,indent=2),encoding="utf8")
    print(info)


if __name__ == "__main__":
    pack(WORK/"letterly.sqlite",json.loads((ASSETS/"lexicon.meta").read_text()))
