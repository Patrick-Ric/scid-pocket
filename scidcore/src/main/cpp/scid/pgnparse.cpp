//////////////////////////////////////////////////////////////////////
//
//  FILE:       pgnparse.cpp
//              PgnParser class methods
//
//  Part of:    Scid (Shane's Chess Information Database)
//  Version:    3.5
//
//  Notice:     Copyright (c) 2001-2003  Shane Hudson.  All rights reserved.
//
//  Author:     Shane Hudson (sgh@users.sourceforge.net)
//
//////////////////////////////////////////////////////////////////////


#include "pgnparse.h"
#include "charsetdetector.h"
#include "charsetconverter.h"

const uint MAX_COMMENT_SIZE = 16000;

// ADDCHAR() macro: Adds one character to a buffer and increments the
//     buffer pointer.
//
// scid-qt6: characters beyond the end of the buffer (BufEnd, set by GetNextToken) are dropped
#define ADDCHAR(buf,ch)  do { if ((buf) < BufEnd) { *(buf) = (ch); (buf)++; } *(buf) = 0; } while (0)


PgnParser::~PgnParser()
{
    delete ErrorBuffer;
    delete CharConverter;
    ClearIgnoredTags();
}


void
PgnParser::Init ()
{
    ErrorBuffer = new DString;
    CharConverter = NULL;
    CharDetector = NULL;
    Reset();
}

void
PgnParser::Reset()
{
    UnGetCount = 0;
    NumErrors = 0;
    BytesSeen = 0;
    ErrorFile = NULL;
    LineCounter = 0;
    GameCounter = 0;
    StorePreGameText = true;
    EndOfInputWarnings = true;
    ResultWarnings = true;
    NewlinesToSpaces = true;
    NumIgnoredTags = 0;
}

// scid-qt6: a text may begin with the mark, too
static const char *
skipUTF8BOM (const char * s)
{
    return (s != NULL  &&  strncmp (s, "\xEF\xBB\xBF", 3) == 0) ? s + 3 : s;
}

void
PgnParser::Init (MFile * infile)
{
    Init();
    InFile = infile;
    InBuffer = InCurrent = NULL;
    EndChar = EOF;
    if (! CheckUTF8BOM()) { CreateCharsetDetector(); } // scid-qt6: as in Reset()
}

void
PgnParser::Reset (MFile * infile)
{
    Reset();
    InFile = infile;
    InBuffer = InCurrent = NULL;
    EndChar = EOF;

    if (CheckUTF8BOM())
    {
        delete CharConverter;
        CharConverter = NULL;
        CharDetector = NULL;
    }
    else
    {
        CreateCharsetDetector();
    }
}

void
PgnParser::CreateCharsetDetector ()
{
    if (CharConverter)
    {
        CharConverter->reset();
        CharDetector->reset();
    }
    else
    {
        CharConverter = new CharsetConverter;
        CharDetector = &CharConverter->detector();
    }
}

void
PgnParser::Init (const char * inbuffer)
{
    Init();
    InFile = NULL;
    InBuffer = InCurrent = skipUTF8BOM (inbuffer);
    EndChar = 0;
    CreateCharsetDetector();
}

void
PgnParser::Reset (const char * inbuffer)
{
    Reset();
    InFile = NULL;
    InBuffer = InCurrent = skipUTF8BOM (inbuffer);
    EndChar = 0;
    CreateCharsetDetector();
}

bool
PgnParser::CheckUTF8BOM()
{
    int ch = GetChar();

    if (ch == 0xEF)
    {
        if ((ch = GetChar()) == 0xBB)
        {
            if ((ch = GetChar()) == 0xBF)
                return true;

            UnGetChar(ch);
            UnGetChar(0xBB); // scid-qt6: not a mark, so it belongs to the text
            UnGetChar(0xEF);
        }
        else
        {
            UnGetChar(ch);
            UnGetChar(0xEF);
        }
    }
    else
    {
        UnGetChar(ch);
    }

    return false;
}

void
PgnParser::AddIgnoredTag (const char * tag)
{
    if (NumIgnoredTags >= MAX_IGNORED_TAGS) { return; }
    if (tag == NULL  ||  tag[0] == 0) { return; }
    IgnoredTags [NumIgnoredTags] = strDuplicate (tag);
    NumIgnoredTags++;
}

void
PgnParser::ClearIgnoredTags ()
{
    for (uint i = 0; i < NumIgnoredTags; i++) {
        delete[] IgnoredTags[i];
    }
    NumIgnoredTags = 0;
}

bool
PgnParser::IsIgnoredTag (const char * tag)
{
    for (uint i = 0; i < NumIgnoredTags; i++) {
        if (strEqual (tag, IgnoredTags[i])) { return true; }
    }
    return false;
}

void
PgnParser::LogError (const char * errMessage, const char * text)
{
    NumErrors++;
    if (ErrorFile != NULL) {
        //fprintf (ErrorFile, "%s%s [line %u]\n", errMessage, text, LineCounter);
        if (InFile != NULL) {
            fprintf (ErrorFile, "%s:", InFile->GetFileName());
        }
        fprintf (ErrorFile, "(game %u, line %u) %s%s\n", GameCounter, LineCounter, errMessage, text);
        return;
    }
    ErrorBuffer->Append ("(game ", GameCounter);
    ErrorBuffer->Append (", line ", LineCounter, ") ");
    ErrorBuffer->Append (errMessage, text, "\n");
}

void
PgnParser::GetLine (char * buffer, uint bufSize)
{
    ASSERT (bufSize > 0);
    while (true) {
        int ch = GetChar();
        if (ch == EndChar  ||  ch == 10) {
            break;
        }
        if (ch == 13) {
            // Handle ascii-13 followed by ascii-10 as a single newline:
            ch = GetChar();
            if (ch != 10) {
                UnGetChar (ch);
            }
            break;
        }
        bufSize--;
        if (bufSize == 0) {
            break;
        }
        *buffer++ = ch;
    }
    *buffer = 0;
    return;
}



// If STANDARD_PLAYER_NAMES is defined, then player names are
// processed with a simple algorithm before adding to the name base,
// to reduce multiple instances of the same player. First, the
// number of spaces after a comma is made consistent (the default
// is one space; see NUM_SPACES_AFTER_COMMA). Second, a dot (".") at
// the END of the name string is removed.

#define STANDARD_PLAYER_NAMES


// NUM_SPACES_AFTER_COMMA: number of spaces to follow every comma in
// a player name, when standardising. Commom values are 0 and 1.

#define NUM_SPACES_AFTER_COMMA 1

