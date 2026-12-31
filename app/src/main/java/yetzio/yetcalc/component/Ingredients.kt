package yetzio.yetcalc.component

import yetzio.yetcalc.engine.Rational

/** The [density] is in grams per millilitre. */
class Ingredient(val icon: String, val density: String)

/**
 * In the order of the names in strings.xml. Add new ones at the end, positions are saved. The densities follow from the
 * usual weight of a US cup or spoon, e.g. 125 g for a cup of flour.
 */
val INGREDIENTS = listOf(
    Ingredient("💧", "1"), // Water
    Ingredient("🥛", "1.03"), // Milk
    Ingredient("🥛", "1.01"), // Cream
    Ingredient("🥣", "1.04"), // Yogurt
    Ingredient("🥣", "0.97"), // Sour cream
    Ingredient("🌻", "0.92"), // Vegetable oil
    Ingredient("🫒", "0.91"), // Olive oil
    Ingredient("🧈", "0.96"), // Butter
    Ingredient("🍯", "1.43"), // Honey
    Ingredient("🍁", "1.33"), // Maple syrup
    Ingredient("🌾", "0.53"), // Flour
    Ingredient("🌾", "0.51"), // Whole wheat flour
    Ingredient("🌾", "0.71"), // Semolina
    Ingredient("🌽", "0.54"), // Corn starch
    Ingredient("🌰", "0.41"), // Ground almonds
    Ingredient("🍚", "0.85"), // Sugar
    Ingredient("🟤", "0.93"), // Brown sugar, packed
    Ingredient("🍚", "0.51"), // Powdered sugar
    Ingredient("🍫", "0.36"), // Cocoa powder
    Ingredient("🍫", "0.72"), // Chocolate chips
    Ingredient("🧂", "1.23"), // Salt
    Ingredient("🧁", "0.93"), // Baking powder
    Ingredient("🧁", "0.93"), // Baking soda
    Ingredient("🍞", "0.81"), // Dry yeast
    Ingredient("🍚", "0.78"), // Rice
    Ingredient("🥣", "0.34"), // Rolled oats
    Ingredient("🍞", "0.46"), // Breadcrumbs
    Ingredient("🧀", "0.42"), // Grated cheese
    Ingredient("🥜", "1.09") // Peanut butter
)

internal fun parseDensity(text: String): Rational? = parseAmount(text)?.takeIf { it.num.signum() > 0 }

/** Densities changed by the user by position of the ingredient, saved as "10=0.6;24=0.8". */
fun parseDensities(text: String): Map<Int, String> = text.split(";").mapNotNull { entry ->
    val position = entry.substringBefore("=").toIntOrNull()?.takeIf { it in INGREDIENTS.indices }
    val density = entry.substringAfter("=", "").takeIf { parseDensity(it) != null }
    if (position != null && density != null) position to density else null
}.toMap()

fun writeDensities(densities: Map<Int, String>) = densities.entries.joinToString(";") { "${it.key}=${it.value}" }

/** Grams per millilitre are 1000 kilograms per cubic metre. */
internal fun volumeToWeight(text: String, volume: ConvUnit, weight: ConvUnit, density: String): String {
    val factor = (parseDensity(density) ?: return "") * r("1000")
    val result = parseAmount(text)?.let(volume::toBase)?.let { weight.fromBase(it * factor) } ?: return ""
    return formatWeighed(result)
}

internal fun weightToVolume(text: String, weight: ConvUnit, volume: ConvUnit, density: String): String {
    val factor = (parseDensity(density) ?: return "") * r("1000")
    val result = parseAmount(text)?.let(weight::toBase)?.let { volume.fromBase(it / factor) } ?: return ""
    return formatWeighed(result)
}

// Densities are averages, so more digits would only look exact
private fun formatWeighed(value: Rational) = if (value.isZero) "0" else formatDecimal(value.round(5), false)
