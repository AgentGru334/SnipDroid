package app.quicksnippet.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue as ComposeTextFieldValue
import androidx.compose.ui.unit.dp
import app.quicksnippet.core.EvalContext
import app.quicksnippet.core.ExpandSettings
import app.quicksnippet.core.Expander
import app.quicksnippet.core.ImportMode
import app.quicksnippet.core.Library
import app.quicksnippet.core.ParsedImport
import app.quicksnippet.expansion.ExpansionService
import java.time.ZonedDateTime
import java.util.Locale

@Composable
fun ImportScreen(onBack: () -> Unit, onPicked: (String, String) -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "BeefText export"
        onPicked(text, name)
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Import from BeefText", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("BeefText on Windows can hand its shortcuts to this phone as a JSON file.", color = Muted)
            Step(1, "In BeefText, select the shortcuts and choose Export. Save the file with any name that does not end in .csv.")
            Step(2, "To keep groups, copy the full combo list instead. On Windows it is usually in %APPDATA%\\beeftext\\comboList.json.")
            Step(3, "Send that file to your phone, then pick it below. You can add it to what you already have, or replace everything.")
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { picker.launch(arrayOf("application/json", "text/plain", "text/*", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Choose JSON file") }
        }
    }
}

@Composable
fun ImportReviewScreen(
    parsed: ParsedImport?,
    label: String,
    onBack: () -> Unit,
    onConfirm: (ImportMode) -> Unit,
) {
    var replace by remember { mutableStateOf(false) }
    if (parsed == null) {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle("Import", onBack)
            Text("Nothing is waiting to import.", color = Muted, modifier = Modifier.padding(20.dp))
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Review import", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, color = AntiqueGold, fontWeight = FontWeight.Medium)
            Text("${parsed.snippets.size} shortcuts", style = MaterialTheme.typography.titleLarge)
            Text("${parsed.groups.size} groups", color = Muted)
            if (parsed.snippets.isNotEmpty()) {
                Text(
                    parsed.snippets.take(6).joinToString("   ") { it.keyword.ifBlank { it.name.ifBlank { "untitled" } } },
                    color = SignatureTeal,
                )
            }
            parsed.warnings.take(8).forEach { warning -> Text(warning, color = SunkenGold) }
            if (parsed.warnings.size > 8) Text("And ${parsed.warnings.size - 8} more notes.", color = Muted)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { onConfirm(ImportMode.MERGE_KEEP) }, modifier = Modifier.fillMaxWidth()) {
                Text("Add new, keep mine")
            }
            OutlinedButton(onClick = { onConfirm(ImportMode.MERGE_REPLACE) }, modifier = Modifier.fillMaxWidth()) {
                Text("Add new, update matches")
            }
            TextButton(onClick = { replace = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Replace everything", color = SunkenGold)
            }
        }
    }
    if (replace) {
        AlertDialog(
            onDismissRequest = { replace = false },
            containerColor = PanelRaised,
            title = { Text("Replace everything on this phone?") },
            text = { Text("Shortcuts you added here will be removed. This can't be undone.") },
            confirmButton = { TextButton(onClick = { replace = false; onConfirm(ImportMode.REPLACE_ALL) }) { Text("Replace", color = SunkenGold) } },
            dismissButton = { TextButton(onClick = { replace = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun SettingsScreen(
    settings: ExpandSettings,
    expansionOn: Boolean,
    onBack: () -> Unit,
    onChange: (ExpandSettings) -> Unit,
    onGuide: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Expansion", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                if (expansionOn) "SnipDroid can expand shortcuts in other apps." else "Expansion is off until you allow it in Accessibility settings.",
                color = if (expansionOn) SignatureTeal else SunkenGold,
                fontWeight = FontWeight.Medium,
            )
            Button(onClick = onGuide, modifier = Modifier.fillMaxWidth()) {
                Text(if (expansionOn) "How it works" else "Turn on expansion")
            }
            Toggle("Expand ;shortcuts immediately", "Shortcuts that include a symbol, such as ;brb, expand when you finish typing them.", settings.immediate) {
                onChange(settings.copy(immediate = it))
            }
            Toggle("Also expand on Space", "Letter-only shortcuts, and a shorter one that shares a prefix, expand when you press Space, Enter, or Tab.", settings.onWhitespace) {
                onChange(settings.copy(onWhitespace = it))
            }
            Toggle("Keep that space", "The space that triggered the shortcut stays after the snippet, so you can keep typing.", settings.keepWhitespace) {
                onChange(settings.copy(keepWhitespace = it))
            }
            Toggle("Also expand before . , ! ?", "A letter-only shortcut can finish when you type punctuation.", settings.onPunctuation) {
                onChange(settings.copy(onPunctuation = it))
            }
            Toggle("Tiny vibration", "A short tick when a shortcut expands.", settings.haptic) { onChange(settings.copy(haptic = it)) }
            Toggle("Show a confirmation", "A small message naming the shortcut that just expanded.", settings.confirmToast) {
                onChange(settings.copy(confirmToast = it))
            }
            if (!settings.immediate && !settings.onWhitespace && !settings.onPunctuation) {
                Text("Shortcuts won't expand until you turn one of these on.", color = SunkenGold)
            }
            Text(
                "Text you type is read only long enough to spot a shortcut. It is not saved, logged, or sent anywhere.",
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun GuideScreen(
    library: Library,
    settings: ExpandSettings,
    expansionOn: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var practice by remember { mutableStateOf(ComposeTextFieldValue("")) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("How shortcuts work", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Step(1, "Add a shortcut, or import a JSON file from BeefText. A semicolon prefix is the easiest trigger on a phone.")
            Step(2, "Allow SnipDroid under Accessibility. On Android 13 and newer, open App info first, tap the menu, and choose Allow restricted settings if the switch is locked.")
            Step(3, "Type ;brb. It expands as soon as the shortcut is complete. If a longer shortcut starts the same way, press Space to use the shorter one.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(if (expansionOn) "Accessibility" else "Enable") }
                OutlinedButton(onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                }) { Text("App info") }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !expansionOn) {
                Text("If Android says the setting is restricted, use App info and allow restricted settings, then come back to Accessibility.", color = AntiqueGold)
            }
            Text("Try it here", style = MaterialTheme.typography.titleMedium)
            Text("This box expands on its own, even before Accessibility is on.", color = Muted)
            PracticeField(practice, library, settings) { practice = it }
            Text("Service check", style = MaterialTheme.typography.titleMedium)
            Text(
                if (expansionOn) "Type ;brb below. If expansion is working, the accessibility service fills it in."
                else "After you turn expansion on, this box is filled by the same service other apps use.",
                color = Muted,
            )
            androidx.compose.material3.Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) { ServiceField() }
            }
            Text("SnipDroid reads only the text field you're editing, and only to notice a shortcut. Nothing leaves the phone.", color = Muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ServiceField() {
    var value by remember { mutableStateOf(ComposeTextFieldValue("")) }
    BasicTextField(
        value = value,
        onValueChange = { value = it },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = ExpansionService.SERVICE_CHECK }
            .testTag(ExpansionService.SERVICE_CHECK),
        textStyle = MaterialTheme.typography.bodyLarge,
        cursorBrush = SolidColor(SignatureTeal),
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty()) Text("Type ;brb", color = Muted)
                inner()
            }
        },
    )
}

@Composable
private fun PracticeField(
    value: ComposeTextFieldValue,
    library: Library,
    settings: ExpandSettings,
    onValue: (ComposeTextFieldValue) -> Unit,
) {
    val context = LocalContext.current
    BasicTextField(
        value = value,
        onValueChange = { next ->
            val found = Expander.find(
                next.text,
                next.selection.end.coerceIn(0, next.text.length),
                library,
                settings,
                EvalContext(ZonedDateTime.now(), readClipboard(context), Locale.getDefault(), library),
            )
            if (found == null || found.prompts.isNotEmpty()) onValue(next)
            else {
                val (text, cursor) = found.appliedTo(next.text)
                onValue(ComposeTextFieldValue(text, TextRange(cursor)))
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ExpansionService.NO_EXPAND),
        textStyle = MaterialTheme.typography.bodyLarge,
        cursorBrush = SolidColor(SignatureTeal),
        decorationBox = { inner ->
            androidx.compose.material3.Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.padding(14.dp)) {
                    if (value.text.isEmpty()) Text("Type ;brb", color = Muted)
                    inner()
                }
            }
        },
    )
}

@Composable
internal fun ScreenTitle(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp)) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(Modifier.padding(top = 12.dp)) {
        Text("$number", color = SignatureTeal, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 10.dp))
        Text(text, color = OnInk)
    }
}

@Composable
private fun Toggle(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(body, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