//~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
// standardDutchName(): standardises various combinations of upper
//       and lower case "v" and "d" in the common Dutch name
//       prefixes "van der", "van de" and "van den" to a capital
//       V and small d, for consisitency to avoid multiple names.
//
static void
standardDutchName (char * s)
{
    if (*s != 'v'  &&  *s != 'V') { return; }
    if (strIsPrefix ("van ", s)) { s[0] = 'V'; }
    if (strIsPrefix ("Van Der ", s) ||
        strIsPrefix ("Van Den ", s) ||
        strIsPrefix ("Van De ", s))
    {
        s[4] = 'd';
    }
}

//~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
// standardPlayerName(): standardises player names to reduce the number
//      of different names referring to the same player. Algorithm:
//      (1) The number of spaces after a comma is standardised, to
//          NUM_SPACES_AFTER_COMMA spaces.
//      (2) Spaces and dots are removed from the END of the name.
//      So "Anand,V" "Anand, V" and "Anand, V." would all become "Anand, V"
//
static void
standardPlayerName (char * source)
{
    char tempName [1024];
    strCopy (tempName, source);
    char * from = tempName;
    char * to = source;
    int afterComma = 0;
    bool startSpaces = true;

    while (*from) {
        if (*from == ',') {
            *to++ = ',';
            afterComma = 1;
            startSpaces = false;
        } else if (*from == ' ') {
            if (!afterComma  &&  !startSpaces) {
                // Not after a ',' or at start of name, so add the space:
                *to++ = ' ';
            }
        } else { // any other character:
            startSpaces = false;
            if (afterComma) {
                // First, insert spaces after the comma:
                uint x = NUM_SPACES_AFTER_COMMA;
                while (x > 0) { *to++ = ' '; x--; }
            }
            *to = *from;
            to++;
            afterComma = 0;
        }
        from++;
    }
    *to = 0;

    // Now trim any trailling spaces, tabs :
    strTrimRight (source, " \t");

    // Now standardise the capital letters of Dutch/etc prefix names:
    standardDutchName(source);
    return;
}

errorT
PgnParser::ExtractPgnTag (const char * buffer, Game * game)
{
    static const uint maxTagLength = 255;
    char tag [maxTagLength + 1]; // need more space for nul byte
    char value [2 * maxTagLength + 2]; // standardPlayerName() may add a space after every comma

    // Skip any initial whitespace:
    while (charIsSpace(*buffer)  &&  *buffer != 0) { buffer++; }
    // Skip the '[' character and any whitespace:
    if (*buffer != '[') { return ERROR_PGNTag; } // scid-qt6: the original read behind the end of the buffer
    buffer++;
    while (charIsSpace(*buffer) && *buffer != 0) { buffer++; }

    // Now at the start of the tag name:
    uint length = 0;
    while (!charIsSpace(*buffer)  &&  *buffer != 0) {
        if (length == MAX_TAG_LEN) { return ERROR_PGNTag; } // scid-qt6: a longer name cannot be stored
        tag[length] = *buffer++;
        length++;
    }
    if (*buffer == 0) { return ERROR_PGNTag; }
    tag[length] = 0;

    // Find the start of the tag value:
    while (*buffer != '"'  &&  *buffer != 0) { buffer++; }
    if (*buffer != '"') { return ERROR_PGNTag; }
    buffer++;
    // Find the end of the tag value: it is the first double-quote (")
    // that is not escaped. The PGN standard writes \" and \\ inside tag values.
    length = 0;
    bool seenEndQuote = false;
    while (*buffer != 0 && !seenEndQuote) {
        if (*buffer == '"') {
            seenEndQuote = true;
        } else {
            if (*buffer == '\\' && (buffer[1] == '"' || buffer[1] == '\\')) { buffer++; }
            if (length == maxTagLength)
                return ERROR_PGNTag;
            value[length] = *buffer;
            length++;
        }
        buffer++;
    }
    if (! seenEndQuote) { return ERROR_PGNTag; }
    value[length] = 0;

    if (CharDetector)
        CharDetector->detect(value, length);

    // Now decide what to add to the game based on this tag:
    if (strEqual (tag, "White")) {
        // The White, Black, Site, Event, Round tags should not be empty
        // (Date and Result should also have values, but these will be set after ExtractPgnTag returns)
        if (length == 0) { return ERROR_PGNTagNull; }
#ifdef STANDARD_PLAYER_NAMES
        standardPlayerName (value);
        value[maxTagLength] = 0;
        length = strLength (value);
#endif
        // Check for a rating in parentheses at the end of the player name:
        uint elo = 0;
        if (length > 7  &&  value[length-1] == ')'
            &&  isdigit(value[length-2])  &&  isdigit(value[length-3])
            &&  isdigit(value[length-4])  &&  isdigit(value[length-5])
            &&  value[length-6] == '('  &&  value[length-7] == ' ') {
            value[length-7] = 0;
            elo = strGetUnsigned (&(value[length-5]));
            if (elo > MAX_ELO) {
                LogError ("Warning: rating too large: ", value);
                elo = MAX_ELO;
            }
            game->SetWhiteElo (elo);
            game->SetWhiteRatingType (RATING_Elo);
        }
        game->SetWhiteStr (value);

    } else if (strEqual (tag, "Black")) {
        if (length == 0) { return ERROR_PGNTagNull; }
#ifdef STANDARD_PLAYER_NAMES
        standardPlayerName (value);
        value[maxTagLength] = 0;
        length = strLength (value);
#endif
        // Check for a rating in parentheses at the end of the player name:
        uint elo = 0;
        if (length > 7  &&  value[length-1] == ')'
            &&  isdigit(value[length-2])  &&  isdigit(value[length-3])
            &&  isdigit(value[length-4])  &&  isdigit(value[length-5])
            &&  value[length-6] == '('  &&  value[length-7] == ' ') {
            value[length-7] = 0;
            elo = strGetUnsigned (&(value[length-5]));
            if (elo > MAX_ELO) {
                LogError ("Warning: rating too large: ", value);
                elo = MAX_ELO;
            }
            game->SetBlackElo (elo);
            game->SetBlackRatingType (RATING_Elo);
        }
        game->SetBlackStr (value);

    } else if (strEqual (tag, "Event")) {
        if (length == 0) { return ERROR_PGNTagNull; }
        game->SetEventStr (value);

    } else if (strEqual (tag, "Site")) {
        if (length == 0) { return ERROR_PGNTagNull; }
        game->SetSiteStr (value);

    } else if (strEqual (tag, "Round")) {
        if (length == 0) { return ERROR_PGNTagNull; }
        game->SetRoundStr (value);

    } else if (strEqual (tag, "Result")) {
        if (strIsPrefix ("0-1", value)) {
            game->SetResult (RESULT_Black);
        } else if (strIsPrefix ("1-0", value)) {
                game->SetResult (RESULT_White);
        } else if (strIsPrefix ("1/2", value)) {
                game->SetResult (RESULT_Draw);
        } else {
            game->SetResult (RESULT_None);
        }

    } else if (strEqual (tag, "Date")) {
        game->SetDate (date_EncodeFromString (value));

    } else if (strEqual (tag, "EventDate")) {
        game->SetEventDate (date_EncodeFromString (value));

    } else if (strEqual (tag, "ECO")) {
        game->SetEco (eco_FromString (value));

    } else if (strEqual (tag, "ScidFlags")) {
        game->SetScidFlags (value);

    } else if (strEqual (tag, "FEN")) {
        if (game->SetStartFen (value) != OK) {
            // Not too sure about storing game comment prior to parsing moves, but seems to be ok S.A.
            char tempStr [500];
            snprintf (tempStr, sizeof(tempStr), "Error Invalid FEN: %s", value);
            game->AppendMoveComment (tempStr);
            LogError ("Error Invalid FEN: ", value);
            return ERROR_InvalidFEN;
        }

    } else {
        // Look for Rating Types: only the first Rating type found for
        // each player is added as the rating. Any extra ratings are
        // just added as normal tags.

        bool isRatingType = false;

        if (strIsPrefix ("White", tag)  &&  game->GetWhiteElo() == 0) {
            char * tagSuffix = tag + 5;
            uint i = 0;
            while (ratingTypeNames[i] != NULL) {
                if (strEqual (tagSuffix, ratingTypeNames[i])) {
                    uint elo = strGetUnsigned (value);
                    if (elo > MAX_ELO) {
                        LogError ("Warning: rating too large: ", value);
                        elo = MAX_ELO;
                    }
                    game->SetWhiteElo (elo);
                    game->SetWhiteRatingType (i);
                    isRatingType = true;
                    break;
                }
                i++;
            }
        }
        if (strIsPrefix ("Black", tag)  &&  game->GetBlackElo() == 0) {
            char * tagSuffix = tag + 5;
            uint i = 0;
            while (ratingTypeNames[i] != NULL) {
                if (strEqual (tagSuffix, ratingTypeNames[i])) {
                    uint elo = strGetUnsigned (value);
                    if (elo > MAX_ELO) {
                        LogError ("Warning: rating too large: ", value);
                        elo = MAX_ELO;
                    }
                    game->SetBlackElo (elo);
                    game->SetBlackRatingType (i);
                    isRatingType = true;
                    break;
                }
                i++;
            }
        }

        if (! isRatingType  &&  ! IsIgnoredTag (tag)) {
            if (! game->AddPgnTag (tag, value)) { LogError ("Too many tags, this one is missing: ", tag); } // scid-qt6
        }
    }
    return OK;
}

