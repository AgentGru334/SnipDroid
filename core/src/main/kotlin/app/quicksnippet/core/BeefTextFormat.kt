package app.quicksnippet.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

class ImportException(message: String) : Exception(message)

data class ParsedImport(
    val version: Int?,
    val groups: List<Group>,
    val snippets: List<Snippet>,
    val warnings: List<String>,
)

data class ImportReport(
    val added: Int,
    val updated: Int,
    val skipped: Int,
    val groupsAdded: Int,
    val warnings: List<String>,
)

enum class ImportMode {
    /** Add shortcuts that are new. Leave ones you already have alone. */
    MERGE_KEEP,
    /** Add new shortcuts and overwrite ones with the same keyword or id. */
    MERGE_REPLACE,
    /** Drop what is on the phone and keep only the file. */
    REPLACE_ALL,
}

object BeefTextFormat {
    const val FILE_FORMAT_VERSION = 10
    private val pretty = Json { prettyPrint = true }
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")

    fun export(library: Library): String {
        val root = buildJsonObject {
            put("fileFormatVersion", FILE_FORMAT_VERSION)
            put("groups", buildJsonArray {
                library.groups.forEach { group ->
                    add(buildJsonObject {
                        put("uuid", brace(group.id))
                        put("name", group.name)
                        put("description", group.description)
                        put("creationDateTime", formatStamp(group.createdAt))
                        put("modificationDateTime", formatStamp(group.modifiedAt))
                        put("enabled", group.enabled)
                    })
                }
            })
            put("combos", buildJsonArray {
                library.snippets.forEach { snippet ->
                    add(buildJsonObject {
                        put("uuid", brace(snippet.id))
                        put("name", snippet.name)
                        put("keyword", snippet.keyword)
                        put("snippet", snippet.body)
                        put("description", snippet.description)
                        put("matchingMode", snippet.matchingMode.ordinal)
                        put("caseSensitivity", snippet.caseSensitivity.ordinal)
                        put("creationDateTime", formatStamp(snippet.createdAt))
                        put("modificationDateTime", formatStamp(snippet.modifiedAt))
                        put("enabled", snippet.enabled)
                        snippet.groupId?.let { put("group", brace(it)) }
                    })
                }
            })
        }
        return pretty.encodeToString(JsonElement.serializer(), root)
    }

