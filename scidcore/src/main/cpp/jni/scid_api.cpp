#include "scid_api.h"

#include "common.h"
#include "index.h"
#include "namebase.h"
#include "gfile.h"
#include "game.h"
#include "textbuf.h"
#include "misc.h"
#include "tokens.h"
#include "dstring.h"
#include "mfile.h"
#include "stored.h"
#include "matsig.h"
#include "position.h"

#include <algorithm>
#include <cstdio>
#include <vector>
#include <cstring>
#include <thread>
#include <string>
#include <sys/stat.h>
#include <strings.h>

// The Scid core is used unchanged. PgnParser always guesses the character set of its input,
// separately for every game, and "converts" the tags and comments when the guess is not UTF-8.
// With only a few non-ASCII letters in a game the guess is often wrong, and valid UTF-8 names
// are damaged (seen with Scid vs PC r3772 itself: "Kristinsson, Jón" becomes Thai letters).
// The parser has no switch for this, only two private pointers. To turn the guessing off for
// text that is valid UTF-8, this one file sees them as public. All headers that pgnparse.h
// includes are included above first, so the define touches nothing but class PgnParser.
#define private public
#include "pgnparse.h"
#undef private

namespace scidapi {

struct DbImpl {
    Index idx;
    NameBase nb;
    GFile gf;
    ByteBuffer bbuf;
    TextBuffer tbuf;
    Game* game = nullptr;
    bool idxOpen = false, gfOpen = false;
    // Highest Elo of each player in the base (NameBase::AddElo), as Scid vs PC computes it when it
    // opens a base (recalcFlagCounts in tkscid.cpp). Searched games without Elo use it.
    bool peakElo = false;

    ~DbImpl() {
        if (gfOpen) gf.Close();
        if (idxOpen) idx.CloseIndexFile();
        nb.Clear();
        delete game;
    }
};

static void check(errorT err, const char* what) {
    if (err != OK) throw Error{(int)err, what};
}

static bool endsWith(const std::string& s, const char* suffix) {
    size_t n = strlen(suffix);
    return s.size() >= n && s.compare(s.size() - n, n, suffix) == 0;
}

Db* Db::open(const std::string& path, bool readOnly) {
    std::string base = path;
    for (const char* suffix : {INDEX_SUFFIX, GFILE_SUFFIX, NAMEBASE_SUFFIX}) {
        if (endsWith(base, suffix)) { base.resize(base.size() - strlen(suffix)); break; }
    }
    if (base.empty() || base.size() > 480) throw Error{ERR_BadArgument, "bad database path"};

    Db* db = new Db;
    db->basePath_ = base;
    db->readOnly_ = readOnly;
    DbImpl* d = db->d_ = new DbImpl;
    try {
        const fileModeT mode = readOnly ? FMODE_ReadOnly : FMODE_Both;
        d->idx.SetFileName(base.c_str());
        d->nb.SetFileName(base.c_str());
        check(d->idx.OpenIndexFile(mode), "cannot open index file (.si4)");
        d->idxOpen = true;
        check(d->nb.ReadNameFile(), "cannot read name file (.sn4)");
        check(d->gf.Open(base.c_str(), mode), "cannot open game file (.sg4)");
        d->gfOpen = true;
        d->bbuf.SetBufferSize(BBUF_SIZE);
        d->tbuf.SetBufferSize(TBUF_SIZE);
        d->game = new Game;
        // A crash while saving can leave the temporary name file behind (see writeNameFileAtomic).
        if (!readOnly) remove((base + ".tmp" + NAMEBASE_SUFFIX).c_str());
    } catch (...) {
        delete db;
        throw;
    }
    return db;
}

Db::~Db() { delete d_; }

// Follows sc_createbase() in tkscid.cpp of Scid vs PC.
void Db::create(const std::string& path) {
    std::string base = path;
    if (endsWith(base, INDEX_SUFFIX)) base.resize(base.size() - strlen(INDEX_SUFFIX));
    if (base.empty() || base.size() > 480) throw Error{ERR_BadArgument, "bad database path"};
    struct stat st;
    for (const char* suffix : {INDEX_SUFFIX, GFILE_SUFFIX, NAMEBASE_SUFFIX}) {
        if (stat((base + suffix).c_str(), &st) == 0) throw Error{ERROR_Exists, "database already exists"};
    }
    Index idx;
    NameBase nb;
    GFile gf;
    idx.SetFileName(base.c_str());
    idx.SetDescription("");
    nb.SetFileName(base.c_str());
    check(idx.CreateIndexFile(FMODE_Both), "cannot create index file (.si4)");
    idx.WriteHeader();
    errorT err = nb.WriteNameFile();
    if (err == OK) err = gf.Create(base.c_str(), FMODE_Both);
    if (err == OK) gf.Close();
    idx.CloseIndexFile();
    check(err, "cannot create name or game file");
}

// The core rewrites the whole name file in place. To survive a crash in the middle, write it
// under another name first and then rename it over the old file (rename is atomic).
void Db::writeNameFileAtomic() {
    const std::string tmpBase = basePath_ + ".tmp";
    d_->nb.SetFileName(tmpBase.c_str());
    errorT err = d_->nb.WriteNameFile();
    d_->nb.SetFileName(basePath_.c_str());
    const std::string tmpFile = tmpBase + NAMEBASE_SUFFIX;
    if (err != OK) { remove(tmpFile.c_str()); throw Error{(int)err, "cannot write name file (.sn4)"}; }
    if (rename(tmpFile.c_str(), (basePath_ + NAMEBASE_SUFFIX).c_str()) != 0) {
        remove(tmpFile.c_str());
        throw Error{ERROR_FileWrite, "cannot replace name file (.sn4)"};
    }
}

static bool isValidUtf8(const std::string& s) {
    const unsigned char* p = (const unsigned char*)s.data();
    const unsigned char* end = p + s.size();
    while (p < end) {
        unsigned c = *p++;
        if (c < 0x80) continue;
        int n;
        unsigned min;
        if ((c & 0xE0) == 0xC0) { n = 1; min = 0x80; c &= 0x1F; }
        else if ((c & 0xF0) == 0xE0) { n = 2; min = 0x800; c &= 0x0F; }
        else if ((c & 0xF8) == 0xF0) { n = 3; min = 0x10000; c &= 0x07; }
        else return false;
        if (end - p < n) return false;
        for (int i = 0; i < n; i++) {
            if ((*p & 0xC0) != 0x80) return false;
            c = (c << 6) | (*p++ & 0x3F);
        }
        if (c < min || c > 0x10FFFF || (c >= 0xD800 && c <= 0xDFFF)) return false;
    }
    return true;
}

// See the comment at the include of pgnparse.h. The parser checks both pointers for NULL.
static void noCharsetGuessing(PgnParser& parser) {
    delete parser.CharConverter;
    parser.CharConverter = NULL;
    parser.CharDetector = NULL;
}

// Follows sc_savegame() and sc_game_save() in tkscid.cpp of Scid vs PC, with one difference in
// the order of the disk writes (game data, then names, then index entry, then index header),
// so that a crash at any point leaves a database that still opens:
//   - before the index entry is written, the index still points to the old data only;
//   - names are written before the index entry that refers to them.
uint32_t Db::saveGame(int64_t index, const std::string& pgn, std::string* warnings) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (readOnly_) throw Error{ERR_ReadOnly, "database is open read-only"};
    if (index >= 0 && (uint64_t)index >= d_->idx.GetNumGames()) throw Error{ERR_BadArgument, "game number out of range"};

