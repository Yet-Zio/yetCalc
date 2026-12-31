package yetzio.yetcalc.tools

import yetzio.yetcalc.component.plain

/** A tool as the search sees it: [words] are other words that people use for it. */
class Findable<T>(val item: T, val name: String, val text: String = "", val words: List<String> = emptyList())

/** The [tools] that a text found, the best ones first. They are [isSure] if they fit the whole text, and not only a part of a question. */
class FoundTools<T>(val tools: List<T>, val isSure: Boolean)

private val WORD = Regex("[\\p{L}\\p{N}]+")
private fun parts(text: String) = WORD.findAll(plain(text)).map { it.value }.toList()

/** Languages without spaces have their words in the middle of a text. */
private fun startsIn(part: String, texts: List<String>) = texts.any { it.startsWith(part) || part[0].code > 0x2E7F && part in it }

/**
 * Finds tools by name, for example with "tax" or the start of a word. A tool whose name or word is part of a longer text, as in "how much is the tip",
 * is only found if nothing fits the whole text. The [common] words are too general for that. Numbers are left out, and a text with them is a question.
 */
fun <T> findTools(text: String, tools: List<Findable<T>>, common: List<String> = emptyList()): FoundTools<T> {
    val all = parts(text)
    val query = all.filter { !it[0].isDigit() }
    if (query.isEmpty() || plain(text).count { it.isLetter() } < 2 && query[0][0].code <= 0x2E7F) return FoundTools(emptyList(), false)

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
    if (fitting.isNotEmpty()) return FoundTools(fitting.sortedByDescending { it.second }.map { it.first }, query.size == all.size)

    // "% of" would be found in every text with "of"
    fun phrases(tool: Findable<T>) = tool.words.filter { it !in common && it.none { sign -> sign == '%' } } + tool.name
    val general = common.flatMap(::parts)
    val important = query.filter { it.length > 3 && it !in general }
    val related = tools.mapNotNull { tool ->
        val phrase = phrases(tool).count { isIn(parts(it), query) }
        // "Volume of a cylinder" also fits "cylinder volume calculator"
        val words = parts(tool.name).count { word -> word !in general && word.length > 3 && isIn(listOf(word), important) }
        if (phrase + words == 0) null else tool.item to 2 * phrase + words
    }
    return FoundTools(related.sortedByDescending { it.second }.map { it.first }, false)
}

/** Whether the words of a phrase are in the text one after another. Longer words can have an ending, like "loans". */
private fun isIn(phrase: List<String>, text: List<String>) = phrase.isNotEmpty() && (0..text.size - phrase.size).any { start ->
    phrase.indices.all { i ->
        val word = text[start + i]
        word == phrase[i] || phrase[i].length > 3 && word.startsWith(phrase[i]) && word.length - phrase[i].length <= 3 || phrase[i][0].code > 0x2E7F && phrase[i] in word
    }
}