    fun parse(text: String, now: Long = System.currentTimeMillis()): ParsedImport {
        val cleaned = text.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) throw ImportException("That file is empty.")
        if (cleaned.length > 5_000_000) throw ImportException("That file is too large to import.")
        if (cleaned.startsWith("{") || cleaned.startsWith("[")) {
            return parseJson(cleaned, now)
        }
        return parseCsv(cleaned, now)
    }

    /** Read the app's own snapshot, where zero saved shortcuts is a valid state. */
    fun readSavedLibrary(text: String, now: Long = System.currentTimeMillis()): Library {
        val parsed = parseJson(text, now, allowEmpty = true)
        return Library(parsed.groups, parsed.snippets)
    }

    fun merge(current: Library, parsed: ParsedImport, mode: ImportMode): Pair<Library, ImportReport> {
        if (mode == ImportMode.REPLACE_ALL) {
            return Library(parsed.groups, parsed.snippets) to ImportReport(
                added = parsed.snippets.size,
                updated = 0,
                skipped = 0,
                groupsAdded = parsed.groups.size,
                warnings = parsed.warnings,
            )
        }
        val groups = current.groups.toMutableList()
        val snippets = current.snippets.toMutableList()
        val groupMap = mutableMapOf<String, String>()
        var groupsAdded = 0
        parsed.groups.forEach { incoming ->
            val existing = groups.find { it.id == incoming.id }
                ?: groups.find { it.name.equals(incoming.name, ignoreCase = true) }
            if (existing == null) {
                groups += incoming
                groupMap[incoming.id] = incoming.id
                groupsAdded++
            } else {
                groupMap[incoming.id] = existing.id
                if (mode == ImportMode.MERGE_REPLACE) {
                    val index = groups.indexOfFirst { it.id == existing.id }
                    groups[index] = incoming.copy(id = existing.id)
                }
            }
        }
        var added = 0
        var updated = 0
        var skipped = 0
        val warnings = parsed.warnings.toMutableList()
        parsed.snippets.forEach { incoming ->
            val remapped = incoming.copy(groupId = incoming.groupId?.let { groupMap[it] ?: it })
            val existing = snippets.find { it.id == remapped.id }
                ?: snippets.find { keywordsClash(remapped.keyword, remapped.caseSensitivity, it) }
            if (existing == null) {
                snippets += remapped
                added++
            } else if (mode == ImportMode.MERGE_KEEP) {
                skipped++
            } else {
                val index = snippets.indexOfFirst { it.id == existing.id }
                snippets[index] = remapped.copy(id = existing.id)
                updated++
            }
        }
        return Library(groups, snippets) to ImportReport(added, updated, skipped, groupsAdded, warnings)
    }

    private fun parseJson(text: String, now: Long, allowEmpty: Boolean = false): ParsedImport {
        val element = try {
            Json.parseToJsonElement(text)
        } catch (_: Exception) {
            throw ImportException("That file isn't valid JSON. Export from BeefText as JSON, or pick the combo list file.")
        }
        val warnings = mutableListOf<String>()
        val rootObject = when (element) {
            is JsonObject -> element
            is JsonArray -> buildJsonObject { put("combos", element) }
            else -> throw ImportException("That file isn't a BeefText export.")
        }
        if (rootObject["combos"] == null && rootObject["comboText"] == null && rootObject["keyword"] == null &&
            rootObject["substitutionText"] == null && rootObject["snippet"] == null
        ) {
            throw ImportException("No shortcuts were found in that file.")
        }
        val single = rootObject["combos"] == null &&
            (rootObject["keyword"] != null || rootObject["comboText"] != null || rootObject["snippet"] != null)
        val comboElements: List<JsonElement> = when {
            single -> listOf(rootObject)
            else -> {
                val value = rootObject["combos"] ?: throw ImportException("No shortcuts were found in that file.")
                if (value !is JsonArray) throw ImportException("The shortcut list in that file isn't readable.")
                value
            }
        }
        val version = rootObject["fileFormatVersion"]?.asIntOrNull()
            ?: inferVersion(comboElements)
        if (version != null && version > FILE_FORMAT_VERSION) {
            warnings += "This file was written by a newer BeefText. Anything SnipDroid doesn't know was skipped."
        }
        val groups = mutableListOf<Group>()
        val groupValue = rootObject["groups"]
        if (groupValue != null && groupValue !is JsonArray) {
            throw ImportException("The group list in that file isn't readable.")
        }
        (groupValue as? JsonArray)?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val name = obj.str("name")?.trim().orEmpty()
            if (name.isEmpty()) {
                warnings += "A group without a name was skipped."
                return@forEach
            }
            val id = normalizeId(obj.str("uuid")) ?: UUID.randomUUID().toString()
            if (groups.any { it.id == id }) return@forEach
            groups += Group(
                id = id,
                name = name,
                description = obj.str("description").orEmpty(),
                enabled = obj.bool("enabled", true),
                createdAt = parseStamp(obj.str("creationDateTime"), now),
                modifiedAt = parseStamp(obj.str("modificationDateTime"), now),
            )
        }
        val knownGroups = groups.map { it.id }.toSet()
        val snippets = mutableListOf<Snippet>()
        var htmlConverted = false
        var missingGroup = 0
        comboElements.forEach { el ->
            val obj = el as? JsonObject
            if (obj == null) {
                warnings += "One entry wasn't a shortcut and was skipped."
                return@forEach
            }
            val useKeyword = version == null || version >= 2
            val keyword = (if (useKeyword) obj.str("keyword") ?: obj.str("comboText") else obj.str("comboText") ?: obj.str("keyword"))
                ?.trim().orEmpty()
            var body = (if (useKeyword) obj.str("snippet") ?: obj.str("substitutionText") else obj.str("substitutionText") ?: obj.str("snippet"))
                .orEmpty()
            if (body.isEmpty()) {
                warnings += "A shortcut${if (keyword.isEmpty()) "" else " for \"$keyword\""} had no snippet and was skipped."
                return@forEach
            }
            if (obj.bool("useHtml", false)) {
                body = htmlToPlain(body)
                htmlConverted = true
            }
            if (keyword.any { it.isWhitespace() }) {
                warnings += "\"$keyword\" contains a space, so it will not expand while you type."
            }
            val matching = readMatching(obj, version)
            val caseMode = if (version != null && version >= 10) {
                readCase(obj.int("caseSensitivity", 0))
            } else {
                CaseSensitivity.DEFAULT
            }
            val groupRaw = obj.str("group")?.let(::normalizeId)
            val groupId = when {
                groupRaw == null -> null
                groupRaw in knownGroups -> groupRaw
                else -> {
                    missingGroup++
                    null
                }
            }
            var snippet = Snippet(
                id = normalizeId(obj.str("uuid")) ?: UUID.randomUUID().toString(),
                name = obj.str("name")?.trim().orEmpty(),
                keyword = keyword,
                body = body,
                description = if (version != null && version >= 10) obj.str("description").orEmpty() else "",
                groupId = groupId,
                enabled = obj.bool("enabled", true),
                matchingMode = matching,
                caseSensitivity = caseMode,
                createdAt = parseStamp(
                    obj.str("creationDateTime") ?: obj.str("created"),
                    now,
                ),
                modifiedAt = parseStamp(
                    obj.str("modificationDateTime") ?: obj.str("lastModified"),
                    now,
                ),
            )
            val clash = snippets.indexOfFirst { it.id == snippet.id || keywordsClash(snippet.keyword, snippet.caseSensitivity, it) }
            if (clash >= 0) {
                warnings += "\"${snippet.keyword.ifBlank { snippet.displayName() }}\" appeared more than once. The last copy was kept."
                if (snippets[clash].id == snippet.id) {
                    snippets[clash] = snippet
                } else {
                    snippet = snippet.copy(id = snippets[clash].id)
                    snippets[clash] = snippet
                }
            } else {
                snippets += snippet
            }
        }
        if (htmlConverted) {
            warnings += "Rich text shortcuts were converted to plain text."
        }
        if (missingGroup > 0) {
            warnings += "$missingGroup shortcuts pointed at a missing group and were left ungrouped."
        }
        if (snippets.isEmpty() && !(allowEmpty && comboElements.isEmpty())) {
            throw ImportException("No usable shortcuts were found. BeefText exports need a snippet for each shortcut.")
        }
        return ParsedImport(version, groups, snippets, warnings)
    }

    private fun parseCsv(text: String, now: Long): ParsedImport {
        val rows = parseCsvRows(text).filter { it.any { cell -> cell.isNotBlank() } }
        if (rows.isEmpty()) throw ImportException("That file has no shortcuts.")
        val width = rows.maxOf { it.size }
        val warnings = mutableListOf<String>()
        val snippets = mutableListOf<Snippet>()
        val groups = mutableListOf<Group>()
        val groupIds = mutableMapOf<String, String>()
        rows.forEach { row ->
            if (row.isEmpty()) return@forEach
            val joined = row.joinToString(" ").lowercase()
            if (joined.contains("keyword") && joined.contains("snippet") && snippets.isEmpty() && row.size >= 3) {
                return@forEach
            }
            val (groupName, name, keyword, body) = when {
                width >= 4 && row.size >= 4 -> CsvCombo(row[0], row[1], row[2], row[3])
                row.size >= 3 -> CsvCombo(null, row[2], row[0], row[1])
                row.size == 2 -> CsvCombo(null, "", row[0], row[1])
                else -> {
                    warnings += "A row didn't have a keyword and a snippet, so it was skipped."
                    return@forEach
                }
            }
            if (body.isBlank()) {
                warnings += "A row for \"${keyword.trim()}\" had no snippet and was skipped."
                return@forEach
            }
            val groupId = groupName?.trim()?.takeIf { it.isNotEmpty() }?.let { label ->
                groupIds.getOrPut(label.lowercase()) {
                    val id = UUID.randomUUID().toString()
                    groups += Group(id = id, name = label, createdAt = now, modifiedAt = now)
                    id
                }
            }
            val snippet = Snippet(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                keyword = keyword.trim(),
                body = body,
                groupId = groupId,
                createdAt = now,
                modifiedAt = now,
            )
            val clash = snippets.indexOfFirst { keywordsClash(snippet.keyword, snippet.caseSensitivity, it) }
            if (clash >= 0) {
                snippets[clash] = snippet.copy(id = snippets[clash].id)
                warnings += "\"${snippet.keyword}\" appeared more than once. The last copy was kept."
            } else {
                snippets += snippet
            }
        }
        if (snippets.isEmpty()) throw ImportException("No usable shortcuts were found in that CSV file.")
        return ParsedImport(null, groups, snippets, warnings)
    }

    private fun inferVersion(combos: List<JsonElement>): Int? {
        val objects = combos.mapNotNull { it as? JsonObject }
        if (objects.isEmpty()) return null
        return when {
            objects.any { it.containsKey("caseSensitivity") || it.containsKey("description") } -> 10
            objects.any { it.containsKey("matchingMode") } -> 9
            objects.any { it.containsKey("creationDateTime") || it.containsKey("modificationDateTime") } -> 3
            objects.any { it.containsKey("keyword") || it.containsKey("snippet") } -> 2
            objects.any { it.containsKey("comboText") || it.containsKey("substitutionText") } -> 1
            else -> null
        }
    }

    private fun readMatching(obj: JsonObject, version: Int?): MatchingMode {
        if (version != null && version >= 9) {
            return when (obj.int("matchingMode", MatchingMode.STRICT.ordinal)) {
                MatchingMode.LOOSE.ordinal -> MatchingMode.LOOSE
                MatchingMode.DEFAULT.ordinal -> MatchingMode.DEFAULT
                else -> MatchingMode.STRICT
            }
        }
        if (obj.containsKey("useLooseMatch")) {
            return if (obj.bool("useLooseMatch", false)) MatchingMode.LOOSE else MatchingMode.DEFAULT
        }
        return MatchingMode.DEFAULT
    }

    private fun readCase(value: Int): CaseSensitivity = when (value) {
        CaseSensitivity.SENSITIVE.ordinal -> CaseSensitivity.SENSITIVE
        CaseSensitivity.INSENSITIVE.ordinal -> CaseSensitivity.INSENSITIVE
        else -> CaseSensitivity.DEFAULT
    }

    private fun htmlToPlain(html: String): String {
        val withBreaks = html
            .replace(Regex("(?i)<\\s*br\\s*/?\\s*>"), "\n")
            .replace(Regex("(?i)</\\s*p\\s*>"), "\n")
            .replace(Regex("(?i)</\\s*div\\s*>"), "\n")
            .replace(Regex("(?i)</\\s*li\\s*>"), "\n")
            .replace(Regex("<[^>]+>"), "")
        return decodeEntities(withBreaks).trimEnd()
    }

    private fun decodeEntities(input: String): String {
        return Regex("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z]+);").replace(input) { match ->
            val body = match.groupValues[1]
            when {
                body.equals("amp", true) -> "&"
                body.equals("lt", true) -> "<"
                body.equals("gt", true) -> ">"
                body.equals("quot", true) -> "\""
                body.equals("apos", true) -> "'"
                body.equals("nbsp", true) -> " "
                body.startsWith("#x", true) -> body.drop(2).toIntOrNull(16)?.toChar()?.toString() ?: match.value
                body.startsWith("#") -> body.drop(1).toIntOrNull()?.toChar()?.toString() ?: match.value
                else -> match.value
            }
        }
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() {
            row += cell.toString()
            cell.clear()
        }
        fun endRow() {
            endCell()
            rows += row.toList()
            row.clear()
        }
        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        quoted = false
                    }
                } else {
                    cell.append(c)
                }
            } else {
                when (c) {
                    '"' -> quoted = true
                    ',' -> endCell()
                    '\n' -> endRow()
                    '\r' -> if (i + 1 < text.length && text[i + 1] == '\n') i++ else endRow()
                    else -> cell.append(c)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    internal fun normalizeId(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var value = raw.trim()
        if (value.startsWith("urn:uuid:", true)) value = value.substring(9)
        if (value.startsWith("{") && value.endsWith("}")) value = value.substring(1, value.length - 1)
        return value.lowercase()
    }

    private fun brace(id: String): String = if (id.startsWith("{")) id else "{$id}"

    internal fun formatStamp(epoch: Long): String {
        val date = Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).toLocalDateTime()
        return stamp.format(date)
    }

    internal fun parseStamp(raw: String?, fallback: Long): Long {
        if (raw.isNullOrBlank()) return fallback
        val value = raw.trim()
        try {
            return Instant.parse(value).toEpochMilli()
        } catch (_: Exception) {
        }
        try {
            return OffsetDateTime.parse(value).toInstant().toEpochMilli()
        } catch (_: Exception) {
        }
        try {
            return LocalDateTime.parse(value).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Exception) {
        }
        return fallback
    }

    private fun JsonObject.str(key: String): String? = this[key]?.asStringOrNull()

    private fun JsonObject.bool(key: String, default: Boolean): Boolean = this[key]?.asBooleanOrNull() ?: default

    private fun JsonObject.int(key: String, default: Int): Int = this[key]?.asIntOrNull() ?: default

    private fun JsonElement.asStringOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun JsonElement.asBooleanOrNull(): Boolean? {
        val primitive = this as? JsonPrimitive ?: return null
        return primitive.booleanOrNull ?: primitive.contentOrNull?.toBooleanStrictOrNull()
    }

    private fun JsonElement.asIntOrNull(): Int? {
        val primitive = this as? JsonPrimitive ?: return null
        return primitive.intOrNull ?: primitive.contentOrNull?.toDoubleOrNull()?.toInt()
    }
}

private data class CsvCombo(
    val group: String?,
    val name: String,
    val keyword: String,
    val body: String,
)