    // PGN text -> Game (as sc_game_import does: text without tags is read as moves only)
    Game* game = d_->game;
    game->Clear();
    const bool utf8 = isValidUtf8(pgn);
    PgnParser parser(pgn.c_str());
    if (utf8) noCharsetGuessing(parser);
    errorT err = parser.ParseGame(game);
    if (err == ERROR_NotFound) {
        game->Clear();
        parser.Reset(pgn.c_str());
        if (utf8) noCharsetGuessing(parser);
        parser.SetEndOfInputWarnings(false);
        parser.SetResultWarnings(false);
        err = parser.ParseMoves(game);
    }
    check(err, "cannot read PGN text");
    if (warnings && parser.ErrorCount() > 0) *warnings = parser.ErrorMessages();
    return storeGame(index, true);
}

// Stores d_->game. index < 0: append. finish = false leaves out the name file and the index
// header (used by importPgn, which writes them once at the end).
uint32_t Db::storeGame(int64_t index, bool finish) {
    d_->peakElo = false;           // a saved game may bring a new highest Elo
    Index& idx = d_->idx;
    NameBase& nb = d_->nb;
    Game* game = d_->game;
    const bool replaceMode = index >= 0;
    errorT err;
    d_->bbuf.Empty();
    IndexEntry iE;
    iE.Init();
    err = game->Encode(&d_->bbuf, &iE);
    if (err == ERROR_GameFull) throw Error{(int)err, "game is too long to be stored"};
    check(err, "cannot encode game");

    gameNumberT gNumber = 0;
    IndexEntry oldCopy;
    if (replaceMode) {
        gNumber = (gameNumberT)index;
        oldCopy = *idx.FetchEntry(gNumber);
        // Encode computes flags; keep the user-settable flags of the old game.
        char flags[32];
        oldCopy.GetFlagStr(flags, NULL);
        iE.SetFlagStr(flags);
    } else {
        check(idx.AddGame(&gNumber, &iE, false), "database is full (maximum number of games)");
    }
    // AddGame has counted the new game in memory. If anything below fails, take it back: otherwise the
    // next index header (written by the import at its end, or by the next save) promises a game whose entry
    // was never written (review 25.12.2026, F5).
    auto writeAll = [&]() {
        d_->bbuf.BackToStart();
        uint offset = 0;
        check(d_->gf.AddGame(&d_->bbuf, &offset), "cannot write game file (.sg4)");
        iE.SetOffset(offset);
        iE.SetLength(d_->bbuf.GetByteCount());

        struct NameSpec { nameT type; const char* str; const char* what; };
        const NameSpec names[5] = {
            {NAME_PLAYER, game->GetWhiteStr(), "too many player names"},
            {NAME_PLAYER, game->GetBlackStr(), "too many player names"},
            {NAME_EVENT, game->GetEventStr(), "too many event names"},
            {NAME_SITE, game->GetSiteStr(), "too many site names"},
            {NAME_ROUND, game->GetRoundStr(), "too many round names"},
        };
        idNumberT ids[5];
        for (int i = 0; i < 5; i++) {
            const char* str = names[i].str ? names[i].str : "?";
            if (nb.AddName(names[i].type, str, &ids[i]) == ERROR_NameBaseFull) throw Error{ERROR_NameBaseFull, names[i].what};
            nb.IncFrequency(names[i].type, ids[i], 1);
        }
        iE.SetWhite(ids[0]);
        iE.SetBlack(ids[1]);
        iE.SetEvent(ids[2]);
        iE.SetSite(ids[3]);
        iE.SetRound(ids[4]);
        if (replaceMode) {
            nb.IncFrequency(NAME_PLAYER, oldCopy.GetWhite(), -1);
            nb.IncFrequency(NAME_PLAYER, oldCopy.GetBlack(), -1);
            nb.IncFrequency(NAME_EVENT, oldCopy.GetEvent(), -1);
            nb.IncFrequency(NAME_SITE, oldCopy.GetSite(), -1);
            nb.IncFrequency(NAME_ROUND, oldCopy.GetRound(), -1);
        }

        if (finish) {
            // the game data must be on disk before the index points to it (F4: the error was not reported)
            check(d_->gf.FlushAll(), "cannot write game file (.sg4)");
            writeNameFileAtomic();
        }
        check(idx.WriteEntries(&iE, gNumber, 1), "cannot write index file (.si4)");
        if (finish) check(idx.WriteHeader(), "cannot write index header (.si4)");
    };
    try {
        writeAll();
    } catch (...) {
        if (!replaceMode) idx.DropLastGame();
        throw;
    }
    treeCache_.clear();
    treeCacheOrder_.clear();
    return gNumber;
}

