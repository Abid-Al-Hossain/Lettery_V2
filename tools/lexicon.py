"""Build Letterly's offline lexicon. Python 3.10+, see compact.py for frequency data dependencies."""
import argparse
from sentences import usable, illustrates
import gzip
import hashlib
import json
import re
import sqlite3
import unicodedata
import urllib.request
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / 'build/lexicon'
OUT = ROOT / 'app/src/main/assets'
REV = 'fb126c0b3666c73ee6e2e76a0302c3725cca0ac7'
RAW = 'https://kaikki.org/dictionary/raw-wiktextract-data.jsonl.gz'
SNAPSHOT = 'https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl.gz'
OEWN = 'https://en-word.net/static/english-wordnet-2025.xml.gz'
POS = {'noun': 1, 'verb': 2, 'adj': 4, 'adv': 8, 'pron': 16, 'prep': 32,
       'conj': 64, 'intj': 128, 'det': 256, 'num': 512, 'article': 1024}
WORD = re.compile('[a-z]{1,256}')


def download(url, dest):
    if not dest.exists():
        temp = dest.with_suffix('.part')
        urllib.request.urlretrieve(url, temp)
        temp.replace(dest)


def unique(values, limit):
    return list(dict.fromkeys(x for x in values if x and len(x) < 80))[:limit]


def clean_title(word):
    word = unicodedata.normalize('NFC', word).replace('’', "'").replace('‑','-').replace('‐','-')
    return ' '.join(word.split())


def fold(word):
    return ''.join(c for c in unicodedata.normalize('NFD', word.lower())
                   if not unicodedata.category(c).startswith('M'))


def entry(row):
    senses = []
    raw = row.get('senses', [])
    forms = [row["word"]] + unique((f.get("form") for f in row.get("forms", [])
                                   if f.get("form") not in ("-", "no-table-tags")), 16)
    for sense in raw:
        gloss = ' '.join(sense.get('glosses', [])).strip()
        if not gloss or 'no-gloss' in sense.get('tags', []):
            continue
        item = {'meaning': gloss}
        example = next((e['text'] for e in sense.get('examples', [])
                        if e.get('type') == 'example' and e.get('text')
                        and not e.get('ref') and illustrates(e['text'], forms)), None)
        if example:
            item['example'] = example
        topics = unique(sense.get('topics', []), 24)
        if topics:
            item['topics'] = topics
        tags = unique(sense.get('tags', []), 16)
        if tags:
            item['labels'] = tags
        # Never guess which of several definitions a headword-level link describes.
        for key in ('synonyms', 'antonyms', 'related', 'form_of', 'hypernyms', 'hyponyms', 'coordinate_terms', 'meronyms', 'holonyms'):
            links = list(sense.get(key, []))
            if len(raw) == 1:
                links.extend(link for link in row.get(key, []) if not link.get('sense'))
            values = unique((clean_title(link['word']) for link in links
                             if link.get('word') and link['word'] != row['word']), 10)
            if values:
                item[key] = values
        senses.append(item)
    if not senses:
        return None
    data = {'pos': row['pos'], 'senses': senses}
    etym = row.get('etymology_text')
    if etym:
        data['origin'] = etym
    if row.get("word"):
        data["sourceTitle"] = row["word"]
    splits = unique(('·'.join(h['parts']) for h in row.get('hyphenations', [])
                     if isinstance(h, dict) and h.get('parts')), 4)
    if splits:
        data['division'] = splits
    accents = unique((' / '.join(sound.get('tags', [])) + '  ' + sound['ipa']
                      for sound in row.get('sounds', []) if sound.get('tags') and sound.get('ipa')), 8)
    if accents:
        data['accents'] = accents
    inflections = unique((f['form']+' · '+', '.join(f['tags']) for f in row.get('forms', [])
                          if f.get('form') not in (None, row['word'], '-', 'no-table-tags') and f.get('tags')
                          and 'table-tags' not in f['tags']), 32)
    if inflections:
        data['grammar'] = inflections
    data['ipa'] = unique((s.get('ipa') for s in row.get('sounds', [])), 4)
    data['forms'] = unique((f.get('form') for f in row.get('forms', [])
                            if f.get('form') not in (row['word'], '-', 'no-table-tags')
                            and 'table-tags' not in f.get('tags', [])), 10)
    return {k: v for k, v in data.items() if v}


def put(db, word, card):
    bit = POS.get(card['pos'], 0)
    previous = db.execute('SELECT bits,data FROM cards WHERE word=?', (word,)).fetchone()
    blocks = []
    if previous:
        bit |= previous[0]
        blocks = json.loads(zlib.decompress(previous[1]))
    blocks.append(card)
    data = zlib.compress(json.dumps(blocks, separators=(',', ':'), ensure_ascii=False).encode(), 2)
    db.execute('INSERT OR REPLACE INTO cards VALUES(?,?,?)', (word, bit, data))


