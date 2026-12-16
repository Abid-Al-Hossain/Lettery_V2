"""Shared editorial filters. Never rewrite a contributor's sentence."""
import re

TOKENS = re.compile(r"[\w]+(?:[-'\u2019][\w]+)*")
LABEL = re.compile(r"^(?:this|that|it|here|there|these|those)\s+(?:is|are|was|were)\s+(?:an? |the |my |our |your )?[\w'-]+[.!?]?$", re.I)
BAD = re.compile(r"https?://|www\.|\[|\]|\{|\}|<|>|(?:\.\.\.)|\u2026|[\r\n\t]|(?:^|\s)(?:TODO|FIXME)\b")

def usable(text):
    if not text or not 20 <= len(text) <= 320 or BAD.search(text) or LABEL.match(text.strip()):
        return False
    tokens = TOKENS.findall(text)
    return 5 <= len(tokens) <= 44 and len(set(t.lower() for t in tokens)) >= 4

def illustrates(text, forms):
    if not usable(text):
        return False
    return any(f and re.search(r"(?<![\w'-])"+re.escape(f)+r"(?![\w'-])",text,re.I) for f in forms)