bool
PgnParser::EndOfInput()
{
    if (InFile != NULL) { return InFile->EndOfFile(); }
    int ch = GetChar();
    if (ch == EndChar) { return true; }
    UnGetChar (ch);
    return false;
}

void
PgnParser::GetComment (std::string & text)
{
    text.clear();
    int ch;
    int startLine = LineCounter;
    ch = GetChar();

    // scid-qt6: any length, the original cuts off after 16000 characters
    while (ch != EndChar  &&  ch != '}') {
        if (NewlinesToSpaces  &&  ch == '\n') { ch = ' '; }
        if (ch != 0) { text += (char) ch; }
        ch = GetChar();
    }
    if (ch == EndChar) {
        char tempStr[80];
        sprintf (tempStr, "started on line %u\n", startLine);
        LogError ("Error: Open Comment at end of input", tempStr);
    }
    if (CharDetector)
        CharDetector->detect(text.c_str(), text.size());
}

//~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
// startsNewToken():
//      The PGN standard does not require a space between a move, NAG or
//      result and a comment, variation or NAG: "1.e4{good}e5 2.Nf3$1(2.f4)".
//
static inline bool
startsNewToken (int ch)
{
    return (ch == '{'  ||  ch == '}'  ||  ch == '('  ||  ch == '$'  ||  ch == ';');
}

void
PgnParser::GetRestOfSuffix (char * buffer, char firstChar)
{
    if (firstChar == '!'  ||  firstChar == '?') {
        int ch = GetChar();
        // Only get successive ! or ? characters, so a complex
        // annotation like "!!+-" can be parsed as two separate
        // entities, "!!" and "+-":
        while (ch == '!'  ||  ch == '?') {
            if (buffer < BufEnd) { *buffer++ = ch; }
            ch = GetChar();
        }
        UnGetChar (ch);
        *buffer = 0;
    } else {
        // Some other Suffix like "+/-" so just get rest of word:
        GetRestOfWord_NoDots (buffer);
    }
}

void
PgnParser::GetRestOfWord_NoDots (char * buffer)
{
    int ch = GetChar();
    while (!charIsSpace (ch) && ch != '.' && ch != ')' && !startsNewToken (ch) && ch != EndChar) {
        if (buffer < BufEnd) { *buffer++ = ch; }
        ch = GetChar();
    }
    UnGetChar (ch);
    *buffer = 0;
}

void
PgnParser::GetRestOfWord_WithDots (char * buffer)
{
    int ch = GetChar();
    while (!charIsSpace (ch)  &&  ch != ')'  &&  ch != '{'  &&  ch != EndChar) {
        if (buffer < BufEnd) { *buffer++ = ch; }
        ch = GetChar();
    }
    UnGetChar (ch);
    *buffer = 0;
}

void
PgnParser::GetRestOfWord_Letters (char * buffer)
{
    int ch = GetChar();
    while (isalpha(ch)) {
        if (buffer < BufEnd) { *buffer++ = ch; }
        ch = GetChar();
    }
    UnGetChar (ch);
    *buffer = 0;
}

tokenT
PgnParser::GetRestOfCastling (char * buffer)
{
    int ch;
    int numOhsSeen = 1;
    while (true) {
        ch = GetChar();
        if (ch == 'O'  ||  ch == 'o'  ||  ch == '0') {
            numOhsSeen++;
            ADDCHAR (buffer, ch);
            continue;
        }
        if (ch == '-') {
            // Check for "-+" or "-/+" after the move:
            int nextCh = GetChar();
            UnGetChar (nextCh);
            if (nextCh == '+'  ||  nextCh == '/') {
                // Seen "-+" or "-/+", e.g. "O-O-+"
                UnGetChar (ch);
                break;
            }
            ADDCHAR (buffer, ch);
            continue;
        }
        if (charIsSpace(ch)  ||  ch == '+'  ||  ch == '#'  ||  ch == '='  ||
              ch == '!'  ||  ch == '?'  ||  ch == ')'  ||  ch == '*'  ||
              startsNewToken (ch)  ||  ch == EndChar) {
            UnGetChar (ch);
            switch (numOhsSeen) {
            case 2:  return TOKEN_Move_Castle_King;
            case 3:  return TOKEN_Move_Castle_Queen;
            default: return  TOKEN_Invalid;
            }
        }
        break;
    }
    // If we reach here, it is not a valid castling move:
    GetRestOfWord_WithDots (buffer);
    return TOKEN_Invalid;
}

