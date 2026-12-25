// Test program for the PC: the same code as on the phone, without JNI.
//   hosttest info  <base>               number of games, description, core version
//   hosttest list  <base> <first> <n>   header lines (index|date|white|black|result|elo|plies|event)
//   hosttest pgn   <base> <index>       one game as PGN
//   hosttest pgns  <base> <file>        PGN of every game number listed in <file> (from 0), each followed by a line =====
//   hosttest dump  <base> [step]        every step-th game: line "#<index> <plies>", the PGN, a line =====  (for tools/masstest.sh)
//   hosttest copy  <src> <dst> [step]   creates <dst> and saves every step-th game of <src> into it (via PGN text)
//   hosttest save  <base> <index|-1> <pgnfile>   saves the PGN text of the file as game <index> (-1 = append)
//   hosttest flag  <base> <index> <flag> <0|1>
//   hosttest import <base> <pgnfile>    appends all games of the PGN file (creates <base> if it is not there)
//   hosttest tree  <base> <fen>         opening tree of the position
//   hosttest selftest <empty folder>    imports games that the old core damaged and compares the result
//   hosttest all   <base> [step]        decodes every step-th game, prints a checksum (speed and crash test)
#include "scid_api.h"

#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <vector>

using namespace scidapi;

static uint32_t rd(const std::string& s, size_t& p, int n) {
    uint32_t v = 0;
    for (int i = 0; i < n; i++) v |= (uint32_t)(unsigned char)s[p++] << (8 * i);
    return v;
}
static std::string rdStr(const std::string& s, size_t& p) {
    uint32_t n = rd(s, p, 2);
    std::string r = s.substr(p, n);
    p += n;
    return r;
}

// Games that the core of Scid vs PC r3775 damaged or lost (corrected in Scid vs Qt).
static int selftest(const std::string& dir) {
    const std::string tags = "[Event \"E\"]\n[Site \"?\"]\n[Date \"2020.01.01\"]\n[Round \"1\"]\n[White \"A\"]\n[Black \"B\"]\n[Result \"1-0\"]\n\n";
    std::string vars, vars2, commas;
    for (int i = 0; i < 256; i++) { vars += "(1. d4 d5) "; vars2 += "( 1.d4 d5 ) "; }
    for (int i = 0; i < 126; i++) commas += "a,";
    const std::string longText(20000, 'x');
    struct Case { const char* name; std::string pgn; std::vector<std::string> want; };
    const std::vector<Case> cases = {
        {"tight", tags + "1.e4{gut}e5 2.Nf3$1(2.f4 exf4)Nc6 3.Bb5 1-0\n", {"{gut}", "e5", "( 2.f4 exf4 )", "Nc6 3.Bb5 1-0"}},
        {"illegal-in-variation", tags + "1. e4 (1. d4 Ke4 2. c4) 1... e5 2. Nf3 Nc6 1-0\n", {"e5 2.Nf3 Nc6 1-0"}},
        {"en-passant", tags + "1. e4 a6 2. e5 d5 3. exd6e.p. exd6 4. d4 1-0\n", {"3.exd6 exd6 4.d4 1-0"}},
        {"tags-in-one-line", "[Event \"E\"] [White \"Karl\"] [Black \"Otto\"] [Result \"1-0\"]\n\n1. e4 e5 1-0\n", {"[White \"Karl\"]", "[Black \"Otto\"]", "[Result \"1-0\"]"}},
        {"long-comment", tags + "1. e4 {" + longText + "} e5 1-0\n", {longText}},
        {"256-variations", tags + "1. e4 " + vars + "e5 2. Nf3 1-0\n", {vars2 + "1...e5 2.Nf3 1-0"}},
        {"many-commas", "[Event \"E\"]\n[White \"" + commas + "\"]\n[Black \"B\"]\n[Result \"1-0\"]\n\n1. e4 e5 1-0\n", {"1.e4 e5 1-0"}},
        {"brace-in-comment", tags + "1. e4 ; a } b\ne5 2. Nf3 1-0\n", {"e5 2.Nf3 1-0"}},
        {"byte-order-mark", "\xEF\xBB\xBF" + tags + "1. e4 e5 1-0\n", {"[White \"A\"]", "1.e4 e5 1-0"}},
    };
    int bad = 0;
    for (const Case& c : cases) {
        const std::string base = dir + "/" + c.name;
        std::ofstream(base + ".pgn", std::ios::binary) << c.pgn;
        std::string out, warn;
        try {
            Db::create(base);
            Db* db = Db::open(base, false);
            if (db->importPgn(base + ".pgn", &warn) == 1) db->gamePgn(0, out);
            const std::string first = out;
            // once more by the way of the app: PGN text, save, read
            out.clear();
            db->gamePgn(db->saveGame(-1, first, &warn), out);
            // the name with too many commas is cut off, its last character may differ
            if (first != out && c.pgn.find(commas) == std::string::npos) out = "SECOND SAVE DIFFERS " + out;
            delete db;
        } catch (const Error& e) { out = "ERROR " + e.what; }
        bool ok = out.compare(0, 6, "SECOND") != 0;
        for (const std::string& w : c.want) ok = ok && out.find(w) != std::string::npos;
        printf("%-22s %s\n", c.name, ok ? "ok" : "BAD");
        if (!ok) { bad++; printf("   %.500s\n", out.c_str()); }
    }
    printf("%s\n", bad ? "FAILED" : "all ok");
    return bad ? 1 : 0;
}

