package org.petero.droidfish;

/**
 * Replacement for the Android resource class of DroidFish, so that the game logic files in
 * org.petero.droidfish.gamelogic can be used unchanged in a plain JVM module.
 * The numbers are only identifiers; texts come from ChessErrors (Kotlin side).
 */
public final class R {
    private R() {}
    public static final class string {
        private string() {}
        public static final int err_too_few_spaces = 1;
        public static final int err_invalid_piece = 2;
        public static final int err_invalid_side = 3;
        public static final int err_invalid_castling_flags = 4;
        public static final int err_invalid_en_passant_square = 5;
        public static final int err_white_num_kings = 6;
        public static final int err_black_num_kings = 7;
        public static final int err_king_capture_possible = 8;
        public static final int err_pawn_on_first_last_rank = 9;
        public static final int err_too_many_columns = 10;
        public static final int err_too_many_rows = 11;
        public static final int err_too_many_white_pieces = 12;
        public static final int err_too_many_black_pieces = 13;
    }
}
