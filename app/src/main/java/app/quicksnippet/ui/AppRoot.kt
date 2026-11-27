package app.quicksnippet.ui

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.quicksnippet.core.Group
import app.quicksnippet.expansion.ExpansionService
import java.io.File

@Composable
fun AppRoot(incoming: Intent?) {
    val viewModel: AppViewModel = viewModel()
    val library by viewModel.store.library.collectAsStateWithLifecycle()
    val settings by viewModel.store.settings.collectAsStateWithLifecycle()
    val bannerDismissed by viewModel.store.bannerDismissed.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val expansionOn = remember(resumeTick) { expansionEnabled(context) }
    var handled by remember { mutableStateOf<Intent?>(null) }
    LaunchedEffect(incoming) {
        if (incoming != null && incoming !== handled) {
            handled = incoming
            viewModel.consume(incoming)
        }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }
    BackHandler(enabled = viewModel.screen !is Screen.Home) { viewModel.back() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        context.contentResolver.openOutputStream(uri)?.use { it.write(viewModel.store.exportText().toByteArray()) }
        viewModel.say("Shortcuts exported")
    }

    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, contentAlignment = Alignment.TopCenter) {
        Scaffold(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
            containerColor = Ink,
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                if (viewModel.screen is Screen.Home) {
                    ExtendedFloatingActionButton(
                        onClick = { viewModel.open(Screen.Editor(null)) },
                        containerColor = SignatureTeal,
                        contentColor = Ink,
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text("Add snippet", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) },
                    )
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (val screen = viewModel.screen) {
                    Screen.Home -> HomeScreen(
                        library = library,
                        expansionOn = expansionOn,
                        bannerDismissed = bannerDismissed,
                        loadWarning = viewModel.store.loadWarning,
                        onAdd = { viewModel.open(Screen.Editor(null)) },
                        onEdit = { viewModel.open(Screen.Editor(it.id)) },
                        onToggle = { viewModel.store.setSnippetEnabled(it.id, !it.enabled) },
                        onDelete = { viewModel.store.deleteSnippet(it.id); viewModel.say("Shortcut deleted") },
                        onSaveGroup = { viewModel.store.saveGroup(it) },
                        onDeleteGroup = { viewModel.store.deleteGroup(it.id); viewModel.say("Group deleted") },
                        onImport = { viewModel.open(Screen.Import) },
                        onExport = { exportLauncher.launch("snipdroid-beeftext.json") },
                        onShare = { shareLibrary(context, viewModel.store.exportText()) },
                        onSettings = { viewModel.open(Screen.Settings) },
                        onGuide = { viewModel.open(Screen.Guide) },
                        onClearExamples = { viewModel.store.clearExamples(); viewModel.say("Examples removed") },
                        onDismissBanner = { viewModel.store.dismissBanner() },
                        onMessage = viewModel::say,
                    )
                    Screen.Import -> ImportScreen(onBack = viewModel::back, onPicked = viewModel::openImport)
                    Screen.ImportReview -> ImportReviewScreen(
                        parsed = viewModel.parsedImport,
                        label = viewModel.importLabel,
                        onBack = viewModel::back,
                        onConfirm = viewModel::confirmImport,
                    )
                    Screen.Settings -> SettingsScreen(
                        settings = settings,
                        expansionOn = expansionOn,
                        onBack = viewModel::back,
                        onChange = viewModel.store::updateSettings,
                        onGuide = { viewModel.open(Screen.Guide) },
                    )
                    Screen.Guide -> GuideScreen(library, settings, expansionOn, viewModel::back)
                    is Screen.Editor -> EditorScreen(
                        library = library,
                        initial = screen.snippetId?.let { id -> library.snippets.find { it.id == id } },
                        prefill = screen.prefill,
                        onBack = viewModel::back,
                        onSave = viewModel::save,
                        onDelete = viewModel::delete,
                        onDirty = { viewModel.editorDirty = it },
                        onCreateGroup = { name ->
                            val now = System.currentTimeMillis()
                            val group = Group(id = java.util.UUID.randomUUID().toString(), name = name, createdAt = now, modifiedAt = now)
                            viewModel.store.saveGroup(group)
                            group
                        },
                    )
                }
            }
        }
    }

    if (viewModel.confirmDiscard) {
        AlertDialog(
            onDismissRequest = { viewModel.confirmDiscard = false },
            containerColor = PanelRaised,
            title = { Text("Discard this shortcut?") },
            text = { Text("Your changes won't be saved.") },
            confirmButton = { TextButton(onClick = viewModel::discardAndLeave) { Text("Discard", color = SunkenGold) } },
            dismissButton = { TextButton(onClick = { viewModel.confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

private fun shareLibrary(context: android.content.Context, text: String) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "snipdroid-beeftext.json")
    file.writeText(text)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val share = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("SnipDroid", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(share, "Share shortcuts"))
}

private fun expansionEnabled(context: android.content.Context): Boolean {
    val expected = android.content.ComponentName(context, ExpansionService::class.java).flattenToString()
    val enabled = android.provider.Settings.Secure.getString(
        context.contentResolver,
        android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}
