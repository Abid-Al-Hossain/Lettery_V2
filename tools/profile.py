"""Reduce a physical API 34+ ART text dump to app-owned, unobfuscated rules."""
from pathlib import Path
import re
import sys

root = Path(__file__).resolve().parents[1]
rules = set()
for rule in Path(sys.argv[1]).read_text(encoding="utf8").splitlines():
    # Discard AndroidX, test harness classes, inline caches and D8-generated names.
    if not re.match(r"^[HSP]*Lcom/example/letterly/", rule):
        continue
    if any(x in rule for x in ("$$", "ExternalSynthetic", "Test;", "ReadmeScreens", "OfflineTest", "androidx/test/", "+", "->access$")):
        continue
    if "->" in rule and not re.fullmatch(r"[HSP]+L[\w/$]+;->[\w$<>-]+\([\w/$;\[]*\)[\w/$;\[]+",rule):
        continue
    rules.add(rule)
assert any("/Letterly;" in rule for rule in rules)
assert any("/WordRepository;" in rule for rule in rules)
output = root/"app/src/main/baseline-prof.txt"
output.write_text("\n".join(sorted(rules))+"\n",encoding="utf8")
print(len(rules), "app profile rules,",sum("->" in r for r in rules),"methods")
