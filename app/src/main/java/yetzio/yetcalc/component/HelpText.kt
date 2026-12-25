package yetzio.yetcalc.component

/** A question with its answer, or a remark without a question. The answer can have [helpPieces] such as links. */
class HelpEntry(val question: String?, val answer: String)

class HelpSection(val title: String, val entries: List<HelpEntry>)

/** A part of an answer that is shown in the same way. */
data class HelpPiece(val text: String, val link: String? = null, val isCode: Boolean = false)

private val questionStart = Regex("""^\d+\.\s+(.*)""")
private val listItem = Regex("""^(\d+\.|-)\s+.*""")
private val spaces = Regex("""\s+""")
private val inline = Regex("""\[([^]]+)]\(([^)\s]+)\)|`([^`]+)`|(https?://[^\s)]+)""")

/**
 * Reads the parts of Markdown that HELP.md uses: sections with ##, numbered questions, and answers that are indented and can have
 * numbered lists.
 */
fun parseHelp(markdown: String): List<HelpSection> {
    val sections = mutableListOf<HelpSection>()
    var entries = mutableListOf<HelpEntry>()
    var question: String? = null
    val answer = mutableListOf<String>()

    fun finishEntry() {
        val text = joinLines(answer)
        if (question != null || text.isNotEmpty()) entries.add(HelpEntry(question, text))
        question = null
        answer.clear()
    }

    for (line in markdown.lines()) {
        val start = questionStart.find(line)
        when {
            line.startsWith("## ") -> {
                finishEntry()
                entries = mutableListOf()
                sections.add(HelpSection(line.removePrefix("## ").trim(), entries))
            }
            sections.isEmpty() -> Unit
            start != null -> {
                finishEntry()
                question = start.groupValues[1].trim()
            }
            else -> {
                // Text at the start of a line, after an empty one, does not belong to the answer above
                if (line.isNotBlank() && !line.first().isWhitespace() && answer.lastOrNull()?.isBlank() == true) finishEntry()
                answer.add(line)
            }
        }
    }
    finishEntry()
    return sections
}

/** Lines of a paragraph belong together. Only empty lines and list items start a new line. */
private fun joinLines(lines: List<String>): String {
    val text = StringBuilder()
    var isNewParagraph = false
    for (line in lines.map { it.trim().replace(spaces, " ") }) {
        if (line.isEmpty()) {
            isNewParagraph = true
            continue
        }
        if (text.isNotEmpty()) text.append(if (isNewParagraph) "\n\n" else if (listItem.matches(line)) "\n" else " ")
        text.append(line)
        isNewParagraph = false
    }
    return text.toString()
}

/** Splits an answer into normal text, links and code. */
fun helpPieces(answer: String): List<HelpPiece> {
    val pieces = mutableListOf<HelpPiece>()
    var end = 0
    for (match in inline.findAll(answer)) {
        if (match.range.first > end) pieces.add(HelpPiece(answer.substring(end, match.range.first)))
        val (label, target, code, address) = match.destructured
        pieces.add(
            when {
                label.isNotEmpty() -> HelpPiece(label, link = target)
                code.isNotEmpty() -> HelpPiece(code, isCode = true)
                else -> HelpPiece(address, link = address)
            }
        )
        end = match.range.last + 1
    }
    if (end < answer.length) pieces.add(HelpPiece(answer.substring(end)))
    return pieces
}
