package app.quicksnippet.core

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

data class EvalContext(
    val now: ZonedDateTime,
    val clipboard: String,
    val locale: Locale,
    val library: Library,
    /** When null, #{input:} is collected. When set, those answers are inserted in order. */
    val inputs: List<String>? = null,
)

data class Evaluated(
    val text: String,
    val cursor: Int,
    val prompts: List<String>,
)

object Variables {
    fun evaluate(template: String, context: EvalContext): Evaluated {
        val buffer = Buffer()
        val prompts = mutableListOf<String>()
        val counter = intArrayOf(0)
        write(template, buffer, context, prompts, counter, depth = 0, stack = emptySet())
        val cursor = (buffer.marker ?: buffer.text.length).coerceIn(0, buffer.text.length)
        return Evaluated(
            text = buffer.text,
            cursor = cursor,
            prompts = if (context.inputs == null) prompts else emptyList(),
        )
    }

    private fun write(
        template: String,
        buffer: Buffer,
        context: EvalContext,
        prompts: MutableList<String>,
        inputCount: IntArray,
        depth: Int,
        stack: Set<String>,
    ) {
        var index = 0
        while (index < template.length) {
            val variable = nextVariable(template, index)
            if (variable == null) {
                buffer.insert(template.substring(index))
                return
            }
            if (variable.start > index) buffer.insert(template.substring(index, variable.start))
            apply(variable, buffer, context, prompts, inputCount, depth, stack)
            index = variable.end
        }
    }

    private fun apply(
        variable: Var,
        buffer: Buffer,
        context: EvalContext,
        prompts: MutableList<String>,
        inputCount: IntArray,
        depth: Int,
        stack: Set<String>,
    ) {
        val name = variable.name
        val param = variable.param
        if (name.isEmpty() || name.any { it.isWhitespace() }) {
            buffer.insert(variable.raw)
            return
        }
        when (name) {
            "cursor" -> buffer.marker = buffer.caret
            "clipboard" -> if (context.clipboard.isNotEmpty()) buffer.insert(context.clipboard)
            "date", "time", "dateTime" -> buffer.insert(formatDate(name, param, context))
            "combo", "lower", "upper" -> insertCombo(name, param, variable.raw, buffer, context, prompts, inputCount, depth, stack)
            "input" -> {
                val prompt = param?.takeIf { it.isNotBlank() } ?: "Text"
                val answers = context.inputs
                if (answers != null) {
                    buffer.insert(answers.getOrElse(inputCount[0]) { "" })
                } else {
                    prompts += prompt
                    buffer.insert("\uE000")
                }
                inputCount[0]++
            }
            "envVar" -> {
                val value = param?.let { System.getenv(it) }
                if (value != null) buffer.insert(value) else buffer.insert(variable.raw)
            }
            "key" -> performKey(buffer, param, variable.raw)
            "delay" -> Unit
            "shortcut", "powershell" -> buffer.insert(variable.raw)
            else -> buffer.insert(variable.raw)
        }
    }

    private fun insertCombo(
        name: String,
        param: String?,
        raw: String,
        buffer: Buffer,
        context: EvalContext,
        prompts: MutableList<String>,
        inputCount: IntArray,
        depth: Int,
        stack: Set<String>,
    ) {
        val keyword = param?.trim().orEmpty()
        if (keyword.isEmpty() || keyword in stack || depth >= 8) {
            buffer.insert(raw)
            return
        }
        val target = findSnippet(context.library, keyword)
        if (target == null || !context.library.isUsable(target)) {
            buffer.insert(raw)
            return
        }
        val nested = Buffer()
        write(target.body, nested, context, prompts, inputCount, depth + 1, stack + keyword)
        val original = nested.text
        val piece = when (name) {
            "lower" -> original.lowercase(context.locale)
            "upper" -> original.uppercase(context.locale)
            else -> original
        }
        val at = buffer.caret
        buffer.insert(piece)
        val marker = nested.marker ?: return
        val mapped = if (piece.length == original.length) marker else piece.length
        buffer.marker = (at + mapped).coerceIn(at, at + piece.length)
    }

    private fun findSnippet(library: Library, keyword: String): Snippet? {
        library.snippets.find { it.keyword == keyword }?.let { return it }
        return library.snippets.find { it.keyword.equals(keyword, ignoreCase = true) }
    }

