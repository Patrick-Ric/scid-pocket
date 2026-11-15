// JNI layer: thin wrappers around scidapi::Db. Kotlin side: ScidNative in ScidDatabase.kt.
// Every C++ error becomes a Java ScidException; nothing is reported by silent return values.
#include "scid_api.h"

#include <jni.h>
#include <new>
#include <string>

using scidapi::Db;
using scidapi::Error;

#define JNI_FN(ret, name) \
    extern "C" JNIEXPORT ret JNICALL Java_io_github_patrickric_scidpocket_scidcore_ScidNative_##name

static void throwScid(JNIEnv* env, int code, const char* what) {
    if (env->ExceptionCheck()) return;
    jclass cls = env->FindClass("io/github/patrickric/scidpocket/scidcore/ScidException");
    if (!cls) return;
    jmethodID ctor = env->GetMethodID(cls, "<init>", "(ILjava/lang/String;)V");
    jstring msg = env->NewStringUTF(what);
    jobject ex = env->NewObject(cls, ctor, (jint)code, msg);
    if (ex) env->Throw((jthrowable)ex);
}

// Runs body; turns C++ exceptions into a pending Java exception and returns fallback.
template <typename R, typename F>
static R guarded(JNIEnv* env, R fallback, F body) {
    try {
        return body();
    } catch (const Error& e) {
        throwScid(env, e.code, e.what.c_str());
    } catch (const std::bad_alloc&) {
        throwScid(env, 151, "out of memory");
    } catch (...) {
        throwScid(env, 9000, "unknown native error");
    }
    return fallback;
}

static Db* db(JNIEnv* env, jlong handle) {
    if (handle == 0) throw Error{scidapi::ERR_BadArgument, "database is closed"};
    return reinterpret_cast<Db*>(handle);
}

static std::string bytes(JNIEnv* env, jbyteArray arr) {
    jsize n = env->GetArrayLength(arr);
    std::string s((size_t)n, '\0');
    if (n > 0) env->GetByteArrayRegion(arr, 0, n, reinterpret_cast<jbyte*>(&s[0]));
    return s;
}

static jbyteArray toArray(JNIEnv* env, const std::string& s) {
    jbyteArray arr = env->NewByteArray((jsize)s.size());
    if (arr && !s.empty()) env->SetByteArrayRegion(arr, 0, (jsize)s.size(), reinterpret_cast<const jbyte*>(s.data()));
    return arr;
}

JNI_FN(jlong, open)(JNIEnv* env, jclass, jbyteArray path, jboolean readOnly) {
    return guarded<jlong>(env, 0, [&] { return reinterpret_cast<jlong>(Db::open(bytes(env, path), readOnly)); });
}

JNI_FN(void, close)(JNIEnv* env, jclass, jlong handle) {
    guarded<int>(env, 0, [&] { delete db(env, handle); return 0; });
}

JNI_FN(jint, gameCount)(JNIEnv* env, jclass, jlong handle) {
    return guarded<jint>(env, 0, [&] { return (jint)db(env, handle)->gameCount(); });
}

JNI_FN(jbyteArray, description)(JNIEnv* env, jclass, jlong handle) {
    return guarded<jbyteArray>(env, nullptr, [&] { return toArray(env, db(env, handle)->description()); });
}

JNI_FN(jbyteArray, headers)(JNIEnv* env, jclass, jlong handle, jint first, jint count) {
    return guarded<jbyteArray>(env, nullptr, [&] {
        if (first < 0 || count < 0) throw Error{scidapi::ERR_BadArgument, "negative game number"};
        std::string out;
        out.reserve((size_t)count * 96);
        db(env, handle)->headers((uint32_t)first, (uint32_t)count, out);
        return toArray(env, out);
    });
}

JNI_FN(jbyteArray, gamePgn)(JNIEnv* env, jclass, jlong handle, jint index) {
    return guarded<jbyteArray>(env, nullptr, [&] {
        if (index < 0) throw Error{scidapi::ERR_BadArgument, "negative game number"};
        std::string out;
        db(env, handle)->gamePgn((uint32_t)index, out);
        return toArray(env, out);
    });
}

JNI_FN(void, create)(JNIEnv* env, jclass, jbyteArray path) {
    guarded<int>(env, 0, [&] { Db::create(bytes(env, path)); return 0; });
}

// warningsOut: array of length 1; element 0 receives the parser messages (or stays null).
JNI_FN(jint, saveGame)(JNIEnv* env, jclass, jlong handle, jint index, jbyteArray pgn, jobjectArray warningsOut) {
    return guarded<jint>(env, -1, [&] {
        std::string warnings;
        uint32_t g = db(env, handle)->saveGame(index, bytes(env, pgn), &warnings);
        if (!warnings.empty() && warningsOut && env->GetArrayLength(warningsOut) > 0) {
            env->SetObjectArrayElement(warningsOut, 0, toArray(env, warnings));
        }
        return (jint)g;
    });
}

JNI_FN(jint, importPgn)(JNIEnv* env, jclass, jlong handle, jbyteArray path, jobjectArray warningsOut) {
    return guarded<jint>(env, -1, [&] {
        std::string warnings;
        uint32_t n = db(env, handle)->importPgn(bytes(env, path), &warnings);
        if (!warnings.empty() && warningsOut && env->GetArrayLength(warningsOut) > 0) {
            env->SetObjectArrayElement(warningsOut, 0, toArray(env, warnings));
        }
        return (jint)n;
    });
}

JNI_FN(jdouble, importProgress)(JNIEnv* env, jclass, jlong handle) {
    return guarded<jdouble>(env, 0.0, [&] { return (jdouble)db(env, handle)->importProgress(); });
}

JNI_FN(void, cancelImport)(JNIEnv* env, jclass, jlong handle) {
    guarded<int>(env, 0, [&] { db(env, handle)->cancelImport(); return 0; });
}

// Returns null if the search was cancelled.
JNI_FN(jbyteArray, tree)(JNIEnv* env, jclass, jlong handle, jbyteArray fen) {
    return guarded<jbyteArray>(env, nullptr, [&]() -> jbyteArray {
        std::string out;
        if (!db(env, handle)->tree(bytes(env, fen), out)) return nullptr;
        return toArray(env, out);
    });
}

JNI_FN(jdouble, treeProgress)(JNIEnv* env, jclass, jlong handle) {
    return guarded<jdouble>(env, 0.0, [&] { return (jdouble)db(env, handle)->treeProgress(); });
}

JNI_FN(void, cancelTree)(JNIEnv* env, jclass, jlong handle) {
    guarded<int>(env, 0, [&] { db(env, handle)->cancelTree(); return 0; });
}

JNI_FN(void, setFlag)(JNIEnv* env, jclass, jlong handle, jint index, jint flag, jboolean on) {
    guarded<int>(env, 0, [&] {
        if (index < 0 || flag < 0) throw Error{scidapi::ERR_BadArgument, "negative game number or flag"};
        db(env, handle)->setFlag((uint32_t)index, (uint32_t)flag, on);
        return 0;
    });
}

JNI_FN(jstring, coreVersion)(JNIEnv* env, jclass) {
    return guarded<jstring>(env, nullptr, [&] { return env->NewStringUTF(scidapi::coreVersion().c_str()); });
}
