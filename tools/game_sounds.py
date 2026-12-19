"""Build or check v1 puzzle assets against Letterly's offline edition."""
import argparse
from pathlib import Path
import sqlite3

ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets"


def read(name):
    return (ASSETS / f"{name}-v1.txt").read_text(encoding="utf-8").splitlines()


def verify(db):
    targets = read("targets")
    lessons = [line.split("|") for line in read("practice")]
    if len(lessons) != 72 or any(len(row) != 6 or row[5].count("~") != 1 for row in lessons):
        raise ValueError("Expected 3 bands of 24 exercises with one blank each")
    exercises = [row[0] for row in lessons]
    for group in (targets, exercises):
        if not group or len(set(group)) != len(group):
            raise ValueError("Empty or duplicate entries")
        for word in group:
            if not db.execute("SELECT 1 FROM words WHERE word=?", (word,)).fetchone():
                raise ValueError(f"Missing dictionary word: {word}")
    for start in range(0, len(exercises), 24):
        band = exercises[start:start + 24]
        for word in band:
            if not any(other != word and set(word).intersection(other) for other in band):
                raise ValueError(f"No crossword partner for {word}")

    sounds = []
    for word in targets:
        rows = db.execute(
            "SELECT code,rhyme,skeleton FROM sounds WHERE word=? ORDER BY code", (word,)
        )
        sounds.extend("|".join((word, *row)) for row in rows)
    return targets, exercises, sounds


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("database", type=Path)
    parser.add_argument("--check", action="store_true", help="Compare without rewriting assets")
    args = parser.parse_args()
    db = sqlite3.connect(args.database.resolve().as_uri() + "?mode=ro", uri=True)
    try:
        targets, exercises, sounds = verify(db)
    finally:
        db.close()
    if args.check:
        if read("sounds") != sounds:
            parser.error("Packaged sounds differ from the dictionary")
    else:
        (ASSETS / "sounds-v1.txt").write_text("\n".join(sounds) + "\n", encoding="utf-8")
    print(len(targets), "targets,", len(exercises), "exercises,", len(sounds), "sound keys")


if __name__ == "__main__":
    main()
