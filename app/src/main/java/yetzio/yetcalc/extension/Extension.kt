package yetzio.yetcalc.extension

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.component.CustomUnit
import yetzio.yetcalc.component.FunctionKey
import yetzio.yetcalc.component.KeyMode
import yetzio.yetcalc.component.baseUnit
import yetzio.yetcalc.engine.CustomFunction
import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.engine.Node
import yetzio.yetcalc.engine.Parser
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.graph.Graph

/** The version of the file format. Files for newer versions of the app are refused. */
const val EXTENSION_FORMAT = 1
const val MAX_EXTENSION_BYTES = 200_000

/** What an extension file has wrong. The [detail] names the place. */
class ExtensionException(val reason: Reason, val detail: String = "") : Exception(detail) {
    enum class Reason { NOT_AN_EXTENSION, TOO_NEW, WRONG }
}

/** A function or constant with its explanation for the list in the settings. */
class Described(val name: String, val usage: String, val description: String)

/** A screen of its own in the mode list, with one or more tools. */
class ExtensionMode(val id: String, val name: String, val tools: List<Tool>, val icon: String)

class ExtensionGraph(val name: String, val graph: Graph, val icon: String)

/**
 * An addition to the app. It is only data: names, texts and expressions, which are calculated by the engine. There is no code in it,
 * so it cannot read files, use the network or see anything the user types elsewhere.
 */
class Extension(
    val id: String, val name: String, val version: String, val author: String, val contact: String, val description: String, val license: String,
    val settings: List<ToolField>, val functions: List<Described>, val constants: List<Described>, val definitions: Definitions,
    val keyModes: List<KeyMode>, val tools: List<Tool>, val modes: List<ExtensionMode>, val graphs: List<ExtensionGraph>, val units: List<CustomUnit>,
    /** A name from [EXTENSION_ICONS], also for everything in it that has no icon of its own. */
    val icon: String,
    /** The file, to save it. */
    val json: JsonObject
)

internal fun wrong(detail: String): Nothing = throw ExtensionException(ExtensionException.Reason.WRONG, detail)

private val ID = Regex("[a-z0-9][a-z0-9-]{1,39}")
private val NAME = Regex("[A-Za-z][A-Za-z0-9_]{0,19}")

/** Texts are shown in one line, and nothing invisible may hide in them. */
internal fun cleanText(text: String, length: Int) =
    text.replace(Regex("[\\p{Cntrl}\\p{Cf}\\s]+"), " ").trim().take(length)

internal fun JsonObject.text(name: String, length: Int): String {
    val value = this[name] ?: return ""
    if (!value.isJsonPrimitive) wrong(name)
    return cleanText(value.asString, length)
}

internal fun JsonObject.objects(name: String, most: Int, where: String): List<JsonObject> {
    val value = this[name] ?: return emptyList()
    if (!value.isJsonArray || value.asJsonArray.size() > most || value.asJsonArray.any { !it.isJsonObject }) wrong("$where: $name")
    return value.asJsonArray.map(JsonElement::getAsJsonObject)
}

/** Names of an extension must not change what the calculator already knows. */
internal fun checkName(name: String, where: String, taken: Collection<String> = emptyList()) {
    val library = Library()
    if (!NAME.matches(name) || library.isFunction(name) || library.isConstant(name) || name in taken) wrong("$where: name $name")
}

internal fun checkExpression(text: String, library: Library, where: String, variables: List<String> = emptyList()): Node = try {
    val node = Parser(text, library).parse()
    // Names without a value would only fail later
    if (node.free().any { it !in variables }) wrong(where)
    node
} catch (_: MathError) {
    wrong(where)
}

// Variables of sums and integrals belong to them
private fun Node.free(): Set<String> {
    val all = HashSet<String>()
    fun look(node: Node, bound: Set<String>) {
        when (node) {
            is Node.Name -> if (node.name !in bound) all += node.name
            is Node.Call -> {
                val names = if (node.function in listOf("sum", "prod", "int", "der", "dern", "solve", "lim")) node.args.filterIsInstance<Node.Name>().map { it.name } else emptyList()
                node.args.forEach { look(it, bound + names) }
            }
            is Node.Binary -> { look(node.left, bound); look(node.right, bound) }
            is Node.Negate -> look(node.of, bound)
            is Node.Percent -> look(node.of, bound)
            is Node.Factorial -> look(node.of, bound)
            is Node.Not -> look(node.of, bound)
            is Node.Number, is Node.Constant -> Unit
        }
    }
    look(this, emptySet())
    return all
}

/** Reads an extension file and checks everything in it. The settings have the [values] that the user chose. */
fun parseExtension(text: String, values: Map<String, String> = emptyMap()): Extension {
    if (text.length > MAX_EXTENSION_BYTES) throw ExtensionException(ExtensionException.Reason.NOT_AN_EXTENSION)
    return try {
        val json = JsonParser.parseString(text.removePrefix("\uFEFF"))
        if (!json.isJsonObject || json.asJsonObject["format"]?.isJsonPrimitive != true) throw ExtensionException(ExtensionException.Reason.NOT_AN_EXTENSION)
        readExtension(json.asJsonObject, values)
    } catch (e: ExtensionException) {
        throw e
    } catch (_: StackOverflowError) {
        throw ExtensionException(ExtensionException.Reason.NOT_AN_EXTENSION)
    } catch (e: RuntimeException) {
        // Gson reports broken files and unexpected types with different exceptions
        throw ExtensionException(ExtensionException.Reason.NOT_AN_EXTENSION, Regex("line \\d+").find(e.message.orEmpty())?.value.orEmpty())
    }
}

