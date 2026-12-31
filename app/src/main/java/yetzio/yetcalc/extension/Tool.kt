package yetzio.yetcalc.extension

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import yetzio.yetcalc.component.formatDecimal
import yetzio.yetcalc.engine.CustomFunction
import yetzio.yetcalc.engine.Evaluator
import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.engine.Node
import yetzio.yetcalc.engine.Num
import yetzio.yetcalc.engine.Parser
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

enum class FieldType { NUMBER, CHOICE, SWITCH }

/** Something the user enters. Expressions use its value by the [name]. The [unit] is only shown. */
data class ToolField(
    val name: String, val label: String, val default: String = "", val type: FieldType = FieldType.NUMBER, val unit: String = "",
    val options: List<ToolOption> = emptyList()
)

data class ToolOption(val label: String, val value: String)

/** A line of the result. With a [name], later expressions can use it. Without [decimals] the number is shown as it is. */
data class ToolResult(val label: String, val expression: String, val decimals: Int? = null, val unit: String = "", val name: String = "")

/** A small calculation with fields, which can be used again and again. */
data class Tool(val id: String, val name: String, val description: String, val fields: List<ToolField>, val results: List<ToolResult>, val icon: String = "")

/** A value of a [ToolResult], or why there is none. */
class ToolValue(val result: ToolResult, val text: String?, val error: MathError.Reason?)

/** Functions, constants and settings that tools and the calculator can use. */
class Definitions(val functions: Map<String, CustomFunction> = emptyMap(), val constants: Map<String, Node> = emptyMap()) {
    fun library() = Library(functions, constants)
    operator fun plus(other: Definitions) = Definitions(other.functions + functions, other.constants + constants)
}

/** The value of a field as a number: "1 234,5" is 1234.5. */
fun fieldNumber(text: String): Node.Number? {
    val cleaned = text.filterNot { it == ' ' || it == '\u00A0' || it == '\u202F' || it == '\'' }.replace('−', '-').replace(',', '.')
    if (cleaned.length > 60 || !Regex("-?(\\d+\\.?\\d*|\\.\\d+)").matches(cleaned)) return null
    return Node.Number(yetzio.yetcalc.engine.Rational.of(BigDecimal(cleaned)))
}

/** Calculates all results of this tool. The [values] belong to the names of the fields. */
fun Tool.calculate(values: Map<String, String>, definitions: Definitions, degrees: Boolean = true): List<ToolValue> {
    val constants = HashMap(definitions.constants)
    val missing = fields.any { field ->
        val number = fieldNumber(values[field.name] ?: field.default)
        if (number != null) constants[field.name] = number
        number == null
    }
    return results.map { result ->
        if (missing) return@map ToolValue(result, null, null)
        try {
            val library = Library(definitions.functions, constants)
            val evaluator = Evaluator(DIGITS, degrees, library)
            val value = evaluator.evaluate(Parser(result.expression, library).parse())
            if (result.name.isNotEmpty()) constants[result.name] = Node.Number(
                when (value) {
                    is Num.Exact -> value.value
                    is Num.Approx -> yetzio.yetcalc.engine.Rational.of(value.value)
                }
            )
            ToolValue(result, write(evaluator.dec(value), result.decimals), null)
        } catch (e: MathError) {
            ToolValue(result, null, e.reason)
        } catch (_: ArithmeticException) {
            ToolValue(result, null, MathError.Reason.UNDEFINED)
        } catch (_: StackOverflowError) {
            ToolValue(result, null, MathError.Reason.INVALID)
        }
    }
}

private const val DIGITS = 16

private fun write(value: BigDecimal, decimals: Int?): String =
    if (decimals != null && value.precision() - value.scale() <= 15) value.setScale(decimals, RoundingMode.HALF_UP).toPlainString()
    else formatDecimal(value.round(MathContext(if (decimals == null) 10 else DIGITS)).stripTrailingZeros(), false)

// ---- Files ----

internal fun Tool.toJson() = JsonObject().apply {
    addProperty("id", id)
    addProperty("name", name)
    if (description.isNotEmpty()) addProperty("description", description)
    if (icon.isNotEmpty()) addProperty("icon", icon)
    add("fields", JsonArray().also { list ->
        for (field in fields) list.add(JsonObject().apply {
            addProperty("name", field.name)
            addProperty("label", field.label)
            addProperty("default", field.default)
            if (field.type != FieldType.NUMBER) addProperty("type", field.type.name.lowercase())
            if (field.unit.isNotEmpty()) addProperty("unit", field.unit)
            if (field.options.isNotEmpty()) add("options", JsonArray().also { options ->
                for (option in field.options) options.add(JsonObject().apply { addProperty("label", option.label); addProperty("value", option.value) })
            })
        })
    })
    add("results", JsonArray().also { list ->
        for (result in results) list.add(JsonObject().apply {
            addProperty("label", result.label)
            addProperty("expression", result.expression)
            result.decimals?.let { addProperty("decimals", it) }
            if (result.unit.isNotEmpty()) addProperty("unit", result.unit)
            if (result.name.isNotEmpty()) addProperty("name", result.name)
        })
    })
}

/** Reads a tool and checks that all of its expressions can be calculated with the [definitions]. */
internal fun readTool(json: JsonObject, definitions: Definitions, where: String): Tool {
    val fields = json.objects("fields", 20, where).map { readField(it, where) }
    val known = HashMap(definitions.constants)
    for (field in fields) {
        checkName(field.name, where, known.keys)
        known[field.name] = Node.ONE
    }
    val results = json.objects("results", 20, where).map { item ->
        val result = ToolResult(
            item.text("label", 80), item.text("expression", 500).ifEmpty { wrong("$where: expression") }, item["decimals"]?.asInt?.coerceIn(0, 10),
            item.text("unit", 20), item.text("name", 20)
        )
        checkExpression(result.expression, Library(definitions.functions, known), "$where: ${result.expression}")
        if (result.name.isNotEmpty()) {
            checkName(result.name, where, known.keys)
            known[result.name] = Node.ONE
        }
        result
    }
    if (results.isEmpty()) wrong("$where: results")
    return Tool(json.text("id", 60), json.text("name", 60).ifEmpty { wrong("$where: name") }, json.text("description", 300), fields, results, json.text("icon", 20))
}

internal fun readField(json: JsonObject, where: String): ToolField {
    val name = json.text("name", 20)
    val type = json.text("type", 20).let { text -> if (text.isEmpty()) FieldType.NUMBER else FieldType.entries.find { it.name.equals(text, true) } ?: wrong("$where: $text") }
    val options = json.objects("options", 30, where).map { ToolOption(it.text("label", 60), it.text("value", 60)) }
    val default = json.text("default", 60)
    val values = if (type == FieldType.CHOICE) options.map { it.value } else if (type == FieldType.SWITCH) listOf("0", "1") else emptyList()
    if (type == FieldType.CHOICE && options.isEmpty() || values.any { fieldNumber(it) == null }) wrong("$where: options of $name")
    if (default.isNotEmpty() && fieldNumber(default) == null || values.isNotEmpty() && default.isNotEmpty() && default !in values) wrong("$where: default of $name")
    return ToolField(name, json.text("label", 60).ifEmpty { name }, default.ifEmpty { values.firstOrNull().orEmpty() }, type, json.text("unit", 20), options)
}
