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

#include <cstdio>
#include <cstring>
#include <string>
#include <sys/stat.h>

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
        d_->gf.FlushAll();
        writeNameFileAtomic();
    }
    check(idx.WriteEntries(&iE, gNumber, 1), "cannot write index file (.si4)");
    if (finish) check(idx.WriteHeader(), "cannot write index header (.si4)");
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
    d_->gf.FlushAll();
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

}  // namespace scidapi
