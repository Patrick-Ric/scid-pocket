#include "tcl.h"
#include <string.h>
#include <strings.h>
static Tcl_Encoding_ encs[3] = {{0},{1},{2}};
void Tcl_DStringInit(Tcl_DString *d) { d->s = 0; }
void Tcl_DStringFree(Tcl_DString *) {}
const char *Tcl_GetEncodingNameFromEnvironment(Tcl_DString *) { return "utf-8"; }
Tcl_Encoding Tcl_GetEncoding(Tcl_Interp *, const char *n) {
  if (!n || !strcasecmp(n, "utf-8")) return &encs[0];
  if (!strcasecmp(n, "cp1252")) return &encs[2];
  return &encs[1];
}
void Tcl_FreeEncoding(Tcl_Encoding) {}
static const unsigned short cp1252[32] = {0x20AC,0x81,0x201A,0x192,0x201E,0x2026,0x2020,0x2021,0x2C6,0x2030,0x160,0x2039,0x152,0x8D,0x17D,0x8F,
  0x90,0x2018,0x2019,0x201C,0x201D,0x2022,0x2013,0x2014,0x2DC,0x2122,0x161,0x203A,0x153,0x9D,0x17E,0x178};
int Tcl_ExternalToUtf(Tcl_Interp *, Tcl_Encoding e, const char *src, int n, int, Tcl_EncodingState *,
                      char *dst, int cap, int *rd, int *wr, int *ch) {
  int i = 0, o = 0, c = 0;
  for (; i < n; i++) {
    unsigned u = (unsigned char)src[i];
    if (e->kind == 0) { if (o + 1 > cap) break; dst[o++] = src[i]; c++; continue; }
    if (e->kind == 2 && u >= 0x80 && u < 0xA0) u = cp1252[u - 0x80];
    int need = u < 0x80 ? 1 : u < 0x800 ? 2 : 3;
    if (o + need > cap) break;
    if (need == 1) dst[o++] = u;
    else if (need == 2) { dst[o++] = 0xC0 | (u >> 6); dst[o++] = 0x80 | (u & 63); }
    else { dst[o++] = 0xE0 | (u >> 12); dst[o++] = 0x80 | ((u >> 6) & 63); dst[o++] = 0x80 | (u & 63); }
    c++;
  }
  *rd = i; *wr = o; if (ch) *ch = c;
  return i < n ? TCL_CONVERT_NOSPACE : TCL_OK;
}
int Tcl_UtfToExternal(Tcl_Interp *, Tcl_Encoding, const char *src, int n, int, Tcl_EncodingState *,
                      char *dst, int cap, int *rd, int *wr, int *ch) {
  int k = n < cap ? n : cap; memcpy(dst, src, k); *rd = k; *wr = k; if (ch) *ch = k;
  return k < n ? TCL_CONVERT_NOSPACE : TCL_OK;
}
