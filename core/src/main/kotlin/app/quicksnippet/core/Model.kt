package app.quicksnippet.core

/**
 * How a shortcut is recognized. [DEFAULT] follows the in-app preference, which
 * matches the way BeefText stores "use the application default".
 */
enum class MatchingMode {
    DEFAULT,
    STRICT,
    LOOSE,
}

enum class CaseSensitivity {
    DEFAULT,
    SENSITIVE,
    INSENSITIVE,
}

data class Group(
    val id: String,
    val name: String,
    val description: String = "",
    val enabled: Boolean = true,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
)

data class Snippet(
    val id: String,
    val name: String,
    val keyword: String,
    val body: String,
    val description: String = "",
    val groupId: String? = null,
    val enabled: Boolean = true,
    val matchingMode: MatchingMode = MatchingMode.STRICT,
    val caseSensitivity: CaseSensitivity = CaseSensitivity.SENSITIVE,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
)

data class Library(
    val groups: List<Group> = emptyList(),
    val snippets: List<Snippet> = emptyList(),
)

fun Library.isUsable(snippet: Snippet): Boolean {
    if (!snippet.enabled || snippet.keyword.isEmpty()) return false
    val group = snippet.groupId?.let { id -> groups.find { it.id == id } }
    return group?.enabled != false
}

fun Library.groupName(groupId: String?): String? =
    groupId?.let { id -> groups.find { it.id == id }?.name }

fun Snippet.displayName(): String = name.ifBlank { keyword.ifBlank { "Untitled" } }

fun Snippet.effectiveMatching(settings: ExpandSettings): MatchingMode =
    if (matchingMode == MatchingMode.DEFAULT) settings.defaultMatching else matchingMode

fun Snippet.effectiveCase(settings: ExpandSettings): CaseSensitivity =
    if (caseSensitivity == CaseSensitivity.DEFAULT) settings.defaultCase else caseSensitivity

/**
 * True when both shortcuts would compete for the same typed text.
 * Two case-sensitive shortcuts that differ only by case are both allowed,
 * which is how BeefText treats them.
 */
fun keywordsClash(keyword: String, sensitivity: CaseSensitivity, other: Snippet): Boolean {
    if (keyword.isEmpty() || other.keyword.isEmpty()) return false
    if (keyword == other.keyword) return true
    if (!keyword.equals(other.keyword, ignoreCase = true)) return false
    val eitherIgnoresCase = sensitivity != CaseSensitivity.SENSITIVE ||
        other.caseSensitivity != CaseSensitivity.SENSITIVE
    return eitherIgnoresCase
}

data class ExpandSettings(
    val immediate: Boolean = true,
    val onWhitespace: Boolean = true,
    val keepWhitespace: Boolean = true,
    val onPunctuation: Boolean = false,
    val haptic: Boolean = true,
    val confirmToast: Boolean = false,
    val defaultMatching: MatchingMode = MatchingMode.STRICT,
    val defaultCase: CaseSensitivity = CaseSensitivity.SENSITIVE,
)
