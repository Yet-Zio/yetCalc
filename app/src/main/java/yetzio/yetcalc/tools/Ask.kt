package yetzio.yetcalc.tools

import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.engine.Node
import yetzio.yetcalc.engine.Parser
import yetzio.yetcalc.extension.Tool
import yetzio.yetcalc.extension.ToolField
import yetzio.yetcalc.extension.ToolResult
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** What a number in a sentence is about. Units of one [group] can be converted: one of them is [size] base units. */
enum class AskUnit(private val sign: String, val group: String, val size: Double = 1.0) {
    PLAIN("", "plain"), MONEY("", "money"), PERCENT("%", "percent"), PEOPLE("", "people"),
    YEAR("", "long", 12.0), MONTH("", "long", 1.0), WEEK("", "long", 12 / 52.1775), DAY("", "long", 12 / 365.25),
    HOUR("h", "short", 60.0), MINUTE("min", "short"),
    KM("km", "length", 1000.0), MILE("mi", "length", 1609.344), METER("m", "length"), CM("cm", "length", 0.01), FOOT("ft", "length", 0.3048), INCH("in", "length", 0.0254),
    KG("kg", "weight", 1000.0), GRAM("g", "weight"), LB("lb", "weight", 453.59237), OUNCE("oz", "weight", 28.349523125),
    LITER("l", "volume"), GALLON("gal", "volume", 3.785411784), KMH("km/h", "speed"), MPH("mph", "speed", 1.609344),
    L100("l/100 km", "use"), MPG("mpg", "economy"), WATT("W", "power"), KILOWATT("kW", "power", 1000.0), KWH("kWh", "energy");

    fun symbol(currency: String) = if (this == MONEY) currency else sign
}

/** All words the reader knows, from the string resources: lists with commas, and lists like "one=1, two=2". */
class AskWords(val units: Map<AskUnit, List<String>>, val numbers: Map<String, String>, val math: Map<String, String>, private val text: (Int) -> String) {
    private val lists = HashMap<Int, List<String>>()
    fun list(id: Int): List<String> = if (id == 0) emptyList() else lists.getOrPut(id) { wordList(text(id)) }
}

fun wordList(text: String) = text.lowercase().split(',').map { it.trim() }.filter { it.isNotEmpty() }
fun wordMap(text: String): Map<String, String> = wordList(text).mapNotNull { pair ->
    val at = pair.indexOf('=')
    if (at <= 0) null else pair.substring(0, at).trim() to pair.substring(at + 1).trim()
}.toMap()

/** A number of a sentence. The [place] counts words. */
class Quantity(val value: BigDecimal, val unit: AskUnit, val place: Int)

/** A tool that answers a sentence, with the numbers of the sentence in its fields. */
class Asked(val tool: Tool, val values: Map<String, String>)

private const val CURRENCIES = "$€£¥₹₽₺₩₴₫₦₱฿"

/** Reads sentences with rules: it looks for known words and gives every number to the field that fits best. Nothing leaves the phone. */
class Ask(private val words: AskWords, private val currency: String, private val usesDecimalComma: Boolean, private val text: (Int) -> String) {
    private class Token(val text: String, val number: BigDecimal?)

    private val number = Regex("\\d+(?:['’\\u00A0\\u202F]\\d{3}(?!\\d)|[.,]\\d+)*")
    private val token = Regex("${number.pattern}|[\\p{L}]+(?:[/²³]\\p{L}+)*|[$CURRENCIES%]|[^\\s]")

    private fun tokens(sentence: String): List<Token> = token.findAll(sentence.lowercase()).map { match ->
        val text = match.value
        Token(text, if (text[0].isDigit()) number(text) else words.numbers[text]?.toBigDecimalOrNull())
    }.toList()

    private fun number(text: String): BigDecimal? {
        val cleaned = text.filterNot { it == '\'' || it == '’' || it == '\u00A0' || it == '\u202F' }
        val last = cleaned.indexOfLast { it == '.' || it == ',' }
        if (last < 0) return cleaned.toBigDecimalOrNull()
        val sign = cleaned[last]
        val other = if (sign == '.') ',' else '.'
        val isGroup = cleaned.count { it == sign } > 1 || other !in cleaned && cleaned.length - last == 4 && cleaned[0] != '0' && sign == (if (usesDecimalComma) '.' else ',')
        val plain = if (isGroup) cleaned.filter { it.isDigit() } else cleaned.substring(0, last).filter { it.isDigit() } + "." + cleaned.substring(last + 1)
        return plain.toBigDecimalOrNull()
    }

    private fun matches(token: String, word: String): Boolean =
        token == word || word.length > 3 && token.startsWith(word) && token.length - word.length <= 3 || word.any { it.code > 0x2E7F } && word in token

