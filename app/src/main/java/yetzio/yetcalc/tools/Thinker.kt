package yetzio.yetcalc.tools

import yetzio.yetcalc.extension.Definitions
import yetzio.yetcalc.extension.ToolField
import yetzio.yetcalc.extension.calculate
import yetzio.yetcalc.model.LanguageModel

/**
 * Lets a language model on the phone turn a question into a tool. The model only writes the formula and names the numbers, the engine calculates.
 * So everyone can see and correct what the model understood.
 */
class Thinker(private val model: LanguageModel) {
    /** The task and the examples, which are the same for every question. */
    val start: IntArray
    internal var lastAnswer = ""

    init {
        val turns = StringBuilder("<|im_start|>system\n$TASK<|im_end|>\n")
        for ((question, answer) in EXAMPLES) turns.append("<|im_start|>user\n$question<|im_end|>\n<|im_start|>assistant\n$answer<|im_end|>\n")
        start = model.tokenizer.encode("$turns<|im_start|>user\n", true)
    }

    /** Returns null when the model wrote something that is no formula. */
    fun ask(question: String, onText: (String) -> Unit = {}): Asked? {
        val end = "<|im_end|>\n<|im_start|>assistant\n" + if (model.canThink) "<think>\n\n</think>\n\n" else ""
        val answer = model.write(start + model.tokenizer.encode(question.trim().take(300)) + model.tokenizer.encode(end, true), 90, onText)
        lastAnswer = answer
        return readAnswer(answer, question)
    }

    private companion object {
        const val TASK = "Turn the question into one formula. Write the name of the result, the formula and the value of every name. Do not calculate."
        val EXAMPLES = listOf(
            "A room is 4 m by 5.5 m, how big is it?" to "Area = length * width; length = 4; width = 5.5",
            "12 eggs cost $3. What does one cost?" to "Price = cost / eggs; cost = 3; eggs = 12",
            "I save 20 a week and already have 150. How much is it after 8 weeks?" to "Savings = start + weekly * weeks; start = 150; weekly = 20; weeks = 8",
            "A phone for 400 is 15% cheaper today" to "New price = price * (1 - discount / 100); price = 400; discount = 15",
            "Two pizzas a month for 11 euros each, how much in a year" to "Yearly cost = pizzas * price * months; pizzas = 2; price = 11; months = 12"
        )
    }
}

/** Numbers that a question means without naming them, like the months of a year. */
private val USUAL = setOf("0.5", "1", "2", "3", "4", "5", "7", "10", "12", "24", "30", "52", "60", "100", "365", "1000").map(String::toBigDecimal)

/** Numbers of well-known formulas, for questions that ask for one. */
private val CONSTANTS = USUAL + (1..12).map { it.toBigDecimal() } + listOf("3.14", "3.1416", "3.14159", "9.8", "9.81").map(String::toBigDecimal)
private val NAME = Regex("[A-Za-z][A-Za-z0-9]*(?:[ _][A-Za-z0-9]+)*")

private val NUMBER = Regex("(?<![A-Za-z0-9_.])\\d+(?:\\.\\d+)?(?![A-Za-z0-9_.])")

/**
 * Reads an answer like "Area = length * width; length = 4; width = 5". Also understands "Area = 4 * 5" and values that are formulas themselves.
 * Returns null when a number of the question is missing or when one was invented, because small models like to do both.
 * A question without numbers, like "volume of a box", gets the formula with values as examples.
 */
