package app.quicksnippet.core

data class Replacement(
    val rangeStart: Int,
    val rangeEnd: Int,
    val insert: String,
    val cursorInInsert: Int,
    val snippet: Snippet,
    val prompts: List<String>,
) {
    fun appliedTo(text: String): Pair<String, Int> {
        val end = rangeEnd.coerceIn(rangeStart, text.length)
        val start = rangeStart.coerceIn(0, end)
        val updated = text.substring(0, start) + insert + text.substring(end)
        val cursor = (start + cursorInInsert).coerceIn(0, updated.length)
        return updated to cursor
    }
}

object Expander {
    private val punctuation = setOf('.', ',', '!', '?')

    /**
     * Shortcuts that contain a symbol, such as `;brb`, expand as soon as they
     * are complete. Letter-only shortcuts wait for Space, Enter, or Tab so they
     * don't fire while a longer word is still being typed. That matches BeefText
     * on Windows, where a shortcut usually completes on the space after it.
     */
    fun find(
        text: String,
        cursor: Int,
        library: Library,
        settings: ExpandSettings,
        context: EvalContext,
    ): Replacement? {
        if (cursor <= 0 || cursor > text.length) return null
        val head = text.substring(0, cursor)
        val last = head.last()
        val boundary = when {
            last.isWhitespace() && settings.onWhitespace -> Boundary.WHITESPACE
            settings.onPunctuation && last in punctuation -> Boundary.PUNCTUATION
            else -> null
        }
        if (boundary != null && head.length >= 2) {
            val stem = head.dropLast(1)
            val token = trailingToken(stem)
            val match = bestMatch(token, library, settings, allowLoose = true)
            if (match != null) {
                return replacement(
                    text = text,
                    keywordStart = stem.length - match.keyword.length,
                    rangeEnd = if (boundary == Boundary.WHITESPACE && !settings.keepWhitespace) cursor else cursor - 1,
                    snippet = match,
                    context = context,
                )
            }
        }
        if (settings.immediate && boundary == null) {
            val token = trailingToken(head)
            val match = bestMatch(token, library, settings, allowLoose = false)
            if (match != null && canFireImmediately(token) && !blockedByLonger(token, match, library)) {
                return replacement(
                    text = text,
                    keywordStart = cursor - match.keyword.length,
                    rangeEnd = cursor,
                    snippet = match,
                    context = context,
                )
            }
        }
        return null
    }

    private fun replacement(
        text: String,
        keywordStart: Int,
        rangeEnd: Int,
        snippet: Snippet,
        context: EvalContext,
    ): Replacement? {
        if (keywordStart < 0 || rangeEnd < keywordStart || rangeEnd > text.length) return null
        val evaluated = Variables.evaluate(snippet.body, context)
        return Replacement(
            rangeStart = keywordStart,
            rangeEnd = rangeEnd,
            insert = evaluated.text,
            cursorInInsert = evaluated.cursor,
            snippet = snippet,
            prompts = evaluated.prompts,
        )
    }

    private fun bestMatch(
        token: String,
        library: Library,
        settings: ExpandSettings,
        allowLoose: Boolean,
    ): Snippet? {
        if (token.isEmpty()) return null
        return library.snippets
            .filter { snippet ->
                library.isUsable(snippet) && matches(snippet, token, settings, allowLoose)
            }
            .maxByOrNull { it.keyword.length }
    }

    private fun matches(snippet: Snippet, token: String, settings: ExpandSettings, allowLoose: Boolean): Boolean {
        val keyword = snippet.keyword
        if (keyword.isEmpty() || keyword.length > token.length) return false
        val sensitive = snippet.effectiveCase(settings) == CaseSensitivity.SENSITIVE
        val mode = snippet.effectiveMatching(settings)
        val loose = allowLoose && mode == MatchingMode.LOOSE
        return if (loose) {
            if (sensitive) token.endsWith(keyword) else token.endsWith(keyword, ignoreCase = true)
        } else {
            if (sensitive) token == keyword else token.equals(keyword, ignoreCase = true)
        }
    }

    private fun canFireImmediately(token: String): Boolean {
        return token.length >= 2 && token.any { !it.isLetterOrDigit() }
    }

    private fun blockedByLonger(token: String, chosen: Snippet, library: Library): Boolean {
        return library.snippets.any { other ->
            other.id != chosen.id &&
                library.isUsable(other) &&
                other.keyword.length > token.length &&
                (other.keyword.startsWith(token) || other.keyword.startsWith(token, ignoreCase = true))
        }
    }

    private fun trailingToken(value: String): String {
        var index = value.length
        while (index > 0 && !value[index - 1].isWhitespace()) index--
        return value.substring(index)
    }

    private enum class Boundary { WHITESPACE, PUNCTUATION }
}