// True if the whole file is valid UTF-8 (read in pieces, so that huge files need no memory).
static bool fileIsUtf8(const std::string& path) {
    FILE* f = fopen(path.c_str(), "rb");
    if (!f) return false;
    std::string buf, rest;
    buf.resize(1 << 20);
    bool ok = true;
    while (ok) {
        size_t n = fread(&buf[0], 1, buf.size(), f);
        if (n == 0) break;
        std::string chunk = rest + buf.substr(0, n);
        // Do not cut a character in two: keep an unfinished one at the end for the next round.
        size_t cut = chunk.size();
        for (int back = 1; back <= 4 && back <= (int)chunk.size(); back++) {
            unsigned char c = (unsigned char)chunk[chunk.size() - back];
            if ((c & 0xC0) == 0x80) continue;                       // continuation byte: look further back
            int need = c < 0x80 ? 1 : (c & 0xE0) == 0xC0 ? 2 : (c & 0xF0) == 0xE0 ? 3 : (c & 0xF8) == 0xF0 ? 4 : 1;
            if (need > back) cut = chunk.size() - back;
            break;
        }
        rest = chunk.substr(cut);
        chunk.resize(cut);
        ok = isValidUtf8(chunk);
    }
    fclose(f);
    return ok && rest.empty();
}

// Follows sc_base_import() in tkscid.cpp of Scid vs PC. Order of the disk writes as in saveGame:
// all game data, then the name file, and the index header (which holds the number of games)
// last. Until the header is written, a crash leaves the database as it was before the import.
uint32_t Db::importPgn(const std::string& pgnPath, std::string* warnings) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (readOnly_) throw Error{ERR_ReadOnly, "database is open read-only"};
    struct stat st;
    if (stat(pgnPath.c_str(), &st) != 0) throw Error{ERROR_FileOpen, "cannot open PGN file"};
    const bool utf8 = fileIsUtf8(pgnPath);
    MFile pgnFile;
    check(pgnFile.Open(pgnPath.c_str(), FMODE_ReadOnly), "cannot open PGN file");
    PgnParser parser(&pgnFile);
    if (utf8) noCharsetGuessing(parser);
    parser.IgnorePreGameText();
    importTotal_ = st.st_size > 0 ? (uint64_t)st.st_size : 1;
    importDone_ = 0;
    importCancel_ = false;
    uint32_t count = 0;
    Error failure{0, ""};
    Game* game = d_->game;
    while (true) {
        game->Clear();
        if (parser.ParseGame(game) == ERROR_NotFound) break;
        try {
            storeGame(-1, false);
        } catch (const Error& e) {
            failure = e;                 // for example: database full. Keep what was imported so far.
            break;
        }
        count++;
        if (count % 100 == 0) {
            importDone_ = parser.BytesUsed();
            if (importCancel_) break;
        }
    }
    pgnFile.Close();
    // F4: a game file that cannot be written must not get an index that points into it
    check(d_->gf.FlushAll(), "cannot write game file (.sg4)");
    writeNameFileAtomic();
    check(d_->idx.WriteHeader(), "cannot write index header (.si4)");
    importDone_ = importTotal_.load();
    if (warnings && parser.ErrorCount() > 0) *warnings = parser.ErrorMessages();
    if (failure.code != 0 && count == 0) throw failure;
    return count;
}

