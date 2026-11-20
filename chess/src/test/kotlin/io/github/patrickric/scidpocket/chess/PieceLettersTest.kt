package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Test

class PieceLettersTest {
    @Test fun lettersAsInScidVsPc() {
        val de = PieceLetters.of("de")
        assertEquals("1.e4 e5 2.Sf3 Sc6 3.Lb5 a6 4.O-O", PieceLetters.apply("1.e4 e5 2.Nf3 Nc6 3.Bb5 a6 4.O-O", de))
        assertEquals("Dxf7#", PieceLetters.apply("Qxf7#", de))
        assertEquals("e8=D+", PieceLetters.apply("e8=Q+", de))
        assertEquals("Txb8", PieceLetters.apply("Rxb8", de))       // file b stays, rook becomes T
        assertEquals("Ke2", PieceLetters.apply("Ke2", de))
        assertEquals("Rf3 Dd1 Tb1 Fc4 Ce5", PieceLetters.apply("Kf3 Qd1 Rb1 Bc4 Ne5", PieceLetters.of("fr")))
        assertEquals("Lb5", PieceLetters.apply("Bb5", PieceLetters.of("de-DE")))
        assertEquals(emptyMap<Char, Char>(), PieceLetters.of("en"))
        assertEquals(emptyMap<Char, Char>(), PieceLetters.of("ru"))
        assertEquals("Nf3", PieceLetters.apply("Nf3", PieceLetters.of("en")))
    }
}
