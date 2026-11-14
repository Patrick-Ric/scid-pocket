#include "common.h"
#include "index.h"
#include "namebase.h"
#include "gfile.h"
#include "game.h"
#include "textbuf.h"
#include <stdio.h>
#include <stdlib.h>
int main(int argc, char **argv) {
  if (argc < 2) return 2;
  Index idx; NameBase nb; GFile gf; ByteBuffer bb; bb.SetBufferSize(BBUF_SIZE);
  idx.SetFileName(argv[1]); nb.SetFileName(argv[1]);
  if (idx.OpenIndexFile(FMODE_ReadOnly) != OK) { puts("index failed"); return 1; }
  if (nb.ReadNameFile() != OK) { puts("names failed"); return 1; }
  if (gf.Open(argv[1], FMODE_ReadOnly) != OK) { puts("gfile failed"); return 1; }
  printf("games: %u\n", idx.GetNumGames());
  uint g = argc > 2 ? atoi(argv[2]) : 0;
  IndexEntry ie; idx.ReadEntries(&ie, g, 1);
  bb.Empty();
  if (gf.ReadGame(&bb, ie.GetOffset(), ie.GetLength()) != OK) { puts("read failed"); return 1; }
  Game *game = new Game;
  if (game->Decode(&bb, GAME_DECODE_ALL) != OK) { puts("decode failed"); return 1; }
  game->LoadStandardTags(&ie, &nb);
  game->AddPgnStyle(PGN_STYLE_TAGS); game->AddPgnStyle(PGN_STYLE_COMMENTS); game->AddPgnStyle(PGN_STYLE_VARS);
  game->SetPgnFormat(PGN_FORMAT_Plain);
  TextBuffer tb; tb.SetBufferSize(TBUF_SIZE); tb.Empty(); tb.SetWrapColumn(99999);
  game->WriteToPGN(&tb);
  puts(tb.GetBuffer());
  return 0;
}
