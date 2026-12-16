"""Independent reader for the packed asset. Run directly to compare every byte with the build input."""
from functools import lru_cache
import json
import sqlite3
import zlib
from pathlib import Path


@lru_cache(maxsize=3)
def block(db, number):
    data, = db.execute("SELECT payload FROM blocks WHERE id=?", (number,)).fetchone()
    return zlib.decompress(data).split(b"\0")


def card(db, index):
    return json.loads(block(db, index // 128)[index % 128])


if __name__ == "__main__":
    work = Path(__file__).resolve().parents[1] / "build/lexicon"
    db = sqlite3.connect((work / "compact.sqlite").as_uri()+"?mode=ro",uri=True)
    db.execute("ATTACH DATABASE ? AS old",(str(work / "letterly.sqlite"),))
    for table, key in (("details","id"),("extra","word")):
        count = 0
        for name, idx, old in db.execute(f"SELECT a.{key},a.data,b.data FROM main.{table} a JOIN old.{table} b USING({key}) ORDER BY a.{key}"):
            assert block(db,idx//128)[idx%128] == zlib.decompress(old), name
            count += 1
        assert count == db.execute(f"SELECT count(*) FROM old.{table}").fetchone()[0]
        print(table, count, "cards matched",flush=True)
