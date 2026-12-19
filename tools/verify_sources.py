"""Audit offline attributions against downloaded corpora. Run after compact.py."""
import bz2
import gzip
import hashlib
import sqlite3
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from card_blocks import card

ROOT = Path(__file__).resolve().parents[1]
WORK = Path(sys.argv[1]).resolve() if __name__ == "__main__" and len(sys.argv)>1 else ROOT / "build/lexicon"
sys.path.insert(0, str(ROOT / "build/qa/corpus-tools"))
import duckdb
import orjson


def fingerprint(*parts):
    return hashlib.sha256(orjson.dumps(parts)).digest()


def audit(db):
    wiki, wordnet = set(), set()
    tatoeba = {"by": set(), "cc0": set()}
    articles = {}
    for data, in db.execute("SELECT data FROM details UNION ALL SELECT data FROM extra"):
        for entry in card(db, data):
            if "origin" in entry:
                wiki.add(fingerprint("origin", entry["sourceTitle"], entry["origin"]))
            for sense in entry["senses"]:
                if "example" not in sense:
                    continue
                if entry.get("source") == "oewn":
                    wordnet.add((sense["synset"], sense["example"]))
                else:
                    wiki.add(fingerprint("example", entry["sourceTitle"], sense["example"]))
    for kind, no, author, text in db.execute("SELECT kind,source_id,credit,example FROM usage"):
        if kind == "simple":
            articles.setdefault(no, set()).add((author, text))
        elif kind == "wiki":
            wiki.add(fingerprint("example", author, text))
        else:
            tatoeba[kind].add((no, author, text))
    print("Distinct source checks",len(wiki),len(wordnet),len(articles),{k:len(v) for k,v in tatoeba.items()})
    import json
    meta=json.loads((ROOT / "app/src/main/assets/lexicon.meta").read_text(encoding="utf8"))
    source=WORK / ("raw-wiktextract-data.jsonl.gz" if "raw-wiktextract" in meta["source"] else "english.jsonl.gz")
    for file,key in [(source,"sourceHash"),(WORK/"oewn.xml.gz","wordnetHash"),(WORK/"compact.sqlite","sha256")]:
        digest=hashlib.sha256()
        with file.open("rb") as stream:
            while chunk:=stream.read(1024*1024):
                digest.update(chunk)
        assert digest.hexdigest()==meta[key], file
    with gzip.open(source) as lines:
        for line in lines:
            if b'"etymology_text"' not in line and b'"examples"' not in line:
                continue
            row = orjson.loads(line)
            title = row.get("word")
            if row.get("etymology_text"):
                wiki.discard(fingerprint("origin", title, row["etymology_text"]))
            for sense in row.get("senses", []):
                for item in sense.get("examples", []):
                    if item.get("type") == "example" and not item.get("ref"):
                        wiki.discard(fingerprint("example", title, item.get("text")))
    assert not wiki, len(wiki)
    print("Matched every Wiktionary origin and example")
    with gzip.open(WORK / "oewn.xml.gz") as stream:
        for _, node in ET.iterparse(stream):
            if node.tag == "Synset":
                for example in node.findall("Example"):
                    wordnet.discard((node.get("id"), example.text))
                node.clear()
            elif node.tag == "LexicalEntry":
                node.clear()
    assert not wordnet, len(wordnet)
    print("Matched every WordNet example to its synset")
    for kind, name in (("cc0","english-cc0"),("by","eng-detailed")):
        with bz2.open(WORK / (name+".tsv.bz2"), "rt", encoding="utf8") as lines:
            for line in lines:
                no, lang, text, *fields = line.rstrip("\r\n").split("\t")
                if lang == "eng":
                    tatoeba[kind].discard((int(no),fields[0] if kind=="by" else "",text))
        assert not tatoeba[kind], (kind,len(tatoeba[kind]))
        print("Matched every Tatoeba",kind,"sentence and credit")
    with duckdb.connect(config={"threads":1,"memory_limit":"256MB"}) as reader:
        rows = reader.execute("SELECT id,title,text FROM read_parquet(?)",[str(WORK / "simple.parquet")])
        while batch := rows.fetchmany(256):
            for page_id, title, body in batch:
                for credit, sentence in articles.pop(int(page_id),()):
                    assert title == credit and sentence in body, page_id
    assert not articles, len(articles)
    print("Matched every Simple English Wikipedia sentence to its article")


if __name__ == "__main__":
    audit(sqlite3.connect((WORK / "compact.sqlite").as_uri()+"?mode=ro",uri=True))
