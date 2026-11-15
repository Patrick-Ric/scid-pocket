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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AppRoot(vm, ::requestFileAccess) }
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
internal fun AppRoot(vm: AppViewModel, onRequestFileAccess: () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors) {
        val snackbar = remember { SnackbarHostState() }
        val message = vm.message
        val messageText = message?.let { stringResource(it.resId, *it.args) }
        LaunchedEffect(message) {
            if (messageText != null) {
                snackbar.showSnackbar(messageText)
                if (vm.message === message) vm.message = null
            }
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar {
                    TabItem(vm, Tab.Board, R.string.tab_board) { Icon(Icons.Filled.Home, null) }
                    TabItem(vm, Tab.Database, R.string.tab_database) { Icon(Icons.AutoMirrored.Filled.List, null) }
                    TabItem(vm, Tab.Analysis, R.string.tab_analysis) { Icon(Icons.Filled.Search, null) }
                    TabItem(vm, Tab.Puzzles, R.string.tab_puzzles) { Icon(Icons.Filled.Star, null) }
                    TabItem(vm, Tab.Settings, R.string.tab_settings) { Icon(Icons.Filled.Settings, null) }
                }
            },
        ) { padding ->
            val m = Modifier.padding(padding)
            Dialogs(vm)
            when (vm.tab) {
                Tab.Board -> GameScreen(vm, m)
                Tab.Database -> DatabaseScreen(vm, onRequestFileAccess, m)
                Tab.Analysis -> Placeholder(R.string.tab_analysis, 3, R.string.analysis_planned, m)
                Tab.Puzzles -> Placeholder(R.string.tab_puzzles, 5, R.string.puzzles_planned, m)
                Tab.Settings -> Placeholder(R.string.tab_settings, 6, R.string.settings_planned, m, showVersions = true)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabItem(vm: AppViewModel, tab: Tab, label: Int, icon: @Composable () -> Unit) {
    NavigationBarItem(
        selected = vm.tab == tab,
        onClick = { vm.tab = tab },
        icon = icon,
        label = {
            // Long words ("Einstellungen") shrink instead of being cut off.
            BasicText(
                stringResource(label), maxLines = 1,
                style = MaterialTheme.typography.labelMedium.copy(color = LocalContentColor.current),
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            )
        },
    )
}

/** Screen of an area that is planned but not built yet (see PLAN.md). */
@Composable
private fun Placeholder(title: Int, stage: Int, text: Int, modifier: Modifier, showVersions: Boolean = false) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.coming_soon, stage), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(text), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (showVersions) {
            val core = remember { try { ScidDatabase.coreVersion } catch (e: Throwable) { e.toString() } }
            Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.scid_core, core), style = MaterialTheme.typography.bodySmall)
        }
    }
}
