#!/usr/bin/python3 -I
# Fetches the Lichess cloud evaluations for the positions of books/cloud.dat of Scid vs PC (the same
# positions as the chessdb.cn part, Patrick 15.11.2026) and writes them in the cache format of the app
# (CloudFeatures.kt / cloud.tcl): "L:<fen 4 fields> TAB time TAB {{pv} score depth} ...".
# One request per second; positions without a Lichess evaluation (404) are left out.
# usage: tools/prefill-lichess.py [cloud.dat] [out]   (default: build/extra-assets/books/...)
import sys, time, json, urllib.request, urllib.parse, urllib.error

src = sys.argv[1] if len(sys.argv) > 1 else "build/extra-assets/books/cloud.dat"
out = sys.argv[2] if len(sys.argv) > 2 else "app/src/main/assets/books/cloud-lichess.dat"
CASTLING = {"e1h1": "e1g1", "e1a1": "e1c1", "e8h8": "e8g8", "e8a8": "e8c8"}

keys = [line.split("\t")[0] for line in open(src, encoding="utf-8") if "\t" in line and not line.startswith("L:")]
lines, missing = [], 0
for i, fen in enumerate(keys):
    url = "https://lichess.org/api/cloud-eval?" + urllib.parse.urlencode({"fen": fen + " 0 1", "multiPv": 5})
    req = urllib.request.Request(url, headers={"User-Agent": "ScidPocket"})
    try:
        data = json.load(urllib.request.urlopen(req, timeout=15))
        pvs = []
        for pv in data.get("pvs", []):
            moves = " ".join(CASTLING.get(m, m) for m in pv["moves"].split())
            score = "#%d" % pv["mate"] if "mate" in pv else str(pv["cp"])
            pvs.append("{{%s} %s %d}" % (moves, score, data["depth"]))
        if pvs:
            lines.append("L:%s\t%d\t%s" % (fen, int(time.time()), " ".join(pvs)))
    except urllib.error.HTTPError as e:
        if e.code == 429:
            print("429: waiting a minute", flush=True)
            time.sleep(60)
        missing += 1
    except Exception as e:
        print("error", fen, e, flush=True)
        missing += 1
    if i % 20 == 0:
        print(i, "/", len(keys), flush=True)
    time.sleep(1.0)

open(out, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print("written", len(lines), "positions, without evaluation or failed:", missing)
