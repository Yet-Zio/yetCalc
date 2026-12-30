package yetzio.yetcalc.component

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private const val MAX_NAME = 40
private const val MAX_THEMES = 50

// What WCAG asks for normal text
private const val READABLE = 4.5
private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** The colors a theme consists of. The [key] is used in theme files and must not change. */
enum class ColorRole(val key: String, val dark: Int, val light: Int, val description: String) {
    BACKGROUND("background", 0xFF191919.toInt(), 0xFFFFFFFF.toInt(), "Behind everything. A dark color makes a dark theme, a light color a light theme"),
    KEYPAD("keypad", 0xFF18251B.toInt(), 0xFFE1F3FF.toInt(), "Behind the keys"),
    BOX("box", 0xFF2C2C2C.toInt(), 0xFFEFEFEF.toInt(), "Input fields, cards and menus"),
    PRESSED("pressed", 0xFF3F5344.toInt(), 0xFFCBDBE6.toInt(), "Keys while they are pressed, and selected items"),
    TEXT("text", 0xFFE3E3E3.toInt(), 0xFF121212.toInt(), "What you type, and most text"),
    SECONDARY_TEXT("secondaryText", 0xFFA0A0A0.toInt(), 0xFF595959.toInt(), "The live result, descriptions and small icons"),
    ACCENT("accent", 0xFFA0CAAB.toInt(), 0xFF425564.toInt(), "The keys, titles, buttons and switches"),
    CLEAR("clear", 0xFFBACC81.toInt(), 0xFF752C4E.toInt(), "The AC key"),
    EQUALS("equals", 0xFF387149.toInt(), 0xFF295979.toInt(), "The circle of the = key"),
    EQUALS_TEXT("equalsText", 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), "The = sign itself");
}

private val SURFACES = listOf(ColorRole.BACKGROUND, ColorRole.KEYPAD, ColorRole.BOX, ColorRole.PRESSED)
private val ON_SURFACES = listOf(ColorRole.TEXT, ColorRole.SECONDARY_TEXT, ColorRole.ACCENT, ColorRole.CLEAR)

class ColorTheme(val name: String, val colors: Map<ColorRole, Int>) {
    val isDark get() = isDark(colors.getValue(ColorRole.BACKGROUND))

    /** Text for things that are not selected or not available: less visible than other text, but still legible. */
    val disabledText: Int get() {
        val surfaces = listOf(ColorRole.BACKGROUND, ColorRole.KEYPAD).map { colors.getValue(it) }
        val text = colors.getValue(ColorRole.TEXT)
        return shift(blend(text, surfaces[0], 0.6), text, 3.0) { color -> surfaces.minOf { contrast(color, it) } }
    }

    /** The same theme, with every color changed that would make something hard to read. */
    fun readable(): ColorTheme {
        val pole = if (isDark) WHITE else BLACK
        val fixed = colors.toMutableMap()
        for (role in SURFACES) fixed[role] = shift(colors.getValue(role), if (isDark) BLACK else WHITE) { contrast(it, pole) }

        val surfaces = SURFACES.map { fixed.getValue(it) }
        for (role in ON_SURFACES) fixed[role] = shift(colors.getValue(role), pole) { color -> surfaces.minOf { contrast(color, it) } }

        val equals = colors.getValue(ColorRole.EQUALS)
        fixed[ColorRole.EQUALS_TEXT] = shift(colors.getValue(ColorRole.EQUALS_TEXT), if (isDark(equals)) WHITE else BLACK) { contrast(it, equals) }
        return ColorTheme(name, fixed)
    }
}

/** Moves [color] towards [target] until its contrast is good enough. */
private fun shift(color: Int, target: Int, wanted: Double = READABLE, contrast: (Int) -> Double) =
    (0..20).map { blend(color, target, it / 20.0) }.firstOrNull { contrast(it) >= wanted } ?: target

/** The [color], changed as little as needed to be seen on [background]. */
fun readableOn(color: Int, background: Int) =
    shift(color, if (isDark(background)) WHITE else BLACK) { contrast(it, background) }

fun isDark(color: Int) = contrast(color, WHITE) >= contrast(color, BLACK)

fun blend(from: Int, to: Int, amount: Double): Int {
    fun channel(shift: Int): Int {
        val start = from shr shift and 0xFF
        return (start + ((to shr shift and 0xFF) - start) * amount).roundToInt() shl shift
    }
    return BLACK or channel(16) or channel(8) or channel(0)
}

/** The contrast ratio as defined by WCAG, from 1 to 21. */
fun contrast(first: Int, second: Int): Double {
    val a = luminance(first)
    val b = luminance(second)
    return (max(a, b) + 0.05) / (min(a, b) + 0.05)
}

