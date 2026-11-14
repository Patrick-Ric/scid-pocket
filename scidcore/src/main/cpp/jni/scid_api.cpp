#include "scid_api.h"

#include "common.h"
#include "index.h"
#include "namebase.h"
#include "gfile.h"
#include "game.h"
#include "textbuf.h"
#include "misc.h"

#include <cstring>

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
    } catch (...) {
        delete db;
        throw;
    }
    return db;
}

Db::~Db() { delete d_; }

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
