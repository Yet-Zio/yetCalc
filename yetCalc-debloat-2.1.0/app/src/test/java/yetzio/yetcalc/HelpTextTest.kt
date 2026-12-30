package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.component.HelpPiece
import yetzio.yetcalc.component.helpPieces
import yetzio.yetcalc.component.parseHelp
import java.io.File

class HelpTextTest {
    @Test
    fun readsQuestionsAndAnswers() {
        val (section) = parseHelp("# Help\n\n## Basics\r\n\r\n1. First?\r\n\r\n    One\r\n    line.\n\n    Two:\n\n    1. a\n    2. b\n\n2. Second?\n   Yes\n\nThe end")
        assertEquals("Basics", section.title)
        assertEquals(listOf("First?", "Second?", null), section.entries.map { it.question })
        assertEquals(listOf("One line.\n\nTwo:\n\n1. a\n2. b", "Yes", "The end"), section.entries.map { it.answer })
    }

    @Test
    fun findsLinksAndCode() {
        assertEquals(
            listOf(HelpPiece("See "), HelpPiece("this", "https://a.b/c"), HelpPiece(", "), HelpPiece("#FF8800", isCode = true), HelpPiece(" or "), HelpPiece("https://d.e", "https://d.e")),
            helpPieces("See [this](https://a.b/c), `#FF8800` or https://d.e")
        )
    }

    /** HELP.md is shown in the app, so it may only use what the app can read. */
    @Test
    fun readsTheWholeFile() {
        val text = File("../HELP.md").readText()
        val sections = parseHelp(text)
        assertEquals(text.lines().count { it.startsWith("## ") }, sections.size)
        val entries = sections.flatMap { it.entries }
        assertEquals(text.lines().count { Regex("""^\d+\. .*""").matches(it) }, entries.count { it.question != null })
        for (entry in entries) {
            assertTrue("No answer: ${entry.question}", entry.answer.isNotEmpty())
            for (piece in helpPieces(entry.answer)) {
                if (!piece.isCode) assertNull("Not supported in: ${piece.text}", Regex("""]\(|`|\*\*|^#|\n#|\||<\w+>""").find(piece.text))
                piece.link?.let { assertTrue("Not a full address: $it", it.startsWith("https://")) }
            }
        }
    }
}
