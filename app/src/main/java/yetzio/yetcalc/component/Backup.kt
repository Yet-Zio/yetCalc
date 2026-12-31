package yetzio.yetcalc.component

import android.content.Context
import androidx.core.content.edit
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.enums.NumberSystem
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.extension.parseExtensions
import yetzio.yetcalc.extension.webAddress
import yetzio.yetcalc.extension.writeExtensions
import yetzio.yetcalc.graph.Graph
import yetzio.yetcalc.graph.parseGraphs
import yetzio.yetcalc.graph.writeGraphs
import yetzio.yetcalc.models.HistoryItem
import yetzio.yetcalc.utils.getUnitsList

private const val APP = "yetCalc"
private const val FORMAT = 1

private val SWITCHES = listOf(
    SharedPrefs.DISABLESCINOTATIONKEY, SharedPrefs.APPENDTORESULTKEY, SharedPrefs.STRICTPERCENTKEY, SharedPrefs.SHOWFRACTIONKEY, SharedPrefs.HAPTICKEY, SharedPrefs.LEFTJUSTRES,
    SharedPrefs.LEFTJUSTPGRES, SharedPrefs.SYSFONTCALCKEY, SharedPrefs.SYSFONTPGCALCKEY, SharedPrefs.SAVE_RECENT_TABKEY,
    SharedPrefs.SAVE_RECENT_UNITKEY, SharedPrefs.REFRESH_SHORTCUT
)

private val CHOICES = mapOf(
    SharedPrefs.TEXTSIZEKEY to listOf("small", "normal", "large"),
    SharedPrefs.TEXTSIZEPGKEY to listOf("small", "normal", "large"),
    SharedPrefs.PRECKEY to DIGIT_CHOICES.map { it.toString() } + listOf("1e-60", "1e-99", "1e-323"), // The last ones are from older versions
    SharedPrefs.DATEHISTKEY to listOf("Default format", "dd, MMMM yyyy HH:mm:ss", "yyyy, MMMM dd HH:mm:ss"),
    SharedPrefs.DATEFMTKEY to listOf("YYYY-MM-DD", "DD-MM-YYYY", "DD-YYYY-MM", "YYYY-DD-MM", "MM-DD-YYYY", "MM-YYYY-DD"),
    SharedPrefs.CURRENTMATSTYLEKEY to
        listOf(SharedPrefs.YOUSTYLE1, SharedPrefs.YOUSTYLE2, SharedPrefs.YOUSTYLE3, SharedPrefs.YOUSTYLE4)
)

private val UNIT_POSITIONS = UNIT_POSITION_KEYS.flatMap { (type, keys) -> keys.toList().map { it to type } }.toMap() +
    mapOf(SharedPrefs.INGREDIENT_VOLUME to UnitType.VOLUME, SharedPrefs.INGREDIENT_WEIGHT to UnitType.WEIGHT)

// The start mode can also be one of an extension: the id of the extension and of its mode
private val EXTENSION_MODE = Regex("[\\w.-]{1,80}/[\\w.-]{1,80}")

/** The [history] and the [programmerHistory] are null if the backup has none. */
class Backup(
    val settings: Map<String, Any>,
    val pins: Map<UnitType, List<String>>,
    val history: List<HistoryItem>?,
    val programmerHistory: List<HistoryItem>? = null
)

/**
 * Writes and reads backup files. Everything that is read is checked, because a file can be edited or
 * come from another version of the app, and a wrong value could make a screen crash.
 *
 * [currencies] are the codes of all currencies, [names] the settings saved as translated text with a fixed name for each value.
 */
