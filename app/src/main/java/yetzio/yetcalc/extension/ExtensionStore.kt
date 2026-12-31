package yetzio.yetcalc.extension

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.component.KeyMode
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getCustomUnits
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.newCustomUnitId
import yetzio.yetcalc.component.writeCustomUnits
import yetzio.yetcalc.engine.Library

private const val MAX_EXTENSIONS = 50

/** The [values] are the settings of the extension, the [unitIds] the units that it added to the converter. */
class InstalledExtension(val extension: Extension, val isOn: Boolean = true, val values: Map<String, String> = emptyMap(), val unitIds: List<Int> = emptyList()) {
    fun copy(isOn: Boolean = this.isOn, values: Map<String, String> = this.values, unitIds: List<Int> = this.unitIds) =
        InstalledExtension(parseExtension(extension.json.toString(), values), isOn, values, unitIds)
}

fun writeExtensions(extensions: List<InstalledExtension>): String = JsonArray().apply {
    for (item in extensions) add(JsonObject().apply {
        addProperty("on", item.isOn)
        add("values", JsonObject().apply { item.values.forEach { (name, value) -> addProperty(name, value) } })
        add("units", JsonArray().apply { item.unitIds.forEach { add(it) } })
        add("extension", item.extension.json)
    })
}.toString()

/** Leaves out everything that cannot be used, because it can come from an edited backup. */
fun parseExtensions(text: String?): List<InstalledExtension> = try {
    if (text == null) emptyList() else JsonParser.parseString(text).asJsonArray.take(MAX_EXTENSIONS).mapNotNull { element ->
        try {
            val item = element.asJsonObject
            val values = item["values"]?.asJsonObject?.entrySet().orEmpty().associate { it.key to it.value.asString }
            InstalledExtension(parseExtension(item["extension"].toString(), values), item["on"]?.asBoolean != false, values, item["units"]?.asJsonArray?.map { it.asInt }.orEmpty())
        } catch (_: Exception) {
            null
        }
    }.distinctBy { it.extension.id }
} catch (_: Exception) {
    // Gson reports broken text and unexpected types with different exceptions
    emptyList()
}

/** What all extensions that are turned on add to the app. */
class ActiveExtensions(val all: List<InstalledExtension>) {
    private val on = all.filter { it.isOn }.map { it.extension }
    // The first extension keeps a name that several use
    val definitions: Definitions = on.fold(Definitions()) { sum, extension -> sum + extension.definitions }
    val keyModes: List<KeyMode> = on.flatMap { it.keyModes }
    val tools: List<Tool> = on.flatMap { it.tools }
    val modes: List<ExtensionMode> = on.flatMap { it.modes }
    val graphs: List<ExtensionGraph> = on.flatMap { it.graphs }
    val library: Library = definitions.library()

    /** Tools always see the names of their own extension. */
    fun definitionsOf(tool: Tool): Definitions = on.find { "${it.id}/" == tool.id.substringBefore('/') + "/" && tool in it.tools }?.definitions ?: definitions
}

object ExtensionStore {
    private var text: String? = null
    private var active = ActiveExtensions(emptyList())

    /** Reads the extensions again only if they changed. */
    @Synchronized
    fun get(context: Context): ActiveExtensions {
        val saved = context.getDefSharedPrefs().getString(SharedPrefs.EXTENSIONS, null)
        if (saved != text) {
            active = ActiveExtensions(parseExtensions(saved))
            text = saved
        }
        return active
    }

    private fun save(context: Context, extensions: List<InstalledExtension>, more: SharedPreferences.Editor.() -> Unit = {}) =
        context.getDefSharedPrefs().edit(commit = true) {
            putString(SharedPrefs.EXTENSIONS, writeExtensions(extensions))
            more()
        }

    /** Adds [extension], or replaces an older version of it and keeps its settings. */
    fun install(context: Context, extension: Extension): Boolean {
        val all = get(context).all
        val old = all.find { it.extension.id == extension.id }
        if (old == null && all.size >= MAX_EXTENSIONS) return false
        val known = extension.settings.associateBy { it.name }
        val values = old?.values.orEmpty().filter { (name, value) ->
            known[name]?.let { field -> field.options.isEmpty() || field.options.any { it.value == value } } == true
        }
        val new = place(context, InstalledExtension(parseExtension(extension.json.toString(), values), true, values), old)
        save(context, if (old == null) all + new.first else all.map { if (it === old) new.first else it }) { putString(SharedPrefs.CUSTOM_UNITS, new.second) }
        return true
    }

    // Units become units of the user, so that the converter treats them like all others. Units with the same name keep their id
    private fun place(context: Context, new: InstalledExtension, old: InstalledExtension?): Pair<InstalledExtension, String> {
        val current = context.getCustomUnits()
        val before = current.filter { it.id in old?.unitIds.orEmpty() }
        var next = maxOf(newCustomUnitId(), (current.maxOfOrNull { it.id } ?: 0) + 1)
        val added = if (!new.isOn) emptyList() else new.extension.units.map { unit ->
            unit.copy(id = before.find { it.name == unit.name && it.type == unit.type }?.id ?: next++)
        }
        return Pair(new.copy(unitIds = added.map { it.id }), writeCustomUnits(current - before.toSet() + added))
    }

    fun setOn(context: Context, id: String, isOn: Boolean) = change(context, id) { it.copy(isOn = isOn) }
    fun setValues(context: Context, id: String, values: Map<String, String>) = change(context, id) { it.copy(values = values) }

    private fun change(context: Context, id: String, change: (InstalledExtension) -> InstalledExtension) {
        val all = get(context).all
        val old = all.find { it.extension.id == id } ?: return
        val (new, units) = place(context, change(old), old)
        save(context, all.map { if (it === old) new else it }) { putString(SharedPrefs.CUSTOM_UNITS, units) }
    }

    fun remove(context: Context, id: String) {
        val all = get(context).all
        val old = all.find { it.extension.id == id } ?: return
        val units = context.getCustomUnits().filter { it.id !in old.unitIds }
        save(context, all - old) { putString(SharedPrefs.CUSTOM_UNITS, writeCustomUnits(units)) }
    }
}
