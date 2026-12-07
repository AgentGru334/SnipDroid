package app.quicksnippet.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import java.util.TimeZone

class BeefTextFormatTest {
    @Test
    fun readsVersionTenWithGroupsAndBracedUuids() {
        val parsed = BeefTextFormat.parse(
            """
            {
              "fileFormatVersion": 10,
              "groups": [{
                "uuid": "{aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa}",
                "name": "Discord",
                "description": "Links",
                "creationDateTime": "2020-05-06T07:08:09.120",
                "modificationDateTime": "2020-05-06T07:08:09.120",
                "enabled": true
              }],
              "combos": [{
                "uuid": "{bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb}",
                "name": "Geniebot channel",
                "keyword": ";gb",
                "snippet": "https://discord.com/channels/example",
                "description": "Pinned",
                "matchingMode": 1,
                "caseSensitivity": 1,
                "creationDateTime": "2020-05-06T07:08:09.120",
                "modificationDateTime": "2020-05-06T07:08:09.120",
                "enabled": true,
                "group": "{AAAAAAAA-AAAA-4AAA-8AAA-AAAAAAAAAAAA}"
              }]
            }
            """.trimIndent(),
        )
        assertEquals(10, parsed.version)
        assertEquals("Discord", parsed.groups.single().name)
        val snippet = parsed.snippets.single()
        assertEquals(";gb", snippet.keyword)
        assertEquals("Geniebot channel", snippet.name)
        assertEquals("Pinned", snippet.description)
        assertEquals(MatchingMode.STRICT, snippet.matchingMode)
        assertEquals(CaseSensitivity.SENSITIVE, snippet.caseSensitivity)
        assertEquals(parsed.groups.single().id, snippet.groupId)
    }

    @Test
    fun readsLegacyComboTextAndLooseMatch() {
        val legacy = BeefTextFormat.parse(
            """
            {"fileFormatVersion":1,"combos":[{
              "uuid":"{11111111-1111-4111-8111-111111111111}",
              "name":"Old",
              "comboText":";old",
              "substitutionText":"Legacy",
              "created":"2020-01-02T03:04:05.000",
              "lastModified":"2020-01-02T03:04:05.000",
              "enabled":true
            }]}
            """.trimIndent(),
        )
        assertEquals(";old", legacy.snippets.single().keyword)
        assertEquals("Legacy", legacy.snippets.single().body)

        val loose = BeefTextFormat.parse(
            """
            {"fileFormatVersion":8,"groups":[],"combos":[{
              "uuid":"22222222-2222-4222-8222-222222222222",
              "keyword":"brb",
              "snippet":"Be right back",
              "useLooseMatch":true,
              "useHtml":true,
              "creationDateTime":"2020-01-02T03:04:05",
              "modificationDateTime":"2020-01-02T03:04:05",
              "enabled":false
            }]}
            """.trimIndent(),
        )
        assertEquals(MatchingMode.LOOSE, loose.snippets.single().matchingMode)
        assertEquals("Hi\nthere & you", BeefTextFormat.parse(
            """
            {"fileFormatVersion":8,"groups":[],"combos":[{
              "keyword":"html",
              "snippet":"<b>Hi</b><br>there &amp; you",
              "useHtml":true,
              "creationDateTime":"2020-01-02T03:04:05",
              "modificationDateTime":"2020-01-02T03:04:05"
            }]}
            """.trimIndent(),
        ).snippets.single().body)
        assertEquals(false, loose.snippets.single().enabled)
    }

    @Test
    fun mergeKeepAndReplace() {
        val existing = Library(
            snippets = listOf(snippet(";brb", "Mine", id = "local")),
        )
        val incoming = BeefTextFormat.parse(
            """
            {"fileFormatVersion":10,"groups":[{"uuid":"{cccccccc-cccc-4ccc-8ccc-cccccccccccc}","name":"Imported","description":"","creationDateTime":"2020-01-02T03:04:05.000","modificationDateTime":"2020-01-02T03:04:05.000","enabled":true}],
             "combos":[
               {"uuid":"{dddddddd-dddd-4ddd-8ddd-dddddddddddd}","name":"","keyword":";brb","snippet":"Theirs","description":"","matchingMode":1,"caseSensitivity":1,"creationDateTime":"2020-01-02T03:04:05.000","modificationDateTime":"2020-01-02T03:04:05.000","enabled":true,"group":"{cccccccc-cccc-4ccc-8ccc-cccccccccccc}"},
               {"uuid":"{eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee}","name":"New","keyword":";omw","snippet":"On my way","description":"","matchingMode":1,"caseSensitivity":1,"creationDateTime":"2020-01-02T03:04:05.000","modificationDateTime":"2020-01-02T03:04:05.000","enabled":true}
             ]}
            """.trimIndent(),
        )
        val (kept, keepReport) = BeefTextFormat.merge(existing, incoming, ImportMode.MERGE_KEEP)
        assertEquals(1, keepReport.added)
        assertEquals(1, keepReport.skipped)
        assertEquals("Mine", kept.snippets.first { it.keyword == ";brb" }.body)
        assertTrue(kept.snippets.any { it.keyword == ";omw" })

        val (replaced, replaceReport) = BeefTextFormat.merge(existing, incoming, ImportMode.MERGE_REPLACE)
        assertEquals(1, replaceReport.updated)
        assertEquals("Theirs", replaced.snippets.first { it.keyword == ";brb" }.body)
        assertEquals("local", replaced.snippets.first { it.keyword == ";brb" }.id)
    }

