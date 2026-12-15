"""Check the actual packaged lexicon, without using Android or an emulator."""
import gzip
import hashlib
import json
import re
import sqlite3
import statistics
import sys
import tempfile
import time
import zipfile
import zlib
from contextlib import ExitStack
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"


def check_all_records(db):
    signatures = cards = senses = examples = 0
    for word, signature in db.execute("SELECT word,signature FROM words"):
        assert 1 <= len(word) <= 32 and signature == "".join(sorted(word)), word
        signatures += 1
    # Iterate one record at a time so the full test also works on low-memory machines.
    for identifier, data in db.execute("SELECT id,data FROM details"):
        entries = json.loads(zlib.decompress(data))
        assert isinstance(entries, list) and entries, identifier
        cards += 1
        for entry in entries:
            assert isinstance(entry["pos"], str) and isinstance(entry["senses"], list), identifier
            for sense in entry["senses"]:
                assert isinstance(sense["meaning"], str) and sense["meaning"].strip(), identifier
                senses += 1
                if "example" in sense:
                    assert isinstance(sense["example"], str) and sense["example"].strip(), identifier
                    examples += 1
    assert signatures == meta["words"] and cards == meta["cards"]
    print("Full scan:", signatures, "signatures,", cards, "cards,", senses, "senses,", examples, "examples")


def verify(db):
    assert db.execute('PRAGMA integrity_check').fetchone() == ('ok',)
    assert db.execute('PRAGMA user_version').fetchone() == (1,)
    counts = [db.execute('SELECT count(*) FROM ' + table).fetchone()[0] for table in ('words','details')]
    assert counts == [meta['words'], meta['cards']]
    print('Words and details:', counts)
    assert db.execute("SELECT count(*) FROM words WHERE word GLOB '*[^a-z]*' OR length(word) != size").fetchone()[0] == 0
    assert db.execute("SELECT count(*) FROM details LEFT JOIN words USING(id) WHERE word IS NULL").fetchone()[0] == 0
    for pattern, expected in [('s??????e','saleable'), ('c?a?e','crane'), ('a[pp]p[^x]e','apple')]:
        size = len(re.sub(r'\[[^]]+\]', '?', pattern))
        rows = {w for w, in db.execute('SELECT word FROM words WHERE word GLOB ? AND size=?',(pattern,size))}
        regex = re.compile(pattern.replace('?', '.'))
        naive = {w for w, in db.execute('SELECT word FROM words WHERE size=?',(size,)) if regex.fullmatch(w)}
        assert expected in rows and rows == naive
        print(pattern, len(rows), 'exhaustive matches')
    assert {'listen','silent','enlist'} <= {w for w, in db.execute("SELECT word FROM words WHERE signature='eilnst'")}
    for field, word, expected in [('code','flower','flour'),('rhyme','cat','hat'),('skeleton','cat','coat')]:
        assert db.execute(f'SELECT 1 FROM sounds a JOIN sounds b ON a.{field}=b.{field} WHERE a.word=? AND b.word=?',(word,expected)).fetchone(), field
    for kind in range(2):
        assert db.execute('SELECT count(*) FROM links WHERE kind=?',(kind,)).fetchone()[0] > 500
    print('Verified spelling, semantic and sound indexes')
    for word in ('bank','apple','dictionary','crane','saleable','internet','smartphone','emoji'):
        result = db.execute('SELECT data FROM details JOIN words USING(id) WHERE word=?',(word,)).fetchone()
        assert result, word
        entries = json.loads(zlib.decompress(result[0]))
        senses = [s for e in entries for s in e['senses']]
        print(word,len(senses),'senses,',sum('example' in s for s in senses),'examples')
        assert all(s['meaning'] for s in senses)
        if word == 'dictionary':
            assert any(s.get('example') for s in senses)
    for name, sql in [
        ('pattern',"SELECT word FROM words WHERE size=8 AND word GLOB 's??????e' ORDER BY tier,word LIMIT 80"),
        ('anagram',"SELECT word FROM words WHERE signature='eilnst' ORDER BY tier,word LIMIT 80"),
        ('detail',"SELECT data FROM details JOIN words USING(id) WHERE word='bank'")]:
        times = []
        for _ in range(9):
            begin = time.perf_counter()
            db.execute(sql).fetchall()
            times.append(1000*(time.perf_counter()-begin))
        print(name,'warm median ms on host',round(statistics.median(times),3))


deep = "--deep" in sys.argv
if deep:
    sys.argv.remove("--deep")

with ExitStack() as stack:
    if sys.argv[1:]:
        package = stack.enter_context(zipfile.ZipFile(sys.argv[1]))
        prefix = 'base/assets/' if sys.argv[1].endswith('.aab') else 'assets/'
        def read(name):
            return package.open(prefix + name)
    else:
        def read(name):
            return (ASSETS / name).open('rb')
    with read('lexicon.meta') as stream:
        meta = json.load(stream)
    for filename in ['Tips.txt','Sources.txt','CMU.txt','ESDB.txt','Privacy.txt']:
        with read(filename) as stream:
            assert len(stream.read().decode('utf8')) > 100
    temp = Path(stack.enter_context(tempfile.TemporaryDirectory(dir=ROOT / 'app')))
    database = temp / 'book.sqlite'
    digest = hashlib.sha256()
    with database.open('wb') as out:
        for n in range(meta['chunks']):
            with read('lexicon.%03d.ldat' % n) as part, gzip.GzipFile(fileobj=part) as raw:
                while block := raw.read(1024 * 1024):
                    digest.update(block)
                    out.write(block)
    assert digest.hexdigest() == meta['sha256'] and database.stat().st_size == meta['bytes']
    db = sqlite3.connect(database.as_uri() + '?mode=ro',uri=True)
    stack.callback(db.close)
    verify(db)
    if deep:
        check_all_records(db)
        with read("fonts/index.txt") as stream:
            names = stream.read().decode("utf8").splitlines()
        assert len(names) == len(set(names)) and len(names) > 0
        for row in names:
            name, key = row.split("|")
            with read("fonts/" + key + ".ttf") as font:
                assert font.read(4) == bytes([0, 1, 0, 0]), name
            with read("fonts/" + key + ".txt") as notice:
                assert "SIL OPEN FONT LICENSE" in notice.read().decode("utf8").upper(), name
        print("Verified", len(names), "font and notice pairs")
    print('Verified',digest.hexdigest())
