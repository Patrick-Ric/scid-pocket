// Plain C++ interface to the Scid core (no JNI, no Android). Used by scid_jni.cpp on the
// phone and by hosttest on the PC. One Db object per open database; no global state.
#ifndef SCID_API_H
#define SCID_API_H

#include <atomic>
#include <cstdint>
#include <deque>
#include <map>
#include <mutex>
#include <string>
#include <vector>

namespace scidapi {

// Thrown for every failure. code is the Scid errorT (see scid/error.h) or one of the values below.
struct Error {
    int code;
    std::string what;
};
const int ERR_BadArgument = 9001;
const int ERR_ReadOnly = 9002;

struct DbImpl;

class Db {
public:
    // basePath: database name with or without ".si4". Throws Error.
    static Db* open(const std::string& basePath, bool readOnly);
    ~Db();

    // Creates a new empty database (three files). Throws Error if it already exists.
    static void create(const std::string& basePath);

    uint32_t gameCount();
    bool readOnly() const { return readOnly_; }
    const std::string& basePath() const { return basePath_; }
    std::string description();

    // Appends the header data of games [first, first+count) to out, as packed records
    // (little endian; layout documented in scid_api.cpp and decoded in ScidDatabase.kt).
    void headers(uint32_t first, uint32_t count, std::string& out);

    // The whole game as PGN text (tags, comments, variations; NAGs as $n; one long line of moves).
    void gamePgn(uint32_t index, std::string& out);

    // Saves a game given as PGN text. index < 0: append as new game; otherwise replace that game
    // (its user flags are kept). Returns the game number. Messages of the PGN parser (unknown
    // moves and so on) are put into *warnings; the game is saved up to the first unreadable move.
    // All three files are up to date on disk when this returns.
    uint32_t saveGame(int64_t index, const std::string& pgn, std::string* warnings);

    // Appends all games of a PGN file. Returns the number of games added. Parser messages go to
    // *warnings. May run for a long time; importProgress() and cancelImport() may be called
    // from another thread meanwhile (games imported before a cancel are kept).
    uint32_t importPgn(const std::string& pgnPath, std::string* warnings);
    double importProgress() const;      // 0..1
    void cancelImport();

    // Opening tree: all moves played in the position [fen] in this database, with statistics.
    // Text result (see scid_api.cpp). Returns false if cancelTree() was called meanwhile.
    // Results are cached; treeProgress() and cancelTree() may be called from another thread.
    bool tree(const std::string& fen, std::string& out);
    double treeProgress() const;
    void cancelTree();
    // Positions in the tree cache (Scid vs PC: "Cache used: n / size"); call on the thread that calls tree().
    size_t treeCacheSize() const { return treeCache_.size(); }
    static constexpr size_t TREE_CACHE_MAX = 1000;

    // Sets or clears one flag of a game (flag = Scid IDX_FLAG_* number, for example 3 = deleted).
    void setFlag(uint32_t index, uint32_t flag, bool on);

    // Header search as "General search" of Scid vs PC (matchGameHeader in tkscid.cpp), reduced to:
    // White, Black (contained, ignoring case and non-letters; "..." with * ? = pattern), ignore colours,
    // Elo ranges, results, half-move range, date range, event. [params]: lines "key=value".
    // [filter]: games to look at (AND with the current filter); empty = all. Returns the matches.
    std::vector<uint32_t> search(const std::string& params, const std::vector<uint32_t>& filter);

    // Names (0 = player, 1 = event, 2 = site) starting with [prefix] (case ignored), most frequent
    // first, as "frequency TAB name TAB peak Elo" lines (as "sc_name match -freq -elo").
    std::string nameMatches(int type, const std::string& prefix, uint32_t max);

private:
    Db() {}
    void writeNameFileAtomic();
    uint32_t storeGame(int64_t index, bool finish);
    std::atomic<uint64_t> importDone_{0}, importTotal_{0};
    std::atomic<bool> importCancel_{false};
    std::map<std::string, std::string> treeCache_;
    std::deque<std::string> treeCacheOrder_;      // oldest first
    std::atomic<uint32_t> treeDone_{0}, treeTotal_{0};
    std::atomic<bool> treeCancel_{false};
    bool treeIsStart_ = false;
    DbImpl* d_ = nullptr;
    bool readOnly_ = true;
    std::string basePath_;
    std::mutex mutex_;
};

// Version text of the Scid core, for the "about" screen and for tests.
std::string coreVersion();

}  // namespace scidapi
#endif
