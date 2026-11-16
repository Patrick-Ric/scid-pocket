// JNI layer for probing Syzygy tablebases (Patrick 16.11.: win/draw/loss per move at the board,
// as DroidFish shows it). The probing code in ../rtb is DroidFish's (Peter Österlund, from Texel,
// GPL 3), unchanged. This file follows DroidFish's RtbProbe.cpp; a mutex guards the global state.
#include <jni.h>
#include <mutex>
#include <string>
#include "../rtb/tbprobe.hpp"
#include "../rtb/position.hpp"
#include "../rtb/rtb-probe.hpp"

static std::mutex lock;
static bool initOk = false;

extern "C" JNIEXPORT jint JNICALL
Java_io_github_patrickric_scidpocket_scidcore_Syzygy_nativeInit(JNIEnv* env, jclass, jstring jPath) {
    const char* p = env->GetStringUTFChars(jPath, nullptr);
    if (!p) return 0;
    std::string path(p);
    env->ReleaseStringUTFChars(jPath, p);
    std::lock_guard<std::mutex> g(lock);
    TBProbe::initialize(path);
    initOk = true;
    return Syzygy::TBLargest;
}

/** result[0] = WDL (0 draw, 1 win, -1 loss for the side to move; 1000 no info), result[1] = DTZ in plies (same signs). */
extern "C" JNIEXPORT void JNICALL
Java_io_github_patrickric_scidpocket_scidcore_Syzygy_nativeProbe(
        JNIEnv* env, jclass, jbyteArray jSquares, jboolean wtm, jint epSq, jint castleMask,
        jint halfMoveClock, jint fullMoveCounter, jintArray result) {
    if (env->GetArrayLength(result) < 2 || env->GetArrayLength(jSquares) != 64) return;
    jint res[2] = {1000, 1000};
    std::lock_guard<std::mutex> g(lock);
    if (initOk) {
        Position pos;
        jbyte* sq = env->GetByteArrayElements(jSquares, nullptr);
        for (int i = 0; i < 64; i++) pos.setPiece(i, sq[i]);
        env->ReleaseByteArrayElements(jSquares, sq, JNI_ABORT);
        pos.setWhiteMove(wtm);
        pos.setEpSquare(epSq);
        pos.setCastleMask(castleMask);
        pos.setHalfMoveClock(halfMoveClock);
        pos.setFullMoveCounter(fullMoveCounter);
        int score;
        if (TBProbe::rtbProbeWDL(pos, score)) res[0] = score;
        if (TBProbe::rtbProbeDTZ(pos, score)) res[1] = score;
    }
    env->SetIntArrayRegion(result, 0, 2, res);
}