double Db::importProgress() const {
    const uint64_t total = importTotal_;
    return total == 0 ? 0.0 : (double)importDone_ / (double)total;
}

void Db::cancelImport() { importCancel_ = true; }


void Db::setFlag(uint32_t index, uint32_t flag, bool on) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (readOnly_) throw Error{ERR_ReadOnly, "database is open read-only"};
    if (index >= d_->idx.GetNumGames() || flag >= IDX_NUM_FLAGS) throw Error{ERR_BadArgument, "bad game number or flag"};
    IndexEntry ie = *d_->idx.FetchEntry(index);
    ie.SetFlag(1u << flag, on);
    check(d_->idx.WriteEntries(&ie, index, 1), "cannot write index file (.si4)");
    check(d_->idx.WriteHeader(), "cannot write index header (.si4)");
}

// ---- opening tree ---------------------------------------------------------------------
// Follows sc_tree_search() and treeMatchGame()/treeAddGame() in tkscid.cpp of Scid vs PC:
// the same shortcuts (stored lines, home pawn signature, material signature) decide which
// games must be decoded at all.

static std::mutex treeGlobalMutex;      // StoredLine keeps its games in static variables

struct TreeNode {
    simpleMoveT sm;
    char san[16];
    uint32_t freq[NUM_RESULT_TYPES] = {0, 0, 0, 0};
    uint32_t total = 0, eloCount = 0, perfCount = 0, yearCount = 0;
    uint64_t eloSum = 0, perfSum = 0, yearSum = 0;
};

