"""Build Letterly's offline lexicon. Python 3.10+, standard library only."""
import argparse
import gzip
import hashlib
import json
import re
import sqlite3
import time
import urllib.request
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / 'build/lexicon'
OUT = ROOT / 'app/src/main/assets'
REV = 'fb126c0b3666c73ee6e2e76a0302c3725cca0ac7'
RAW = 'https://kaikki.org/dictionary/raw-wiktextract-data.jsonl.gz'
POS = {'noun': 1, 'verb': 2, 'adj': 4, 'adv': 8, 'pron': 16, 'prep': 32,
       'conj': 64, 'intj': 128, 'det': 256, 'num': 512, 'article': 1024}
WORD = re.compile('[a-z]{1,32}')


def download(url, dest):
    if not dest.exists():
        temp = dest.with_suffix('.part')
        urllib.request.urlretrieve(url, temp)
        temp.replace(dest)


def unique(values, limit):
    return list(dict.fromkeys(x for x in values if x and len(x) < 80))[:limit]


def entry(row):
    senses = []
    raw = row.get('senses', [])
    for sense in raw:
        if 'no-gloss' in sense.get('tags', []):
            continue
        gloss = ' '.join(sense.get('glosses', []))
        if not gloss:
            continue
        item = {'meaning': gloss}
        example = next((e['text'] for e in sense.get('examples', [])
                        if e.get('type') == 'example' and e.get('text')
                        and not e.get('ref') and len(e['text']) <= 250), None)
        if example:
            item['example'] = example
        tags = unique(sense.get('tags', []), 4)
        if tags:
            item['labels'] = tags
        senses.append(item)
    if not senses:
        return None
    data = {'pos': row['pos'], 'senses': senses[:12]}
    if row.get('etymology_text'):
        etym = row['etymology_text']
        data['origin'] = etym if len(etym) <= 450 else etym[:447] + '…'
    for key in ('synonyms', 'antonyms', 'related', 'form_of'):
        data[key] = unique((link.get('word') for part in [row] + raw
                            for link in part.get(key, [])), 10)
    data['ipa'] = unique((s.get('ipa') for s in row.get('sounds', [])), 4)
    data['forms'] = unique((f.get('form') for f in row.get('forms', [])
                            if f.get('form') not in (row['word'], '-', 'no-table-tags')
                            and 'table-tags' not in f.get('tags', [])), 10)
    data['bn'] = unique((s.get('word') for s in row.get('translations', [])
                         if s.get('code') == 'bn'), 8)
    return {k: v for k, v in data.items() if v}


class Growing:
    """Optionally read a download in progress. Gzip verifies its final CRC."""
    def __init__(self, stream, wait):
        self.stream = stream
        self.wait = wait

    def read(self, size):
        chunk = self.stream.read(size)
        if not chunk and self.wait and size > 0:
            # A completed gzip ends at the end of the download.
            stop = time.monotonic() + (3 if size == 2 else 180)
            while not chunk and time.monotonic() < stop:
                time.sleep(1)
                chunk = self.stream.read(size)
        return chunk


def extract(db, path, wait):
    db.executescript("""
        DROP TABLE IF EXISTS cards;
        CREATE TABLE cards (word TEXT PRIMARY KEY, bits INTEGER, data BLOB) WITHOUT ROWID;
    """)
    with path.open('rb') as source, gzip.GzipFile(fileobj=Growing(source, wait)) as lines:
        count = 0
        for line in lines:
            if b'"en"' not in line and b'"English"' not in line:
                continue
            row = json.loads(line)
            word = row.get('word', '')
            bit = POS.get(row.get('pos'))
            if row.get('lang_code') != 'en' or not bit or not WORD.fullmatch(word):
                continue
            card = entry(row)
            if not card:
                continue
            previous = db.execute('SELECT bits,data FROM cards WHERE word=?', (word,)).fetchone()
            blocks = []
            if previous:
                bit |= previous[0]
                blocks = json.loads(zlib.decompress(previous[1]))
            blocks.append(card)
            data = zlib.compress(json.dumps(blocks, separators=(',', ':'), ensure_ascii=False).encode(), 2)
            db.execute('INSERT OR REPLACE INTO cards VALUES(?,?,?)', (word, bit, data))
            count += 1
            if count % 50000 == 0:
                db.commit()
                print(count, 'entries at', source.tell(), 'compressed bytes', flush=True)
    db.commit()
    print('Extracted', count, 'English entries', flush=True)