    @Test
    fun savedLibraryRoundTripsAfterDeletingEveryShortcut() {
        val group = Group("group-1", "Keep me", createdAt = 1_588_000_000_000, modifiedAt = 1_588_000_000_000)
        for (library in listOf(Library(), Library(groups = listOf(group)))) {
            val snapshot = BeefTextFormat.export(library)
            assertEquals(library, BeefTextFormat.readSavedLibrary(snapshot))
            assertThrows(ImportException::class.java) { BeefTextFormat.parse(snapshot) }
        }
    }

    @Test
    fun invalidSavedShortcutsAreNotMistakenForAnEmptyLibrary() {
        assertThrows(ImportException::class.java) {
            BeefTextFormat.readSavedLibrary("""{"groups":[],"combos":[{"keyword":";bad"}]}""")
        }
    }

    @Test
    fun roundTripAndCsv() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val original = Library(
            groups = listOf(Group("group-1", "My Shortcuts", createdAt = 1_588_000_000_000, modifiedAt = 1_588_000_000_000)),
            snippets = listOf(
                snippet(";sig", "Talk soon", groupId = "group-1", id = "snip-1").copy(
                    createdAt = 1_588_000_000_000,
                    modifiedAt = 1_588_000_000_000,
                    description = "Sign off",
                ),
            ),
        )
        val parsed = BeefTextFormat.parse(BeefTextFormat.export(original))
        assertEquals(";sig", parsed.snippets.single().keyword)
        assertEquals("Talk soon", parsed.snippets.single().body)
        assertEquals("My Shortcuts", parsed.groups.single().name)
        assertEquals(parsed.groups.single().id, parsed.snippets.single().groupId)
        assertEquals("Sign off", parsed.snippets.single().description)

        val csv = BeefTextFormat.parse(";brb,\"Line one\nline two\",Away\n;omw,On my way,")
        assertEquals(2, csv.snippets.size)
        assertEquals("Line one\nline two", csv.snippets.first().body)
        assertEquals("Away", csv.snippets.first().name)
    }
}

class VariableTest {
    private val moment: ZonedDateTime = ZonedDateTime.of(2018, 1, 29, 20, 35, 12, 120_000_000, ZoneOffset.UTC)
    private val library = Library(
        snippets = listOf(
            snippet("xxfn", "John Fitzgerald"),
            snippet("xxln", "Kennedy"),
        ),
    )

    @Test
    fun formatsDatesLikeBeefText() {
        val text = Variables.evaluate(
            "#{dateTime:yyyy-MM-dd, HH:mm:ss.zzz} / #{dateTime:+1d-1y+2h:yyyy-MM-dd HH:mm:ss}",
            context(),
        ).text
        assertEquals("2018-01-29, 20:35:12.120 / 2017-01-30 22:35:12", text)
    }

    @Test
    fun expandsCombosClipboardCursorAndKeys() {
        val nested = Variables.evaluate("#{combo:xxfn} #{upper:xxln}", context())
        assertEquals("John Fitzgerald KENNEDY", nested.text)

        val cursor = Variables.evaluate("Hello #{cursor}world", context())
        assertEquals("Hello world", cursor.text)
        assertEquals(6, cursor.cursor)

        val keys = Variables.evaluate("1#{key:tab}2#{key:left}X", context())
        assertEquals("1\tX2", keys.text)

        assertEquals("Hello !", Variables.evaluate("Hello #{clipboard}!", context(clipboard = "")).text)
        assertEquals("Hello board!", Variables.evaluate("Hello #{clipboard}!", context(clipboard = "board")).text)
        assertEquals("#{nope}", Variables.evaluate("#{nope}", context()).text)
    }

    @Test
    fun collectsInputPromptsInOrder() {
        val pending = Variables.evaluate("Hi #{input:First name} #{input:City}", context())
        assertEquals(listOf("First name", "City"), pending.prompts)
        val filled = Variables.evaluate("Hi #{input:First name} #{input:City}", context(inputs = listOf("Ada", "Paris")))
        assertEquals("Hi Ada Paris", filled.text)
        assertTrue(filled.prompts.isEmpty())
    }