    // The unit after a number: the longest name wins, because "miles per hour" starts with "miles"
    private fun unitAt(tokens: List<Token>, start: Int): Pair<AskUnit, Int>? {
        var best: Pair<AskUnit, Int>? = null
        for ((unit, names) in words.units) for (name in names) {
            val parts = token.findAll(name).map { it.value }.toList()
            if (parts.size <= (best?.second ?: 0) || start + parts.size > tokens.size) continue
            // Short names like m or l have to be complete
            if (parts.indices.all { i -> (tokens[start + i].number == null || parts[i][0].isDigit()) && if (parts[i].length <= 3) tokens[start + i].text == parts[i] else matches(tokens[start + i].text, parts[i]) }) best = unit to parts.size
        }
        return best
    }

    /** All numbers with their units. "5 ft 11 in" is one number. */
    private fun quantities(tokens: List<Token>): List<Quantity> {
        val found = ArrayList<Quantity>()
        var i = 0
        while (i < tokens.size) {
            var value = tokens[i].number
            if (value == null) { i++; continue }
            val place = i++
            if (tokens.getOrNull(i)?.text in listOf("k", "tsd")) { value = value.multiply(BigDecimal(1000)); i++ }
            else words.numbers["*" + tokens.getOrNull(i)?.text]?.toBigDecimalOrNull()?.let { value = value.multiply(it); i++ }
            val unit = when {
                tokens.getOrNull(place - 1)?.text?.let { it in CURRENCIES } == true -> AskUnit.MONEY
                tokens.getOrNull(i)?.text?.let { it in CURRENCIES } == true -> { i++; AskUnit.MONEY }
                else -> unitAt(tokens, i)?.let { (unit, length) -> i += length; unit } ?: AskUnit.PLAIN
            }
            val before = found.lastOrNull()
            if (before != null && i > place && before.unit == AskUnit.FOOT && (unit == AskUnit.INCH || unit == AskUnit.PLAIN) && place - before.place <= 3) {
                found[found.lastIndex] = Quantity(before.value.multiply(BigDecimal(12)).add(value), AskUnit.INCH, before.place)
            } else found += Quantity(value, unit, place)
        }
        return found
    }

    /** Returns null when the sentence is about nothing that is known. */
    fun read(sentence: String): Asked? {
        val tokens = tokens(sentence.take(500))
        val quantities = quantities(tokens)
        if (quantities.isEmpty() || quantities.size > 6) return expression(sentence)
        var best: Pair<Double, Asked>? = null
        for (template in TEMPLATES) {
            val found = words.list(template.words).filter { isIn(it, tokens) }
            if (found.isEmpty()) continue
            val (fit, places) = assign(template, quantities, tokens) ?: continue
            val score = fit + 2.0 * found.size + 0.1 * found.sumOf { it.length }.coerceAtMost(20)
            if (best == null || score > best.first) best = score to fill(template, places)
        }
        // "100 divided by 8" is a calculation, although a bill is divided as well
        return best?.second?.takeIf { it.tool.id == "percent" } ?: expression(sentence) ?: best?.second
    }

    /** Fills a [template] that was found in another way. */
    fun fill(template: Template, sentence: String): Asked {
        val tokens = tokens(sentence.take(500))
        return fill(template, assign(template, quantities(tokens).take(6), tokens, true)?.second ?: emptyMap())
    }

    private fun isIn(word: String, tokens: List<Token>): Boolean {
        val parts = token.findAll(word).map { it.value }.toList()
        return (0..tokens.size - parts.size).any { start -> parts.indices.all { matches(tokens[start + it].text, parts[it]) } }
    }

    private fun fit(quantity: Quantity, field: TemplateField, tokens: List<Token>, all: List<Quantity>): Double? {
        val base = when {
            quantity.unit == field.unit -> 3.0
            quantity.unit.group == field.unit.group -> 2.0
            quantity.unit == AskUnit.PLAIN -> when (field.unit) {
                AskUnit.PEOPLE -> if (quantity.value.stripTrailingZeros().scale() <= 0) 0.9 else return null
                AskUnit.PERCENT -> 0.5
                else -> 1.0
            }
            field.unit == AskUnit.PLAIN && quantity.unit != AskUnit.PERCENT -> 1.5
            // 3 kg cost 5, how much do 7 kg cost
            else -> return null
        }
        // Words between this number and the ones next to it
        val from = maxOf(quantity.place - 4, (all.filter { it.place < quantity.place }.maxOfOrNull { it.place } ?: -1) + 1)
        val to = minOf(quantity.place + 5, all.filter { it.place > quantity.place }.minOfOrNull { it.place } ?: tokens.size, tokens.size)
        val near = tokens.subList(from, to)
        val before = tokens.subList(from, quantity.place)
        val hints = words.list(field.hints)
        return base + if (hints.any { isIn(it, before.takeLast(2)) }) 2.0 else if (hints.any { isIn(it, near) }) 1.0 else 0.0
    }

