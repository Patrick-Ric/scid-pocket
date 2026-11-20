package io.github.patrickric.scidpocket.chess

/**
 * Piece letters of the move notation in the language of the user (Patrick 20.11.: "in Germany S for
 * Springer"), taken from Scid vs PC (tcl/language.tcl, transPieces). Only for showing: PGN that is
 * copied, shared or saved keeps the English letters K Q R B N. Languages without an entry there
 * (English, Polish, Russian, Chinese, Finnish, Serbian, Brazilian Portuguese …) keep K Q R B N; Greek
 * is left out, its letters in Scid vs PC are stored in an old 8-bit encoding.
 */
object PieceLetters {
    /** Language (ISO 639-1) -> letters for K Q R B N. */
    private val LETTERS = mapOf(
        "de" to "KDTLS",   // Deutsch:     König Dame Turm Läufer Springer
        "fr" to "RDTFC",   // Français:    Roi Dame Tour Fou Cavalier
        "es" to "RDTAC",   // Español:     Rey Dama Torre Alfil Caballo
        "it" to "RDTAC",   // Italiano:    Re Donna Torre Alfiere Cavallo
        "nl" to "KDTLP",   // Nederlands:  Koning Dame Toren Loper Paard
        "cs" to "KDVSJ",   // Čeština:     Král Dáma Věž Střelec Jezdec
        "hu" to "KVBFH",   // Magyar:      Király Vezér Bástya Futó Huszár
        "nb" to "KDTLS", "no" to "KDTLS", "nn" to "KDTLS",   // Norsk
        "sv" to "KDTLS",   // Svenska:     Kung Dam Torn Löpare Springare
        "tr" to "SVKFA",   // Türkçe:      Şah Vezir Kale Fil At
        "pt" to "RDTBC",   // Português:   Rei Dama Torre Bispo Cavalo
    )

    /** Map from the English letter to the letter of [language]; empty if it uses K Q R B N. */
    fun of(language: String): Map<Char, Char> {
        val l = LETTERS[language.lowercase().substringBefore('-').substringBefore('_')] ?: return emptyMap()
        return "KQRBN".zip(l).filter { (a, b) -> a != b }.toMap()
    }

    /** [text] (SAN moves, also several with move numbers) with the letters of [map]. */
    fun apply(text: String, map: Map<Char, Char>): String =
        if (map.isEmpty()) text else buildString(text.length) { for (c in text) append(map[c] ?: c) }
}