tokenT
PgnParser::GetRestOfMove (char * buffer)
{
    int moveLength = 1;
    int ch;
    while (true) {
        ch = GetChar();
        if (charIsSpace(ch)) {
            UnGetChar (ch);
            return (moveLength == 1 ? TOKEN_Suffix : TOKEN_Move_Piece);
        }
        if ((ch >= '1'  &&  ch <= '8')  ||  (ch >= 'a'  &&  ch <= 'h')) {
            ADDCHAR (buffer, ch);
            moveLength++;
            continue;
        }
        if (ch == '-') {
            // Check for "-+" or "-/+" after the move:
            int nextCh = GetChar();
            UnGetChar (nextCh);
            if (nextCh == '+'  ||  nextCh == '/') {
                // Seen "-+" or "-/+", e.g. "Bb5-+"
                UnGetChar (ch);
                break;
            }
            // Otherwise, just ignore "-" in a move:
            moveLength++;
            continue;
        }
        if (ch == 'x'  ||  ch == ':') {
            // We allow ":" as a capture as well as "x".
            moveLength++;
            continue;
        }
        if (ch == ')'  ||  ch == '+'  ||  ch == '!'  ||  ch == '='  ||
              ch == '?'  ||  ch == '#'  ||  ch == '*'  ||  startsNewToken (ch)  ||  ch == EndChar) {
            // Put c back into the infile buffer for next token.
            UnGetChar (ch);
            return (moveLength == 1 ? TOKEN_Suffix : TOKEN_Move_Piece);
        }
        break;
    }

    // If we get here, it is an invalid Move character:
    return TOKEN_Invalid;
}


tokenT
PgnParser::GetRestOfPawnMove (char * buffer)
{
    int ch;
    bool seenDigit = false;

    // allows for using lowercase 'b' for bishop promotion
    // eg. OliThink uses a7b8b for FEN "1q6/P6k/8/5N1K/8/8/8/8 w - - 0 1"
    bool pawn2seen = false;

    // First, check for "ep" or "e.p." on its own, not a move at all:
    if (*(buffer-1) == 'e') {
        ch = GetChar ();
        UnGetChar (ch);
        if (ch == 'p'  ||  ch == '.') {
            GetRestOfWord_WithDots (buffer);
            return TOKEN_Ignore;
        }
    }

    while (true) {
        ch = GetChar ();
        if (charIsSpace (ch)) {
            UnGetChar (ch);
            return TOKEN_Move_Pawn;
        }
        // Check for "ep" or "e.p." after a digit:
        if (seenDigit) {
            if (ch == 'e') {
                int nextCh = GetChar (); // scid-qt6: as a char, 0xFF looked like the end of the file
                UnGetChar (nextCh);
                if (nextCh == 'p'  ||  nextCh == '.') { continue; }
            }
            if (ch == 'p'  ||  ch == '.') { continue; }
        }
        if (ch >= '1'  &&  ch <= '8') {
            seenDigit = true;
            ADDCHAR (buffer, ch);
            continue;
        }
        if (ch >= 'a'  &&  ch <= 'h' && !pawn2seen) {
            pawn2seen = true;
            ADDCHAR (buffer, ch);
            continue;
        }

        if (ch == '-') {
            // Check for "-+" or "-/+" after the move:
            int nextCh = GetChar();
            UnGetChar (nextCh);
            if (nextCh == '+'  ||  nextCh == '/') {
                // Seen "-+" or "-/+", e.g. "e4-+"
                UnGetChar (ch);
                return TOKEN_Move_Pawn;
            }
            // Otherwise, just ignore "-" in a move:
            continue;
        }
        if (ch == 'x'  ||  ch == ':') {
            // Omit capture symbols, etc:
            continue;
        }
        if (ch == '=') {   // A promotion!
            ch = GetChar();
            // Convert "K" for promoted piece from King to Knight:
            //if (ch == 'K') { ch = 'N'; }
            if (ch == 'Q' || ch == 'R' || ch == 'B'  ||  ch == 'N') {
                ADDCHAR (buffer, '=');
                ADDCHAR (buffer, ch);
                return TOKEN_Move_Promote;
            } else {
                // OK, the "=" is NOT a promotion, but may be part of
                // a symbol like "e4=" or "e4=+" so put it back:
                UnGetChar (ch);
                UnGetChar ('=');
                return TOKEN_Move_Pawn;
            }
        }
        // Convert "K" for promoted piece from King to Knight:
        //if (ch == 'K') { ch = 'N'; }
        if (ch == 'q' || ch == 'r' || ch == 'b'  ||  ch == 'n') {
            // Promotion with the "=" sign missing.
            // Faile and Spike use lower case letters.. Will this break anything else ? S.A.
            ADDCHAR (buffer, '=');
            ADDCHAR (buffer, toupper(ch));
            return TOKEN_Move_Promote;
        }
        if (ch == 'Q' || ch == 'R' || ch == 'B'  ||  ch == 'N') {
            // Promotion with the "=" sign missing. We insert it.
            ADDCHAR (buffer, '=');
            ADDCHAR (buffer, ch);
            return TOKEN_Move_Promote;
        }
        if (ch == ')'  ||  ch == '+'  ||  ch == '!'  ||
            ch == '?'  ||  ch == '#'  ||  ch == '*'  ||  startsNewToken (ch)  ||  ch == EndChar) {
            UnGetChar (ch);
            return TOKEN_Move_Pawn;
        }
        break;
    }
    // If we reach here, it is an invalid move:
    return TOKEN_Invalid;
}

