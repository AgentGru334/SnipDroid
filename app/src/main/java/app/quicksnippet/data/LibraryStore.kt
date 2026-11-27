package app.quicksnippet.data

import android.content.Context
import android.content.SharedPreferences
import app.quicksnippet.core.BeefTextFormat
import app.quicksnippet.core.CaseSensitivity
import app.quicksnippet.core.ExpandSettings
import app.quicksnippet.core.Group
import app.quicksnippet.core.ImportMode
import app.quicksnippet.core.ImportReport
import app.quicksnippet.core.Library
import app.quicksnippet.core.MatchingMode
import app.quicksnippet.core.ParsedImport
import app.quicksnippet.core.Snippet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

object Samples {
    const val GROUP_MINE = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa1"
    const val GROUP_EXAMPLES = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa2"
    val snippetIds = setOf(
        "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb1",
        "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2",
        "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb3",
        "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb4",
        "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb5",
        "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb6",
        "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb7",
    )
    val groupIds = setOf(GROUP_MINE, GROUP_EXAMPLES)
}

class LibraryStore(context: Context) {
    private val file = File(context.filesDir, "combos.json")
    private val prefs: SharedPreferences = context.getSharedPreferences("quicksnippet", Context.MODE_PRIVATE)
    private val lock = Any()
    private val libraryFlow = MutableStateFlow(Library())
    private val settingsFlow = MutableStateFlow(ExpandSettings())
    private val bannerFlow = MutableStateFlow(false)

    val library: StateFlow<Library> = libraryFlow.asStateFlow()
    val settings: StateFlow<ExpandSettings> = settingsFlow.asStateFlow()
    val bannerDismissed: StateFlow<Boolean> = bannerFlow.asStateFlow()
    var loadWarning: String? = null
        private set

    init {
        settingsFlow.value = readSettings()
        bannerFlow.value = prefs.getBoolean(KEY_BANNER, false)
        load()
    }

    fun saveSnippet(snippet: Snippet) = update { library ->
        val snippets = library.snippets.toMutableList()
        val index = snippets.indexOfFirst { it.id == snippet.id }
        if (index >= 0) snippets[index] = snippet else snippets.add(0, snippet)
        library.copy(snippets = snippets)
    }

    fun deleteSnippet(id: String) = update { library ->
        library.copy(snippets = library.snippets.filterNot { it.id == id })
    }

