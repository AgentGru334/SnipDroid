package app.quicksnippet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.quicksnippet.core.CaseSensitivity
import app.quicksnippet.core.Group
import app.quicksnippet.core.Library
import app.quicksnippet.core.MatchingMode
import app.quicksnippet.core.Snippet
import app.quicksnippet.core.Variables
import app.quicksnippet.core.keywordsClash
import app.quicksnippet.expansion.ExpansionService
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    library: Library,
    initial: Snippet?,
    prefill: String?,
    onBack: () -> Unit,
    onSave: (Snippet) -> Unit,
    onDelete: (Snippet) -> Unit,
    onDirty: (Boolean) -> Unit,
    onCreateGroup: (String) -> Group,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var keyword by remember(initial?.id) { mutableStateOf(initial?.keyword ?: ";") }
    var body by remember(initial?.id) { mutableStateOf(initial?.body ?: prefill.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var groupId by remember(initial?.id) { mutableStateOf(initial?.groupId) }
    var enabled by remember(initial?.id) { mutableStateOf(initial?.enabled ?: true) }
    var matching by remember(initial?.id) { mutableStateOf(initial?.matchingMode ?: MatchingMode.STRICT) }
    var caseMode by remember(initial?.id) { mutableStateOf(initial?.caseSensitivity ?: CaseSensitivity.SENSITIVE) }
    var confirmDelete by remember { mutableStateOf(false) }
    val baseline = remember(initial?.id, prefill) {
        listOf(initial?.name.orEmpty(), initial?.keyword ?: ";", initial?.body ?: prefill.orEmpty(), initial?.description.orEmpty(), initial?.groupId, initial?.enabled ?: true, matching, caseMode).joinToString("|")
    }
    val current = listOf(name, keyword, body, description, groupId, enabled, matching, caseMode).joinToString("|")
    LaunchedEffect(current) { onDirty(current != baseline) }

    val keywordError = keywordProblem(library, keyword, caseMode, initial?.id)
    val bodyError = if (body.isBlank()) "Write the text this shortcut should expand to" else null
    val suggestPrefix = keyword.isNotEmpty() && keyword.all { it.isLetterOrDigit() }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Text(if (initial == null) "New snippet" else "Edit snippet", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(
                onClick = {
                    val now = System.currentTimeMillis()
                    onSave(
                        Snippet(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            name = name.trim(),
                            keyword = keyword.trim(),
                            body = body,
                            description = description.trim(),
                            groupId = groupId,
                            enabled = enabled,
                            matchingMode = matching,
                            caseSensitivity = caseMode,
                            createdAt = initial?.createdAt ?: now,
                            modifiedAt = now,
                        ),
                    )
                },
                enabled = keywordError == null && bodyError == null,
            ) { Text("Save", color = if (keywordError == null && bodyError == null) SignatureTeal else Muted, fontWeight = FontWeight.SemiBold) }
        }
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Field("Name", name, { name = it }, "Be right back", single = true)
            Field("Keyword", keyword, { keyword = it }, ";brb", single = true, error = keywordError, tag = ExpansionService.NO_EXPAND)
            Text(
                "Type the keyword and it is replaced. A semicolon, like ;brb, expands as soon as you finish it. Words made only of letters wait until you press Space.",
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
            )
            if (suggestPrefix) {
                TextButton(onClick = { keyword = ";$keyword" }) { Text("Use ;$keyword so it won't fire inside a word", color = SunkenGold) }
            }
            Field("Snippet", body, { body = it }, "The text that replaces the keyword", single = false, error = bodyError, tag = ExpansionService.NO_EXPAND, lines = 6)
            Text("Insert", color = Muted, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Date" to "#{date}",
                    "Time" to "#{time}",
                    "Date & time" to "#{dateTime:yyyy-MM-dd HH:mm}",
                    "Clipboard" to "#{clipboard}",
                    "Cursor" to "#{cursor}",
                    "Ask me" to "#{input:Text}",
                ).forEach { (label, token) ->
                    TextButton(onClick = { body += token }) { Text(label, color = SignatureTeal) }
                }
            }
            val preview = remember(body, library) {
                runCatching {
                    Variables.evaluate(body, app.quicksnippet.core.EvalContext(java.time.ZonedDateTime.now(), "", java.util.Locale.getDefault(), library))
                }.getOrNull()
            }
            if (preview != null && preview.prompts.isEmpty() && preview.text != body) {
                Text("Preview", color = AntiqueGold, style = MaterialTheme.typography.labelMedium)
                Text(preview.text, color = OnInk)
            }
            Text("Group", color = Muted, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("None", groupId == null) { groupId = null }
                library.groups.forEach { group ->
                    ChoiceChip(group.name, groupId == group.id) { groupId = group.id }
                }
            }
            var newGroup by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newGroup,
                    onValueChange = { newGroup = it },
                    modifier = Modifier.weight(1f).testTag(ExpansionService.NO_EXPAND),
                    label = { Text("New group") },
                    singleLine = true,
                    colors = fieldColors(),
                )
                TextButton(
                    onClick = {
                        val created = onCreateGroup(newGroup.trim())
                        groupId = created.id
                        newGroup = ""
                    },
                    enabled = newGroup.isNotBlank(),
                ) { Text("Add") }
            }
            Field("Description", description, { description = it }, "Optional note", single = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Enabled", fontWeight = FontWeight.Medium)
                    Text("Off shortcuts stay in the list but don't expand.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Text("Matching", color = Muted, style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Strict", matching != MatchingMode.LOOSE) { matching = MatchingMode.STRICT }
                ChoiceChip("Loose", matching == MatchingMode.LOOSE) { matching = MatchingMode.LOOSE }
            }
            Text(
                if (matching == MatchingMode.LOOSE) "Loose also matches when the shortcut is only the end of what you typed."
                else "Strict matches the whole shortcut, so ;gb won't fire inside x;gb.",
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Case", color = Muted, style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Match case", caseMode != CaseSensitivity.INSENSITIVE) { caseMode = CaseSensitivity.SENSITIVE }
                ChoiceChip("Ignore case", caseMode == CaseSensitivity.INSENSITIVE) { caseMode = CaseSensitivity.INSENSITIVE }
            }
            if (initial != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { confirmDelete = true }) { Text("Delete snippet", color = SunkenGold) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmDelete && initial != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = PanelRaised,
            title = { Text("Delete ${initial.name.ifBlank { initial.keyword }}?") },
            confirmButton = { TextButton(onClick = { onDelete(initial) }) { Text("Delete", color = SunkenGold) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    placeholder: String,
    single: Boolean,
    error: String? = null,
    tag: String? = null,
    lines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = single,
        minLines = if (single) 1 else lines,
        isError = error != null,
        supportingText = { if (error != null) Text(error, color = SunkenGold) },
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors(),
    )
}

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SunkenGold,
    unfocusedBorderColor = Line,
    cursorColor = SignatureTeal,
    focusedTextColor = OnInk,
    unfocusedTextColor = OnInk,
    focusedLabelColor = SignatureTeal,
    unfocusedLabelColor = Muted,
    focusedContainerColor = Panel,
    unfocusedContainerColor = Panel,
    focusedPlaceholderColor = Muted,
    unfocusedPlaceholderColor = Muted,
    errorBorderColor = SunkenGold,
    errorLabelColor = SunkenGold,
    errorSupportingTextColor = SunkenGold,
    errorCursorColor = SunkenGold,
)

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        shape = RoundedCornerShape(50),
    ) {
        Text(label, color = if (selected) SignatureTeal else Muted, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

private fun keywordProblem(library: Library, keyword: String, sensitivity: CaseSensitivity, selfId: String?): String? {
    val trimmed = keyword.trim()
    if (trimmed.isEmpty()) return "Add a shortcut, such as ;brb"
    if (trimmed.any { it.isWhitespace() }) return "Shortcuts can't contain spaces"
    if (trimmed.length > 80) return "That shortcut is too long"
    val clash = library.snippets.any { it.id != selfId && keywordsClash(trimmed, sensitivity, it) }
    if (clash) return "Another shortcut already uses $trimmed"
    return null
}