tokenT
PgnParser::GetGameToken (char * buffer, uint bufSize)
{
    char * buf = buffer;
    int ch = GetChar();
    if (ch == EndChar) { return TOKEN_EndOfInput; }

    // Read past any whitespace, dots and newlines.
    while ((charIsSpace(ch)  ||  (ch == '.'))) {
        ch = GetChar();
        if (ch == EndChar) { return TOKEN_EndOfInput; }
    }
    ADDCHAR (buf, ch);

    // Now try to figure out what sort of token we have...

    if (isdigit(ch)) {   // MoveNumber, or result, or invalid
        int allDigits = 1; // Set to zero when a non-digit is found.
        GetRestOfWord_NoDots (buf);
        char *temp = buffer;
        // Verify if token is all digits, or could be a result:
        while (*temp) {
            if (! isdigit(*temp)) {
                allDigits = 0;
                break;
            }
            temp++;
        }
        if (allDigits) { // Token was all digits.
            // We should just return TOKEN_MoveNum now, unless we
            // want to check for the ugly "00" and "000" (with zeroes) for
            // castling. PGN input that bad doesn't deserve to get accepted!
            return TOKEN_MoveNum;
        }

        // Now we check each acceptable result string.
        // Note that we also check for the awful "0-0" (castling with zeroes
        // instead of big-Ohs) although it is BAD PGN input.

        if (*buffer == '0') {   // token starts with '0'
            if (strEqual (buffer, "0-1")) { return TOKEN_Result_Black; }
            if (strEqual (buffer, "0:1")) { return TOKEN_Result_Black; }
            if (strIsPrefix ("0-0-0", buffer)) { return TOKEN_Move_Castle_Queen; }
            if (strIsPrefix ("000", buffer)) { return TOKEN_Move_Castle_Queen; }
            if (strIsPrefix ("0-0", buffer)) { return TOKEN_Move_Castle_King; }
            if (strIsPrefix ("00", buffer)) { return TOKEN_Move_Castle_King; }
        } else if (*buffer == '1') {   // token starts with '1'
            if (strEqual (buffer, "1-0")) { return TOKEN_Result_White; }
            if (strEqual (buffer, "1:0")) { return TOKEN_Result_White; }
            if (strEqual (buffer, "1/2")) { return TOKEN_Result_Draw; }
            if (strEqual (buffer, "1/2-1/2")) { return TOKEN_Result_Draw; }
            if (strEqual (buffer, "1/2:1/2")) { return TOKEN_Result_Draw; }
        }

        // If we get here, it must be invalid (Not a move number or a result)
        return TOKEN_Invalid;
    }

    // Now we check for Moves.

    if (ch >= 'a'  &&  ch <= 'h') {   // Pawn move.
        return GetRestOfPawnMove (buf);
    }
    if (ch == 'P') {
        // Treat "P..." as a pawn move, ignoring the initial "P":
        buf = buffer;
        ADDCHAR (buf, GetChar());
        return GetRestOfPawnMove (buf);
    }
    if (ch == 'N'  ||  ch == 'B'  ||  ch == 'R'  ||  ch == 'Q'  ||  ch == 'K') {
        return GetRestOfMove (buf);
    }
    if (ch == 'O'  ||  ch == 'o') { //letter "O": must be Castling or invalid
        return GetRestOfCastling (buf);
    }

    // Check for null move:
    if (ch == 'n') {
        GetRestOfWord_Letters (buf);
        if (strEqual (buffer, "null")) {
            return TOKEN_Move_Null;
        }
        return TOKEN_Invalid;
    }

    // Now we check for other tokens.......
    if (ch == ';'  ||  ch == '%') { // LineComment.
        // "%" should only mark a comment if at the start of the line, but we allow it anywhere on a line.
        // S.A - There's a bug here with the parser, but not sure if it's fixable:
        //       stray ';' before variations and/or comments SPLIT OVER MULTIPLE LINES cause chaos
        GetLine (buf, bufSize-1);
        return TOKEN_LineComment;
    }
    if (ch == '{') {   // regular comment. We let caller read until a "}".
        return TOKEN_Comment;
    }

    if (ch == '}') {   // Close-brace outside a comment. Should not happen.
        return TOKEN_CommentEnd;
    }

    if (ch == '(') {   // variation. We let caller parse it out.
        return TOKEN_VarStart;
    }
    if (ch == ')') { return TOKEN_VarEnd; }

    if (ch == '!'  ||  ch == '?'  ||  ch == '='  ||  ch == '-') {   // Suffix
        GetRestOfSuffix (buf, ch);
        // Treat the sequence "--" as a null move:
        if (strEqual (buffer, "--")) {
            return TOKEN_Move_Null;
        }
        return TOKEN_Suffix;
    }
    if (ch == '$') {   // NAG
        GetRestOfWord_NoDots (buf);
        return TOKEN_Nag;
    }

    if (ch == '+'  ||  ch == '#') {   // Check or mate or invalid
        tokenT t = (ch == '+' ? TOKEN_Check : TOKEN_Mate);
        // Can be followed by: space, !, ? or $.  So peek at next input char
        int nextc = GetChar(); // scid-qt6: as a char, 0xFF looked like the end of the file
        // If "+" is followed by another "+", treat it as a double-check:
        if (ch == '+'  &&  nextc == '+') { return t; }
        UnGetChar (nextc);
        if (charIsSpace(nextc)  ||  nextc == '!'  ||  nextc == '?' ||
                nextc == ')'  ||  nextc == '*'  ||  startsNewToken (nextc)  ||  nextc == EndChar) {
            return t;   // Token was a valid "+" or "#".
        }
        // If we get here, token looks invalid.
        // It could be a suffix, e.g. "+=", so return as that:
        GetRestOfSuffix (buf, ch);
        return TOKEN_Suffix;
    }

    if (ch == '*') {   // "*" (Result).  Must be followed by whitespace.
        GetRestOfWord_NoDots (buf);
        if (buf[0] != '\0') { // We have a word with more than just "*"
            return TOKEN_Invalid;
        }
        return TOKEN_Result_Star;
    }

    if (ch == '[') {   // Tag! This shouldn't happen! But return TOKEN_Tag.
        // Put the '[' back so it can be read as a tag of the next game:
        UnGetChar (ch);
        return TOKEN_Tag;
    }

    if (ch == 'D') {  // Diagram symbol:
        GetRestOfWord_NoDots (buf);
        return TOKEN_Nag;
    }

    if (ch == '~') {  // "Unclear" annotation symbol:
        GetRestOfSuffix (buf, ch);
        return TOKEN_Suffix;
    }

    // Convert Z0 to Null Move (thanks to Marcin Kasperski)
    if (ch == 'Z') {   // Z0 - nullmove in CA notation
        int nextCh = GetChar();
        if (nextCh == '0')
            return TOKEN_Move_Null;
        UnGetChar(nextCh);
    }

    // If we get down this far, the first character of our token is invalid.
    // Probably a letter like C or z, or punctuation or nonprintable.

    GetRestOfWord_WithDots (buf);
    // Any other null-move notations to be checked for here?
    return TOKEN_Invalid;
}


