package app.quicksnippet.expansion

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.quicksnippet.ui.Muted
import app.quicksnippet.ui.OnInk
import app.quicksnippet.ui.Panel
import app.quicksnippet.ui.QuickSnippetTheme

class PromptActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pending = ExpansionBridge.pending
        if (pending == null) {
            finish()
            return
        }
        ExpansionBridge.promptActive = true
        setContent {
            QuickSnippetTheme {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    PromptCard(
                        title = pending.title,
                        prompts = pending.prompts,
                        onCancel = { finishWith(null) },
                        onInsert = { finishWith(it) },
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) ExpansionBridge.promptActive = false
        super.onDestroy()
    }

    private fun finishWith(answers: List<String>?) {
        val callback = ExpansionBridge.pending?.onResult
        ExpansionBridge.pending = null
        ExpansionBridge.promptActive = false
        callback?.invoke(answers)
        finish()
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, PromptActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
private fun PromptCard(
    title: String,
    prompts: List<String>,
    onCancel: () -> Unit,
    onInsert: (List<String>) -> Unit,
) {
    val answers = remember { mutableStateListOf(*Array(prompts.size) { "" }) }
    Surface(color = Panel, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, color = OnInk, fontWeight = FontWeight.SemiBold)
            Text("This shortcut needs a few details before it can expand.", color = Muted)
            prompts.forEachIndexed { index, prompt ->
                OutlinedTextField(
                    value = answers[index],
                    onValueChange = { answers[index] = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(prompt) },
                    singleLine = true,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(onClick = { onInsert(answers.toList()) }, modifier = Modifier.weight(1f)) {
                    Text("Insert")
                }
            }
        }
    }
}
