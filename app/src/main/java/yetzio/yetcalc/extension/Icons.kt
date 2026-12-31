package yetzio.yetcalc.extension

import androidx.annotation.DrawableRes
import yetzio.yetcalc.R

/** The icons that extensions can choose from by name. Names are part of the file format: add new ones, but do not change or remove any. */
val EXTENSION_ICONS: Map<String, Int> = mapOf(
    "calculator" to R.drawable.ic_baseline_calculate_24,
    "percent" to R.drawable.ic_percent_24,
    "money" to R.drawable.ic_currency_exchange_24,
    "graph" to R.drawable.ic_graph_24,
    "chart" to R.drawable.ic_area_chart_24,
    "table" to R.drawable.ic_table_24,
    "ruler" to R.drawable.ic_straighten_24,
    "weight" to R.drawable.ic_monitor_weight_24,
    "temperature" to R.drawable.ic_thermostat_24,
    "pressure" to R.drawable.ic_pressure_24,
    "speed" to R.drawable.ic_speed_24,
    "energy" to R.drawable.ic_energy_24,
    "electricity" to R.drawable.ic_bolt_24,
    "time" to R.drawable.ic_time_24,
    "date" to R.drawable.ic_date_24,
    "history" to R.drawable.round_history_24,
    "food" to R.drawable.ic_ingredients_24,
    "drink" to R.drawable.ic_local_drink_24,
    "home" to R.drawable.outline_home_24,
    "code" to R.drawable.ic_baseline_code_24,
    "electronics" to R.drawable.ic_ext_electronics_24,
    "science" to R.drawable.ic_ext_science_24,
    "atom" to R.drawable.ic_ext_atom_24,
    "fitness" to R.drawable.ic_ext_fitness_24,
    "shapes" to R.drawable.ic_ext_shapes_24,
    "star" to R.drawable.ic_ext_star_24,
    "heart" to R.drawable.ic_ext_heart_24,
    "car" to R.drawable.ic_ext_car_24,
    "dice" to R.drawable.ic_ext_dice_24,
    "music" to R.drawable.ic_ext_music_24,
    "plant" to R.drawable.ic_ext_plant_24,
    "book" to R.drawable.ic_ext_book_24
)

/** The icon with this [name]. Extensions for newer versions of the app can have names that are not known yet. */
@DrawableRes
fun extensionIcon(name: String, @DrawableRes otherwise: Int = R.drawable.ic_extension_24): Int = EXTENSION_ICONS[name] ?: otherwise