    private fun formatDate(name: String, param: String?, context: EvalContext): String {
        if (param == null) return defaultDate(name, context.now, context.locale)
        if (param.startsWith("+") || param.startsWith("-")) {
            val colon = param.indexOf(':')
            val shift = if (colon < 0) param else param.substring(0, colon)
            val pattern = if (colon < 0) "" else param.substring(colon + 1)
            if (isShift(shift)) {
                val shifted = applyShift(context.now, shift)
                return if (pattern.isEmpty()) defaultDate(name, shifted, context.locale) else formatQt(pattern, shifted, context.locale)
            }
        }
        return formatQt(param, context.now, context.locale)
    }

    private fun defaultDate(name: String, time: ZonedDateTime, locale: Locale): String {
        val formatter = when (name) {
            "date" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            "time" -> DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            else -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        }
        return formatter.withLocale(locale).format(time)
    }

    private fun isShift(value: String): Boolean {
        if (value.isEmpty()) return false
        var index = 0
        var parts = 0
        while (index < value.length) {
            val sign = value[index]
            if (sign != '+' && sign != '-') return false
            index++
            val start = index
            while (index < value.length && value[index].isDigit()) index++
            if (index == start || index >= value.length) return false
            if (value[index] !in "yMwdhmsz") return false
            index++
            parts++
        }
        return parts > 0
    }

    private fun applyShift(time: ZonedDateTime, shift: String): ZonedDateTime {
        var result = time
        var index = 0
        while (index < shift.length) {
            val sign = if (shift[index] == '-') -1L else 1L
            index++
            val start = index
            while (index < shift.length && shift[index].isDigit()) index++
            val amount = shift.substring(start, index).toLong() * sign
            val unit = shift[index]
            index++
            result = when (unit) {
                'y' -> result.plusYears(amount)
                'M' -> result.plusMonths(amount)
                'w' -> result.plusWeeks(amount)
                'd' -> result.plusDays(amount)
                'h' -> result.plusHours(amount)
                'm' -> result.plusMinutes(amount)
                's' -> result.plusSeconds(amount)
                'z' -> result.plusNanos(amount * 1_000_000)
                else -> result
            }
        }
        return result
    }

    internal fun formatQt(pattern: String, time: ZonedDateTime, locale: Locale): String {
        val twelveHour = usesAmPm(pattern)
        val out = StringBuilder()
        var index = 0
        while (index < pattern.length) {
            val c = pattern[index]
            if (c == '\'') {
                if (index + 1 < pattern.length && pattern[index + 1] == '\'') {
                    out.append('\'')
                    index += 2
                    continue
                }
                val end = pattern.indexOf('\'', index + 1)
                if (end < 0) {
                    out.append(pattern.substring(index + 1))
                    break
                }
                out.append(pattern.substring(index + 1, end))
                index = end + 1
                continue
            }
            if (c == 'A' && index + 1 < pattern.length && pattern[index + 1] == 'P') {
                out.append(ampm(time, locale, upper = true))
                index += 2
                continue
            }
            if (c == 'a' && index + 1 < pattern.length && pattern[index + 1] == 'p') {
                out.append(ampm(time, locale, upper = false))
                index += 2
                continue
            }
            if (c == 'A' || c == 'a') {
                out.append(ampm(time, locale, upper = c == 'A'))
                index++
                continue
            }
            var end = index
            while (end < pattern.length && pattern[end] == c) end++
            out.append(token(c, end - index, time, locale, twelveHour))
            index = end
        }
        return out.toString()
    }

    private fun usesAmPm(pattern: String): Boolean {
        var index = 0
        while (index < pattern.length) {
            val c = pattern[index]
            if (c == '\'') {
                if (index + 1 < pattern.length && pattern[index + 1] == '\'') {
                    index += 2
                    continue
                }
                val end = pattern.indexOf('\'', index + 1)
                if (end < 0) return false
                index = end + 1
                continue
            }
            if (c == 'a' || c == 'A') return true
            index++
        }
        return false
    }

    private fun token(c: Char, run: Int, time: ZonedDateTime, locale: Locale, twelveHour: Boolean): String {
        return when (c) {
            'y' -> if (run == 2) (time.year % 100).toString().padStart(2, '0') else time.year.toString()
            'M' -> when (run) {
                1 -> time.monthValue.toString()
                2 -> time.monthValue.toString().padStart(2, '0')
                3 -> time.month.getDisplayName(TextStyle.SHORT, locale)
                else -> time.month.getDisplayName(TextStyle.FULL, locale)
            }
            'd' -> when (run) {
                1 -> time.dayOfMonth.toString()
                2 -> time.dayOfMonth.toString().padStart(2, '0')
                3 -> time.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                else -> time.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            }
            'h' -> {
                val hour = if (twelveHour) {
                    val wrapped = time.hour % 12
                    if (wrapped == 0) 12 else wrapped
                } else {
                    time.hour
                }
                if (run == 1) hour.toString() else hour.toString().padStart(2, '0')
            }
            'H' -> if (run == 1) time.hour.toString() else time.hour.toString().padStart(2, '0')
            'm' -> if (run == 1) time.minute.toString() else time.minute.toString().padStart(2, '0')
            's' -> if (run == 1) time.second.toString() else time.second.toString().padStart(2, '0')
            'z' -> {
                val millis = time.nano / 1_000_000
                if (run >= 3) millis.toString().padStart(3, '0') else millis.toString()
            }
            'w' -> {
                val week = time.get(WeekFields.of(locale).weekOfWeekBasedYear())
                if (run >= 2) week.toString().padStart(2, '0') else week.toString()
            }
            else -> c.toString().repeat(run)
        }
    }

