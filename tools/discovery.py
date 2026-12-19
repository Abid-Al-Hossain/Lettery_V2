"""Offline term and spelling indexes. All tables use ordinary SQLite 3.8 features."""
import json
import re
import unicodedata
import zlib

# Keep in sync with WordFilters.kt. Categories may overlap.
def categories(title, entries):
    tags = {t for e in entries for s in e['senses'] for t in s.get('labels', ())}
    topics = {t.lower() for e in entries for s in e['senses'] for t in s.get('topics', ())}
    key = title.lower()
    conditions = [
        any(e['pos'] == 'name' for e in entries),
        bool(topics & {'geography','places','cities','countries','rivers','towns','villages','geographical'}) or
        bool(tags & {'place', 'toponym'}),
        any(e['pos'] == 'abbrev' for e in entries) or bool(tags & {'abbreviation','initialism','acronym'}) or
        (title.isupper() and sum(c.isalpha() for c in title)>1),
        any(c in key for c in '-‐‑–—−'),
        "'" in key or '’' in key or any(e['pos'].startswith('contraction') for e in entries),
        ' ' in key, any(c.isdigit() for c in key),
        any(unicodedata.combining(c) for c in unicodedata.normalize('NFD', key)),
        bool(tags & {'archaic','obsolete','dated','historical'}),
        bool(topics),
        key.isalpha() and len(key)>1 and key==key[::-1],
        any(a==b and a.isalpha() for a,b in zip(key,key[1:])),
        any('a'<=a<='z' and 'a'<=b<='z' and abs(ord(a)-ord(b))==1 for a,b in zip(key,key[1:]))
    ]
    return sum(1<<i for i,v in enumerate(conditions) if v)


def add_discovery(db, work, ranks, info):
    from lexicon import POS
    db.executescript("""
        PRAGMA temp_store=FILE;
        PRAGMA cache_size=-48000;
        ALTER TABLE words ADD COLUMN flags INTEGER NOT NULL DEFAULT 0;
        CREATE TABLE pattern_extra(size INTEGER,word TEXT,title TEXT,bits INTEGER,repeated INTEGER,
            pop INTEGER,tier INTEGER,flags INTEGER,id INTEGER PRIMARY KEY,grid TEXT,grid_size INTEGER);
        CREATE TABLE phones(word TEXT,arp TEXT,stresses TEXT,PRIMARY KEY(word,arp,stresses)) WITHOUT ROWID;
        CREATE TEMP TABLE tokens(term TEXT,doc INTEGER,sense INTEGER);
    """)
    with (work/'cmu-cmudict.dict').open(encoding='utf8') as source:
        for line in source:
            parts = line.split('#')[0].split()
            if len(parts)<2:
                continue
            word = parts[0].split('(')[0].lower()
            phones = ' '.join(x.rstrip('012') for x in parts[1:])
            stress = ''.join(x[-1] for x in parts[1:] if x[-1] in '012')
            db.execute("INSERT OR IGNORE INTO phones VALUES (?,?,?)",(word,phones,stress))
    translation = str.maketrans({"–":"-", "—":"-", "‐":"-", "‑":"-", "−":"-", "’":"'", "‘":"'"})
    regex = re.compile(r"[^\W_]+")
    block_id = -1
    pending = []
    for extra, sql in enumerate(["SELECT word,id,data FROM details JOIN words USING(id) ORDER BY id",
                                 "SELECT word,-data-1,data FROM extra ORDER BY word"]):
        for title, doc, index in db.execute(sql):
            if index // 128 != block_id:
                block_id = index // 128
                payload, = db.execute("SELECT payload FROM blocks WHERE id=?", (block_id,)).fetchone()
                block = zlib.decompress(payload).split(b"\0")
            entries = json.loads(block[index%128])
            flags = categories(title,entries)
            if extra:
                bits = 0
                for e in entries:
                    bits |= POS.get("noun" if e["pos"] == "name" else e["pos"],0)
                key = unicodedata.normalize("NFC", title).lower().translate(translation)
                letters = [c for c in key if c.isalpha()]
                grid = re.sub(r"[- '.]", "",key)
                # Prefer known components to unranked names and codes, without inventing a frequency.
                parts = regex.findall(key)
                pop = 1000 + max((ranks.get(p,999) for p in parts),default=999)
                pop += (200 if flags & 1 else 0) + (300 if flags & 68 else 0)
                db.execute("INSERT INTO pattern_extra VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                           (len(key),key,title,bits,int(len(set(letters)) < len(letters)),pop,2,flags,doc,grid,len(grid)))
            elif flags:
                db.execute("UPDATE words SET flags=? WHERE id=?", (flags,doc))
            sense = 0
            for entry in entries:
                for s in entry['senses']:
                    sense += 1
                    tokens = set(regex.findall(s['meaning'].lower()))
                    tokens.update('#'+t for tag in s.get('topics',[]) for t in regex.findall(tag.lower()))
                    pending.extend((term,doc,sense) for term in tokens)
            if len(pending)>12000:
                db.executemany("INSERT INTO tokens VALUES(?,?,?)",pending)
                pending.clear()
        print("Prepared terms",extra,flush=True)
    db.executemany("INSERT INTO tokens VALUES(?,?,?)",pending)
    db.executescript("""
        CREATE INDEX extra_rank ON pattern_extra(size,pop,tier,title);
        CREATE INDEX grid_rank ON pattern_extra(grid_size,pop,tier,title);
        CREATE INDEX extra_by_key ON pattern_extra(size,word,title);
        CREATE TABLE clues(term TEXT,doc INTEGER,sense INTEGER,PRIMARY KEY(term,doc,sense)) WITHOUT ROWID;
        INSERT INTO clues SELECT term,doc,sense FROM tokens ORDER BY term,doc,sense;
        DROP TABLE tokens;
    """)
    info['clues'] = db.execute("SELECT count(*) FROM clues").fetchone()[0]
    assert db.execute("SELECT count(*) FROM pattern_extra").fetchone()[0] == info['extra']
    assert db.execute("SELECT 1 FROM clues JOIN words ON doc=id WHERE word='crane' AND term='bird'").fetchone()
    print("Clue tokens",info["clues"],flush=True)