def extract(db, path):
    db.executescript("""
        DROP TABLE IF EXISTS cards;
        CREATE TABLE cards (word TEXT PRIMARY KEY, bits INTEGER, data BLOB) WITHOUT ROWID;
    """)
    extra_pos = {'name', 'phrase', 'proverb', 'contraction', 'particle', 'abbrev', 'contraction-form', 'contraction-verb'}
    with gzip.open(path) as lines:
        for i, line in enumerate(lines):
            row = json.loads(line)
            word = clean_title(row.get('word', ''))
            if row.get('lang_code') != 'en' or not word or not any(c.isalpha() for c in word):
                continue
            if row['pos'] not in POS and row['pos'] not in extra_pos:
                continue
            if len(word) > 960:
                print('Long title outside input limit:', len(word))
                continue
            card = entry(row)
            if card:
                put(db, word, card)
            if i % 100000 == 0:
                db.commit()
                print(i, 'entries scanned', flush=True)
    db.commit()


def wordnet(db, path):
    """Keep WordNet definitions separate, even when a Wiktionary sense looks similar."""
    import xml.etree.ElementTree as ET
    import collections
    members = collections.defaultdict(list)
    # Resolve relation targets by synset, including forward references.
    related = collections.defaultdict(list)
    with gzip.open(path) as stream:
        for _, node in ET.iterparse(stream):
            if node.tag == 'LexicalEntry':
                lemma = clean_title(node.find('Lemma').get('writtenForm'))
                for sense in node.findall('Sense'):
                    related[sense.get('synset')].append(lemma)
                node.clear()
            elif node.tag == 'Synset':
                node.clear()
    names = {}
    pos = {'n':'noun', 'v':'verb', 'a':'adj', 's':'adj', 'r':'adv'}
    count = 0
    with gzip.open(path) as stream:
        for _, node in ET.iterparse(stream):
            if node.tag == 'LexicalEntry':
                word = clean_title(node.find('Lemma').get('writtenForm'))
                for sense in node.findall('Sense'):
                    names[sense.get('id')] = word
                    opposite = [r.get('target') for r in sense.findall('SenseRelation')
                                if r.get('relType') == 'antonym']
                    members[sense.get('synset')].append((word, opposite))
                node.clear()
            elif node.tag == 'Synset':
                group = members.pop(node.get('id'), [])
                gloss = node.findtext('Definition')
                examples = [x.text for x in node.findall('Example') if x.text and not x.get('source')]
                for word, opposite in group:
                    if not gloss or not word:
                        continue
                    # Require the actual headword or a recorded inflection in the example.
                    previous = db.execute('SELECT data FROM cards WHERE word=?', (word,)).fetchone()
                    forms = {word.lower()}
                    part = pos[node.get('partOfSpeech')]
                    if previous:
                        for block in json.loads(zlib.decompress(previous[0])):
                            if block['pos'] == part:
                                forms.update(f.lower() for f in block.get('forms', []))
                    example = next((x for x in examples if len(x) <= 320 and
                                    any(re.search(r'(?<!\w)' + re.escape(f) + r'(?!\w)', x.lower())
                                        for f in forms)), None)
                    item = {'meaning':gloss, 'synset':node.get('id')}
                    for rel, label in [('hypernym','hypernyms'),('hyponym','hyponyms'),
                                       ('mero_part','meronyms'),('holo_part','holonyms')]:
                        targets = unique((name for r in node.findall("SynsetRelation")
                                          if r.get("relType") == rel for name in related[r.get("target")]
                                          if name != word), 12)
                        if targets:
                            item[label] = targets
                    if example and usable(example):
                        item['example'] = example
                    synonyms = unique((w for w, _ in group if w != word), 10)
                    antonyms = unique((names.get(x) for x in opposite), 10)
                    if synonyms:
                        item['synonyms'] = synonyms
                    if antonyms:
                        item['antonyms'] = antonyms
                    put(db, word, {'pos':part, 'senses':[item], 'source':'oewn'})
                    count += 1
                node.clear()
    db.commit()
    print(count, 'WordNet senses',flush=True)


def build():
    parser = argparse.ArgumentParser()
    parser.add_argument('--repack', action='store_true')
    parser.add_argument('--snapshot', action='store_true',
                        help='Use the already downloaded English-only archive for reproducible builds')
    parser.add_argument('--extract-only', action='store_true')
    args = parser.parse_args()
    WORK.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    raw = WORK / ('english.jsonl.gz' if args.snapshot else 'raw-wiktextract-data.jsonl.gz')
    oewn = WORK / 'oewn.xml.gz'
    db = sqlite3.connect(WORK / 'cards.sqlite')
    db.executescript('PRAGMA cache_size=-64000; PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;')
    if not args.repack:
        if args.snapshot and not raw.is_file():
            raise FileNotFoundError("Supply the archived english.jsonl.gz or use the default raw feed")
        download(RAW, raw)
        download(OEWN, oewn)
        extract(db, raw)
        wordnet(db, oewn)
    if not args.extract_only:
        package(db, raw)


