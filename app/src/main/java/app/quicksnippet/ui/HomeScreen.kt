package app.quicksnippet.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.quicksnippet.core.EvalContext
import app.quicksnippet.core.Group
import app.quicksnippet.core.Library
import app.quicksnippet.core.Snippet
import app.quicksnippet.core.Variables
import app.quicksnippet.core.displayName
import app.quicksnippet.core.groupName
import app.quicksnippet.data.Samples
import app.quicksnippet.expansion.ExpansionService
import java.time.ZonedDateTime
import java.util.Locale
import java.util.UUID

private const val ALL = "__all__"
private const val UNGROUPED = "__none__"

@Composable
fun HomeScreen(
    library: Library,
    expansionOn: Boolean,
    bannerDismissed: Boolean,
    loadWarning: String?,
    onAdd: () -> Unit,
    onEdit: (Snippet) -> Unit,
    onToggle: (Snippet) -> Unit,
    onDelete: (Snippet) -> Unit,
    onSaveGroup: (Group) -> Unit,
    onDeleteGroup: (Group) -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onSettings: () -> Unit,
    onGuide: () -> Unit,
    onClearExamples: () -> Unit,
    onDismissBanner: () -> Unit,
    onMessage: (String) -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(ALL) }
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var focusSearch by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Group?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deletingGroup by remember { mutableStateOf<Group?>(null) }
    var deletingSnippet by remember { mutableStateOf<Snippet?>(null) }
    val context = LocalContext.current

    LaunchedEffect(library.groups, selected) {
        if (selected != ALL && selected != UNGROUPED && library.groups.none { it.id == selected }) selected = ALL
    }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            focus.requestFocus()
            focusSearch = false
        }
    }

    val shown = library.snippets.filter { snippet ->
        val inGroup = when {
            tab != 0 -> true
            selected == ALL -> true
            selected == UNGROUPED -> snippet.groupId == null
            else -> snippet.groupId == selected
        }
        val haystack = listOf(snippet.name, snippet.keyword, snippet.body, snippet.description, library.groupName(snippet.groupId))
        val matches = query.isBlank() || haystack.any { it?.contains(query, ignoreCase = true) == true }
        inGroup && matches
    }
    val hasExamples = library.snippets.any { it.id in Samples.snippetIds }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("SnipDroid", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = { focusSearch = true }) {
                Icon(Icons.Outlined.Search, contentDescription = "Search shortcuts")
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = PanelRaised) {
                    DropdownMenuItem(text = { Text("Import BeefText JSON") }, onClick = { menu = false; onImport() })
                    DropdownMenuItem(text = { Text("Export JSON") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(text = { Text("Share JSON") }, onClick = { menu = false; onShare() })
                    DropdownMenuItem(text = { Text("Expansion") }, onClick = { menu = false; onSettings() })
                    DropdownMenuItem(text = { Text("How shortcuts work") }, onClick = { menu = false; onGuide() })
                    if (hasExamples) {
                        DropdownMenuItem(text = { Text("Remove examples") }, onClick = { menu = false; onClearExamples() })
                    }
                }
            }
        }
        SearchField(
            query = query,
            onQuery = { query = it },
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .focusRequester(focus)
                .testTag(ExpansionService.NO_EXPAND),
        )
        TabRow(
            selectedTabIndex = tab,
            containerColor = Ink,
            contentColor = SignatureTeal,
            indicator = { positions ->
                if (tab < positions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(positions[tab]),
                        color = SignatureTeal,
                        height = 3.dp,
                    )
                }
            },
            divider = { HorizontalDivider(color = Line) },
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Groups", color = if (tab == 0) OnInk else Muted) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("All snippets", color = if (tab == 1) OnInk else Muted) })
        }
        if (tab == 0) {
            GroupChips(
                library = library,
                selected = selected,
                onSelect = { selected = it },
                onCreate = { creating = true },
                onRename = { renaming = it },
                onToggle = { group -> onSaveGroup(group.copy(enabled = !group.enabled, modifiedAt = System.currentTimeMillis())) },
                onDelete = { deletingGroup = it },
            )
        }
        if (!loadWarning.isNullOrBlank()) {
            Notice(loadWarning, "The previous save was kept as combos.json.bak.")
        } else if (!expansionOn && !bannerDismissed) {
            Banner(
                title = "Turn on expansion",
                body = "Allow SnipDroid in Accessibility, then a shortcut like ;brb fills itself in wherever you type.",
                action = "Set it up",
                onAction = onGuide,
                dismiss = "Not now",
                onDismiss = onDismissBanner,
            )
        } else if (!expansionOn) {
            Text(
                "Expansion is off",
                color = SunkenGold,
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clickable(onClick = onGuide),
                fontWeight = FontWeight.Medium,
            )
        }
        if (shown.isEmpty()) {
            EmptyState(
                modifier = Modifier.weight(1f),
                title = if (query.isNotBlank()) "Nothing matches “$query”" else "No shortcuts yet",
                body = if (query.isNotBlank()) "Try a keyword, a group name, or part of the snippet."
                else "Add one here, or bring over a JSON file exported from BeefText.",
                primary = if (query.isBlank()) "Add snippet" else null,
                onPrimary = onAdd,
                secondary = if (query.isBlank()) "Import BeefText JSON" else null,
                onSecondary = onImport,
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(shown, key = { it.id }) { snippet ->
                    SnippetCard(
                        snippet = snippet,
                        groupLabel = if (tab == 1) library.groupName(snippet.groupId) else null,
                        onCopy = {
                            val (text, note) = copyText(context, snippet, library)
                            copyToClipboard(context, text)
                            onMessage(note)
                        },
                        onCopyKeyword = {
                            copyToClipboard(context, snippet.keyword)
                            onMessage("Keyword copied")
                        },
                        onEdit = { onEdit(snippet) },
                        onToggle = { onToggle(snippet) },
                        onDelete = { deletingSnippet = snippet },
                    )
                }
            }
        }
    }

    GroupNameDialog(
        title = if (creating) "New group" else "Rename group",
        initial = renaming?.name.orEmpty(),
        visible = creating || renaming != null,
        onDismiss = { creating = false; renaming = null },
        onSave = { name ->
            val now = System.currentTimeMillis()
            val current = renaming
            if (current == null) {
                onSaveGroup(Group(id = UUID.randomUUID().toString(), name = name, createdAt = now, modifiedAt = now))
            } else {
                onSaveGroup(current.copy(name = name, modifiedAt = now))
            }
            creating = false
            renaming = null
        },
    )
    deletingGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            containerColor = PanelRaised,
            title = { Text("Delete ${group.name}?") },
            text = { Text("Shortcuts in this group stay on your phone. They just won't belong to a group.") },
            confirmButton = {
                TextButton(onClick = { onDeleteGroup(group); deletingGroup = null }) { Text("Delete group", color = SunkenGold) }
            },
            dismissButton = { TextButton(onClick = { deletingGroup = null }) { Text("Cancel") } },
        )
    }
    deletingSnippet?.let { snippet ->
        AlertDialog(
            onDismissRequest = { deletingSnippet = null },
            containerColor = PanelRaised,
            title = { Text("Delete ${snippet.displayName()}?") },
            text = { Text("${snippet.keyword} will stop expanding.") },
            confirmButton = {
                TextButton(onClick = { onDelete(snippet); deletingSnippet = null }) { Text("Delete", color = SunkenGold) }
            },
            dismissButton = { TextButton(onClick = { deletingSnippet = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Panel)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        textStyle = MaterialTheme.typography.bodyLarge,
        cursorBrush = SolidColor(SignatureTeal),
        singleLine = true,
        decorationBox = { inner ->
            if (query.isEmpty()) Text("Search snippets & keywords...", color = Muted)
            inner()
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupChips(
    library: Library,
    selected: String,
    onSelect: (String) -> Unit,
    onCreate: () -> Unit,
    onRename: (Group) -> Unit,
    onToggle: (Group) -> Unit,
    onDelete: (Group) -> Unit,
) {
    val ungrouped = library.snippets.any { it.groupId == null }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { FilterChip("All", selected == ALL, icon = false, onClick = { onSelect(ALL) }) }
        items(library.groups, key = { it.id }) { group ->
            var open by remember(group.id) { mutableStateOf(false) }
            Box {
                FilterChip(
                    label = group.name,
                    selected = selected == group.id,
                    icon = true,
                    dimmed = !group.enabled,
                    onClick = { onSelect(group.id) },
                    onLongClick = { open = true },
                )
                DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = PanelRaised) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { open = false; onRename(group) })
                    DropdownMenuItem(
                        text = { Text(if (group.enabled) "Turn group off" else "Turn group on") },
                        onClick = { open = false; onToggle(group) },
                    )
                    DropdownMenuItem(text = { Text("Delete group") }, onClick = { open = false; onDelete(group) })
                }
            }
        }
        if (ungrouped) {
            item { FilterChip("Ungrouped", selected == UNGROUPED, icon = false, onClick = { onSelect(UNGROUPED) }) }
        }
        item {
            FilterChip("New", selected = false, icon = false, onClick = onCreate)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    icon: Boolean,
    dimmed: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val background = if (selected) SignatureTeal else androidx.compose.ui.graphics.Color.Transparent
    val content = if (selected) Ink else OnInk
    Row(
        Modifier
            .alpha(if (dimmed) 0.55f else 1f)
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, if (selected) SignatureTeal else Line, RoundedCornerShape(50))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon) {
            Icon(Icons.Outlined.Folder, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = content, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SnippetCard(
    snippet: Snippet,
    groupLabel: String?,
    onCopy: () -> Unit,
    onCopyKeyword: () -> Unit,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (snippet.enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .border(1.dp, Line, RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onEdit, onLongClick = { menu = true })
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(snippet.displayName(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!snippet.enabled) Text("Off", color = AntiqueGold, fontSize = 12.sp)
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy snippet", tint = OnInk)
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Edit, contentDescription = "Edit snippet", tint = OnInk)
            }
            Box {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = PanelRaised) {
                    DropdownMenuItem(text = { Text("Copy keyword") }, onClick = { menu = false; onCopyKeyword() })
                    DropdownMenuItem(text = { Text(if (snippet.enabled) "Turn off" else "Turn on") }, onClick = { menu = false; onToggle() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text(snippet.keyword.ifBlank { "No keyword" }, color = SignatureTeal, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            Spacer(Modifier.width(8.dp))
            Pill("Keyword")
            if (groupLabel != null) {
                Spacer(Modifier.width(8.dp))
                Text(groupLabel, color = AntiqueGold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(
                snippet.body.replace('\n', ' '),
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                fontSize = 14.sp,
            )
            Spacer(Modifier.width(8.dp))
            Pill("Snippet")
        }
    }
}

@Composable
private fun Pill(label: String) {
    Text(
        label,
        color = SignatureTeal,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(DeepReef)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun Banner(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    dismiss: String,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AbyssalTeal)
            .padding(16.dp),
    ) {
        Text(title, color = SunkenGold, fontWeight = FontWeight.SemiBold)
        Text(body, color = OnInk, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 8.dp)) {
            Text(action, color = SignatureTeal, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onAction).padding(vertical = 6.dp, horizontal = 2.dp))
            Spacer(Modifier.width(16.dp))
            Text(dismiss, color = Muted, modifier = Modifier.clickable(onClick = onDismiss).padding(vertical = 6.dp))
        }
    }
}

@Composable
private fun Notice(title: String, body: String) {
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AbyssalTeal)
            .padding(16.dp),
    ) {
        Text(title, color = SunkenGold, fontWeight = FontWeight.SemiBold)
        Text(body, color = OnInk, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun EmptyState(
    modifier: Modifier = Modifier,
    title: String,
    body: String,
    primary: String?,
    onPrimary: () -> Unit,
    secondary: String?,
    onSecondary: () -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, color = Muted, modifier = Modifier.padding(top = 8.dp))
        if (primary != null) {
            Text(primary, color = SignatureTeal, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp).clickable(onClick = onPrimary))
        }
        if (secondary != null) {
            Text(secondary, color = AntiqueGold, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 10.dp).clickable(onClick = onSecondary))
        }
    }
}

@Composable
private fun GroupNameDialog(
    title: String,
    initial: String,
    visible: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    if (!visible) return
    var name by remember(initial, visible) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelRaised,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Group name") },
                modifier = Modifier.testTag(ExpansionService.NO_EXPAND),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onSave(name.trim()) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun copyText(context: Context, snippet: Snippet, library: Library): Pair<String, String> {
    val evaluated = runCatching {
        Variables.evaluate(
            snippet.body,
            EvalContext(ZonedDateTime.now(), readClipboard(context), Locale.getDefault(), library),
        )
    }.getOrNull()
    return if (evaluated == null || evaluated.prompts.isNotEmpty()) {
        snippet.body to "Copied the template. This shortcut asks a question when it expands."
    } else {
        evaluated.text to "Copied"
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("SnipDroid", text))
}

internal fun readClipboard(context: Context): String {
    return try {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return ""
        if (clip.itemCount == 0) "" else clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
    } catch (_: Throwable) {
        ""
    }
}