static inline char *
firstNonBlank (char * s)
{
    char *x = s;
    while (*x) {
        if (! charIsSpace(*x))  { return x; }
        x++;
    }
    return x;
}

tokenT
PgnParser::GetNextToken (char * buffer, uint bufSize)
{
    BufEnd = buffer + bufSize - 1;
    if (ParseMode == PARSE_Header) {
        if (EndOfInput()) { return TOKEN_EndOfInput; }

        // We want to read a while line, but first we need to
        // peek at the first character of the line to see if
        // we are past the tags and already at the moves.
        // If this happens, it means there was no blank line
        // between the tags and the moves which is not good PGN,
        // but it is very common we need to accept it.

        char * buf = buffer;
        int ch = GetChar();
        ADDCHAR (buf,ch);
        if (ch == EndChar) { return TOKEN_EndOfInput; }

        // Read past any whitespace, dots and newlines.
        // but preserve them in buffer.
        while ((charIsSpace(ch)  ||  (ch == '.'))) {
            ch = GetChar();
            ADDCHAR (buf, ch);
            if (ch == EndChar) { return TOKEN_EndOfInput; }
        }

        if ((ch == '%')||(ch ==';')) {
            GetLine (buf, bufSize-(buf-buffer));
            return TOKEN_LineComment;
        }

        if (ch == '[') {
            // scid-qt6: only the tag itself, very many empty lines before it left no room for it
            buf = buffer;
            ADDCHAR (buf, ch);
            GetLine (buf, bufSize-(buf-buffer));
            return TOKEN_Tag;
        }

        if (ch == '\0') {
            return TOKEN_TagEnd;
        }

        // We've got the start of the moves.
        UnGetChar (ch);
        return TOKEN_TagEnd;
    }  // End of Header Mode

    if (ParseMode == PARSE_Searching) {
        // Looking for first Header Tag of game.  In this mode, nothing is
        // invalid. Lines without a PGN Header Tag are treated as a Line
        // Comment, even if they don't start with "%" or ";".
        if (EndOfInput())  { return TOKEN_EndOfInput; }
        GetLine (buffer, bufSize);
        char * s = firstNonBlank (buffer);
        if (*s == '[') { return TOKEN_Tag; }
        return TOKEN_LineComment;
    }   // End of Searching mode.

   // If we reach here, we are in Game mode, the most complex.
    return GetGameToken (buffer, bufSize);
}


// PgnParser::AddLineComment():
//      A line starting with ";" is a comment until the end of the line.
//      Store it like a {} comment, with any braces in it made into
//      ( and ), so it can be written back as {}. Lines starting with
//      "%" are ignored.
//
void
PgnParser::AddLineComment (char * buffer, Game * game)
{
    char * s = firstNonBlank (buffer);
    if (*s != ';') { return; }
    s = firstNonBlank (s + 1);
    strTrimRight (s);
    if (*s == 0) { return; }
    strConvertBraces (s);
    if (CharDetector)
        CharDetector->detect (s, strLength (s));
    game->AppendMoveComment (s);
}

//~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
// PgnParser::HeaderComment():
//      scid-qt6: Reads {comments} behind a tag. Returns true if more tags
//      of the same game follow, false if the moves follow.
//
bool
PgnParser::HeaderComment (Game * game)
{
    bool seen = false;
    int ch = GetChar();
    int before = 0; // the last white space, for a "%" or ";" at the start of a line
    while (charIsSpace (ch)  ||  ch == '{') {
        before = ch;
        if (ch == '{') {
            std::string text;
            GetComment (text);
            strSingleSpace (&text[0]);
            game->AppendMoveComment (text.c_str());
            seen = true;
            before = 0;
        }
        ch = GetChar();
    }
    bool more = false;
    if (seen  &&  ch == '[') {
        // "[Event" begins the next game
        const char * event = "Event";
        int next [6];
        uint n = 0;
        while (n < 6) {
            next[n] = GetChar();
            n++;
            if (n > 5  ||  next[n-1] != event[n-1]) { break; }
        }
        more = !(n == 6  &&  charIsSpace (next[5]));
        while (n > 0) { UnGetChar (next[--n]); }
    }
    UnGetChar (ch);
    if (before != 0) { UnGetChar (before); }
    return more;
}

// scid-qt6: the next tag in the same line, or NULL
static const char *
nextTagInLine (const char * s)
{
    while (*s != 0  &&  *s != '"') { s++; }
    if (*s == 0) { return NULL; }
    s++;
    while (*s != 0  &&  *s != '"') {
        if (*s == '\\'  &&  s[1] != 0) { s++; }
        s++;
    }
    if (*s == 0) { return NULL; }
    s++;
    while (charIsSpace (*s)) { s++; }
    if (*s != ']') { return NULL; }
    s++;
    while (charIsSpace (*s)) { s++; }
    return (*s == '[') ? s : NULL;
}

errorT
PgnParser::ParseMoves (Game * game)
{
    char * buffer = new char [MAX_COMMENT_SIZE];
    errorT err = ParseMoves (game, buffer, MAX_COMMENT_SIZE);
    delete[] buffer;
    return err;
}