private fun luminance(color: Int): Double {
    fun channel(shift: Int): Double {
        val value = (color shr shift and 0xFF) / 255.0
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/** A theme file that cannot be used. The [detail] is the wrong entry, or where the file is broken. */
class ThemeFileException(val reason: Reason, val detail: String = "") : Exception() {
    enum class Reason { NOT_A_THEME, BROKEN, WRONG_COLOR }
}

/** Reads a file made from the template. Colors that are left out get a default that fits the background. */
fun parseThemeFile(text: String): ColorTheme {
    // The last line of the template is often removed, which leaves a comma that JSON does not allow
    val cleaned = text.removePrefix("\uFEFF").replace(Regex(""",((?:\s|//[^\n]*)*\})"""), "$1")
    val json = try {
        JsonParser.parseString(cleaned)
    } catch (e: JsonParseException) {
        throw ThemeFileException(ThemeFileException.Reason.BROKEN, Regex("line \\d+").find(e.message.orEmpty())?.value.orEmpty())
    }
    if (!json.isJsonObject) throw ThemeFileException(ThemeFileException.Reason.NOT_A_THEME)

    val colors = mutableMapOf<ColorRole, Int>()
    for (role in ColorRole.entries) {
        val value = json.asJsonObject[role.key] ?: continue
        val color = value.takeIf { it.isJsonPrimitive }?.let { parseColor(it.asString) }
        colors[role] = color ?: throw ThemeFileException(ThemeFileException.Reason.WRONG_COLOR, role.key)
    }
    if (colors.isEmpty()) throw ThemeFileException(ThemeFileException.Reason.NOT_A_THEME)

    val name = json.asJsonObject["name"]?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    return ColorTheme(cleanName(name).ifEmpty { "My theme" }, complete(colors))
}

private fun cleanName(name: String) = name.replace(Regex("\\s+"), " ").trim().take(MAX_NAME)

private fun complete(colors: Map<ColorRole, Int>): Map<ColorRole, Int> {
    val dark = colors[ColorRole.BACKGROUND]?.let(::isDark) ?: true
    val all = ColorRole.entries.associateWith { colors[it] ?: if (dark) it.dark else it.light }.toMutableMap()

    // Surfaces that are left out get a tint of the chosen colors
    fun mix(role: ColorRole, from: ColorRole, to: ColorRole, amount: Double) {
        if (role !in colors) all[role] = blend(all.getValue(from), all.getValue(to), amount)
    }
    mix(ColorRole.KEYPAD, ColorRole.BACKGROUND, ColorRole.ACCENT, 0.1)
    mix(ColorRole.BOX, ColorRole.BACKGROUND, ColorRole.TEXT, 0.08)
    mix(ColorRole.PRESSED, ColorRole.KEYPAD, ColorRole.ACCENT, 0.2)
    return all
}

private fun parseColor(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    val full = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
    if (full.length != 6 || full.any { it.digitToIntOrNull(16) == null }) return null
    return BLACK or full.toInt(16)
}

private fun colorText(color: Int) = "#%06X".format(java.util.Locale.ROOT, color and 0xFFFFFF)

/** A theme file with comments that explain every color, filled with the colors of [theme]. */
fun writeThemeFile(theme: ColorTheme): String = buildString {
    appendLine("// A theme for yetCalc")
    appendLine("//")
    appendLine("// 1. Change the name and the colors below. The text after // only explains them.")
    appendLine("// 2. Colors are written like \"#FF8800\": two digits each for red, green and blue, from 00 to FF.")
    appendLine("//    Any color picker app or website shows colors this way.")
    appendLine("// 3. Import the file in yetCalc: Settings > Appearance > Import a theme.")
    appendLine("//")
    appendLine("// You can delete colors that you do not want to choose. Colors that would be hard to read")
    appendLine("// are made lighter or darker. A theme with the same name is replaced.")
    appendLine("{")
    appendLine("  \"name\": ${JsonArray().apply { add(theme.name) }.toString().removeSurrounding("[", "]")},")
    for (role in ColorRole.entries) {
        val comma = if (role == ColorRole.entries.last()) "" else ","
        appendLine()
        appendLine("  // ${role.description}")
        appendLine("  \"${role.key}\": \"${colorText(theme.colors.getValue(role))}\"$comma")
    }
    appendLine("}")
}

/** The imported themes as they are saved in the settings. */
fun writeThemes(themes: List<ColorTheme>): String = JsonArray().apply {
    for (theme in themes) add(JsonObject().apply {
        addProperty("name", theme.name)
        for ((role, color) in theme.colors) addProperty(role.key, colorText(color))
    })
}.toString()

/** Leaves out everything that is not a theme, because it can come from an edited backup. */
fun parseThemes(text: String?): List<ColorTheme> = try {
    JsonParser.parseString(text.orEmpty()).takeIf { it.isJsonArray }?.asJsonArray.orEmpty().mapNotNull {
        try {
            parseThemeFile(it.toString())
        } catch (_: ThemeFileException) {
            null
        }
    }.distinctBy { it.name }.take(MAX_THEMES)
} catch (_: JsonParseException) {
    emptyList()
}

private fun JsonArray?.orEmpty() = this ?: JsonArray()

/** Adds [theme] at the end, or in the place of the theme with the same name. */
fun List<ColorTheme>.with(theme: ColorTheme): List<ColorTheme> =
    if (any { it.name == theme.name }) map { if (it.name == theme.name) theme else it } else (this + theme).takeLast(MAX_THEMES)
