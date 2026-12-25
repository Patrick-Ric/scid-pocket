package io.github.patrickric.scidpocket

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import io.github.patrickric.scidpocket.ui.MenuButton
import io.github.patrickric.scidpocket.ui.SettingsScreen
import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.scidcore.ScidDatabase
import io.github.patrickric.scidpocket.ui.DatabaseScreen
import io.github.patrickric.scidpocket.ui.Dialogs
import io.github.patrickric.scidpocket.ui.GameScreen
import java.io.File

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    private val legacyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshFileAccess() }

    /** Import of an opening book (as DroidFish): any file, checked as Polyglot when copied. */
    private val bookPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importBook(uri) }

    /** Own Syzygy files (several at once), copied by the view model. */
    private val syzygyPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.importSyzygy(uris) }

    /** The language chosen in the settings (if any) replaces the system language for this screen. */
    override fun attachBaseContext(newBase: Context) {
        val code = newBase.getSharedPreferences("scidpocket", Context.MODE_PRIVATE).getString("language", "") ?: ""
        if (code.isEmpty()) { super.attachBaseContext(newBase); return }
        val config = Configuration(newBase.resources.configuration)
        // Plain "en" lets Android pick the pseudo-locale resources of the libraries (en-XB, with hidden
        // direction marks, seen on the Moto G30); a country avoids that. The app's English is British.
        config.setLocale(Locale.forLanguageTag(if (code == "en") "en-GB" else code))
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        vm.pickBook = { bookPicker.launch(arrayOf("application/octet-stream", "*/*")) }
        vm.pickSyzygy = { syzygyPicker.launch(arrayOf("*/*")) }
        setContent {
            // screen stays on while the engine works or a game runs (switch in the settings)
            val keep = vm.screenShouldStayOn
            androidx.compose.runtime.LaunchedEffect(keep) {
                if (keep) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            AppRoot(vm, ::requestFileAccess, onLanguage = { vm.changeLanguage(it); recreate() })
        }
        if (savedInstanceState == null) handleTestIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTestIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshFileAccess()
    }

    /** Opens the system page where the user grants "access to all files" (Android 11+). */
    private fun requestFileAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            legacyPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    /**
     * For tests from the PC:
     *   adb shell am start -n io.github.patrickric.scidpocket/.MainActivity --es open /sdcard/x/base.si4 --ei game 5
     * opens the database and (optionally) game number 5 (counted from 0).
     */
    private fun handleTestIntent(intent: Intent?) {
        if (intent == null) return
        val path = intent.getStringExtra("open")
        if (path != null) {
            vm.openDatabase(File(path), intent.getIntExtra("game", -1))
            vm.tab = if (intent.hasExtra("game")) Tab.Board else Tab.Database
            return
        }
        // A PGN file opened from another app, or a game shared as text.
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { vm.receiveUri(it) }
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (stream != null) vm.receiveUri(stream) else if (!text.isNullOrBlank()) vm.receivePgn("shared", text)
            }
        }
    }
}

