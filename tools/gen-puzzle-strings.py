#!/usr/bin/python3 -I
# Writes the texts of the puzzle trainer (theme names and descriptions, categories, feedback) as
# Android resources, taken from the translations of the Lichess app (GPL-3.0, like this app):
#   ref/lichess-mobile/lib/l10n/app_en_US.arb and app_de.arb
# Output: app/src/main/res/values/puzzle_strings.xml and values-de/puzzle_strings.xml
# The theme keys are written as the untranslated array "puzzle_theme_keys"; the names and
# descriptions are arrays in the same order. Categories as in lichess-mobile
# lib/src/model/puzzle/puzzle_theme.dart (puzzleThemeCategoriesProvider).
# usage: tools/gen-puzzle-strings.py   (from the project folder)
import json, os, re

ARB = "ref/lichess-mobile/lib/l10n/app_%s.arb"
LANGS = {"values": "en_US", "values-de": "de", "values-fr": "fr", "values-es": "es", "values-it": "it",
         "values-nl": "nl", "values-sv": "sv", "values-nb": "nb", "values-pl": "pl", "values-cs": "cs",
         "values-hu": "hu", "values-ru": "ru", "values-el": "el", "values-pt": "pt", "values-pt-rBR": "pt_BR",
         "values-tr": "tr", "values-zh-rCN": "zh", "values-fi": "fi"}
# Serbian is left out: the Lichess texts are Cyrillic, the app uses Latin script (English is shown).

CATEGORIES = [
    ("puzzleRecommended", ["mix"]),
    ("puzzlePhases", ["opening", "middlegame", "endgame", "rookEndgame", "bishopEndgame", "pawnEndgame",
                      "knightEndgame", "queenEndgame", "queenRookEndgame"]),
    ("puzzleMotifs", ["advancedPawn", "attackingF2F7", "capturingDefender", "discoveredAttack", "doubleCheck",
                      "exposedKing", "fork", "hangingPiece", "kingsideAttack", "pin", "queensideAttack",
                      "sacrifice", "skewer", "trappedPiece"]),
    ("puzzleAdvanced", ["attraction", "clearance", "collinearMove", "discoveredCheck", "defensiveMove",
                        "deflection", "interference", "intermezzo", "quietMove", "xRayAttack", "zugzwang"]),
    ("puzzleMates", ["mate", "mateIn1", "mateIn2", "mateIn3", "mateIn4", "mateIn5"]),
    ("puzzleMateThemes", ["anastasiaMate", "arabianMate", "backRankMate", "balestraMate", "blindSwineMate",
                          "bodenMate", "cornerMate", "doubleBishopMate", "dovetailMate", "epauletteMate",
                          "hookMate", "killBoxMate", "pillsburysMate", "morphysMate", "operaMate",
                          "swallowstailMate", "triangleMate", "vukovicMate", "smotheredMate"]),
    ("puzzleSpecialMoves", ["castling", "enPassant", "promotion", "underPromotion"]),
    ("puzzleGoals", ["equality", "advantage", "crushing", "mate"]),
    ("puzzleLengths", ["oneMove", "short", "long", "veryLong"]),
    ("puzzleOrigin", ["master", "masterVsMaster", "superGM"]),
]

TEXTS = {
    "puzzle_not_the_move": "puzzleNotTheMove", "puzzle_try_something_else": "puzzleTrySomethingElse",
    "puzzle_best_move": "puzzleBestMove", "puzzle_keep_going": "puzzleKeepGoing", "puzzle_your_turn": "yourTurn",
    "puzzle_find_white": "puzzleFindTheBestMoveForWhite", "puzzle_find_black": "puzzleFindTheBestMoveForBlack",
    "puzzle_success": "puzzlePuzzleSuccess", "puzzle_complete": "puzzlePuzzleComplete",
    "puzzle_hint": "getAHint", "puzzle_solution": "viewTheSolution", "puzzle_continue": "puzzleContinueTraining",
    "puzzle_analysis": "analysis", "puzzle_difficulty": "puzzleDifficultyLevel",
    "puzzle_easiest": "puzzleEasiest", "puzzle_easier": "puzzleEasier", "puzzle_normal": "puzzleNormal",
    "puzzle_harder": "puzzleHarder", "puzzle_hardest": "puzzleHardest",
    "puzzle_jump_next": "puzzleJumpToNextPuzzleImmediately", "puzzle_themes_title": "puzzlePuzzleThemes",
    "puzzle_rating_x": "puzzleRatingX", "puzzle_history": "puzzleHistory",
    "puzzle_rating_unchanged": "puzzleYourPuzzleRatingWillNotChange",
    "puzzle_failed": "puzzleFailed", "puzzle_solved": "puzzleSolved",
}