def build():
    parser = argparse.ArgumentParser()
    parser.add_argument('--wait', action='store_true')
    parser.add_argument('--repack', action='store_true')
    args = parser.parse_args()
    WORK.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    raw = WORK / 'raw.jsonl.gz'
    if not args.repack:
        download(RAW, raw)
    db = sqlite3.connect(WORK / 'cards.sqlite')
    db.executescript('PRAGMA cache_size=-12000; PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;')
    if not args.repack:
        extract(db, raw, args.wait)
    package(db, raw)


CMU = '74790861f652b15e4ac49015a90074ad62a27690'


def add_indexes(db):
    for name in ('cmudict.dict', 'LICENSE'):
        download('https://raw.githubusercontent.com/cmusphinx/cmudict/' + CMU + '/' + name,
                 WORK / ('cmu-' + name))
    (OUT / 'CMU.txt').write_bytes((WORK / 'cmu-LICENSE').read_bytes())
    db.executescript("""
        CREATE TABLE book.sounds(word TEXT, code TEXT, rhyme TEXT, skeleton TEXT);
        CREATE TABLE book.links(src TEXT, kind INTEGER, target TEXT,
            PRIMARY KEY(src,kind,target)) WITHOUT ROWID;
        CREATE TABLE book.positions(n INTEGER PRIMARY KEY);
    """)
    db.executemany('INSERT INTO book.positions VALUES(?)', ((i,) for i in range(1,65)))
    # Encode each stressless phoneme as one symbol for SQLite's single-character GLOB.
    alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789'
    symbols = {}
    with (WORK / 'cmu-cmudict.dict').open(encoding='utf8') as f:
        for raw in f:
            pieces = raw.split('#')[0].split()
            if len(pieces) < 2:
                continue
            word = pieces[0].split('(')[0].lower()
            if not WORD.fullmatch(word):
                continue
            code = consonants = ''
            vowel = stressed = None
            for i, token in enumerate(pieces[1:]):
                sound = token.rstrip('012')
                if sound not in symbols:
                    symbols[sound] = alphabet[len(symbols)]
                code += symbols[sound]
                if token != sound:
                    vowel = i
                    if token[-1] in '12':
                        stressed = i
                else:
                    consonants += symbols[sound]
            start = stressed if stressed is not None else vowel
            rhyme = code[start:] if start is not None else None
            db.execute('INSERT INTO book.sounds VALUES(?,?,?,?)', (word,code,rhyme,consonants))
    db.executescript("""
        CREATE INDEX book.by_word ON sounds(word);
        CREATE INDEX book.by_rhyme ON sounds(rhyme);
        CREATE INDEX book.by_code ON sounds(code);
        CREATE INDEX book.by_consonants ON sounds(skeleton);
        CREATE INDEX book.by_length ON sounds(length(code));
    """)
    for word, data in db.execute('SELECT word,data FROM main.cards'):
        for item in json.loads(zlib.decompress(data)):
            for kind, field in enumerate(('synonyms','antonyms')):
                for target in item.get(field, []):
                    target = target.lower()
                    if target != word and WORD.fullmatch(target):
                        db.executemany('INSERT OR IGNORE INTO book.links VALUES(?,?,?)',
                                       [(word,kind,target),(target,kind,word)])
    db.commit()
    for table in ('sounds','links'):
        print(table, db.execute('SELECT count(*) FROM book.' + table).fetchone(), flush=True)


