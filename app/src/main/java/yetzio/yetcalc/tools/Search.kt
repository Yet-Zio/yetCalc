package yetzio.yetcalc.tools

import yetzio.yetcalc.component.plain

/** A tool as the search sees it: [words] are other words that people use for it. */
class Findable<T>(val item: T, val name: String, val text: String = "", val words: List<String> = emptyList())

private val WORD = Regex("[\\p{L}\\p{N}]+")
private fun parts(text: String) = WORD.findAll(plain(text)).map { it.value }.toList()

/** Languages without spaces have their words in the middle of a text. */
private fun startsIn(part: String, texts: List<String>) = texts.any { it.startsWith(part) || part[0].code > 0x2E7F && part in it }

/**
 * Finds tools by name, for example with "tax" or the start of a word. A tool whose name or word is part of a longer text, as in "how much is the tip",
 * is only found if nothing fits the whole text. The best ones come first.
 */
fun <T> findTools(text: String, tools: List<Findable<T>>): List<T> {
    val query = parts(text)
    if (query.isEmpty() || plain(text).count { it.isLetter() } < 2 && query[0][0].code <= 0x2E7F) return emptyList()

    val whole = plain(text).trim()
    val fitting = tools.mapNotNull { tool ->
        val name = parts(tool.name)
        val words = tool.words.flatMap(::parts)
        val about = parts(tool.text)
        val score = query.sumOf { part ->
            when {
                startsIn(part, name) -> 100
                startsIn(part, words) -> 10
                startsIn(part, about) -> 1
                else -> return@mapNotNull null
            }
        }
        tool.item to if (plain(tool.name).trim() == whole) Int.MAX_VALUE else score
    }
    if (fitting.isNotEmpty()) return fitting.sortedByDescending { it.second }.map { it.first }

    return tools.filter { tool -> (tool.words + tool.name).any { isIn(parts(it), query) } }.map { it.item }
}

/** Whether the words of a phrase are in the text one after another. Longer words can have an ending, like "loans". */
private fun isIn(phrase: List<String>, text: List<String>) = phrase.isNotEmpty() && (0..text.size - phrase.size).any { start ->
    phrase.indices.all { i ->
        val word = text[start + i]
        word == phrase[i] || phrase[i].length > 3 && word.startsWith(phrase[i]) && word.length - phrase[i].length <= 3 || phrase[i][0].code > 0x2E7F && phrase[i] in word
    }
}