bool Db::tree(const std::string& fen, std::string& out) {
    out.clear();
    std::lock_guard<std::mutex> lock(mutex_);
    auto cached = treeCache_.find(fen);
    if (cached != treeCache_.end()) { out = cached->second; return true; }
    std::lock_guard<std::mutex> global(treeGlobalMutex);
    treeCancel_ = false;
    treeDone_ = 0;

    Position pos;
    if (pos.ReadFromFEN(fen.c_str()) != OK) throw Error{ERR_BadArgument, "bad FEN for tree search"};
    Index& idx = d_->idx;
    const uint32_t numGames = idx.GetNumGames();
    treeTotal_ = numGames ? numGames : 1;
    const matSigT msig = matsig_Make(pos.GetMaterial());
    const uint hpSig = pos.GetHPSig();
    StoredLine storedLine(&pos);
    {
        Position start;
        start.StdStart();
        char a[120], b[120];
        start.PrintFEN(a, FEN_COMPACT);
        pos.PrintFEN(b, FEN_COMPACT);
        // (compared below through isStartPos)
        treeIsStart_ = strcmp(a, b) == 0;
    }
    const bool isStartPos = treeIsStart_;

    // The index must be in memory before the threads start (FetchEntry loads it on first use).
    if (numGames > 0 && idx.FetchEntry(0) == NULL) throw Error{ERROR_FileRead, "cannot read index"};

    const size_t BEST = 40;
    typedef std::pair<uint32_t, uint32_t> EloGame;          // (mean Elo, game number)
    struct Part {
        std::vector<TreeNode> nodes;
        std::vector<EloGame> best;                          // min-heap of the BEST strongest games
        uint32_t total = 0;
        int error = 0;
    };
    const bool whiteToMove = pos.GetToMove() == WHITE;
    std::atomic<uint32_t> done{0};

    // Searches the games [from, to). Each thread has its own game file handle, buffer and Game.
    auto searchRange = [&](uint32_t from, uint32_t to, Part& part, GFile* gf, ByteBuffer* bbuf, Game* game) {
        auto cmp = [](const EloGame& x, const EloGame& y) { return x > y; };
        simpleMoveT sm;
        for (uint32_t i = from; i < to; i++) {
            if ((i & 0x3FF) == 0) {
                done += 0x400;
                if (treeCancel_) return;
            }
            IndexEntry* ie = idx.FetchEntry(i);
            if (ie->GetLength() == 0) continue;
            uint ply = 0;
            if (!storedLine.CanMatch(ie->GetStoredLineCode(), &ply, &sm)) continue;
            bool found = ply > 0;
            if (!isStartPos && ie->GetNumHalfMoves() == 0) continue;
            if (!found && !ie->GetStartFlag()) {
                if (hpSig != HPSIG_StdStart && !hpSig_PossibleMatch(hpSig, ie->GetHomePawnData())) continue;
            }
            if (!found && msig != MATSIG_StdStart
                && !matsig_isReachable(msig, ie->GetFinalMatSig(), ie->GetPromotionsFlag(), ie->GetUnderPromoFlag())) continue;
            if (!found) {
                bbuf->Empty();
                if (gf->ReadGame(bbuf, ie->GetOffset(), ie->GetLength()) != OK) { part.error = ERROR_FileRead; return; }
                if (!game->ExactMatch(&pos, bbuf, &sm)) continue;
            }
            size_t n = 0;
            for (; n < part.nodes.size(); n++) {
                const simpleMoveT& o = part.nodes[n].sm;
                if (o.from == sm.from && o.to == sm.to && o.promote == sm.promote) break;
            }
            if (n == part.nodes.size()) {
                part.nodes.emplace_back();
                part.nodes[n].sm = sm;
                part.nodes[n].san[0] = 0;
            }
            TreeNode& node = part.nodes[n];
            const uint32_t w = ie->GetWhiteElo(), b = ie->GetBlackElo();
            const uint32_t elo = whiteToMove ? w : b;
            const uint32_t oppElo = whiteToMove ? b : w;
            const uint32_t year = ie->GetYear();
            node.total++;
            node.freq[ie->GetResult()]++;
            if (elo > 0) { node.eloSum += elo; node.eloCount++; }
            if (oppElo > 0) { node.perfSum += oppElo; node.perfCount++; }
            if (year != 0) { node.yearSum += year; node.yearCount++; }
            part.total++;
            const uint32_t mean = (w > 0 && b > 0) ? (w + b) / 2 : (w > b ? w : b) * 3 / 4;
            if (part.best.size() < BEST) { part.best.emplace_back(mean, i); std::push_heap(part.best.begin(), part.best.end(), cmp); }
            else if (EloGame(mean, i) > part.best.front()) {
                std::pop_heap(part.best.begin(), part.best.end(), cmp);
                part.best.back() = EloGame(mean, i);
                std::push_heap(part.best.begin(), part.best.end(), cmp);
            }
        }
    };

    // Small databases: one thread. Large ones: up to 4 threads (the phone's fast cores).
    unsigned threads = numGames < 60000 ? 1 : std::min(4u, std::max(1u, std::thread::hardware_concurrency()));
    std::vector<Part> parts(threads);
    if (threads == 1) {
        searchRange(0, numGames, parts[0], &d_->gf, &d_->bbuf, d_->game);
    } else {
        std::vector<std::thread> pool;
        // Many small blocks handed out in turn: the games of one opening are not spread evenly.
        std::atomic<uint32_t> next{0};
        const uint32_t BLOCK = 20000;
        for (unsigned t = 0; t < threads; t++) {
            pool.emplace_back([&, t] {
                GFile gf;
                if (gf.Open(basePath_.c_str(), FMODE_ReadOnly) != OK) { parts[t].error = ERROR_FileOpen; return; }
                ByteBuffer bbuf;
                bbuf.SetBufferSize(BBUF_SIZE);
                Game* game = new Game;
                while (!treeCancel_ && parts[t].error == 0) {
                    const uint32_t from = next.fetch_add(BLOCK);
                    if (from >= numGames) break;
                    searchRange(from, std::min(numGames, from + BLOCK), parts[t], &gf, &bbuf, game);
                    treeDone_ = std::min(numGames, done.load());
                }
                delete game;
                gf.Close();
            });
        }
        for (auto& th : pool) th.join();
    }
    if (treeCancel_) return false;

    // Merge the parts.
    std::vector<TreeNode> nodes;
    std::vector<EloGame> best;
    uint32_t totalCount = 0;
    for (Part& part : parts) {
        if (part.error != 0) throw Error{part.error, "tree search: cannot read game file"};
        totalCount += part.total;
        best.insert(best.end(), part.best.begin(), part.best.end());
        for (const TreeNode& pn : part.nodes) {
            size_t n = 0;
            for (; n < nodes.size(); n++) {
                const simpleMoveT& o = nodes[n].sm;
                if (o.from == pn.sm.from && o.to == pn.sm.to && o.promote == pn.sm.promote) break;
            }
            if (n == nodes.size()) { nodes.push_back(pn); continue; }
            TreeNode& node = nodes[n];
            node.total += pn.total;
            for (uint r = 0; r < NUM_RESULT_TYPES; r++) node.freq[r] += pn.freq[r];
            node.eloSum += pn.eloSum; node.eloCount += pn.eloCount;
            node.perfSum += pn.perfSum; node.perfCount += pn.perfCount;
            node.yearSum += pn.yearSum; node.yearCount += pn.yearCount;
        }
    }
    for (TreeNode& node : nodes) {
        if (node.sm.from == NULL_SQUARE) strcpy(node.san, "[end]");
        else pos.MakeSANString(&node.sm, node.san, SAN_CHECKTEST);
    }
    if (best.size() > BEST) {
        std::partial_sort(best.begin(), best.begin() + BEST, best.end(), [](const EloGame& x, const EloGame& y) { return x > y; });
        best.resize(BEST);
    }
    treeDone_ = numGames;

    std::sort(nodes.begin(), nodes.end(), [](const TreeNode& x, const TreeNode& y) { return x.total > y.total; });
    std::sort(best.begin(), best.end(), [](const EloGame& x, const EloGame& y) { return x > y; });
    // Text result: first line "T <games>", then one line per move, then "G <game numbers of the best games>".
    char line[400];
    snprintf(line, sizeof line, "T %u\n", totalCount);
    out += line;
    for (const TreeNode& nd : nodes) {
        snprintf(line, sizeof line, "M %s %u %u %u %u %u %llu %u %llu %u %llu %u\n", nd.san, nd.total,
                 nd.freq[RESULT_White], nd.freq[RESULT_Black], nd.freq[RESULT_Draw], nd.freq[RESULT_None],
                 (unsigned long long)nd.eloSum, nd.eloCount, (unsigned long long)nd.perfSum, nd.perfCount,
                 (unsigned long long)nd.yearSum, nd.yearCount);
        out += line;
    }
    out += "G";
    for (auto& g : best) { snprintf(line, sizeof line, " %u", g.second); out += line; }
    out += "\n";
    // Full: the oldest entry goes (Scid vs PC: TREECACHE_Oldest), not the whole cache.
    if (treeCache_.size() >= TREE_CACHE_MAX && !treeCacheOrder_.empty()) {
        treeCache_.erase(treeCacheOrder_.front());
        treeCacheOrder_.pop_front();
    }
    if (treeCache_.emplace(fen, out).second) treeCacheOrder_.push_back(fen);
    return true;
}