    private fun ampm(time: ZonedDateTime, locale: Locale, upper: Boolean): String {
        val text = DateTimeFormatter.ofPattern("a", locale).format(time)
        return if (upper) text.uppercase(locale) else text.lowercase(locale)
    }

    private fun performKey(buffer: Buffer, param: String?, raw: String) {
        if (param.isNullOrBlank()) {
            buffer.insert(raw)
            return
        }
        val pieces = param.split(':')
        val key = pieces[0]
        val times = pieces.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 100) ?: 1
        repeat(times) {
            when (key) {
                "space" -> buffer.insert(" ")
                "tab" -> buffer.insert("\t")
                "enter" -> buffer.insert("\n")
                "left" -> buffer.left()
                "right" -> buffer.right()
                "up" -> buffer.up()
                "down" -> buffer.down()
                "home" -> buffer.home()
                "end" -> buffer.endLine()
                "delete" -> buffer.deleteForward()
                "insert", "pageUp", "pageDown", "escape", "printScreen", "pause", "numLock",
                "volumeMute", "volumeUp", "volumeDown", "mediaNextTrack", "mediaPreviousTrack",
                "mediaStop", "mediaPlayPause", "mediaSelect", "windows", "control", "alt", "shift",
                -> Unit
                else -> if (key.matches(Regex("f([1-9]|1[0-9]|2[0-4])"))) Unit else {
                    buffer.insert(raw)
                    return
                }
            }
        }
    }

    private data class Var(val start: Int, val end: Int, val body: String, val raw: String) {
        val name: String = body.substringBefore(':')
        val param: String? = if (':' in body) body.substringAfter(':') else null
    }

    private fun nextVariable(text: String, from: Int): Var? {
        val start = text.indexOf("#{", from)
        if (start < 0) return null
        val body = StringBuilder()
        var index = start + 2
        while (index < text.length) {
            val c = text[index]
            if (c == '\\' && index + 1 < text.length) {
                body.append(text[index + 1])
                index += 2
                continue
            }
            if (c == '}') return Var(start, index + 1, body.toString(), text.substring(start, index + 1))
            body.append(c)
            index++
        }
        return null
    }

    private class Buffer {
        private val value = StringBuilder()
        var caret: Int = 0
        var marker: Int? = null

        val text: String get() = value.toString()

        fun insert(text: String) {
            if (text.isEmpty()) return
            value.insert(caret, text)
            if (marker != null && marker!! > caret) marker = marker!! + text.length
            caret += text.length
        }

        fun left() {
            caret = (caret - 1).coerceAtLeast(0)
        }

        fun right() {
            caret = (caret + 1).coerceAtMost(value.length)
        }

        fun home() {
            caret = lineStart(caret)
        }

        fun endLine() {
            caret = lineEnd(caret)
        }

        fun up() {
            val start = lineStart(caret)
            val column = caret - start
            if (start == 0) return
            val previousEnd = start - 1
            val previousStart = lineStart(previousEnd)
            caret = (previousStart + column).coerceAtMost(previousEnd)
        }

        fun down() {
            val start = lineStart(caret)
            val column = caret - start
            val end = lineEnd(caret)
            if (end >= value.length) return
            val nextStart = end + 1
            val nextEnd = lineEnd(nextStart)
            caret = (nextStart + column).coerceAtMost(nextEnd)
        }

        fun deleteForward() {
            if (caret >= value.length) return
            value.deleteCharAt(caret)
            if (marker != null && marker!! > caret) marker = marker!! - 1
        }

        private fun lineStart(position: Int): Int {
            val newline = value.lastIndexOf("\n", (position - 1).coerceAtLeast(0))
            return if (newline < 0 || position == 0) 0 else newline + 1
        }

        private fun lineEnd(position: Int): Int {
            val newline = value.indexOf("\n", position)
            return if (newline < 0) value.length else newline
        }
    }
}