int main(int argc, char** argv) {
    if (argc < 3) { fprintf(stderr, "usage: hosttest info|list|pgn|all <base> ...\n"); return 2; }
    try {
        std::string cmd = argv[1];
        if (cmd == "selftest") return selftest(argv[2]);
        if (cmd == "copy" && argc >= 4) {
            Db* src = Db::open(argv[2], true);
            Db::create(argv[3]);
            Db* dst = Db::open(argv[3], false);
            // copy <src> <dst> [step] [limit]: limit = only the first games (puzzle package of the app)
            uint32_t step = argc >= 5 ? atoi(argv[4]) : 1, n = src->gameCount(), done = 0, warned = 0;
            if (argc >= 6 && (uint32_t)atoi(argv[5]) < n) n = atoi(argv[5]);
            auto t0 = std::chrono::steady_clock::now();
            std::string pgn, warn;
            for (uint32_t g = 0; g < n; g += step) {
                src->gamePgn(g, pgn);
                warn.clear();
                dst->saveGame(-1, pgn, &warn);
                if (!warn.empty() && warned++ < 5) fprintf(stderr, "game %u: %s\n", g, warn.c_str());
                done++;
            }
            double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count();
            printf("games copied: %u (with parser warnings: %u), %.0f ms\n", done, warned, ms);
            delete dst;
            delete src;
            return 0;
        }
        if (cmd == "import" && argc >= 4) {
            try { Db::create(argv[2]); } catch (const Error&) {}
            Db* dst = Db::open(argv[2], false);
            std::string warn;
            auto t0 = std::chrono::steady_clock::now();
            uint32_t n = dst->importPgn(argv[3], &warn);
            double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count();
            printf("imported %u games in %.0f ms, games now: %u\n", n, ms, dst->gameCount());
            if (!warn.empty()) printf("warnings: %.2000s\n", warn.c_str());
            delete dst;
            return 0;
        }
        const bool writing = cmd == "save" || cmd == "flag";
        Db* db = Db::open(argv[2], !writing);
        if (cmd == "info") {
            printf("games: %u\ndescription: %s\ncore: %s\n", db->gameCount(), db->description().c_str(), coreVersion().c_str());
        } else if (cmd == "list" && argc >= 5) {
            std::string buf;
            db->headers(atoi(argv[3]), atoi(argv[4]), buf);
            size_t p = 0;
            static const char* res[] = {"*", "1-0", "0-1", "1/2-1/2"};
            while (p < buf.size()) {
                uint32_t g = rd(buf, p, 4), date = rd(buf, p, 4), we = rd(buf, p, 2), be = rd(buf, p, 2);
                uint32_t r = rd(buf, p, 1); p += 3;
                uint32_t plies = rd(buf, p, 2); rd(buf, p, 2); rd(buf, p, 4);
                std::string w = rdStr(buf, p), b = rdStr(buf, p), ev = rdStr(buf, p), site = rdStr(buf, p), round = rdStr(buf, p), eco = rdStr(buf, p);
                printf("%u|%04u.%02u.%02u|%s|%s|%s|%u|%u|%u|%s|%s\n", g, date >> 9, (date >> 5) & 15, date & 31,
                       w.c_str(), b.c_str(), res[r & 3], we, be, plies, eco.c_str(), ev.c_str());
            }
        } else if (cmd == "pgn" && argc >= 4) {
            std::string pgn;
            db->gamePgn(atoi(argv[3]), pgn);
            fputs(pgn.c_str(), stdout);
        } else if (cmd == "pgns" && argc >= 4) {
            FILE* f = fopen(argv[3], "r");
            if (!f) { fprintf(stderr, "cannot read %s\n", argv[3]); return 2; }
            unsigned g;
            std::string pgn;
            while (fscanf(f, "%u", &g) == 1) {
                db->gamePgn(g, pgn);
                fputs(pgn.c_str(), stdout);
                fputs("\n=====\n", stdout);
            }
            fclose(f);
        } else if (cmd == "dump") {
            uint32_t step = argc >= 4 ? atoi(argv[3]) : 1, n = db->gameCount();
            std::string pgn, hdr;
            for (uint32_t g = 0; g < n; g += step) {
                hdr.clear();
                db->headers(g, 1, hdr);
                size_t p = 16;                       // offset of numHalfMoves in the packed record
                printf("#%u %u\n", g, rd(hdr, p, 2));
                db->gamePgn(g, pgn);
                fputs(pgn.c_str(), stdout);
                fputs("\n=====\n", stdout);
            }
        } else if (cmd == "save" && argc >= 5) {
            FILE* f = fopen(argv[4], "rb");
            if (!f) { fprintf(stderr, "cannot read %s\n", argv[4]); return 2; }
            std::string pgn, warn;
            char buf[65536];
            size_t k;
            while ((k = fread(buf, 1, sizeof buf, f)) > 0) pgn.append(buf, k);
            fclose(f);
            uint32_t g = db->saveGame(atoll(argv[3]), pgn, &warn);
            printf("saved as game %u, games now: %u\n", g, db->gameCount());
            if (!warn.empty()) printf("warnings: %s\n", warn.c_str());
        } else if (cmd == "tree" && argc >= 4) {
            std::string out;
            auto t0 = std::chrono::steady_clock::now();
            db->tree(argv[3], out);
            double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count();
            fputs(out.c_str(), stdout);
            fprintf(stderr, "%.0f ms\n", ms);
        } else if (cmd == "search" && argc >= 4) {
            // search <base> "key=value;key=value": number of matches and the first ten game numbers
            std::string params = argv[3];
            for (char& c : params) if (c == ';') c = '\n';
            auto t0 = std::chrono::steady_clock::now();
            std::vector<uint32_t> r = db->search(params, {});
            double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count();
            printf("%zu", r.size());
            for (size_t i = 0; i < r.size() && i < 10; i++) printf(" %u", r[i] + 1);
            printf("\n");
            fprintf(stderr, "%.0f ms\n", ms);
        } else if (cmd == "names" && argc >= 5) {
            fputs(db->nameMatches(atoi(argv[3]), argv[4], 10).c_str(), stdout);
        } else if (cmd == "flag" && argc >= 6) {
            db->setFlag(atoi(argv[3]), atoi(argv[4]), atoi(argv[5]) != 0);
        } else if (cmd == "all") {
            uint32_t step = argc >= 4 ? atoi(argv[3]) : 1, n = db->gameCount(), done = 0;
            unsigned long long sum = 0, bytes = 0;
            auto t0 = std::chrono::steady_clock::now();
            std::string pgn;
            for (uint32_t g = 0; g < n; g += step) {
                db->gamePgn(g, pgn);
                for (unsigned char c : pgn) sum = sum * 131 + c;
                bytes += pgn.size();
                done++;
            }
            double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count();
            printf("games decoded: %u, pgn bytes: %llu, checksum: %016llx, %.0f ms\n", done, bytes, sum, ms);
        } else {
            fprintf(stderr, "bad command\n");
            return 2;
        }
        delete db;
    } catch (const Error& e) {
        fprintf(stderr, "ERROR %d: %s\n", e.code, e.what.c_str());
        return 1;
    }
    return 0;
}
