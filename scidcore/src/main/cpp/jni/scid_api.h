// Plain C++ interface to the Scid core (no JNI, no Android). Used by scid_jni.cpp on the
// phone and by hosttest on the PC. One Db object per open database; no global state.
#ifndef SCID_API_H
#define SCID_API_H

#include <cstdint>
#include <mutex>
#include <string>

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

    uint32_t gameCount();
    bool readOnly() const { return readOnly_; }
    const std::string& basePath() const { return basePath_; }
    std::string description();

    // Appends the header data of games [first, first+count) to out, as packed records
    // (little endian; layout documented in scid_api.cpp and decoded in ScidDatabase.kt).
    void headers(uint32_t first, uint32_t count, std::string& out);

    // The whole game as PGN text (tags, comments, variations; NAGs as $n; one long line of moves).
    void gamePgn(uint32_t index, std::string& out);

private:
    Db() {}
    DbImpl* d_ = nullptr;
    bool readOnly_ = true;
    std::string basePath_;
    std::mutex mutex_;
};

// Version text of the Scid core, for the "about" screen and for tests.
std::string coreVersion();

}  // namespace scidapi
#endif