double Db::treeProgress() const { const uint32_t t = treeTotal_; return t == 0 ? 0.0 : (double)treeDone_ / t; }
void Db::cancelTree() { treeCancel_ = true; }

uint32_t Db::gameCount() {
    std::lock_guard<std::mutex> lock(mutex_);
    return d_->idx.GetNumGames();
}

std::string Db::description() {
    std::lock_guard<std::mutex> lock(mutex_);
    return d_->idx.GetDescription();
}

// ---- packed header records -------------------------------------------------------------
// All numbers little endian.
//   u32 gameIndex
//   u32 date       Scid dateT: year << 9 | month << 5 | day   (0 parts = unknown)
//   u16 whiteElo, u16 blackElo
//   u8  result     0 none, 1 white wins, 2 black wins, 3 draw
//   u8  varCount (capped as Scid stores it), u8 commentCount, u8 reserved
//   u16 numHalfMoves
//   u16 eco        Scid ecoT (0 = none)
//   u32 flags      bit n = Scid IDX_FLAG_n (3 = deleted, 0 = own start position)
//   6 strings (white, black, event, site, round, eco like "B12"): u16 length + bytes
//   (names in the encoding stored in the database: UTF-8 or Latin-1/CP1252)

static void put8(std::string& o, uint32_t v) { o.push_back((char)(v & 0xFF)); }
static void put16(std::string& o, uint32_t v) { put8(o, v); put8(o, v >> 8); }
static void put32(std::string& o, uint32_t v) { put16(o, v); put16(o, v >> 16); }
static void putStr(std::string& o, const char* s) {
    if (!s) s = "";
    size_t n = strlen(s);
    if (n > 0xFFFF) n = 0xFFFF;
    put16(o, (uint32_t)n);
    o.append(s, n);
}

void Db::headers(uint32_t first, uint32_t count, std::string& out) {
    std::lock_guard<std::mutex> lock(mutex_);
    const uint32_t total = d_->idx.GetNumGames();
    if (first >= total) return;
    if (count > total - first) count = total - first;
    IndexEntry ie;
    for (uint32_t g = first; g < first + count; g++) {
        check(d_->idx.ReadEntries(&ie, g, 1), "cannot read index entry");
        put32(out, g);
        put32(out, ie.GetDate());
        put16(out, ie.GetWhiteElo());
        put16(out, ie.GetBlackElo());
        put8(out, ie.GetResult());
        put8(out, ie.GetVariationCount() > 255 ? 255 : ie.GetVariationCount());
        put8(out, ie.GetCommentCount() > 255 ? 255 : ie.GetCommentCount());
        put8(out, 0);
        put16(out, ie.GetNumHalfMoves());
        put16(out, ie.GetEcoCode());
        put32(out, ie.GetAllFlags());
        putStr(out, ie.GetWhiteName(&d_->nb));
        putStr(out, ie.GetBlackName(&d_->nb));
        putStr(out, ie.GetEventName(&d_->nb));
        putStr(out, ie.GetSiteName(&d_->nb));
        putStr(out, ie.GetRoundName(&d_->nb));
        char eco[8] = "";
        if (ie.GetEcoCode() != 0) eco_ToBasicString(ie.GetEcoCode(), eco);
        putStr(out, eco);
    }
}