fun readAnswer(answer: String, question: String): Asked? {
    val formulas = LinkedHashMap<String, String>()
    val values = LinkedHashMap<String, String>()
    var label = ""
    for (part in answer.removePrefix("Formula:").split(';', '\n')) {
        // "Area = 4 * 5 = 20" also has a result, which the engine calculates better
        val sides = part.split('=').map { it.trim().trimEnd('.') }
        val name = sides[0]
        if (sides.size < 2 || !NAME.matches(name) || name.length > 40) continue
        val key = name.lowercase()
        val text = sides[1].replace(Regex("[$€£]"), "").replace(Regex("(?<=[\\d%]) of (?=\\w)"), " * ").trim()
        val number = text.removeSuffix("%").trim().toBigDecimalOrNull()
        when {
            // In "Tip = cost * tip / 100; tip = 20" the name of the result is also a value
            number != null -> values.putIfAbsent(key, number.toPlainString())
            key in formulas || key in values -> continue
            text.isEmpty() || text.length > 200 -> return null
            else -> { formulas[key] = text; if (label.isEmpty()) label = name }
        }
    }
    if (label.isEmpty() || values.size + formulas.size > 12) return null

    val given = Regex("\\d+(?:[.,]\\d+)*").findAll(question).mapNotNull { it.value.replace(Regex(",(?=\\d{3}(?!\\d))"), "").replace(',', '.').toBigDecimalOrNull() }.toList()
    // Values that are formulas are put into the first one
    var formula = replaceNames(formulas.getValue(label.lowercase()), formulas.keys - label.lowercase() - values.keys) { "(${formulas.getValue(it)})" }

    // The engine knows short names without spaces, and some names already mean something. So the names are replaced by safe ones.
    val fields = LinkedHashMap<String, ToolField>()
    val labels = HashMap<String, String>()
    fun field(label: String, value: String): String {
        val name = "n${fields.size + 1}"
        fields[name] = ToolField(name, label.replace('_', ' ').replaceFirstChar(Char::uppercase), value)
        labels[name] = label.replace('_', ' ')
        return name
    }
    val names = HashMap<String, String>()
    formula = replaceNames(formula, values.keys) { key -> names.getOrPut(key) { field(key, values.getValue(key)) } }
    var isCircle = false
    replaceNames(formula, formulas.keys) { isCircle = true; it }
    if (isCircle) return null
    formula = NUMBER.replace(formula) { match ->
        if (given.any { it.compareTo(match.value.toBigDecimal()) == 0 }) field("${fields.size + 1}", match.value).also { labels[it] = match.value } else match.value
    }
    if (given.isNotEmpty() && fields.isEmpty() || fields.size > 10) return null
    val examples = if (given.isEmpty()) emptyList() else fields.values.map { it.default.toBigDecimal() }
    val written = examples + NUMBER.findAll(formula).map { it.value.toBigDecimal() }
    if (given.any { number -> written.none { it.compareTo(number) == 0 } }) return null
    val usual = if (given.isEmpty()) CONSTANTS else USUAL
    if (written.any { number -> usual.none { it.compareTo(number) == 0 } && given.none { it.compareTo(number) == 0 } }) return null

    // The same number with two names is mostly a mistake as well
    if (given.isNotEmpty() && fields.values.groupBy { it.default.toBigDecimal().stripTrailingZeros() }.any { (number, same) -> same.size > maxOf(1, given.count { it.compareTo(number) == 0 }) }) return null

    val tool = customTool(question.trim().take(60), "x = $formula") ?: return null
    // Words next to each other are a sentence and no formula
    if (Regex("[A-Za-z]{2,} +[A-Za-z]{2,}").containsMatchIn(formula)) return null
    for (field in tool.fields) if (field.name !in fields) {
        if (given.isNotEmpty()) return null
        fields[field.name] = field
    }
    if (fields.isEmpty()) return null
    val shown = Regex("\\bn\\d+\\b").replace(formula) { labels[it.value] ?: it.value }
    val result = tool.copy(description = "$label = $shown", fields = fields.values.toList(), results = listOf(tool.results[0].copy(label = label, name = "", decimals = null)))
    val asked = Asked(result, fields.values.associate { it.name to it.default })
    return asked.takeIf { result.calculate(it.values, Definitions()).none { value -> value.error != null } }
}

private fun replaceNames(text: String, names: Set<String>, by: (String) -> String): String {
    if (names.isEmpty()) return text
    val anyName = Regex(names.sortedByDescending { it.length }.joinToString("|", "(?<![A-Za-z0-9_])(?:", ")(?![A-Za-z0-9_])") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
    return anyName.replace(text) { by(it.value.lowercase()) }
}