    fun setSnippetEnabled(id: String, enabled: Boolean) = update { library ->
        library.copy(snippets = library.snippets.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun saveGroup(group: Group) = update { library ->
        val groups = library.groups.toMutableList()
        val index = groups.indexOfFirst { it.id == group.id }
        if (index >= 0) groups[index] = group else groups += group
        library.copy(groups = groups)
    }

    fun deleteGroup(id: String) = update { library ->
        library.copy(
            groups = library.groups.filterNot { it.id == id },
            snippets = library.snippets.map { if (it.groupId == id) it.copy(groupId = null) else it },
        )
    }

    fun import(parsed: ParsedImport, mode: ImportMode): ImportReport {
        var report = ImportReport(0, 0, 0, 0, emptyList())
        update { library ->
            val (next, result) = BeefTextFormat.merge(library, parsed, mode)
            report = result
            next
        }
        return report
    }

    fun updateSettings(settings: ExpandSettings) {
        synchronized(lock) {
            settingsFlow.value = settings
            prefs.edit()
                .putBoolean(KEY_IMMEDIATE, settings.immediate)
                .putBoolean(KEY_SPACE, settings.onWhitespace)
                .putBoolean(KEY_KEEP, settings.keepWhitespace)
                .putBoolean(KEY_PUNCT, settings.onPunctuation)
                .putBoolean(KEY_HAPTIC, settings.haptic)
                .putBoolean(KEY_TOAST, settings.confirmToast)
                .putString(KEY_MATCH, settings.defaultMatching.name)
                .putString(KEY_CASE, settings.defaultCase.name)
                .apply()
        }
    }

    fun dismissBanner() {
        bannerFlow.value = true
        prefs.edit().putBoolean(KEY_BANNER, true).apply()
    }

    fun clearExamples() = update { library ->
        val snippets = library.snippets.filterNot { it.id in Samples.snippetIds }
        val groups = library.groups.filterNot { group ->
            group.id in Samples.groupIds && snippets.none { it.groupId == group.id }
        }
        library.copy(groups = groups, snippets = snippets)
    }

    fun exportText(): String = BeefTextFormat.export(libraryFlow.value)

    private fun update(block: (Library) -> Library) {
        synchronized(lock) {
            val next = block(libraryFlow.value)
            libraryFlow.value = next
            file.writeText(BeefTextFormat.export(next))
        }
    }

    private fun load() {
        if (!file.exists()) {
            val seeded = sampleLibrary(System.currentTimeMillis())
            libraryFlow.value = seeded
            file.writeText(BeefTextFormat.export(seeded))
            return
        }
        try {
            val parsed = BeefTextFormat.parse(file.readText())
            libraryFlow.value = Library(parsed.groups, parsed.snippets)
        } catch (error: Exception) {
            loadWarning = error.message ?: "Saved shortcuts could not be read."
            val backup = File(file.parentFile, "combos.json.bak")
            if (!file.renameTo(backup)) file.delete()
        }
    }

    private fun readSettings(): ExpandSettings {
        val match = runCatching { MatchingMode.valueOf(prefs.getString(KEY_MATCH, "STRICT")!!) }.getOrDefault(MatchingMode.STRICT)
        val caseMode = runCatching { CaseSensitivity.valueOf(prefs.getString(KEY_CASE, "SENSITIVE")!!) }.getOrDefault(CaseSensitivity.SENSITIVE)
        return ExpandSettings(
            immediate = prefs.getBoolean(KEY_IMMEDIATE, true),
            onWhitespace = prefs.getBoolean(KEY_SPACE, true),
            keepWhitespace = prefs.getBoolean(KEY_KEEP, true),
            onPunctuation = prefs.getBoolean(KEY_PUNCT, false),
            haptic = prefs.getBoolean(KEY_HAPTIC, true),
            confirmToast = prefs.getBoolean(KEY_TOAST, false),
            defaultMatching = if (match == MatchingMode.DEFAULT) MatchingMode.STRICT else match,
            defaultCase = if (caseMode == CaseSensitivity.DEFAULT) CaseSensitivity.SENSITIVE else caseMode,
        )
    }

    private fun sampleLibrary(now: Long): Library {
        fun snippet(id: String, name: String, keyword: String, body: String, groupId: String) = Snippet(
            id = id,
            name = name,
            keyword = keyword,
            body = body,
            groupId = groupId,
            createdAt = now,
            modifiedAt = now,
        )
        return Library(
            groups = listOf(
                Group(Samples.GROUP_MINE, "My Shortcuts", "Everyday replies", createdAt = now, modifiedAt = now),
                Group(Samples.GROUP_EXAMPLES, "Examples", "Shortcuts that fill themselves in", createdAt = now, modifiedAt = now),
            ),
            snippets = listOf(
                snippet("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb1", "Be right back", ";brb", "Be right back — I'll reply in a few minutes.", Samples.GROUP_MINE),
                snippet("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2", "On my way", ";omw", "On my way.", Samples.GROUP_MINE),
                snippet("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb3", "Email", ";email", "you@example.com", Samples.GROUP_MINE),
                snippet("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb4", "Thanks", ";ty", "Thank you!", Samples.GROUP_MINE),
                snippet("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb5", "Today", ";date", "#{date}", Samples.GROUP_EXAMPLES),
                snippet("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb6", "Timestamp", ";now", "#{dateTime:yyyy-MM-dd HH:mm}", Samples.GROUP_EXAMPLES),
                snippet("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb7", "Sign-off", ";sig", "Talk soon,\n#{cursor}", Samples.GROUP_EXAMPLES),
            ),
        )
    }

    private companion object {
        const val KEY_IMMEDIATE = "immediate"
        const val KEY_SPACE = "on_whitespace"
        const val KEY_KEEP = "keep_whitespace"
        const val KEY_PUNCT = "on_punctuation"
        const val KEY_HAPTIC = "haptic"
        const val KEY_TOAST = "toast"
        const val KEY_MATCH = "default_matching"
        const val KEY_CASE = "default_case"
        const val KEY_BANNER = "banner_dismissed"
    }
}