class BackupFormat(private val currencies: List<String>, private val names: Map<String, Map<String, String>>) {
    val keys = SWITCHES + CHOICES.keys + UNIT_POSITIONS.keys + names.keys + listOf(
        SharedPrefs.CURRENCY_FIRST, SharedPrefs.CURRENCY_SECOND, SharedPrefs.CURRENCY_LIST,
        SharedPrefs.KEY_ENABLED_GROUPS, SharedPrefs.KEY_DISABLED_GROUPS, SharedPrefs.CUSTOM_UNITS,
        SharedPrefs.INGREDIENT, SharedPrefs.INGREDIENT_DENSITIES,
        SharedPrefs.FESTIVE_CHOICE, SharedPrefs.CUSTOM_CHOICE, SharedPrefs.CUSTOM_THEMES,
        SharedPrefs.TIME_PLACES, SharedPrefs.TIME_HOME,
        SharedPrefs.GRAPH, SharedPrefs.SAVED_GRAPHS,
        SharedPrefs.EXTENSIONS, SharedPrefs.TOOLS, SharedPrefs.THEME_CATALOG, SharedPrefs.EXTENSION_CATALOG
    )

    fun write(backup: Backup): String {
        val settings = JsonObject()
        for (key in keys) {
            val value = backup.settings[key] ?: continue
            when (value) {
                is Boolean -> settings.addProperty(key, value)
                is Int -> settings.addProperty(key, value)
                is String -> settings.addProperty(key, names[key]?.let { it.entries.find { name -> name.value == value }?.key } ?: value)
            }
        }

        val pins = JsonObject()
        for ((type, pinned) in backup.pins) {
            if (pinned.isNotEmpty()) pins.add(type.name.lowercase(), JsonArray().apply { pinned.forEach { add(it) } })
        }

        val root = JsonObject()
        root.addProperty("app", APP)
        root.addProperty("format", FORMAT)
        root.add("settings", settings)
        root.add("pins", pins)
        backup.history?.let { root.add("history", writeHistory(it)) }
        backup.programmerHistory?.let { root.add("programmerHistory", writeHistory(it)) }
        return GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root)
    }

    private fun writeHistory(items: List<HistoryItem>) = JsonArray().apply {
        for (item in items) add(JsonObject().apply {
            addProperty("time", item.timestamp)
            addProperty("expression", item.expression)
            addProperty("result", item.result)
            item.numberSystem?.let { addProperty("base", it.radix) }
        })
    }

    /** Returns null if [text] is not a backup this version can read. */
    fun read(text: String): Backup? = try {
        val root = JsonParser.parseString(text).asJsonObject
        if (root["app"].asString != APP || root["format"].asInt != FORMAT) null
        else {
            val settings = readSettings(root["settings"].asJsonObject)
            Backup(
                settings, readPins(root["pins"], customUnits(settings)), root["history"]?.let(::readHistory),
                // The numbers of an entry mean nothing without their number system
                root["programmerHistory"]?.let(::readHistory)?.filter { it.numberSystem != null }
            )
        }
    } catch (_: Exception) {
        // Gson reports broken files and unexpected types with different exceptions
        null
    }

    private fun readSettings(json: JsonObject): Map<String, Any> {
        val settings = mutableMapOf<String, Any>()
        for (key in keys) {
            val value = json[key]?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: continue
            val unitType = UNIT_POSITIONS[key]
            when {
                key in SWITCHES -> if (value.isBoolean) settings[key] = value.asBoolean
                key == SharedPrefs.INGREDIENT ->
                    value.asString.toIntOrNull()?.takeIf { it in INGREDIENTS.indices }?.let { settings[key] = it }
                unitType != null ->
                    value.asString.toIntOrNull()?.let { settings[key] = it }
                value.isString -> readText(key, value.asString)?.let { settings[key] = it }
            }
        }

        // The units added by the user are only known now
        val customUnits = customUnits(settings)
        settings.entries.removeAll { (key, id) -> UNIT_POSITIONS[key]?.let { !exists(it, id as Int, customUnits) } == true }

        // Groups that are in neither list, because the file is older, are shown
        val groups = listOf(SharedPrefs.KEY_ENABLED_GROUPS, SharedPrefs.KEY_DISABLED_GROUPS)
        val names = groups.flatMap { (settings[it] as? String).orEmpty().split(",") }.filter { it.isNotEmpty() }
        if (!UNIT_GROUPS.containsAll(names) || names.distinct().size != names.size) settings -= groups.toSet()
        return settings
    }

    private fun readText(key: String, value: String): String? {
        return when (key) {
            in names -> names.getValue(key)[value] ?: value.takeIf { key == SharedPrefs.PREFMODEKEY && EXTENSION_MODE.matches(it) }
            in CHOICES -> value.takeIf { it in CHOICES.getValue(key) }
            SharedPrefs.CURRENCY_FIRST, SharedPrefs.CURRENCY_SECOND -> value.takeIf { it in currencies }
            SharedPrefs.CURRENCY_LIST -> value.split(",").filter { it in currencies }.distinct().joinToString(",")
            SharedPrefs.INGREDIENT_DENSITIES -> writeDensities(parseDensities(value))
            SharedPrefs.CUSTOM_THEMES -> writeThemes(parseThemes(value))
            SharedPrefs.TIME_PLACES, SharedPrefs.TIME_HOME -> cleanPlaces(value)
            SharedPrefs.GRAPH -> Graph.fromText(value)?.toJson()?.toString()
            SharedPrefs.SAVED_GRAPHS -> writeGraphs(parseGraphs(value))
            SharedPrefs.CUSTOM_UNITS -> writeCustomUnits(parseCustomUnits(value))
            SharedPrefs.EXTENSIONS -> writeExtensions(parseExtensions(value))
            // Tools can use functions of extensions, so they are only checked when they are shown
            SharedPrefs.TOOLS -> value.takeIf { it.startsWith("[") }
            SharedPrefs.THEME_CATALOG, SharedPrefs.EXTENSION_CATALOG -> webAddress(value)
            else -> value
        }
    }

    private fun customUnits(settings: Map<String, Any>) =
        (settings[SharedPrefs.CUSTOM_UNITS] as? String)?.let(::parseCustomUnits).orEmpty()

    private fun exists(type: UnitType, id: Int, customUnits: List<CustomUnit>) =
        id in UNITS.getValue(type).indices || customUnits.any { it.type == type && it.id == id }

    private fun readPins(json: JsonElement?, customUnits: List<CustomUnit>): Map<UnitType, List<String>> {
        val pins = json?.asJsonObject ?: return emptyMap()
        return UnitType.entries.associateWith { type ->
            pins[type.name.lowercase()]?.asJsonArray?.map { it.asString }?.filter { pin ->
                if (type == UnitType.CURRENCY) pin in currencies else pin.toIntOrNull()?.let { exists(type, it, customUnits) } == true
            }.orEmpty()
        }
    }

    private fun readHistory(json: JsonElement) = json.asJsonArray.map { it.asJsonObject }.map {
        val base = it["base"]?.asInt
        HistoryItem(
            it["time"].asString, it["expression"].asString, it["result"].asString, NumberSystem.entries.find { it.radix == base }
        )
    }
}

private fun Context.backupFormat() = BackupFormat(getUnitsList(UnitType.CURRENCY), localizedPrefNames())

fun Context.createBackup(history: History?, programmerHistory: History?): String {
    val settings = getDefSharedPrefs().all.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
    val pins = UnitType.entries.associateWith { getPins(it) }
    return backupFormat().write(Backup(settings, pins, history?.exportItems(), programmerHistory?.exportItems()))
}

fun Context.readBackup(text: String): Backup? = backupFormat().read(text)

/** Replaces the settings. Entries are added to the histories, if they are not null, and nothing is removed from them. */
fun Context.restoreBackup(backup: Backup, history: History?, programmerHistory: History?) {
    getDefSharedPrefs().edit(commit = true) {
        // A setting that is missing in the file was at its default
        backupFormat().keys.forEach { remove(it) }
        for ((key, value) in backup.settings) {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is String -> putString(key, value)
            }
        }
    }
    migrateTextSize()
    for ((type, pinned) in backup.pins) savePins(type, pinned)
    backup.history?.let { history?.importItems(it) }
    backup.programmerHistory?.let { programmerHistory?.importItems(it) }
}
