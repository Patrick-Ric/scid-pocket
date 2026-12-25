package io.github.patrickric.scidpocket

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the screens of the app on the PC and writes them as pictures to app/build/shots/.
 * Not a pass/fail test of the look: the pictures are for looking at. It fails if a screen crashes.
 * Size of the Moto G30: 720 x 1600, density 280 dpi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-280dpi")
class ScreenshotTest {
    private val root = File(System.getProperty("scidpocket.root") ?: "..")
    private val shots = File(root, "app/build/shots").apply { mkdirs() }
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private fun settle() = Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    /** View models of this test; their engines are stopped afterwards, so that no engine of an
     *  earlier test keeps the processor busy (the play tests failed in the full run because of that). */
    private val vms = ArrayList<AppViewModel>()
    private fun newVm() = AppViewModel(app).also { vms.add(it) }

    @org.junit.After fun stopEngines() {
        for (vm in vms) { vm.engine.stopPlay(); vm.engine.cancelAnnotate(); vm.engine.shutdown() }
    }

    private fun shot(name: String, vm: AppViewModel) {
        settle()
        captureRoboImage(File(shots, "$name.png").path) { AppRoot(vm, {}) }
    }

    /** Waits until [done] (at most [ms]); the PC may be busy with other programs, fixed waits failed then. */
    private fun waitUntil(ms: Long = 20_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!done() && System.currentTimeMillis() < end) waitFor(100)
    }

    /** Lets engine results (posted from other threads) arrive for [ms] milliseconds. */
    private fun waitFor(ms: Long) {
        val end = System.currentTimeMillis() + ms
        // The clock of the main looper also moves on, so that coroutine delays (puzzle trainer) end.
        while (System.currentTimeMillis() < end) { Thread.sleep(50); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)) }
    }

    private fun lichessGame(vm: AppViewModel) {
        val pgn = File(root, "chess/src/test/resources/lichess50.pgn").readText().substringAfter("[Event \"IM Round 6").let { "[Event \"IM Round 6$it" }
        vm.loadPgnText(pgn)
    }

    @Test fun boardWithGame() {
        val vm = newVm()
        lichessGame(vm)
        vm.showPanel(Panel.Moves)
        repeat(23) { vm.goForward() }
        // engine off: the line below the board shows the moves around the current one (Patrick 24.12.)
        val (text, bold) = vm.moveWindow(2)
        org.junit.Assert.assertEquals("11.Bg5 h6 12.Bd2 Ng8 13.g4", text)
        org.junit.Assert.assertEquals("12.Bd2", text.substring(bold!!))
        shot("board-game", vm)
    }

    @Test fun editMove() {
        val vm = newVm()
        vm.loadPgnText("[Event \"t\"]\n\n1.e4 e5 (1...c5 2.Nf3 (2.c3 d5) 2...d6) 2.Nf3 {Gut} *\n")
        vm.showPanel(Panel.Moves)
        val c3 = vm.game.root.children[0].children[1].children[1]
        vm.goTo(c3)
        vm.dialog = Dialog.EditMove(c3)
        shot("edit-move", vm)
        vm.dialog = null
        // assessment and comment, then promote twice: 1...c5 2.c3 d5 becomes the main line
        vm.editMove(c3, listOf(5, 14), "Solide")
        vm.promoteVariation(c3, all = true)
        org.junit.Assert.assertEquals(listOf("e4", "c5", "c3", "d5"), vm.game.mainLine().map { it.san })
        org.junit.Assert.assertTrue(vm.modified)
        org.junit.Assert.assertEquals("Solide", c3.commentAfter)
        // delete the variation 1...e5 while the board stands in it: the board goes to its branch point
        val e5 = vm.game.root.children[0].children[1]
        org.junit.Assert.assertEquals("e5", e5.san)
        vm.goTo(e5.children[0])
        vm.deleteVariation(e5.children[0])
        org.junit.Assert.assertSame(vm.game.root.children[0], vm.node)
        vm.deleteFromHere(c3)
        // the next variation (2.Nf3 d6) moves up into its place
        org.junit.Assert.assertEquals(listOf("e4", "c5", "Nf3", "d6"), vm.game.mainLine().map { it.san })
        shot("edit-move-after", vm)
    }

    /** Syzygy at the board with the real 3-4 piece tables in build/syzygy (tools: see STAND.md). */
    @Test fun tablebase() {
        val tables = File(root, "build/syzygy")
        org.junit.Assume.assumeTrue("no tables in build/syzygy", (tables.list()?.size ?: 0) > 0)
        val vm = newVm()
        vm.engine.changeSyzygyPath(tables.path)
        // queen against rook: White wins; Qxc2 wins at once (DTZ 1), a king move only later
        vm.loadPgnText("[Event \"KQKR\"]\n[SetUp \"1\"]\n[FEN \"4k3/8/8/8/8/8/2r5/3QK3 w - - 0 1\"]\n\n*\n")
        vm.showPanel(Panel.Tablebase)
        waitUntil { vm.tablebase.info?.status == TbInfo.Status.Ok }
        val info = vm.tablebase.info!!
        org.junit.Assert.assertEquals(1, info.position!!.wdl)
        org.junit.Assert.assertEquals("Qxc2", info.moves.first().san)
        org.junit.Assert.assertEquals(1, info.moves.first().result.dtz)
        // Kd2?? is not possible (check by the rook? no: c2 rook attacks d2) - every legal move is listed
        org.junit.Assert.assertEquals(org.petero.droidfish.gamelogic.MoveGen.instance.legalMoves(vm.position).size, info.moves.size)
        vm.onSquareTapped(3)             // the queen on d1: coloured targets on the board
        org.junit.Assert.assertTrue(vm.tbTargets.isNotEmpty())
        shot("tablebase", vm)
        // king and pawn against king, the defender in front of the pawn: draw
        vm.loadPgnText("[Event \"KPK\"]\n[SetUp \"1\"]\n[FEN \"4k3/8/8/8/8/8/4P3/4K3 b - - 0 1\"]\n\n*\n")
        waitUntil { vm.tablebase.info?.fen?.startsWith("4k3/8/8/8/8/8/4P3") == true }
        org.junit.Assert.assertEquals(0, vm.tablebase.info!!.position!!.wdl)
        // five pieces: more than the tables cover
        vm.loadPgnText("[Event \"5\"]\n[SetUp \"1\"]\n[FEN \"4k3/8/8/8/8/8/2r1P3/3QK3 w - - 0 1\"]\n\n*\n")
        waitUntil { vm.tablebase.info?.status == TbInfo.Status.TooManyPieces }
        shot("tablebase-5", vm)
    }

    @Test fun boardEmpty() {
        val vm = newVm()
        vm.showPanel(Panel.Moves)
        shot("board-empty", vm)
    }

    @Test fun enginePanel() {
        val vm = newVm()
        lichessGame(vm)
        vm.showPanel(Panel.Engine)
        org.junit.Assert.assertTrue("choosing the engine panel starts the engine", vm.engine.analysing)
        repeat(30) { vm.goForward() }
        waitFor(2500)
        shot("engine", vm)
        vm.engine.changeArrowMode(ArrowMode.Absolute)
        waitFor(1500)
        shot("engine-absolute", vm)
        // black and grey as Scid vs PC (Patrick 23.11.)
        vm.engine.changeArrowMode(ArrowMode.Mono)
        waitFor(1500)
        shot("engine-mono", vm)
        vm.engine.changeArrowMode(ArrowMode.Relative)
        // the engine area shows the lines, so the line below the board shows the moves (Patrick 25.12.): see engine*.png
        vm.engine.shutdown()
    }

    /** DroidFish's way of adding moves and its "Edit game" menu (long press in the PGN panel). */
    @Test fun moveMenuAndAddMove() {
        val vm = newVm()
        vm.loadPgnText("[Event \"t\"]\n\n1.e4 e5 (1...c5 2.Nf3) 2.Nf3 Nc6 *\n")
        vm.goTo(vm.game.root.children[0])
        // analysis: a new move becomes the last variation, the main line stays
        vm.playSan("e6")
        org.junit.Assert.assertEquals(listOf("e5", "c5", "e6"), vm.game.root.children[0].children.map { it.san })
        // a known move is only followed
        vm.goTo(vm.game.root.children[0]); vm.playSan("c5")
        org.junit.Assert.assertEquals(listOf("e5", "c5", "e6"), vm.game.root.children[0].children.map { it.san })
        // discard variations: only the played move stays
        vm.toggleDiscardVariations()
        try {
            vm.goTo(vm.game.root.children[0]); vm.playSan("e5")
            org.junit.Assert.assertEquals(listOf("e5"), vm.game.root.children[0].children.map { it.san })
        } finally { vm.toggleDiscardVariations() }
        vm.showPanel(Panel.Pgn)
        val e5 = vm.game.root.children[0].children[0]
        vm.goTo(e5)
        vm.dialog = Dialog.MoveMenu(e5)
        shot("move-menu", vm)
        vm.dialog = null
        vm.addNullMove()
        org.junit.Assert.assertEquals("--", vm.node.san)
        println("PGN with null move:\n" + vm.currentPgn())
    }

    /** Piece sets of DroidFish and the dark design (Patrick 16.11.). */
    @Test fun pieceSetsAndDesign() {
        val vm = newVm()
        lichessGame(vm)
        repeat(23) { vm.goForward() }
        vm.showPanel(Panel.Moves)
        try {
            for (set in listOf("merida", "alpha", "leipzig", "chesscases")) {
                vm.changePieceSet(set)
                shot("pieces-$set", vm)
            }
            vm.changeThemeMode(ThemeMode.Dark)
            shot("design-dark", vm)
            vm.tab = Tab.Settings
            shot("settings-design", vm)
        } finally {
            vm.changePieceSet(io.github.patrickric.scidpocket.ui.PieceSets.DEFAULT)
            vm.changeThemeMode(ThemeMode.System)
        }
    }

    /** Board editor (Lichess app / DroidFish EditBoard). */
    @Test fun setupPosition() {
        val vm = newVm()
        lichessGame(vm)
        repeat(23) { vm.goForward() }
        vm.openSetup()
        shot("setup-from-game", vm)
        vm.setupClear()
        shot("setup-empty", vm)
        fun sq(n: String) = org.petero.droidfish.gamelogic.TextIO.getSquare(n)
        vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.WKING); vm.setupTap(sq("e1"))
        vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.WROOK); vm.setupTap(sq("h1"))
        vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.BKING); vm.setupTap(sq("e8"))
        vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.BPAWN); vm.setupTap(sq("d5"))
        vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.WPAWN); vm.setupTap(sq("e5"))
        vm.setupMove(sq("e5"), sq("c5"))       // dragged
        vm.setupMove(sq("c5"), sq("e5"))
        vm.setupToggleCastle(org.petero.droidfish.gamelogic.Position.H1_CASTLE)
        vm.setupEp(sq("d6"))
        shot("setup-built", vm)
        org.junit.Assert.assertEquals("4k3/8/8/3pP3/8/8/8/4K2R w K d6 0 1", io.github.patrickric.scidpocket.chess.BoardSetup.fen(vm.setup!!.position))
        vm.newGame()                           // nothing unsaved: no question
        vm.openSetup(); vm.setupLoad("4k3/8/8/3pP3/8/8/8/4K2R w K d6 0 1")
        vm.closeSetup(apply = true)
        org.junit.Assert.assertEquals(Tab.Board, vm.tab)
        org.junit.Assert.assertEquals("4k3/8/8/3pP3/8/8/8/4K2R w K d6 0 1", vm.game.header("FEN"))
        vm.playSan("exd6")
        org.junit.Assert.assertEquals("exd6", vm.node.san)
    }

    /** Landscape: board on the left, the rest on the right (Moto G30 turned: 914 x 411 dp). */
    @Test @Config(qualifiers = "w914dp-h411dp-land-280dpi") fun landscape() {
        val vm = newVm()
        lichessGame(vm)
        repeat(23) { vm.goForward() }
        vm.showPanel(Panel.Moves)
        shot("land-board", vm)
        vm.showPanel(Panel.Graph)
        shot("land-graph", vm)
        vm.openSetup()
        shot("land-setup", vm)
        vm.closeSetup(apply = false)
        vm.tab = Tab.Puzzles
        waitFor(1500)
        shot("land-puzzle", vm)
        vm.tab = Tab.Settings
        shot("land-settings", vm)
        vm.tab = Tab.Database
        shot("land-database", vm)
    }

    @Test fun graphAndPgnPanel() {
        val vm = newVm()
        lichessGame(vm)
        repeat(40) { vm.goForward() }
        vm.showPanel(Panel.Graph)
        vm.changeGraphView(GraphView.Score)
        shot("graph", vm)
        vm.toggleGraphStats()
        shot("graph-stats", vm)
        vm.toggleGraphStats()
        vm.changeGraphView(GraphView.Time)
        shot("graph-time", vm)
        vm.changeGraphView(GraphView.TimeScore)
        shot("graph-time-score", vm)
        // a move with an assessment: the badge on its square (Patrick 21.11.)
        // (this game has no signs in the PGN: the blunder comes from the evaluations, as the red dot of the graph)
        val marked = vm.game.mainLine().first { n -> io.github.patrickric.scidpocket.ui.moveGlyph(vm, n) == 4 }
        vm.goTo(marked, animate = false)
        shot("board-glyph", vm)
        vm.changeGraphView(GraphView.Score)
        vm.showPanel(Panel.Pgn)
        shot("pgn", vm)
    }

    @Test fun annotateShortGame() {
        val vm = newVm()
        vm.loadPgnText("1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6 4. Ng5 d5 5. exd5 Nxd5 6. Nxf7 Kxf7 7. Qf3+ Ke8 8. Bxd5 Qe7 9. Bxc6+ bxc6 10. Qxc6+ Kd8 11. Qxa8 *")
        vm.showPanel(Panel.Graph)
        vm.engine.annotate(150)
        waitFor(500)
        waitUntil(30_000) { !vm.engine.annotating }
        org.junit.Assert.assertFalse("annotation must be finished", vm.engine.annotating)
        vm.goToMoveNumber(8)
        shot("annotated-graph", vm)
        vm.showPanel(Panel.Moves)
        shot("annotated-moves", vm)
        println("ANNOTATED PGN:\n" + vm.currentPgn())
        vm.engine.shutdown()
    }

    /** Patrick 16.11.: after a second analysis the graph still showed the first one. */
    @Test fun annotateTwice() {
        val vm = newVm()
        vm.loadPgnText("1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6 4. Ng5 d5 5. exd5 Nxd5 6. Nxf7 Kxf7 7. Qf3+ Ke8 8. Bxd5 Qe7 9. Bxc6+ bxc6 10. Qxc6+ Kd8 11. Qxa8 *")
        vm.showPanel(Panel.Graph)
        vm.engine.annotate(300)
        waitFor(500)
        waitUntil(30_000) { !vm.engine.annotating }
        settle()
        val first = vm.game.mainLine().map { it.commentAfter }
        shot("annotate-1", vm)
        vm.engine.annotate(10, forward = true, watch = true)
        waitFor(500)
        waitUntil(30_000) { !vm.engine.annotating }
        settle()
        val second = vm.game.mainLine().map { it.commentAfter }
        shot("annotate-2", vm)
        println("FIRST:  $first\nSECOND: $second")
        org.junit.Assert.assertNotEquals("second analysis must write new scores", first, second)
    }

    @Test fun gamesPanelAndDatabase() {
        val vm = newVm()
        val base = File(shots, "shotbase")
        for (e in listOf(".si4", ".sg4", ".sn4")) File(base.path + e).delete()
        io.github.patrickric.scidpocket.scidcore.ScidDatabase.create(base.path)
        io.github.patrickric.scidpocket.scidcore.ScidDatabase.open(base.path, readOnly = false).use { it.importPgn(File(root, "chess/src/test/resources/annotated30.pgn").path) }
        vm.openDatabase(File(base.path + ".si4"), 3)
        waitFor(1500)
        vm.showPanel(Panel.Games)
        waitFor(500)
        shot("games-panel", vm)
        vm.showPanel(Panel.Moves)
        shot("variations", vm)
        vm.tab = Tab.Database
        waitFor(300)
        shot("database", vm)
        // the file list: every base with 🌳 "open as tree" (Patrick 23.11.)
        vm.browsingFiles = true
        waitFor(300)
        shot("database-files", vm)
        vm.openAsTree(base.path + ".si4")
        waitFor(1500)
        org.junit.Assert.assertEquals(Tab.Board, vm.tab)
        org.junit.Assert.assertEquals(Panel.Tree, vm.panel)
        shot("tree-from-list", vm)
    }

    @Test fun treePanel() {
        val bases = File("/home/pg/Downloads/Schach/scid SI4/Bundesliga_all.si4")
        org.junit.Assume.assumeTrue(bases.exists())
        val vm = newVm()
        vm.showPanel(Panel.Tree)
        vm.openDatabase(bases)
        waitFor(1500)
        vm.tab = Tab.Board
        for (m in listOf("e4", "c5", "Nf3", "d6")) { vm.playSan(m); waitFor(600) }
        org.junit.Assert.assertNotNull(vm.tree)
        shot("tree", vm)
    }

    @Test fun settingsScreen() {
        val vm = newVm()
        vm.tab = Tab.Settings
        shot("settings", vm)
        // search (Patrick 23.11.): only the options about arrows are left
        vm.settingsQuery = "arrow"
        shot("settings-search", vm)
        vm.settingsQuery = "animation"
        shot("settings-search-animation", vm)
        vm.settingsQuery = ""
    }

    @Test fun playAgainstEngine() {
        val vm = newVm()
        vm.showPanel(Panel.Engine)
        vm.engine.startPlay(PlayState(userWhite = false, baseMs = 0, incMs = 0, moveTimeMs = 500, elo = 1500))
        waitUntil { vm.game.mainLine().isNotEmpty() }
        org.junit.Assert.assertEquals("the engine has made its first move", 1, vm.game.mainLine().size)
        shot("play", vm)
        vm.engine.shutdown()
    }

    @Test fun playWithClockAsBlack() {
        val vm = newVm()
        vm.showPanel(Panel.Graph)
        vm.engine.startPlay(PlayState(userWhite = false, baseMs = 300_000, incMs = 3000, moveTimeMs = 0, elo = 1600))
        waitUntil { vm.game.mainLine().isNotEmpty() }   // the app gives the limited engine 300 s / 60 + 3 s / 2 = 6.5 s
        org.junit.Assert.assertEquals("the engine has made its first move", 1, vm.game.mainLine().size)
        vm.engine.shutdown()
    }

    /** Plays real puzzles of the package: wrong move, right moves, solution, theme list. */
    @Test fun puzzles() {
        val vm = newVm()
        vm.tab = Tab.Puzzles
        val p = vm.puzzles
        vm.openPuzzles()
        val t0 = System.currentTimeMillis()
        while (p.preparing >= 0f && p.error == null && System.currentTimeMillis() - t0 < 60_000) waitFor(200)
        org.junit.Assert.assertNull(p.error)
        org.junit.Assert.assertEquals(150_000, p.count)
        println("puzzle index built in ${System.currentTimeMillis() - t0} ms")
        org.junit.Assert.assertEquals(150_000, p.themeCounts[0])
        waitFor(800)                                    // the opponent's first move
        org.junit.Assert.assertEquals(1, p.node.ply)
        shot("puzzle-turn", vm)

        // a wrong move: any legal move that is not the solution and not a mate
        val pos = p.position
        val right = p.node.mainChild!!.move!!
        val legal = org.petero.droidfish.gamelogic.MoveGen.instance.legalMoves(org.petero.droidfish.gamelogic.Position(pos))
        val wrong = legal.first { it != right && it.promoteTo == org.petero.droidfish.gamelogic.Piece.EMPTY }
        p.onSquare(wrong.from); p.onSquare(wrong.to)
        org.junit.Assert.assertEquals(io.github.patrickric.scidpocket.puzzle.Feedback.NotTheMove, p.feedback)
        shot("puzzle-wrong", vm)
        waitFor(1000)
        org.junit.Assert.assertEquals(1, p.node.ply)    // taken back

        // now the solution, move by move as a user would play it
        while (!p.done) {
            val m = p.node.mainChild!!.move!!
            p.onSquare(m.from); p.onSquare(m.to)
            p.promotion?.let { c -> p.choosePromotion(c.first { it == m }) }
            waitFor(700)
        }
        org.junit.Assert.assertEquals(io.github.patrickric.scidpocket.puzzle.Feedback.Complete, p.feedback)
        org.junit.Assert.assertTrue("failed puzzle lowers the rating", p.ratingDiff < 0)
        shot("puzzle-complete", vm)

        // next puzzle solved without mistakes
        p.next()
        waitFor(800)
        while (!p.done) {
            val m = p.node.mainChild!!.move!!
            p.onSquare(m.from); p.onSquare(m.to)
            p.promotion?.let { c -> p.choosePromotion(c.first { it == m }) }
            waitFor(700)
        }
        org.junit.Assert.assertEquals(io.github.patrickric.scidpocket.puzzle.Feedback.Success, p.feedback)
        org.junit.Assert.assertTrue(p.ratingDiff > 0)
        shot("puzzle-success", vm)

        p.next(); waitFor(800); p.hint()
        shot("puzzle-hint", vm)
        p.showSolution(); waitUntil(30_000) { p.done }
        org.junit.Assert.assertTrue(p.done)
        org.junit.Assert.assertEquals("hint: not rated (as Lichess)", 0, p.ratingDiff)
        org.junit.Assert.assertEquals(io.github.patrickric.scidpocket.puzzle.Feedback.Complete, p.feedback)

        p.showThemes = true
        shot("puzzle-themes", vm)
        p.showThemes = false
        // history: every puzzle played to the end, newest first; the first had a wrong move (2 tries)
        org.junit.Assert.assertEquals(3, p.history.size)
        org.junit.Assert.assertEquals(listOf(false, true, false), p.history.map { it.won }.reversed())
        org.junit.Assert.assertEquals(2, p.history.last().tries)
        p.showHistory = true
        shot("puzzle-history", vm)
        p.close()
    }

    @Test fun openingBook() {
        val vm = newVm()
        vm.selectBook("gm2600.bin")
        vm.showPanel(Panel.Book)
        waitFor(1000)
        val sans = vm.books.moves.map { it.san }
        org.junit.Assert.assertTrue(sans.toString(), "e4" in sans && "d4" in sans)
        shot("book", vm)
        // the engine answers from the book at once instead of thinking 5 s
        vm.engine.startPlay(PlayState(userWhite = false, baseMs = 0, incMs = 0, moveTimeMs = 5000, elo = 0, bookMoves = 12))
        waitFor(1200)
        org.junit.Assert.assertEquals("book move played", 1, vm.game.mainLine().size)
        org.junit.Assert.assertTrue(vm.game.mainLine()[0].san in sans)
        vm.engine.stopPlay()
        vm.engine.shutdown()
    }

    /** Cloud panel without network: the chessdb.cn positions of Scid vs PC (books/cloud.dat). */
    @Test fun cloudOffline() {
        val vm = newVm()
        if (vm.cloud.online) vm.cloud.toggleOnline()
        vm.cloud.changeSource(CloudSource.Chessdb)
        vm.showPanel(Panel.Cloud)
        waitFor(1500)
        org.junit.Assert.assertEquals(CloudStatus.Cache, vm.cloud.status)
        org.junit.Assert.assertTrue(vm.cloud.lines.size >= 15)
        org.junit.Assert.assertEquals("e4", vm.cloud.lines[0].san)
        shot("cloud", vm)
        // the Lichess evaluations of the same positions come with the app (tools/prefill-lichess.py)
        vm.cloud.changeSource(CloudSource.Lichess)
        waitFor(800)
        org.junit.Assert.assertEquals(CloudStatus.Cache, vm.cloud.status)
        org.junit.Assert.assertEquals(5, vm.cloud.lines.size)
        shot("cloud-lichess-offline", vm)
    }

    /**
     * Panel "Broadcast" right below "Cloud" (Patrick 25.12.), with answers of Lichess from files
     * (src/test/resources/broadcast): list, round with small boards, players with standings
     * (Scid vs Qt), the games of a player. No network.
     */
    @Test fun broadcastPanel() {
        fun res(name: String) = javaClass.getResource("/broadcast/$name")!!.readText()
        val vm = newVm()
        val topJson = org.json.JSONObject(res("top.json"))
        val top = BcTop(
            (0 until topJson.getJSONArray("active").length()).map { BroadcastClient.entry(topJson.getJSONArray("active").getJSONObject(it)) },
            emptyList(), null,
        )
        vm.broadcast.showForTest(top, null, null)
        vm.showPanel(Panel.Broadcast)
        org.junit.Assert.assertEquals(Panel.Cloud.ordinal + 1, Panel.Broadcast.ordinal)
        waitFor(500)
        shot("broadcast-panel-list", vm)
        // search while typing: parts of words in the loaded tournaments (Lichess finds whole words only)
        org.junit.Assert.assertTrue(vm.broadcast.searchResults("Budap").any { it.tour.name.startsWith("Total Chess") })
        org.junit.Assert.assertTrue(vm.broadcast.searchResults("Carlse").isNotEmpty())
        // tab "Past": only the past tournaments
        vm.broadcast.showForTest(BcTop(top.active, top.active.take(3), 2), null, null)
        // tabs: both on at the start; "Current" off = only the past; the last one stays on (Patrick 25.12.)
        org.junit.Assert.assertTrue(vm.broadcast.showCurrent && vm.broadcast.showPast)
        waitFor(500)
        shot("broadcast-panel-both", vm)
        org.junit.Assert.assertTrue(vm.broadcast.toggleCurrent())
        org.junit.Assert.assertTrue(!vm.broadcast.showCurrent && vm.broadcast.showPast)
        waitFor(500)
        shot("broadcast-panel-past", vm)
        org.junit.Assert.assertFalse(vm.broadcast.togglePast())
        org.junit.Assert.assertTrue(!vm.broadcast.showCurrent && vm.broadcast.showPast)
        org.junit.Assert.assertTrue(vm.broadcast.toggleCurrent())
        org.junit.Assert.assertTrue(vm.broadcast.togglePast())
        org.junit.Assert.assertFalse(vm.broadcast.toggleCurrent())
        org.junit.Assert.assertTrue(vm.broadcast.togglePast())
        vm.broadcast.showForTest(top, null, null)

        val r = org.json.JSONObject(res("round.json"))
        val round = BcRoundData(
            BroadcastClient.tour(r.getJSONObject("tour")), BroadcastClient.round(r.getJSONObject("round")),
            (0 until r.getJSONArray("games").length()).map { BroadcastClient.game(r.getJSONArray("games").getJSONObject(it)) },
        )
        vm.broadcast.showForTest(top, BcTourData(round.tour, listOf(round.round), round.round.id), round)
        waitFor(500)
        shot("broadcast-panel-round", vm)

        val tour = BroadcastClient.tourData(org.json.JSONObject(res("tour.json")))
        org.junit.Assert.assertEquals(listOf("Open A", "Open B"), tour.group.map { it.name })
        val players = BroadcastClient.parsePlayers(res("players.json"))
        org.junit.Assert.assertEquals("Van Foreest, Lucas", players[0].name)
        org.junit.Assert.assertEquals(7.5, players[0].score, 0.0)
        org.junit.Assert.assertEquals(2676, players[0].performance)
        org.junit.Assert.assertEquals(13, players[0].ratingDiff)
        org.junit.Assert.assertEquals("1039792", players[0].playerId)
        vm.broadcast.showForTest(top, tour, null, players, showPlayers = true)
        waitFor(500)
        shot("broadcast-panel-players", vm)

        val pg = BroadcastClient.parsePlayerGames(res("player.json"))
        org.junit.Assert.assertEquals(9, pg.second.size)
        org.junit.Assert.assertEquals("Hobson, Kenneth", pg.second[0].opponent.name)
        org.junit.Assert.assertFalse(pg.second[0].white)
        org.junit.Assert.assertEquals("AOdbsWge", pg.second[0].roundId)
        vm.broadcast.showForTest(top, tour, null, players, pg, showPlayers = true)
        waitFor(500)
        shot("broadcast-panel-player", vm)
    }

    /** Real queries (one per source). Runs only with -Dscidpocket.online=1, so normal test runs stay offline. */
    @Test fun cloudOnline() {
        org.junit.Assume.assumeTrue(System.getProperty("scidpocket.online") == "1")
        org.robolectric.shadows.ShadowLog.stream = System.out
        val vm = newVm()
        if (!vm.cloud.online) vm.cloud.toggleOnline()
        vm.cloud.changeSource(CloudSource.Chessdb)
        vm.showPanel(Panel.Cloud)
        for (sq in listOf("h2", "h4", "a7", "a5")) vm.onSquareTapped(org.petero.droidfish.gamelogic.TextIO.getSquare(sq))
        val t0 = System.currentTimeMillis()
        while (vm.cloud.status != CloudStatus.Online && System.currentTimeMillis() - t0 < 15000) waitFor(200)
        println("chessdb: ${vm.cloud.status} in ${System.currentTimeMillis() - t0} ms: " + vm.cloud.lines.take(3))
        org.junit.Assert.assertEquals(CloudStatus.Online, vm.cloud.status)
        shot("cloud-chessdb-online", vm)
        vm.cloud.changeSource(CloudSource.Lichess)
        val t1 = System.currentTimeMillis()
        while (vm.cloud.status == CloudStatus.Wait && System.currentTimeMillis() - t1 < 15000) waitFor(200)
        println("lichess: ${vm.cloud.status} in ${System.currentTimeMillis() - t1} ms: " + vm.cloud.lines.take(2))
        shot("cloud-lichess-online", vm)
        vm.cloud.save()
    }

    /** Different clocks: the user 30 minutes, the engine 1 minute (+0); the engine plays fast. */
    @Test fun playWithOwnEngineTime() {
        val vm = newVm()
        vm.engine.startPlay(PlayState(userWhite = false, baseMs = 30 * 60_000, incMs = 0, moveTimeMs = 0, elo = 0, engineBaseMs = 60_000, engineIncMs = 0))
        org.junit.Assert.assertEquals(60_000L, vm.engine.whiteClockMs)
        org.junit.Assert.assertEquals(30 * 60_000L, vm.engine.blackClockMs)
        // up to 15 s: in the full test run the PC is busy with other tests
        val t0 = System.currentTimeMillis()
        while (vm.game.mainLine().isEmpty() && System.currentTimeMillis() - t0 < 15_000) waitFor(200)
        org.junit.Assert.assertEquals("the engine has moved within its short time", 1, vm.game.mainLine().size)
        // the engine used a few seconds of its minute; now the user's clock runs. It counts down in steps of
        // 100 ms: checked at once after the move, it still stood at 30:00 now and then (20.11.2026)
        waitFor(400)
        org.junit.Assert.assertTrue("white ${vm.engine.whiteClockMs}", vm.engine.whiteClockMs in 30_000L..59_000L)
        org.junit.Assert.assertTrue("black ${vm.engine.blackClockMs}", vm.engine.blackClockMs in 29 * 60_000L until 30 * 60_000L)
        vm.engine.stopPlay()
        vm.engine.shutdown()
    }

    /** Quick buttons: arrows on/off, numbers cycle, assigning another function. */
    @Test fun quickButtons() {
        val vm = newVm()
        val e = vm.engine
        e.changeArrowMode(ArrowMode.Absolute)
        vm.runQuick(QuickAction.Arrows)
        org.junit.Assert.assertEquals(ArrowMode.Off, e.arrowMode)
        vm.runQuick(QuickAction.Arrows)
        org.junit.Assert.assertEquals("the colour mode used last comes back", ArrowMode.Absolute, e.arrowMode)
        e.changeArrowLabel(ArrowLabel.Difference)
        vm.runQuick(QuickAction.ArrowLabels)
        org.junit.Assert.assertEquals(ArrowLabel.Rank, e.arrowLabel)
        vm.setQuick(2, QuickAction.Flip)
        org.junit.Assert.assertEquals(QuickAction.Flip, vm.quick2)
        vm.setQuick(2, QuickAction.ArrowLabels)
        vm.showPanel(Panel.Engine)
        org.junit.Assert.assertTrue("choosing the engine panel starts the engine", e.analysing)
        waitFor(3000)
        org.junit.Assert.assertTrue(e.arrows.isNotEmpty() && e.arrows.all { it.label == it.rank.toString() })
        shot("engine-quick", vm)
        e.toggleAnalysis()
        e.shutdown()
    }

    /** Header search with the real Bundesliga base; numbers as tcscid (tools/compare-search.sh). */
    @Test fun headerSearch() {
        val base = File("/home/pg/Downloads/Schach/scid SI4/Bundesliga_all.si4")
        org.junit.Assume.assumeTrue(base.exists())
        val vm = newVm()
        vm.openDatabase(base)
        waitFor(1500)
        val names = kotlinx.coroutines.runBlocking { vm.nameSuggestions(0, "kas") }
        org.junit.Assert.assertEquals("Kasimdzhanov, Rustam", names.first().name)
        vm.tab = Tab.Database
        vm.searchOpen = true
        vm.searchForm = SearchForm(white = "Kasparov", ignoreColors = true, dateMin = "2000", dateMax = "2011")
        shot("search", vm)
        vm.runSearch()
        waitFor(1000)
        org.junit.Assert.assertEquals(3, vm.filter?.size)
        org.junit.Assert.assertFalse(vm.searchOpen)
        shot("search-result", vm)
        // AND: a second search only looks at these 3 games
        vm.searchForm = SearchForm(whiteWins = false, draws = false, noResult = false)
        vm.runSearch()
        waitFor(1000)
        // all three are draws: no match, the filter stays as it was, and the user is told
        org.junit.Assert.assertEquals(3, vm.filter?.size)
        org.junit.Assert.assertEquals(R.string.search_none, vm.message?.resId)
        vm.resetFilter()
        org.junit.Assert.assertNull(vm.filter)
    }

    /** Ponder: after its move the engine thinks on the expected reply; playing it gives "ponderhit". */
    @Test fun playWithPonder() {
        val vm = newVm()
        val e = vm.engine
        e.startPlay(PlayState(userWhite = true, baseMs = 0, incMs = 0, moveTimeMs = 1500, elo = 0, ponder = true))
        val sq = { s: String -> org.petero.droidfish.gamelogic.TextIO.getSquare(s) }
        vm.onSquareTapped(sq("e2")); vm.onSquareTapped(sq("e4"))
        var t0 = System.currentTimeMillis()
        while (vm.game.mainLine().size < 2 && System.currentTimeMillis() - t0 < 15_000) waitFor(100)
        org.junit.Assert.assertEquals("the engine answered", 2, vm.game.mainLine().size)
        waitFor(300)
        org.junit.Assert.assertTrue("the engine ponders on the user's reply", e.isPondering)
        // play the move the engine expects: it continues its search (ponderhit) and answers
        val expected = e.javaClass.getDeclaredField("ponderMove").apply { isAccessible = true }.get(e) as String
        val m = org.petero.droidfish.gamelogic.TextIO.UCIstringToMove(expected)
        waitFor(1000)                                   // the user "thinks" a second
        vm.onSquareTapped(m.from); vm.onSquareTapped(m.to)
        t0 = System.currentTimeMillis()
        while (vm.game.mainLine().size < 4 && System.currentTimeMillis() - t0 < 15_000) waitFor(100)
        println("ponderhit reply after ${System.currentTimeMillis() - t0} ms")
        org.junit.Assert.assertEquals("the engine answered after ponderhit", 4, vm.game.mainLine().size)
        // a move the engine did not expect: the pondering is thrown away, a new search runs
        waitFor(300)
        val other = org.petero.droidfish.gamelogic.MoveGen.instance.legalMoves(org.petero.droidfish.gamelogic.Position(vm.position))
            .first { org.petero.droidfish.gamelogic.TextIO.moveToUCIString(it) != e.javaClass.getDeclaredField("ponderMove").apply { isAccessible = true }.get(e) && it.promoteTo == org.petero.droidfish.gamelogic.Piece.EMPTY }
        vm.onSquareTapped(other.from); vm.onSquareTapped(other.to)
        t0 = System.currentTimeMillis()
        while (vm.game.mainLine().size < 6 && System.currentTimeMillis() - t0 < 15_000) waitFor(100)
        org.junit.Assert.assertEquals("the engine answered a move it did not expect", 6, vm.game.mainLine().size)
    }
}
