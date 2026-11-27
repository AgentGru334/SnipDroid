package app.quicksnippet.expansion

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import app.quicksnippet.QuickSnippetApp
import app.quicksnippet.core.EvalContext
import app.quicksnippet.core.Expander
import app.quicksnippet.core.Library
import app.quicksnippet.core.Snippet
import app.quicksnippet.core.Variables
import java.time.ZonedDateTime
import java.util.ArrayDeque
import java.util.Locale

internal object ExpansionBridge {
    @Volatile var promptActive: Boolean = false

    data class Pending(
        val title: String,
        val prompts: List<String>,
        val onResult: (List<String>?) -> Unit,
    )

    @Volatile var pending: Pending? = null
}

class ExpansionService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var suppressUntil = 0L
    private var echo: String? = null
    private var promptedFor: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        if (ExpansionBridge.promptActive || ExpansionBridge.pending != null) return
        if (SystemClock.uptimeMillis() < suppressUntil) return
        val node = event.source ?: return
        try {
            handle(event, node)
        } catch (_: Throwable) {
            suppressUntil = SystemClock.uptimeMillis() + 500
        } finally {
            node.recycle()
        }
    }

    override fun onInterrupt() = Unit

    private fun handle(event: AccessibilityEvent, node: AccessibilityNodeInfo) {
        if (node.isPassword) return
        if (!canWrite(node)) return
        if (!shouldHandle(event, node)) return
        node.refresh()
        val text = node.text?.toString() ?: return
        if (text == echo) return
        if (text == promptedFor) return
        val selectionStart = node.textSelectionStart
        val selectionEnd = node.textSelectionEnd
        if (selectionStart >= 0 && selectionEnd >= 0 && selectionStart != selectionEnd) return
        val cursor = when {
            selectionEnd in 0..text.length -> selectionEnd
            else -> text.length
        }
        val app = application as? QuickSnippetApp ?: return
        val library = app.store.library.value
        val settings = app.store.settings.value
        val context = evalContext(library, inputs = null)
        val found = Expander.find(text, cursor, library, settings, context) ?: return
        if (found.prompts.isNotEmpty()) {
            ask(found.snippet, found.prompts, text, found.rangeStart, found.rangeEnd, event.packageName?.toString().orEmpty())
            return
        }
        val (updated, caret) = found.appliedTo(text)
        if (updated == text) return
        commit(node, text, updated, caret, found.rangeStart, found.rangeEnd, found.insert, found.snippet.keyword, settings.haptic, settings.confirmToast)
    }

    private fun ask(snippet: Snippet, prompts: List<String>, before: String, start: Int, end: Int, packageName: String) {
        promptedFor = before
        suppressUntil = SystemClock.uptimeMillis() + 600
        ExpansionBridge.pending = ExpansionBridge.Pending(
            title = snippet.name.ifBlank { snippet.keyword },
            prompts = prompts,
        ) { answers ->
            ExpansionBridge.promptActive = false
            if (answers == null) return@Pending
            val app = application as? QuickSnippetApp ?: return@Pending
            val current = app.store.library.value.snippets.find { it.id == snippet.id } ?: snippet
            val evaluated = Variables.evaluate(current.body, evalContext(app.store.library.value, answers))
            val safeEnd = end.coerceIn(0, before.length)
            val safeStart = start.coerceIn(0, safeEnd)
            val updated = before.substring(0, safeStart) + evaluated.text + before.substring(safeEnd)
            val caret = (safeStart + evaluated.cursor).coerceIn(0, updated.length)
            val node = findNode { info ->
                info.packageName?.toString() == packageName && info.text?.toString() == before && canWrite(info)
            }
            if (node == null) {
                if (copy(evaluated.text)) toast("The field closed. The snippet is on your clipboard.")
                return@Pending
            }
            try {
                commit(node, before, updated, caret, safeStart, safeEnd, evaluated.text, current.keyword, app.store.settings.value.haptic, false)
            } finally {
                node.recycle()
            }
        }
        ExpansionBridge.promptActive = true
        startActivity(PromptActivity.intent(this))
    }

    private fun commit(
        node: AccessibilityNodeInfo,
        before: String,
        updated: String,
        caret: Int,
        start: Int,
        end: Int,
        insert: String,
        keyword: String,
        haptic: Boolean,
        confirm: Boolean,
    ) {
        val wrote = writeText(node, before, updated, caret, start, end, insert)
        if (wrote) {
            echo = updated
            promptedFor = null
            suppressUntil = SystemClock.uptimeMillis() + 280
            if (haptic) tick()
            if (confirm) toast("Expanded $keyword")
        } else {
            suppressUntil = SystemClock.uptimeMillis() + 800
            if (copy(insert)) toast("This field blocked the shortcut. It's on your clipboard — paste to finish.")
            else toast("This field blocked the shortcut.")
        }
    }

    private fun writeText(
        node: AccessibilityNodeInfo,
        before: String,
        updated: String,
        caret: Int,
        start: Int,
        end: Int,
        insert: String,
    ): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
        }
        val accepted = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        node.refresh()
        val after = node.text?.toString()
        if (accepted && after != null && after != before) {
            val selection = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caret.coerceIn(0, after.length))
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caret.coerceIn(0, after.length))
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
            return true
        }
        return paste(node, start, end, insert)
    }

    private fun paste(node: AccessibilityNodeInfo, start: Int, end: Int, insert: String): Boolean {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return false
        val previous = runCatching { clipboard.primaryClip }.getOrNull()
        val selection = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
        if (!copy(insert)) return false
        val pasted = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        if (previous != null) {
            main.postDelayed({ runCatching { clipboard.setPrimaryClip(previous) } }, 800)
        }
        return pasted
    }

    private fun shouldHandle(event: AccessibilityEvent, node: AccessibilityNodeInfo): Boolean {
        val ownApp = event.packageName?.toString() == packageName
        return if (ownApp) hasMarker(node, SERVICE_CHECK) else !hasMarker(node, NO_EXPAND)
    }

    private fun canWrite(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        return node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
    }

    private fun hasMarker(start: AccessibilityNodeInfo, marker: String): Boolean {
        if (matches(start, marker)) return true
        var current = start.parent ?: return false
        var hops = 0
        try {
            while (hops < 8) {
                if (matches(current, marker)) return true
                val next = current.parent ?: return false
                current.recycle()
                current = next
                hops++
            }
        } catch (_: Throwable) {
            return false
        } finally {
            runCatching { current.recycle() }
        }
        return false
    }

    private fun matches(node: AccessibilityNodeInfo, marker: String): Boolean {
        val id = node.viewIdResourceName.orEmpty()
        val description = node.contentDescription?.toString().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString().orEmpty() else ""
        return id.contains(marker) || description.contains(marker) || hint.contains(marker)
    }

    private fun findNode(predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val roots = windows?.mapNotNull { it.root }?.ifEmpty { null } ?: listOfNotNull(rootInActiveWindow)
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        roots.forEach { pending.add(it) }
        val seen = ArrayDeque<AccessibilityNodeInfo>()
        var match: AccessibilityNodeInfo? = null
        var count = 0
        while (pending.isNotEmpty() && count < 800 && match == null) {
            val node = pending.removeFirst()
            count++
            if (predicate(node)) {
                match = node
            } else {
                seen.add(node)
                for (index in 0 until node.childCount) {
                    node.getChild(index)?.let { pending.add(it) }
                }
            }
        }
        seen.forEach { runCatching { it.recycle() } }
        while (pending.isNotEmpty()) {
            val extra = pending.removeFirst()
            if (extra !== match) runCatching { extra.recycle() }
        }
        return match
    }

    private fun evalContext(library: Library, inputs: List<String>?) = EvalContext(
        now = ZonedDateTime.now(),
        clipboard = readClipboard(),
        locale = Locale.getDefault(),
        library = library,
        inputs = inputs,
    )

    private fun readClipboard(): String {
        return try {
            val clip = getSystemService(ClipboardManager::class.java)?.primaryClip ?: return ""
            if (clip.itemCount == 0) "" else clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
        } catch (_: Throwable) {
            ""
        }
    }

    private fun copy(text: String): Boolean {
        return try {
            val clipboard = getSystemService(ClipboardManager::class.java) ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText("SnipDroid", text))
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun tick() {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(12, 40))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(12)
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val SERVICE_CHECK = "qs_service_check"
        const val NO_EXPAND = "qs_no_expand"
    }
}