def package(db, raw):
    levels = {}
    for name in ('en_US', 'en_GB-ise', 'en_US-large', 'en_GB-large', 'Copyright'):
        file = name if name == 'Copyright' else name + '.txt'
        dest = WORK / file
        download('https://raw.githubusercontent.com/en-wl/wordlist-diff/' + REV + '/' + file, dest)
        if name == 'Copyright':
            (OUT / 'ESDB.txt').write_bytes(dest.read_bytes())
        else:
            for word in dest.read_text(encoding='utf8').splitlines():
                if WORD.fullmatch(word):
                    levels.setdefault(word, int('large' in name))
    for word in ('a', 'i'):
        levels[word] = 0
    db.execute('DROP TABLE IF EXISTS levels')
    db.execute('CREATE TABLE levels (word TEXT PRIMARY KEY, tier INTEGER) WITHOUT ROWID')
    db.executemany('INSERT INTO levels VALUES (?,?)', levels.items())
    db.commit()
    output = WORK / 'letterly.sqlite'
    output.unlink(missing_ok=True)
    db.execute('ATTACH DATABASE ? AS book', (str(output),))
    db.create_function('signature', 1, lambda word: ''.join(sorted(word)))
    db.executescript("""
        PRAGMA book.journal_mode=OFF;
        PRAGMA book.synchronous=OFF;
        PRAGMA book.user_version=1;
        CREATE TABLE book.words(id INTEGER PRIMARY KEY, word TEXT NOT NULL UNIQUE,
            size INTEGER NOT NULL, tier INTEGER NOT NULL, bits INTEGER NOT NULL, signature TEXT NOT NULL);
        CREATE TABLE book.details(id INTEGER PRIMARY KEY, data BLOB NOT NULL);
        INSERT INTO book.words(word,size,tier,bits,signature)
        SELECT word,length(word),coalesce(tier,2),coalesce(bits,0),signature(word)
        FROM (SELECT word FROM main.levels UNION SELECT word FROM main.cards)
        LEFT JOIN main.levels USING(word) LEFT JOIN main.cards USING(word) ORDER BY word;
        INSERT INTO book.details SELECT id,data FROM book.words JOIN main.cards USING(word);
        CREATE INDEX book.length_idx ON words(size,word);
        CREATE INDEX book.tier_idx ON words(tier,word);
        CREATE INDEX book.anagram_idx ON words(signature);
    """)
    add_indexes(db)
    assert db.execute('PRAGMA book.integrity_check').fetchone()[0] == 'ok'
    stats = dict(db.execute('SELECT tier, count(*) FROM book.words GROUP BY tier'))
    total = sum(stats.values())
    details = db.execute('SELECT count(*) FROM book.details').fetchone()[0]
    assert total > 100000 and details > 80000 and stats[0] > 40000
    print('Tiers', stats, 'Total', total, 'Cards', details, flush=True)
    db.close()
    digest = hashlib.sha256()
    chunks = 0
    with output.open('rb') as f:
        while block := f.read(32 * 1024 * 1024):
            digest.update(block)
            with (OUT / ('lexicon.%03d.ldat' % chunks)).open('wb') as part:
                with gzip.GzipFile(filename='', fileobj=part, mode='wb', compresslevel=6, mtime=0) as zipped:
                    zipped.write(block)
            chunks += 1
    for extra in OUT.glob('lexicon.*.ldat'):
        if int(extra.name.split('.')[1]) >= chunks:
            extra.unlink()
    source = hashlib.sha256()
    with raw.open('rb') as f:
        while block := f.read(1024 * 1024):
            source.update(block)
    info = dict(words=total, cards=details, tiers=stats, chunks=chunks, bytes=output.stat().st_size,
                sha256=digest.hexdigest(), source=RAW, sourceHash=source.hexdigest(), esdb=REV, cmudict=CMU)
    (OUT / 'lexicon.meta').write_text(json.dumps(info, indent=2), encoding='utf8')
    print(info)


if __name__ == '__main__':
    build()