    private fun context(clipboard: String = "", inputs: List<String>? = null) = EvalContext(
        now = moment,
        clipboard = clipboard,
        locale = Locale.US,
        library = library,
        inputs = inputs,
    )
}

class ExpanderTest {
    private val moment: ZonedDateTime = ZonedDateTime.of(2018, 1, 29, 20, 35, 12, 0, ZoneOffset.UTC)

    @Test
    fun symbolShortcutsExpandImmediately() {
        val library = Library(snippets = listOf(snippet(";brb", "Be right back"), snippet(";date", "#{dateTime:yyyy-MM-dd}")))
        val hit = Expander.find("see ;brb", 8, library, ExpandSettings(), context(library))
        val (text, cursor) = hit!!.appliedTo("see ;brb")
        assertEquals("see Be right back", text)
        assertEquals(text.length, cursor)

        val dated = Expander.find(";date", 5, library, ExpandSettings(), context(library))!!
        assertEquals("2018-01-29", dated.appliedTo(";date").first)
        assertNull(Expander.find(";br", 3, library, ExpandSettings(), context(library)))
    }

    @Test
    fun letterShortcutsWaitForSpaceAndCanKeepIt() {
        val library = Library(snippets = listOf(snippet("brb", "Be right back")))
        assertNull(Expander.find("brb", 3, library, ExpandSettings(), context(library)))
        val kept = Expander.find("brb ", 4, library, ExpandSettings(keepWhitespace = true), context(library))!!
        assertEquals("Be right back ", kept.appliedTo("brb ").first)
        val eaten = Expander.find("brb ", 4, library, ExpandSettings(keepWhitespace = false), context(library))!!
        assertEquals("Be right back", eaten.appliedTo("brb ").first)
    }

    @Test
    fun waitsWhenALongerShortcutSharesThePrefix() {
        val library = Library(snippets = listOf(snippet(";gb", "short"), snippet(";gba", "long")))
        assertNull(Expander.find(";gb", 3, library, ExpandSettings(), context(library)))
        assertEquals("short ", Expander.find(";gb ", 4, library, ExpandSettings(), context(library))!!.appliedTo(";gb ").first)
        assertEquals("long", Expander.find(";gba", 4, library, ExpandSettings(), context(library))!!.appliedTo(";gba").first)
    }

    @Test
    fun strictDoesNotMatchInsideAWordButLooseCan() {
        val strict = Library(snippets = listOf(snippet(";gb", "channel")))
        assertNull(Expander.find("x;gb ", 5, strict, ExpandSettings(), context(strict)))

        val loose = Library(snippets = listOf(snippet("brb", "Back", mode = MatchingMode.LOOSE)))
        val hit = Expander.find("xxbrb ", 6, loose, ExpandSettings(keepWhitespace = false), context(loose))!!
        assertEquals("xxBack", hit.appliedTo("xxbrb ").first)
    }

    @Test
    fun honorsCaseDisabledGroupsAndCursor() {
        val sensitive = Library(snippets = listOf(snippet(";Hi", "Hello")))
        assertNull(Expander.find(";hi", 3, sensitive, ExpandSettings(), context(sensitive)))
        val insensitive = Library(
            snippets = listOf(snippet(";Hi", "Hello", caseMode = CaseSensitivity.INSENSITIVE)),
        )
        assertEquals("Hello", Expander.find(";hi", 3, insensitive, ExpandSettings(), context(insensitive))!!.insert)

        val grouped = Library(
            groups = listOf(Group("g", "Off", enabled = false)),
            snippets = listOf(snippet(";brb", "Away", groupId = "g")),
        )
        assertNull(Expander.find(";brb", 4, grouped, ExpandSettings(), context(grouped)))

        val cursorLib = Library(snippets = listOf(snippet(";sig", "Talk soon,#{cursor}")))
        val source = "Hi ;sig"
        val replacement = Expander.find(source, source.length, cursorLib, ExpandSettings(), context(cursorLib))!!
        val (text, cursor) = replacement.appliedTo(source)
        assertEquals("Hi Talk soon,", text)
        assertEquals(text.length, cursor)
    }

    @Test
    fun punctuationTriggerKeepsTheMark() {
        val library = Library(snippets = listOf(snippet("brb", "Be right back")))
        val settings = ExpandSettings(onPunctuation = true)
        val hit = Expander.find("brb.", 4, library, settings, context(library))!!
        assertEquals("Be right back.", hit.appliedTo("brb.").first)
    }

    private fun context(library: Library) = EvalContext(moment, "", Locale.US, library)
}

private fun snippet(
    keyword: String,
    body: String,
    id: String = keyword,
    groupId: String? = null,
    mode: MatchingMode = MatchingMode.STRICT,
    caseMode: CaseSensitivity = CaseSensitivity.SENSITIVE,
) = Snippet(
    id = id,
    name = "",
    keyword = keyword,
    body = body,
    groupId = groupId,
    matchingMode = mode,
    caseSensitivity = caseMode,
)
