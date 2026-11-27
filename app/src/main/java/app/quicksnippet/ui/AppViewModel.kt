package app.quicksnippet.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.quicksnippet.QuickSnippetApp
import app.quicksnippet.core.ImportException
import app.quicksnippet.core.ImportMode
import app.quicksnippet.core.ParsedImport
import app.quicksnippet.core.Snippet
import app.quicksnippet.data.LibraryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data object Import : Screen
    data object ImportReview : Screen
    data object Settings : Screen
    data object Guide : Screen
    data class Editor(val snippetId: String?, val prefill: String? = null) : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store: LibraryStore = (app as QuickSnippetApp).store
    private val stack = ArrayDeque<Screen>().apply { add(Screen.Home) }
    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var parsedImport by mutableStateOf<ParsedImport?>(null)
        private set
    var importLabel by mutableStateOf("")
        private set
    var editorDirty by mutableStateOf(false)
    var confirmDiscard by mutableStateOf(false)
    private val messagesFlow = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = messagesFlow.asSharedFlow()

    fun open(next: Screen) {
        if (next !is Screen.Editor) editorDirty = false
        stack.addLast(next)
        screen = next
    }

    fun back() {
        if (screen is Screen.Editor && editorDirty) {
            confirmDiscard = true
            return
        }
        pop()
    }

    fun discardAndLeave() {
        editorDirty = false
        confirmDiscard = false
        pop()
    }

    fun pop() {
        editorDirty = false
        confirmDiscard = false
        if (stack.size > 1) stack.removeLast()
        screen = stack.last()
    }

    fun home() {
        editorDirty = false
        confirmDiscard = false
        stack.clear()
        stack.add(Screen.Home)
        screen = Screen.Home
    }

    fun say(text: String) {
        messagesFlow.tryEmit(text)
    }

    fun openImport(text: String, label: String) {
        try {
            parsedImport = app.quicksnippet.core.BeefTextFormat.parse(text)
            importLabel = label
            open(Screen.ImportReview)
        } catch (error: ImportException) {
            say(error.message ?: "Couldn't read that file.")
        } catch (_: Exception) {
            say("Couldn't read that file.")
        }
    }

    fun confirmImport(mode: ImportMode) {
        val parsed = parsedImport ?: return
        val report = store.import(parsed, mode)
        parsedImport = null
        home()
        val pieces = buildList {
            add("${report.added} added")
            if (report.updated > 0) add("${report.updated} updated")
            if (report.skipped > 0) add("${report.skipped} kept")
        }
        say("Import finished: ${pieces.joinToString(", ")}.")
    }

    fun save(snippet: Snippet) {
        store.saveSnippet(snippet)
        editorDirty = false
        pop()
        say("Shortcut saved")
    }

    fun delete(snippet: Snippet) {
        store.deleteSnippet(snippet.id)
        editorDirty = false
        pop()
        say("Shortcut deleted")
    }

    fun consume(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_VIEW) return
        if (intent.getBooleanExtra(HANDLED, false)) return
        intent.putExtra(HANDLED, true)
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) { readIncoming(getApplication(), intent) } ?: return@launch
            val trimmed = text.trimStart()
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) openImport(text, "Shared file")
            else open(Screen.Editor(snippetId = null, prefill = text.take(20_000)))
        }
    }

    private fun readIncoming(context: Context, intent: Intent): String? {
        val resolver = context.contentResolver
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            else -> intent.streamUri() ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }
        if (uri != null) {
            return resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }
        return intent.getStringExtra(Intent.EXTRA_TEXT)
    }

    @Suppress("DEPRECATION")
    private fun Intent.streamUri(): Uri? = getParcelableExtra(Intent.EXTRA_STREAM)

    private companion object {
        const val HANDLED = "qs_handled"
    }
}