void Db::gamePgn(uint32_t index, std::string& out) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (index >= d_->idx.GetNumGames()) throw Error{ERR_BadArgument, "game number out of range"};
    IndexEntry ie;
    check(d_->idx.ReadEntries(&ie, index, 1), "cannot read index entry");
    d_->bbuf.Empty();
    check(d_->gf.ReadGame(&d_->bbuf, ie.GetOffset(), ie.GetLength()), "cannot read game data");
    Game* game = d_->game;
    game->Clear();
    check(game->Decode(&d_->bbuf, GAME_DECODE_ALL), "cannot decode game");
    game->LoadStandardTags(&ie, &d_->nb);
    game->ResetPgnStyle();
    game->AddPgnStyle(PGN_STYLE_TAGS);
    game->AddPgnStyle(PGN_STYLE_COMMENTS);
    game->AddPgnStyle(PGN_STYLE_VARS);
    game->SetPgnFormat(PGN_FORMAT_Plain);
    d_->tbuf.Empty();
    d_->tbuf.SetWrapColumn(99999);
    check(game->WriteToPGN(&d_->tbuf), "cannot write PGN");
    out.assign(d_->tbuf.GetBuffer(), d_->tbuf.GetByteCount());
}

std::string coreVersion() {
    return std::string("Scid vs PC ") + SCID_VERSION_STRING + " (" + SCID_VERSION_DATE + ")";
}


// ---------------------------------------------------------------- header search

namespace {
// Glob match with * and ?, case-sensitive like Tcl_StringMatch (which is not in the shim).
bool globMatch(const char* s, const char* p) {
    while (*p) {
        if (*p == '*') {
            p++;
            if (!*p) return true;
            for (; *s; s++) if (globMatch(s, p)) return true;
            return false;
        }
        if (!*s) return false;
        if (*p != '?' && *p != *s) return false;
        p++; s++;
    }
    return *s == 0;
}

// Which names of [nt] match [search] (as in sc_search_header): "..." = pattern, else contained.
std::vector<bool> matchNames(NameBase& nb, nameT nt, std::string search) {
    idNumberT n = nb.GetNumNames(nt);
    std::vector<bool> m(n, false);
    bool wildcard = search.size() >= 2 && search.front() == '"' && search.back() == '"';
    if (wildcard) search = search.substr(1, search.size() - 2);
    for (idNumberT i = 0; i < n; i++) {
        const char* name = nb.GetName(nt, i);
        m[i] = wildcard ? globMatch(name, search.c_str()) : strAlphaContains(name, search.c_str());
    }
    return m;
}

struct HeaderSearch {
    std::vector<bool> white, black, event;
    bool hasWhite = false, hasBlack = false, hasEvent = false;
    dateT dateMin = 0, dateMax = DATE_MAKE(YEAR_MAX, 12, 31);
    bool results[NUM_RESULT_TYPES] = {true, true, true, true};
    int wMin = 0, wMax = 4000, bMin = 0, bMax = 4000;
    uint32_t hmMin = 0, hmMax = 9999;

    // matchGameHeader of tkscid.cpp, reduced to the fields above
    bool match(IndexEntry* ie, NameBase& nb, bool swapped) const {
        const bool* res = results;
        bool flipped[NUM_RESULT_TYPES];
        if (swapped) {
            flipped[RESULT_None] = results[RESULT_None];
            flipped[RESULT_White] = results[RESULT_Black];
            flipped[RESULT_Draw] = results[RESULT_Draw];
            flipped[RESULT_Black] = results[RESULT_White];
            res = flipped;
        }
        if (!res[ie->GetResult()]) return false;
        uint32_t hm = ie->GetNumHalfMoves();
        if (hm < hmMin || hm > hmMax) return false;
        dateT date = ie->GetDate();
        if (date < dateMin || date > dateMax) return false;
        int we = ie->GetWhiteElo(), be = ie->GetBlackElo();
        if (we == 0) we = nb.GetElo(ie->GetWhite());
        if (be == 0) be = nb.GetElo(ie->GetBlack());
        int w1 = swapped ? bMin : wMin, w2 = swapped ? bMax : wMax;
        int b1 = swapped ? wMin : bMin, b2 = swapped ? wMax : bMax;
        if (we < w1 || we > w2 || be < b1 || be > b2) return false;
        // A damaged .si4 may hold name IDs beyond the name file: such a name matches nothing
        // (review 25.12.2026, F2: the vectors were indexed without a check).
        auto has = [](const std::vector<bool>& v, idNumberT id) { return id < v.size() && v[id]; };
        if (hasEvent && !has(event, ie->GetEvent())) return false;
        const std::vector<bool>& mw = swapped ? black : white;
        const std::vector<bool>& mb = swapped ? white : black;
        bool hw = swapped ? hasBlack : hasWhite, hb = swapped ? hasWhite : hasBlack;
        if (hw && !has(mw, ie->GetWhite())) return false;
        if (hb && !has(mb, ie->GetBlack())) return false;
        return true;
    }
};
}  // namespace