def esc(s):
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"')
    return re.sub(r"\{\w+\}", "%1$s", s)


def cap(key):
    return "puzzleTheme" + key[0].upper() + key[1:]


# Descriptions the Lichess app does not have (own text).
FALLBACK = {
    ("en_US", "promotion"): "Promote one of your pawns to a queen or another piece.",
    ("de", "promotion"): "Einer deiner Bauern wird umgewandelt, in eine Dame oder eine andere Figur.",
}


def description(d, key, lang):
    if (lang, key) in FALLBACK:
        return FALLBACK[(lang, key)]
    if ("en_US", key) in FALLBACK and not any(x.startswith(cap(key)) and x.endswith("Description") for x in d.get("__own__", ())):
        return FALLBACK[("en_US", key)]
    # Lichess renamed a few description keys (fork: puzzleThemeForkOpposingPiecesDescription).
    k = cap(key) + "Description"
    if k in d:
        return d[k]
    base = cap(key)
    # also Pillsbury's / Morphy's mate: puzzleThemePillsburyMateRookAndBishopDescription
    stems = [base, base[:-5] if base.endswith("sMate") else base]
    alt = [x for x in d if x.endswith("Description") and any(x.startswith(st) for st in stems)]
    if not alt:
        raise SystemExit("no description for " + key)
    return d[alt[0]]


keys = []
for _, ks in CATEGORIES:
    for k in ks:
        if k not in keys:
            keys.append(k)

for folder, lang in LANGS.items():
    # texts missing in a translation are taken from English
    own = json.load(open(ARB % lang, encoding="utf-8"))
    d = dict(json.load(open(ARB % "en_US", encoding="utf-8")))
    d.update(own)
    d["__own__"] = list(own)
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           "<!-- Generated by tools/gen-puzzle-strings.py from the translations of the Lichess app. Do not edit. -->",
           "<resources>"]
    if folder == "values":
        out.append('    <string-array name="puzzle_theme_keys" translatable="false">')
        out += ["        <item>%s</item>" % k for k in keys]
        out.append("    </string-array>")
        out.append('    <string-array name="puzzle_category_sizes" translatable="false">')
        out += ["        <item>%d</item>" % len(ks) for _, ks in CATEGORIES]
        out.append("    </string-array>")
        out.append('    <string-array name="puzzle_category_keys" translatable="false">')
        out += ["        <item>%s</item>" % k for _, ks in CATEGORIES for k in ks]
        out.append("    </string-array>")
    out.append('    <string-array name="puzzle_theme_names">')
    out += ["        <item>%s</item>" % esc(d[cap(k)]) for k in keys]
    out.append("    </string-array>")
    out.append('    <string-array name="puzzle_theme_descriptions">')
    out += ["        <item>%s</item>" % esc(description(d, k, lang)) for k in keys]
    out.append("    </string-array>")
    out.append('    <string-array name="puzzle_categories">')
    out += ["        <item>%s</item>" % esc(d[c]) for c, _ in CATEGORIES]
    out.append("    </string-array>")
    for name, key in TEXTS.items():
        out.append('    <string name="%s">%s</string>' % (name, esc(d[key])))
    out.append("</resources>")
    path = "app/src/main/res/%s/puzzle_strings.xml" % folder
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "w", encoding="utf-8").write("\n".join(out) + "\n")
    print(path, len(keys), "themes")
