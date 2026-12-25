# Scid core (Scid vs PC with the corrections of Scid vs Qt, unchanged in scid/) + shim + JNI layer.
# Android: builds libscidjni.so. PC (plain cmake): builds the test program "hosttest".
cmake_minimum_required(VERSION 3.22)
project(scidcore CXX)

# IMPORTANT: Scid compares and sorts names with plain "char", which is signed on PCs (x86) but
# unsigned on ARM. Without this option, name files with non-ASCII names made on a PC are
# rejected on the phone (Scid error 152 in StrTree::AddLast), and name files written on the
# phone would be in the wrong order for Scid on the PC. Scid on the go switched the check off
# instead (its jni/scid/strtree.h:484); here the cause is removed. Applies to all targets.
add_compile_options(-fsigned-char)

set(SCID_CORE
    misc index date namebase position game gfile matsig bytebuf textbuf myassert stralloc
    mfile dstring pgnparse stored movelist charsetdetector charsetconverter)
set(SCID_SRCS)
foreach(f ${SCID_CORE})
  list(APPEND SCID_SRCS scid/${f}.cpp)
endforeach()
file(GLOB UCD_SRCS scid/universalchardet/*.cpp)

add_library(scid STATIC ${SCID_SRCS} ${UCD_SRCS} shim/tclshim.cpp)
# shim first: tcl.h and the empty tkscid.h come from there.
target_include_directories(scid PUBLIC shim scid)
# The Scid code is old style C++; it is compiled as C++11 like in Scid's own Makefile.conf.
set_target_properties(scid PROPERTIES CXX_STANDARD 11 CXX_STANDARD_REQUIRED ON CXX_EXTENSIONS ON
                      POSITION_INDEPENDENT_CODE ON)
target_compile_options(scid PRIVATE -w -fno-strict-aliasing)
find_package(ZLIB REQUIRED)
find_package(Threads REQUIRED)
target_link_libraries(scid PUBLIC ZLIB::ZLIB)

add_library(scidapi STATIC jni/scid_api.cpp)
target_link_libraries(scidapi PUBLIC scid Threads::Threads)
target_include_directories(scidapi PUBLIC jni)
set_target_properties(scidapi PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON POSITION_INDEPENDENT_CODE ON)
target_compile_options(scidapi PRIVATE -Wall -Wno-register -Wno-deprecated-register)

# Syzygy probing (DroidFish's code, GPL 3) as its own library: it has a class "Position" of its
# own, like Scid. Hidden symbols keep the two apart; only the JNI functions are exported.
file(GLOB RTB_SRCS rtb/*.cpp)
add_library(syzygy SHARED ${RTB_SRCS} jni/syzygy_jni.cpp)
set_target_properties(syzygy PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON
                      CXX_VISIBILITY_PRESET hidden VISIBILITY_INLINES_HIDDEN ON)
# "-include cstddef": newer compilers no longer pull in size_t by themselves (rtb/move.hpp)
target_compile_options(syzygy PRIVATE -w -DNDEBUG -include cstddef)
target_link_libraries(syzygy PRIVATE Threads::Threads)

if(ANDROID)
  target_link_options(syzygy PRIVATE -Wl,--gc-sections)
  add_library(scidjni SHARED jni/scid_jni.cpp)
  set_target_properties(scidjni PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
  target_link_libraries(scidjni PRIVATE scidapi log)
  target_link_options(scidjni PRIVATE -Wl,--gc-sections)
else()
  add_executable(hosttest hosttest/hosttest.cpp)
  set_target_properties(hosttest PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
  target_link_libraries(hosttest PRIVATE scidapi)
  # The JNI library for the PC, so that the app's tests (Robolectric, screenshots) can open real databases.
  find_package(JNI)
  if(JNI_FOUND)
    target_include_directories(syzygy PRIVATE ${JNI_INCLUDE_DIRS})
    add_library(scidjni SHARED jni/scid_jni.cpp)
    set_target_properties(scidjni PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
    target_include_directories(scidjni PRIVATE ${JNI_INCLUDE_DIRS})
    target_link_libraries(scidjni PRIVATE scidapi)
  endif()
endif()