@Composable
internal fun AppRoot(vm: AppViewModel, onRequestFileAccess: () -> Unit, onLanguage: (String) -> Unit = {}) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (vm.themeMode) { ThemeMode.Light -> false; ThemeMode.Dark -> true; ThemeMode.System -> systemDark }
    val context = LocalContext.current
    remember(context) { io.github.patrickric.scidpocket.ui.PieceSets.init(context.assets) }
    // icons of the status and navigation bar dark on a light design, light on a dark one
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val colors = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors) {
      androidx.compose.runtime.CompositionLocalProvider(
          io.github.patrickric.scidpocket.ui.LocalBoardStyle provides io.github.patrickric.scidpocket.ui.BoardStyle(vm.boardTheme, vm.coordinates, vm.pieceSet, vm.moveAnimationMs),
      ) {
        val snackbar = remember { SnackbarHostState() }
        val message = vm.message
        val messageText = message?.let { stringResource(it.resId, *it.args) }
        LaunchedEffect(message) {
            if (messageText != null) {
                snackbar.showSnackbar(messageText)
                if (vm.message === message) vm.message = null
            }
        }
        // Main areas are in a drawer (button at the top left), so that no bar takes room from the
        // board and the panels. The drawer does not react to swipes on the screen (they belong to
        // the board and to the panels); it opens with the button only.
        val drawer = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val openMenu: () -> Unit = { scope.launch { drawer.open() } }
        // help as an extra page over the areas (kept out of the Tab list of the view model)
        var showHelp by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        BackHandler(enabled = drawer.isOpen || showHelp || vm.tab != Tab.Board || vm.analysingPuzzle) {
            when {
                drawer.isOpen -> scope.launch { drawer.close() }
                showHelp -> showHelp = false
                vm.tab == Tab.Board && vm.analysingPuzzle -> vm.backToPuzzles()
                vm.tab == Tab.Database && vm.browsingFiles && vm.dbName != null -> vm.browsingFiles = false
                else -> vm.tab = Tab.Board
            }
        }
        ModalNavigationDrawer(
            drawerState = drawer,
            gesturesEnabled = drawer.isOpen,
            drawerContent = {
                ModalDrawerSheet(Modifier.width(280.dp)) {
                  // scrolls, so that all entries are reachable in landscape
                  androidx.compose.foundation.layout.Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    Text(stringResource(R.string.app_name), Modifier.padding(start = 28.dp, top = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
                    @Composable
                    fun entry(tab: Tab, label: Int, icon: @Composable () -> Unit) {
                        NavigationDrawerItem(
                            label = { Text(stringResource(label)) }, icon = icon, selected = vm.tab == tab && !showHelp,
                            onClick = { showHelp = false; vm.tab = tab; scope.launch { drawer.close() } },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    @Composable
                    fun action(label: String, symbol: String, run: () -> Unit) {
                        NavigationDrawerItem(
                            label = { Text(label) }, icon = { Text(symbol, fontSize = 20.sp) }, selected = false,
                            onClick = { scope.launch { drawer.close() }; run() },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    // the most used actions first (Patrick 15.11.)
                    action(stringResource(R.string.menu_new_game), "＋") { vm.newGame(); vm.tab = Tab.Board }
                    action(stringResource(R.string.menu_play), "⚔") { vm.tab = Tab.Board; vm.dialog = Dialog.Play }
                    action(stringResource(R.string.setup_menu), "✎") { vm.openSetup() }
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
                    entry(Tab.Board, R.string.tab_board) { Icon(Icons.Filled.Home, null) }
                    entry(Tab.Database, R.string.tab_database) { Icon(Icons.AutoMirrored.Filled.List, null) }
                    // own symbols for training and bookmarks (Patrick 21.11.: both had the same star)
                    entry(Tab.Puzzles, R.string.tab_puzzles) { Text("🧩", fontSize = 20.sp) }
                    // bookmarks in a window of their own (Patrick 16.11.: 100-200 do not fit into the menu)
                    entry(Tab.Bookmarks, R.string.bookmarks_title) { Text("🔖", fontSize = 20.sp) }
                    entry(Tab.Broadcast, R.string.tab_broadcast) { Icon(io.github.patrickric.scidpocket.ui.AppIcons.Live, null) }
                    entry(Tab.Settings, R.string.tab_settings) { Icon(Icons.Filled.Settings, null) }
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.help_title)) }, icon = { Text("❓", fontSize = 20.sp) }, selected = showHelp,
                        onClick = { showHelp = true; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
                    val (tbFiles, tbPieces) = vm.engine.syzygyStatus
                    action(
                        if (tbFiles > 0) stringResource(R.string.drawer_syzygy, tbPieces) else stringResource(R.string.drawer_syzygy_none), "♚",
                    ) { vm.dialog = Dialog.Syzygy }
                    // opening book for the panel "Book" and for the engine when it plays
                    var books by remember { mutableStateOf(false) }
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.drawer_book, vm.books.label(vm.books.selected))) },
                        icon = { Text("📖", fontSize = 18.sp) }, selected = false, onClick = { books = !books },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    if (books) {
                        for (b in remember(vm.books.selected) { vm.books.available(listOf(vm.dbPath?.let { java.io.File(it).parentFile })) }) {
                            Text(
                                (if (b == vm.books.selected) "● " else "○ ") + vm.books.label(b),
                                Modifier.fillMaxWidth().clickable { vm.selectBook(b); books = false }.padding(start = 64.dp, top = 8.dp, bottom = 8.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Text(
                            stringResource(R.string.book_import),
                            Modifier.fillMaxWidth().clickable { books = false; scope.launch { drawer.close() }; vm.pickBook?.invoke() }
                                .padding(start = 64.dp, top = 8.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                  }
                }
            },
        ) {
            Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
                val m = Modifier.padding(padding)
                Dialogs(vm)
                if (showHelp) io.github.patrickric.scidpocket.ui.HelpScreen(openMenu, m) else when (vm.tab) {
                    Tab.Board -> GameScreen(vm, openMenu, m)
                    Tab.Database -> DatabaseScreen(vm, onRequestFileAccess, openMenu, m)
                    Tab.Puzzles -> io.github.patrickric.scidpocket.ui.PuzzleScreen(vm, openMenu, m)
                    Tab.Analysis -> Placeholder(R.string.tab_puzzles, 5, R.string.puzzles_planned, m, openMenu)
                    Tab.Settings -> SettingsScreen(vm, openMenu, onLanguage, m)
                    Tab.Bookmarks -> io.github.patrickric.scidpocket.ui.BookmarksScreen(vm, openMenu, m)
                    Tab.Setup -> io.github.patrickric.scidpocket.ui.SetupScreen(vm, openMenu, m)
                    Tab.Broadcast -> io.github.patrickric.scidpocket.ui.BroadcastScreen(vm, openMenu, m)
                }
                // broadcast search over the program window, the status bar stays free (Patrick 25.12.)
                if (vm.broadcast.searchOpen) io.github.patrickric.scidpocket.ui.BroadcastSearch(vm, padding)
            }
        }
    }
      }
    }

/** Screen of an area that is planned but not built yet (see PLAN.md). */
@Composable
private fun Placeholder(title: Int, stage: Int, text: Int, modifier: Modifier, onMenu: () -> Unit) {
  Column(modifier.fillMaxSize()) {
    MenuButton(onMenu)
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.coming_soon, stage), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(text), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
}
