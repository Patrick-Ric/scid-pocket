package io.github.patrickric.scidpocket.scidcore

/**
 * Raw access to the Syzygy probing code (libsyzygy.so: DroidFish's rtb code + jni/syzygy_jni.cpp).
 * Squares and pieces are numbered as in DroidFish's Position class.
 */
object Syzygy {
    init { System.loadLibrary("syzygy") }

    /** "No information" in [nativeProbe]'s result. */
    const val NOINFO = 1000

    /** Opens the tables in [path] (folders separated by ':'; "" = none). Returns the most pieces covered (0 = none). */
    @JvmStatic external fun nativeInit(path: String): Int

    /**
     * [result] gets [WDL, DTZ] for the side to move: WDL 1 win, 0 draw, -1 loss; DTZ plies to the next
     * capture or pawn move, signed like WDL (0 = draw). [NOINFO] where the tables say nothing.
     */
    @JvmStatic external fun nativeProbe(
        squares: ByteArray, whiteMove: Boolean, epSquare: Int, castleMask: Int,
        halfMoveClock: Int, fullMoveCounter: Int, result: IntArray,
    )
}