errorT
PgnParser::ParseMoves (Game * game, char * buffer, uint bufSize)
{
    errorT err = OK;
    uint moveErrorCount  = 0;
    const uint maxMoveErrorsPerGame = 1;
    uint moveErrorLevel = 0;    // variation level of the illegal move
    uint skippedVars = 0;       // open variations behind an illegal move
    uint deepVars = 0;          // scid-qt6: open variations that are nested too deeply, left out
    const uint maxVarLevel = 1000; // functions that call themselves for every level need the stack
    uint commentErrorCount = 0;
    const uint maxCommentErrorsPerGame = 1;
    simpleMoveT sm;
    byte nag;
    std::string comment;
    const uint startLevel = game->GetVarLevel();

    // Uncomment next line to allow castling after King or Rook have moved:
    // game->GetCurrentPos()->SetStrictCastling (false);
    ParseMode = PARSE_Game;
    tokenT token = GetNextToken (buffer, bufSize);
    while (! TOKEN_isResult(token)) {
        if (deepVars > 0  &&  token != TOKEN_Tag  &&  token != TOKEN_EndOfInput) {
            if (token == TOKEN_VarStart) { deepVars++; }
            else if (token == TOKEN_VarEnd) { deepVars--; }
            else if (token == TOKEN_Comment) { GetComment (comment); }
            token = GetNextToken (buffer, bufSize);
            continue;
        }
        switch (token) {
        case TOKEN_Move_Pawn:
        case TOKEN_Move_Promote:
        case TOKEN_Move_Piece:
        case TOKEN_Move_Castle_King:
        case TOKEN_Move_Castle_Queen:
        case TOKEN_Move_Null:
            err = game->GetCurrentPos()->ReadMove (&sm, buffer, token);

            // If king castling failed, maybe it's OO meaning castle queen-side
            // scid-qt6: not if it says O-O
            if (err != OK  &&  token == TOKEN_Move_Castle_King  &&  strchr (buffer, '-') == NULL) {
                err = game->GetCurrentPos()->ReadMove (&sm, buffer, TOKEN_Move_Castle_Queen);
            }

            // The most common type of "illegal" move in standard
            // chess is castling when the king or rook have already
            // moved. So if a castling move failed, turn off
            // strict checking of castling rights and try again,
            // but still print a warning if that succeeded:

            if (err != OK  &&  (token == TOKEN_Move_Castle_King  ||
                                token == TOKEN_Move_Castle_Queen)) {
                bool prevFlag = game->GetCurrentPos()->GetStrictCastling();
                game->GetCurrentPos()->SetStrictCastling (false);
                err = game->GetCurrentPos()->ReadMove (&sm, buffer, token);
                game->GetCurrentPos()->SetStrictCastling (prevFlag);

                // If no longer an error, castling without strict checking
                // worked, but still print a warning about it:
                if (err == OK) {
                    char tempStr[500];
                    snprintf (tempStr, sizeof(tempStr), "(%s) in game %s - %s, %u",
                             buffer, game->GetWhiteStr(), game->GetBlackStr(),
                             date_GetYear (game->GetDate()));
                    LogError ("Warning: illegal castling ", tempStr);
                }
            }

            if (err == OK  &&  moveErrorCount == 0) {
                err = game->AddMove (&sm, NULL);
            }

             // Report an error if the move could not be added:
            if (err != OK) {
                if (moveErrorCount == 0) { moveErrorLevel = game->GetVarLevel(); }
                moveErrorCount++;
                if (moveErrorCount <= maxMoveErrorsPerGame) {
                    char tempStr [500];
                    // Add an error comment to the game:
                    snprintf (tempStr, sizeof(tempStr), "Error reading move: %s", buffer);
                    game->AppendMoveComment (tempStr);
                    snprintf (tempStr, sizeof(tempStr), "Error reading move in game %s - %s, %u: ",
                             game->GetWhiteStr(), game->GetBlackStr(),
                             date_GetYear (game->GetDate()));
                    LogError (tempStr, buffer);
                }
            }
            break;

        case TOKEN_Ignore:
        case TOKEN_MoveNum:
        case TOKEN_Check:
        case TOKEN_Mate:
            break;  // Move numbers, check and made symbols: just ignore.

        case TOKEN_Nag:
            nag = game_parseNag (buffer);
            if (moveErrorCount == 0  &&  game->AddNag (nag) == ERROR_GameFull) { // scid-qt6
                LogError ("Warning: Too many annotation symbols for one move: ", buffer);
            }
            break;

        case TOKEN_Suffix:
            nag = game_parseNag (buffer);
            if (nag == 0) {
                LogError ("Warning: Invalid annotation symbol: ", buffer);
            } else {
                if (moveErrorCount == 0) {
                    if (game->AddNag (nag) == ERROR_GameFull) { // scid-qt6
                        LogError ("Warning: Too many annotation symbols for one move: ", buffer);
                    }
                }
            }
            break;

        case TOKEN_VarStart:
            // scid-qt6: a variation of a move that is not there
            if (moveErrorCount > 0) { skippedVars++; break; }
            if (game->GetVarLevel() >= maxVarLevel) {
                LogError ("Error: Variations nested too deeply, left out", "");
                deepVars = 1;
                break;
            }
            if (game->AddVariation() != OK) {
                LogError ("Error: Unable to add variation", "");
                return ERROR_Game;
            }
            break;

        case TOKEN_VarEnd:
            if (skippedVars > 0) { skippedVars--; break; }
            // scid-qt6: do not leave the variation in which the caller started, the next moves would replace those of the game
            if (startLevel > 0  &&  game->GetVarLevel() <= startLevel) {
                LogError ("Error: \")\" without a variation", "");
                return ERROR_Game;
            }
            game->MoveExitVariation();
            game->MoveForward();
            // An illegal move ends its own variation, not the whole game
            if (moveErrorCount > 0  &&  game->GetVarLevel() < moveErrorLevel) { moveErrorCount = 0; }
            break;

        case TOKEN_Comment:
            GetComment (comment);
            // We remove extra spaces from comments.
            // Problem is, this is fine for indented comments (as we'd find in column formatted pgn)
            // , but not desirable for non-indented comments, where we want to preserve newlines (for eg)
            strSingleSpace (&comment[0]);
            game->AppendMoveComment (comment.c_str());
            break;

        case TOKEN_LineComment:
            AddLineComment (buffer, game);
            break;

        case TOKEN_CommentEnd:
            if (commentErrorCount < maxCommentErrorsPerGame) {
                char tempStr [500];
                snprintf (tempStr, sizeof(tempStr), " in game %s - %s, %u: ",
                    game->GetWhiteStr(), game->GetBlackStr(),
                    date_GetYear (game->GetDate()));
                LogError ("Warning: \"}\" seen outside a comment", tempStr);
                commentErrorCount++;
            }
            break;

        case TOKEN_Tag:
            // This is often seen when missing TOKEN_Result
            LogError ("PGN header '[' seen inside game (result missing ?)", "");
            return ERROR_Game;

        case TOKEN_EndOfInput:
            if (EndOfInputWarnings) {
                LogError ("End of input reached in game (result missing ?)", "");
                return ERROR_Game;
            } else {
                return OK;
            }

        default:
            LogError ("Error: Unexpected symbol: ", buffer);
        }

        token = GetNextToken (buffer, bufSize);
    }

    // Now the token value is the game result:
    resultT r = RESULT_None;
    switch (token) {
    case TOKEN_Result_White: r = RESULT_White; break;
    case TOKEN_Result_Black: r = RESULT_Black; break;
    case TOKEN_Result_Draw:  r = RESULT_Draw;  break;
    default:
        r = RESULT_None;
    }

    // Verify the result matches that from the header:
    if (r != game->GetResult()) {
        // Use the end-of-game result instead of the header tag result:
        game->SetResult (r);
        if (ResultWarnings) {
            LogError ("Result did not match the header result", "");
        }
    }
    return OK;
}


