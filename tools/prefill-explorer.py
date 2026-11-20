#!/usr/bin/python3 -I
# Fetches the Lichess opening explorer for the positions of books/cloud.dat of Scid vs PC (the ~215
# positions that come with the app for chessdb.cn and Lichess Eval; Patrick 20.11.2026: the same for the
# other online databases) and writes them in the cache format of MastersExplorer.kt:
#   "<fen 4 fields> TAB time TAB compact"                     Lichess Masters (no token needed)
#   "G:blitz,rapid,classical/2000,2200,2500:<fen> TAB …"      Lichess Games, default filter (token needed)
# compact = moves (san, white, draws, black, avgRating) and best games (id, white, elo, black, elo, winner,
# year), separated by ASCII 0x1D (part), 0x1E (record), 0x1F (field) – exactly as MastersExplorer.encode.
# Lichess Games is fetched only when the environment variable LICHESS_TOKEN holds a personal token.
# One request per second.
# usage: [LICHESS_TOKEN=lip_…] tools/prefill-explorer.py [cloud.dat] [out]
import os, re, sys, time, json, urllib.request, urllib.parse, urllib.error

src = sys.argv[1] if len(sys.argv) > 1 else "build/extra-assets/books/cloud.dat"
out = sys.argv[2] if len(sys.argv) > 2 else "app/src/main/assets/books/explorer.dat"
token = os.environ.get("LICHESS_TOKEN", "").strip()
PART, REC, FLD = "\x1d", "\x1e", "\x1f"
GAMES_FILTER = "blitz,rapid,classical/2000,2200,2500"      # MastersExplorer.DEFAULT_SPEEDS / DEFAULT_RATINGS


def clean(s):
    return re.sub("[\x1d\x1e\x1f\t\n\r]", " ", s or "")


def encode(o):
    moves = REC.join(FLD.join([m.get("san", ""), str(m.get("white", 0)), str(m.get("draws", 0)),
                               str(m.get("black", 0)), str(m.get("averageRating", 0))]) for m in o.get("moves", []))
    games = REC.join(FLD.join([g.get("id", ""), clean((g.get("white") or {}).get("name")), str((g.get("white") or {}).get("rating", 0)),
                               clean((g.get("black") or {}).get("name")), str((g.get("black") or {}).get("rating", 0)),
                               g.get("winner") or "", str(g.get("year", 0))]) for g in o.get("topGames", []))
    return moves + PART + games


def fetch(url):
    headers = {"User-Agent": "ScidPocket"}
    if token:
        headers["Authorization"] = "Bearer " + token
    for attempt in range(3):
        try:
            return json.load(urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=20))
        except urllib.error.HTTPError as e:
            if e.code == 429:
                print("429: waiting a minute", flush=True)
                time.sleep(60)
                continue
            raise
    raise IOError("429 three times")


keys = [line.split("\t")[0] for line in open(src, encoding="utf-8") if "\t" in line and not line.startswith(("L:", "G:"))]
sources = [("", "https://explorer.lichess.org/masters?moves=20&topGames=15&fen=")]
if token:
    sources.append(("G:" + GAMES_FILTER + ":", "https://explorer.lichess.org/lichess?moves=20&topGames=4&recentGames=0"
                    "&speeds=blitz,rapid,classical&ratings=2000,2200,2500&fen="))
else:
    print("no LICHESS_TOKEN: only Lichess Masters", flush=True)

lines, failed = [], 0
for prefix, base in sources:
    for i, fen in enumerate(keys):
        try:
            o = fetch(base + urllib.parse.quote(fen + " 0 1"))
            if o.get("moves"):
                lines.append("%s%s\t%d\t%s" % (prefix, fen, int(time.time()), encode(o)))
        except Exception as e:
            print("error", prefix, fen, e, flush=True)
            failed += 1
        if i % 20 == 0:
            print(prefix or "M:", i, "/", len(keys), flush=True)
        time.sleep(1.0)

open(out, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print("written", len(lines), "entries to", out, "- failed:", failed)
