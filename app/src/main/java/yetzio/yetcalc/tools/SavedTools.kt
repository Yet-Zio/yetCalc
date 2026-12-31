package yetzio.yetcalc.tools

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.extension.Definitions
import yetzio.yetcalc.extension.Tool
import yetzio.yetcalc.extension.readTool
import yetzio.yetcalc.extension.toJson

private const val MAX_TOOLS = 200

/** A tool of the user with the numbers that were entered last. */
data class SavedTool(val tool: Tool, val values: Map<String, String>)

fun writeTools(tools: List<SavedTool>): String = JsonArray().apply {
    for (saved in tools) add(JsonObject().apply {
        add("tool", saved.tool.toJson())
        add("values", JsonObject().apply { saved.values.forEach { (name, value) -> addProperty(name, value) } })
    })
}.toString()

/** Leaves out everything that cannot be used, because it can come from an edited backup. */
fun parseTools(text: String?, definitions: Definitions = Definitions()): List<SavedTool> = try {
    if (text == null) emptyList() else JsonParser.parseString(text).asJsonArray.take(MAX_TOOLS).mapNotNull { element ->
        try {
            val json = element.asJsonObject
            val tool = readTool(json["tool"].asJsonObject, definitions, "tool")
            val names = tool.fields.map { it.name }
            SavedTool(tool, json["values"].asJsonObject.entrySet().filter { it.key in names }.associate { it.key to it.value.asString.take(60) })
        } catch (_: Exception) {
            null
        }
    }.distinctBy { it.tool.id }
} catch (_: Exception) {
    // Gson reports broken text and unexpected types with different exceptions
    emptyList()
}

/** The tools of the user. A tool that needs an extension which is gone stays saved, but is not shown. */
class SavedTools(private val preferences: SharedPreferences, private val definitions: Definitions) {
    val all get() = parseTools(preferences.getString(SharedPrefs.TOOLS, null), definitions)

    private fun raw(): JsonArray = try {
        JsonParser.parseString(preferences.getString(SharedPrefs.TOOLS, null) ?: "[]").asJsonArray
    } catch (_: Exception) {
        JsonArray()
    }

    private fun idOf(item: com.google.gson.JsonElement) = try { item.asJsonObject["tool"].asJsonObject["id"].asString } catch (_: Exception) { null }

    /** Adds a tool at the start, or replaces the one with the same id. */
    fun save(saved: SavedTool) {
        val new = JsonParser.parseString(writeTools(listOf(saved))).asJsonArray[0]
        val old = raw()
        val at = old.indexOfFirst { idOf(it) == saved.tool.id }
        val result = JsonArray()
        if (at < 0) result.add(new)
        old.forEachIndexed { i, item -> if (result.size() < MAX_TOOLS) result.add(if (i == at) new else item) }
        preferences.edit { putString(SharedPrefs.TOOLS, result.toString()) }
    }

    fun delete(id: String) {
        val result = JsonArray()
        raw().filter { idOf(it) != id }.forEach(result::add)
        preferences.edit { putString(SharedPrefs.TOOLS, result.toString()) }
    }

    fun newId(): String = "my-" + java.util.UUID.randomUUID().toString().take(8)
}

fun Context.askWords(): AskWords = askWords { getString(it) }