    private fun assign(template: Template, quantities: List<Quantity>, tokens: List<Token>, isLenient: Boolean = false): Pair<Double, Map<TemplateField, Quantity>>? {
        var best: Pair<Double, Map<TemplateField, Quantity>>? = null
        fun search(next: Int, score: Double, used: Map<TemplateField, Quantity>, last: Int) {
            if (next == quantities.size) {
                // Fields without a number keep their default, but a tool with more of them is less likely
                val total = score - 1.0 * (template.fields.size - used.size)
                if (used.isNotEmpty() && total > (best?.first ?: Double.NEGATIVE_INFINITY)) best = total to used
                return
            }
            for ((place, field) in template.fields.withIndex()) {
                if (field in used) continue
                val fit = fit(quantities[next], field, tokens, quantities) ?: continue
                search(next + 1, score + fit - if (place < last) 0.3 else 0.0, used + (field to quantities[next]), place)
            }
            search(next + 1, score - if (isLenient) 1.0 else 3.0, used, last)
        }
        search(0, 0.0, emptyMap(), -1)
        return best
    }

    private fun fill(template: Template, places: Map<TemplateField, Quantity>): Asked {
        val tool = template.tool(currency, text)
        return Asked(tool, template.fields.associate { field ->
            val quantity = places[field]
            val value = when {
                quantity == null -> BigDecimal(if (template.id == "savings" && field.name == "monthly") "0" else field.default)
                quantity.unit == field.unit || quantity.unit.group != field.unit.group -> quantity.value
                else -> quantity.value.multiply(BigDecimal(quantity.unit.size)).divide(BigDecimal(field.unit.size), MathContext(12)).setScale(2, RoundingMode.HALF_EVEN)
            }
            field.name to value.stripTrailingZeros().toPlainString()
        })
    }

    // ---- Sentences that are only a calculation ----

    private fun expression(sentence: String): Asked? {
        var rest = " " + sentence.lowercase().trim().trimEnd('?', '.', '=', '!') + " "
        for ((word, sign) in words.math.entries.sortedByDescending { it.key.length }) rest = rest.replace(" $word ", " $sign ")
        val expression = number.replace(rest) { number(it.value)?.toPlainString() ?: it.value }.trim()
        val fields = ArrayList<ToolField>()
        // Numbers in brackets after a name and small powers belong to the formula, the others can be changed
        val formula = Regex("(?<![\\^\\w.])\\d+(?:\\.\\d+)?").replace(expression) { match ->
            if (fields.size == 10) match.value else {
                val name = "n${fields.size + 1}"
                fields += ToolField(name, "${fields.size + 1}", match.value)
                " $name "
            }
        }
        if (fields.isEmpty() || expression.none { it in "+-*/^×÷−(%" }) return null
        val library = Library(customConstants = fields.associate { it.name to Node.ONE })
        try {
            if (Parser(formula, library).parse().let { node -> node is Node.Name }) return null
            Parser(expression, Library()).parse()
        } catch (_: MathError) {
            return null
        }
        val tidy = formula.replace(Regex("\\s+"), " ").trim()
        val tool = customTool(expression.replace(Regex("\\s+"), ""), "${text(yetzio.yetcalc.R.string.tool_result)} = $tidy", library) ?: return null
        return Asked(tool.copy(fields = fields), fields.associate { it.name to it.default })
    }
}

/**
 * A tool made from formulas, one in each line, like "Tip = bill*rate/100". Every name that is not known becomes a field.
 * Returns null if a formula is wrong.
 */
fun customTool(name: String, formulas: String, known: Library = Library(), old: Tool? = null, id: String = ""): Tool? {
    val lines = formulas.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty() || lines.size > 20) return null
    val fields = LinkedHashMap<String, ToolField>()
    val results = ArrayList<ToolResult>()
    for ((i, line) in lines.withIndex()) {
        val at = line.indexOf('=')
        val label = if (at > 0) line.substring(0, at).trim() else ""
        val expression = if (at > 0) line.substring(at + 1).trim() else line
        for (match in Regex("[A-Za-z_][A-Za-z0-9_]*").findAll(expression)) {
            val word = match.value
            val isCall = expression.getOrNull(match.range.last + 1) == '('
            if (known.isFunction(word) && (isCall || word.length > 1) || known.isConstant(word) || word in results.map { it.name }) continue
            if (word.length > 20 || !word[0].isLetter()) return null
            fields.getOrPut(word) { old?.fields?.find { it.name == word } ?: ToolField(word, word.replace('_', ' ').replaceFirstChar(Char::uppercase), "1") }
        }
        // Later formulas can use the result by its name
        val resultName = label.takeIf { Regex("[A-Za-z][A-Za-z0-9_]{0,19}").matches(it) && !known.isFunction(it) && !known.isConstant(it) && it !in fields }.orEmpty()
        results += (old?.results?.find { it.label == label } ?: ToolResult(label, "")).copy(label = label.ifEmpty { "${i + 1}" }, expression = expression, name = resultName)
    }
    if (fields.size > 20) return null
    return Tool(id, name, old?.description.orEmpty(), fields.values.toList(), results, old?.icon.orEmpty())
}
