// Minimal Tcl shim: only what src/charsetconverter.cpp needs. Latin-1/CP1252/UTF-8 only.
#ifndef TCL_SHIM_H
#define TCL_SHIM_H
#include <string>
struct Tcl_Encoding_ { int kind; };            // 0 utf-8, 1 latin1, 2 cp1252
typedef struct Tcl_Encoding_ *Tcl_Encoding;
typedef struct Tcl_Interp Tcl_Interp;
typedef int Tcl_EncodingState;
struct Tcl_DString { std::string *s; };
#define TCL_OK 0
#define TCL_CONVERT_MULTIBYTE (-1)
#define TCL_CONVERT_SYNTAX (-2)
#define TCL_CONVERT_UNKNOWN (-3)
#define TCL_CONVERT_NOSPACE (-4)
#define TCL_ENCODING_START 1
#define TCL_ENCODING_END 2
#define TCL_ENCODING_STOPONERROR 4
void Tcl_DStringInit(Tcl_DString *d);
void Tcl_DStringFree(Tcl_DString *d);
const char *Tcl_GetEncodingNameFromEnvironment(Tcl_DString *d);
Tcl_Encoding Tcl_GetEncoding(Tcl_Interp *, const char *name);
void Tcl_FreeEncoding(Tcl_Encoding e);
int Tcl_UtfToExternal(Tcl_Interp *, Tcl_Encoding, const char *src, int srcLen, int flags, Tcl_EncodingState *,
                      char *dst, int dstLen, int *srcRead, int *dstWrote, int *dstChars);
int Tcl_ExternalToUtf(Tcl_Interp *, Tcl_Encoding, const char *src, int srcLen, int flags, Tcl_EncodingState *,
                      char *dst, int dstLen, int *srcRead, int *dstWrote, int *dstChars);
#endif