CMU = '74790861f652b15e4ac49015a90074ad62a27690'


def add_indexes(db):
    for name in ('cmudict.dict', 'LICENSE'):
        download('https://raw.githubusercontent.com/cmusphinx/cmudict/' + CMU + '/' + name,
                 WORK / ('cmu-' + name))
    (OUT / 'CMU.txt').write_bytes((WORK / 'cmu-LICENSE').read_bytes())
    db.executescript("""
        CREATE TABLE book.sounds(word TEXT, code TEXT, rhyme TEXT, skeleton TEXT, phones INTEGER);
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
            db.execute('INSERT INTO book.sounds VALUES(?,?,?,?,?)', (word,code,rhyme,consonants,len(code)))
    db.executescript("""
        CREATE INDEX book.by_word ON sounds(word);
        CREATE INDEX book.by_rhyme ON sounds(rhyme);
        CREATE INDEX book.by_code ON sounds(code);
        CREATE INDEX book.by_consonants ON sounds(skeleton);
        CREATE INDEX book.by_length ON sounds(phones);
    """)
    for word, data in db.execute('SELECT word,data FROM main.cards WHERE puzzle(word)'):
        for item in json.loads(zlib.decompress(data)):
            for kind, field in enumerate(('synonyms','antonyms')):
                for target in (w for sense in item['senses'] for w in sense.get(field, [])):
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
    db.create_function('puzzle', 1, lambda w: int(bool(WORD.fullmatch(w))))
    db.create_function('fold', 1, fold)
    db.executescript("""
        PRAGMA book.journal_mode=OFF;
        PRAGMA book.synchronous=OFF;
        PRAGMA book.user_version=2;
        CREATE TABLE book.words(id INTEGER PRIMARY KEY, word TEXT NOT NULL UNIQUE,
            size INTEGER NOT NULL, tier INTEGER NOT NULL, bits INTEGER NOT NULL, signature TEXT NOT NULL);
        CREATE TABLE book.details(id INTEGER PRIMARY KEY, data BLOB NOT NULL);
        CREATE TABLE book.extra(word TEXT PRIMARY KEY, folded TEXT NOT NULL, data BLOB NOT NULL) WITHOUT ROWID;
        INSERT INTO book.extra SELECT word,fold(word),data FROM main.cards WHERE NOT puzzle(word);
        CREATE INDEX book.extra_lookup ON extra(folded);
        INSERT INTO book.words(word,size,tier,bits,signature)
        SELECT word,length(word),coalesce(tier,2),coalesce(bits,0),signature(word)
        FROM (SELECT word FROM main.levels UNION SELECT word FROM main.cards WHERE puzzle(word))
        LEFT JOIN main.levels USING(word) LEFT JOIN main.cards USING(word) ORDER BY word;
        INSERT INTO book.details SELECT id,data FROM book.words JOIN main.cards USING(word);
        CREATE INDEX book.length_idx ON words(size,word);
        CREATE INDEX book.tier_idx ON words(tier,word);
        CREATE INDEX book.anagram_idx ON words(signature);
    """)
    db.commit()
    extra = db.execute('SELECT count(*) FROM book.extra').fetchone()[0]
    print('Extra entries:', extra, 'longest puzzle entry:', db.execute(
        'SELECT max(size) FROM book.words').fetchone(), flush=True)
    add_indexes(db)
    assert db.execute('PRAGMA book.integrity_check').fetchone()[0] == 'ok'
    stats = dict(db.execute('SELECT tier, count(*) FROM book.words GROUP BY tier'))
    total = sum(stats.values())
    details = db.execute('SELECT count(*) FROM book.details').fetchone()[0]
    assert total > 100000 and details > 80000 and stats[0] > 40000
    print('Tiers', stats, 'Total', total, 'Cards', details, flush=True)
    db.close()
    source = hashlib.sha256()
    with raw.open('rb') as f:
        while block := f.read(1024 * 1024):
            source.update(block)
    oewn_hash = hashlib.sha256((WORK / 'oewn.xml.gz').read_bytes()).hexdigest()
    from compact import pack
    pack(output, dict(extra=extra, wordnet=OEWN, wordnetHash=oewn_hash, words=total,
                      cards=details, tiers=stats, source=SNAPSHOT if raw.name == "english.jsonl.gz" else RAW, sourceHash=source.hexdigest(), esdb=REV, cmudict=CMU))


if __name__ == '__main__':
    build()