private fun readExtension(json: JsonObject, values: Map<String, String>): Extension {
    if (json["format"].asInt > EXTENSION_FORMAT) throw ExtensionException(ExtensionException.Reason.TOO_NEW)
    val id = json.text("id", 60)
    if (!ID.matches(id)) wrong("id")
    val name = json.text("name", 60).ifEmpty { wrong("name") }

    val icon = json.text("icon", 20)
    val settings = json.objects("settings", 30, "settings").map { readField(it, "settings") }
    val constants = LinkedHashMap<String, Node>()
    for (setting in settings) {
        checkName(setting.name, "settings", constants.keys)
        constants[setting.name] = fieldNumber(values[setting.name] ?: setting.default) ?: fieldNumber(setting.default) ?: Node.ZERO
    }
    val functions = LinkedHashMap<String, CustomFunction>()
    val describedConstants = json.objects("constants", 200, "constants").map { item ->
        val constant = item.text("name", 60)
        checkName(constant, "constants", constants.keys)
        // Only what comes before it is known, so nothing can go round in circles
        constants[constant] = checkExpression(item.text("value", 200), Library(functions, constants), "constants: $constant")
        Described(constant, constant, item.text("description", 200))
    }
    val describedFunctions = json.objects("functions", 200, "functions").map { item ->
        val function = item.text("name", 60)
        checkName(function, "functions", constants.keys + functions.keys)
        val parameters = item["parameters"]?.asJsonArray?.map { it.asString }.orEmpty()
        if (parameters.isEmpty() || parameters.size > 8 || parameters.distinct().size != parameters.size || parameters.any { it.length != 1 || it[0] !in 'a'..'z' || it == "e" || it == "i" }) {
            wrong("functions: parameters of $function")
        }
        functions[function] = CustomFunction(parameters, checkExpression(item.text("expression", 500), Library(functions, constants), "functions: $function", parameters))
        Described(function, "$function(${parameters.joinToString(", ")})", item.text("description", 200))
    }
    val definitions = Definitions(functions, constants)
    val library = definitions.library()

    val keyModes = json.objects("keys", 10, "keys").map { item ->
        val title = item.text("title", 40).ifEmpty { wrong("keys: title") }
        val keys = item.objects("keys", KeyMode.KEYS, "keys: $title").map { key ->
            val label = key.text("label", 10).ifEmpty { wrong("keys: $title") }
            FunctionKey(label, key.text("input", 40).ifEmpty { if (library.isFunction(label)) "$label(" else label })
        }
        if (keys.size != KeyMode.KEYS) wrong("keys: $title")
        KeyMode(item.text("name", 5).ifEmpty { title.take(5) }, title, 0, keys)
    }
    val tools = json.objects("tools", 50, "tools").map { item -> readTool(item, definitions, "tools").let { it.copy(id = "$id/${it.id.ifEmpty { it.name }}", icon = it.icon.ifEmpty { icon }) } }
    if (tools.map { it.id }.distinct().size != tools.size) wrong("tools: id")
    val modes = json.objects("modes", 5, "modes").map { item ->
        val mode = item.text("id", 40)
        val names = item["tools"]?.asJsonArray?.map { "$id/${it.asString}" }.orEmpty()
        val used = names.map { tool -> tools.find { it.id == tool } ?: wrong("modes: $tool") }
        if (!ID.matches(mode) || used.isEmpty()) wrong("modes: $mode")
        ExtensionMode("$id/$mode", item.text("name", 30).ifEmpty { wrong("modes: name") }, used, item.text("icon", 20).ifEmpty { icon })
    }
    val graphs = json.objects("graphs", 30, "graphs").map { item ->
        ExtensionGraph(item.text("name", 60).ifEmpty { wrong("graphs: name") }, Graph.fromJson(item) ?: wrong("graphs: ${item.text("name", 60)}"), icon)
    }
    val units = json.objects("units", 100, "units").map { item ->
        val unit = item.text("name", 40)
        val type = UnitType.entries.find { it.name.equals(item.text("group", 20), true) }?.takeIf { it != UnitType.CURRENCY } ?: wrong("units: $unit")
        // The id is only given when it is installed
        CustomUnit(0, type, unit, item.text("size", 40), baseUnit(type), item.text("offset", 40).ifEmpty { "0" })
            .takeIf { unit.isNotEmpty() && it.isUsable } ?: wrong("units: $unit")
    }
    if (functions.isEmpty() && describedConstants.isEmpty() && keyModes.isEmpty() && tools.isEmpty() && graphs.isEmpty() && units.isEmpty()) wrong("empty")
    return Extension(
        id, name, json.text("version", 20).ifEmpty { "1.0" }, json.text("author", 60), json.text("contact", 200), json.text("description", 1000), json.text("license", 40),
        settings, describedFunctions, describedConstants, definitions, keyModes, tools, modes, graphs, units, icon, json
    )
}