//~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
// PgnParser::ParseGame():
//      Parses the next game from the input source.
//      Returns: OK if a game was found and free of fatal errors;
//               ERROR_NotFound if no game was found;
//               or some other appropriate error code upon error.
//
errorT
PgnParser::ParseGame (Game * game)
{
    char * buffer = new char [MAX_COMMENT_SIZE];
    uint preGameTextLength = 0;

    char * preGameTextBuffer = new char [MAX_COMMENT_SIZE];

    GameCounter++;
    errorT err = ERROR_NotFound;
    ParseMode = PARSE_Searching;
    tokenT token = GetNextToken (buffer, MAX_COMMENT_SIZE);
    while (token != TOKEN_EndOfInput) {
        if (TOKEN_isTag (token)) {
            // Found a PGN Header tag, e.g. [Event "..."]
            if (ParseMode == PARSE_Searching) {
                // This is the first tag of a new game:
                game->Clear();
                if (StorePreGameText  &&  preGameTextLength > 0
                    &&  ! strIsAllWhitespace (preGameTextBuffer)) {
                    // Remove last newline and store pre-game comment:
                    preGameTextBuffer[preGameTextLength-1] = 0;
                    if (CharDetector) { CharDetector->detect (preGameTextBuffer, strLength (preGameTextBuffer)); } // scid-qt6
                    game->SetMoveComment (preGameTextBuffer);
                }
                ParseMode = PARSE_Header;
            }
            // scid-qt6: a line may have several tags
            for (const char * tag = buffer; tag != NULL; tag = nextTagInLine (tag)) {
            errorT pgnRes = ExtractPgnTag (tag, game);
            // Don't throw errors for null pgn tags - too verbose
            if (pgnRes != OK && pgnRes != ERROR_PGNTagNull && pgnRes != ERROR_InvalidFEN ) {
                LogError ("Error reading tag: ", tag);
            }
            }

        } else if (token == TOKEN_LineComment  &&  ParseMode == PARSE_Header) {
            // A ";" comment between the tags and the moves:
            AddLineComment (buffer, game);

        } else if (token == TOKEN_LineComment) {
            // Add the line to the pre-game text if necessary:
            if (preGameTextLength > 0  ||  buffer[0] != 0) {
                uint len = strLength (buffer);
                if (preGameTextLength + len + 1 < MAX_COMMENT_SIZE) {
                    strCopy (&(preGameTextBuffer[preGameTextLength]), buffer);
                    preGameTextLength += len;
                    preGameTextBuffer[preGameTextLength] = '\n';
                    preGameTextLength++;
                    preGameTextBuffer[preGameTextLength] = 0;
                }
            }

        } else if (token == TOKEN_Comment) {
            // Get, but ignore, this comment:
            { std::string ignored; GetComment (ignored); }

        } else if (token == TOKEN_TagEnd  &&  HeaderComment (game)) {
            // more tags follow
        } else if (token == TOKEN_TagEnd) {
            // A blank line after the PGN header tags:
            ParseMode = PARSE_Game;
            err = ParseMoves (game, buffer, MAX_COMMENT_SIZE);
            break;
        } else {
            // Any other token is invalid here:
            LogError ("Warning: Invalid text in PGN game header: ", buffer);
        }

        token = GetNextToken (buffer, MAX_COMMENT_SIZE);
    }
    delete[] buffer;
    delete[] preGameTextBuffer;

    if (err != ERROR_NotFound && CharDetector)
    {
        CharDetector->finish();

        if (CharDetector->charset() != CharsetDetector::UTF8)
            DoCharsetConversion(game);

        CharDetector->reset();
        CharConverter->reset();
    }

    if (ParseMode == PARSE_Header) {
        if (EndOfInputWarnings) {
            LogError ("Warning: End of input in PGN header tags section", "");
            err = ERROR_Game;
        } else {
            err = OK;
        }
    }
    return err;
}


std::string
PgnParser::ConvertToUTF8(char * str)
{
    std::string tmp(str);

    if (tmp.empty())
        return tmp;

    std::string res;

    if (CharDetector->isASCII() && !CharConverter->fixLatin1(tmp, res))
        res.clear();

    if (res.empty())
        CharConverter->convertToUTF8(tmp, res);

    return res;
}


typedef char* (Game::*GetTag)();
typedef void (Game::*SetTag)(const char *);

struct Pair
{
  GetTag getter;
  SetTag setter;
  Pair(GetTag g, SetTag s) :getter(g), setter(s) {}
};

static Pair GetSetTbl[5] =
{
  Pair(&Game::GetEventStr, &Game::SetEventStr ),
  Pair(&Game::GetSiteStr,  &Game::SetSiteStr  ),
  Pair(&Game::GetWhiteStr, &Game::SetWhiteStr ),
  Pair(&Game::GetBlackStr, &Game::SetBlackStr ),
  Pair(&Game::GetRoundStr, &Game::SetRoundStr ),
};


void
PgnParser::DoCharsetConversion(Game * game)
{
    CharConverter->setupDetected();

    // Convert standard tags.

    for (unsigned i = 0; i < sizeof(::GetSetTbl)/sizeof(::GetSetTbl[0]); ++i)
    {
        Pair const& p = ::GetSetTbl[i];

        char * str((game->*p.getter)());

        if (!CharsetConverter::isAscii(str))
            (game->*p.setter)(ConvertToUTF8(str).c_str());
    }

    // Convert extra tags.

    tagT * tag = game->GetExtraTags();
    tagT * end = tag + game->GetNumExtraTags();

    for ( ; tag < end; ++tag)
    {
        if (!CharsetConverter::isAscii(tag->value))
        {
            std::string res(ConvertToUTF8(tag->value));
            delete [] tag->value;
            tag->value = strDuplicate(res.c_str());
        }
    }

    // Convert comments.
    game->MoveToPly(0);
    ConvertComments(game);
}


void
PgnParser::ConvertComments(Game * game)
{
    if (game->GetMoveComment())
    {
        char * str(game->GetMoveComment());

        if (!CharsetConverter::isAscii(str))
            game->SetMoveComment(ConvertToUTF8(str).c_str());
    }

    while (game->GetCurrentMove())
    {
        if (uint n = game->GetNumVariations())
        {
            for (uint i = 0; i < n; ++i)
            {
                game->MoveIntoVariation(i);
                ConvertComments(game);
                game->MoveExitVariation();
            }
        }

        game->MoveForward();

        if (game->GetMoveComment())
        {
            char * str(game->GetMoveComment());

            if (!CharsetConverter::isAscii(str))
                game->SetMoveComment(ConvertToUTF8(str).c_str());
        }
    }
}


//////////////////////////////////////////////////////////////////////
//  EOF: pgnparse.cpp
//////////////////////////////////////////////////////////////////////