// Computes the highest Elo of each player once (see DbImpl::peakElo). The caller holds mutex_.
static void ensurePeakElo(DbImpl* d) {
    if (d->peakElo) return;
    uint32_t n = d->idx.GetNumGames();
    for (uint32_t g = 0; g < n; g++) {
        IndexEntry* ie = d->idx.FetchEntry(g);
        if (ie == NULL) continue;
        if (ie->GetWhiteElo() > 0) d->nb.AddElo(ie->GetWhite(), ie->GetWhiteElo());
        if (ie->GetBlackElo() > 0) d->nb.AddElo(ie->GetBlack(), ie->GetBlackElo());
    }
    d->peakElo = true;
}

std::vector<uint32_t> Db::search(const std::string& params, const std::vector<uint32_t>& filter) {
    std::lock_guard<std::mutex> lock(mutex_);
    ensurePeakElo(d_);
    Index& idx = d_->idx;
    NameBase& nb = d_->nb;
    HeaderSearch h;
    bool ignoreColors = false;
    size_t pos = 0;
    while (pos < params.size()) {
        size_t end = params.find('\n', pos);
        if (end == std::string::npos) end = params.size();
        std::string line = params.substr(pos, end - pos);
        pos = end + 1;
        size_t eq = line.find('=');
        if (eq == std::string::npos) continue;
        std::string k = line.substr(0, eq), v = line.substr(eq + 1);
        if (v.empty()) continue;
        if (k == "white") { h.white = matchNames(nb, NAME_PLAYER, v); h.hasWhite = true; }
        else if (k == "black") { h.black = matchNames(nb, NAME_PLAYER, v); h.hasBlack = true; }
        else if (k == "event") { h.event = matchNames(nb, NAME_EVENT, v); h.hasEvent = true; }
        else if (k == "ignoreColors") ignoreColors = v == "1";
        else if (k == "dateMin") h.dateMin = date_EncodeFromString(v.c_str());
        else if (k == "dateMax") h.dateMax = date_EncodeFromString(v.c_str());
        else if (k == "wEloMin") h.wMin = atoi(v.c_str());
        else if (k == "wEloMax") h.wMax = atoi(v.c_str());
        else if (k == "bEloMin") h.bMin = atoi(v.c_str());
        else if (k == "bEloMax") h.bMax = atoi(v.c_str());
        else if (k == "hmMin") h.hmMin = atoi(v.c_str());
        else if (k == "hmMax") h.hmMax = atoi(v.c_str());
        else if (k == "results") {           // e.g. "1=0*": the results to find
            for (uint32_t r = 0; r < NUM_RESULT_TYPES; r++) h.results[r] = false;
            for (char c : v) {
                if (c == '1') h.results[RESULT_White] = true;
                else if (c == '0') h.results[RESULT_Black] = true;
                else if (c == '=') h.results[RESULT_Draw] = true;
                else if (c == '*') h.results[RESULT_None] = true;
            }
        }
    }
    std::vector<uint32_t> out;
    uint32_t n = idx.GetNumGames();
    auto test = [&](uint32_t g) {
        IndexEntry* ie = idx.FetchEntry(g);
        if (ie == NULL) return;
        if (h.match(ie, nb, false) || (ignoreColors && h.match(ie, nb, true))) out.push_back(g);
    };
    if (filter.empty()) { for (uint32_t g = 0; g < n; g++) test(g); }
    else { for (uint32_t g : filter) if (g < n) test(g); }
    return out;
}

std::string Db::nameMatches(int type, const std::string& prefix, uint32_t max) {
    std::lock_guard<std::mutex> lock(mutex_);
    ensurePeakElo(d_);
    NameBase& nb = d_->nb;
    nameT nt = type == 1 ? NAME_EVENT : type == 2 ? NAME_SITE : NAME_PLAYER;
    idNumberT n = nb.GetNumNames(nt);
    std::vector<std::pair<uint32_t, idNumberT>> found;      // (frequency, id)
    for (idNumberT i = 0; i < n; i++) {
        const char* name = nb.GetName(nt, i);
        if (strncasecmp(name, prefix.c_str(), prefix.size()) == 0) found.push_back({nb.GetFrequency(nt, i), i});
    }
    std::sort(found.begin(), found.end(), [&](const std::pair<uint32_t, idNumberT>& a, const std::pair<uint32_t, idNumberT>& b) {
        if (a.first != b.first) return a.first > b.first;
        return strcmp(nb.GetName(nt, a.second), nb.GetName(nt, b.second)) < 0;
    });
    std::string out;
    for (size_t i = 0; i < found.size() && i < max; i++) {
        idNumberT id = found[i].second;
        out += std::to_string(found[i].first) + "\t" + nb.GetName(nt, id) + "\t" +
               std::to_string(nt == NAME_PLAYER ? nb.GetElo(id) : 0) + "\n";
    }
    return out;
}

}  // namespace scidapi

