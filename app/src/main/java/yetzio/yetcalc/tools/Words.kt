package yetzio.yetcalc.tools

import yetzio.yetcalc.R

private val UNIT_WORDS = mapOf(
    AskUnit.MONEY to R.string.ask_unit_money, AskUnit.PERCENT to R.string.ask_unit_percent, AskUnit.PEOPLE to R.string.ask_unit_people,
    AskUnit.YEAR to R.string.ask_unit_year, AskUnit.MONTH to R.string.ask_unit_month, AskUnit.WEEK to R.string.ask_unit_week, AskUnit.DAY to R.string.ask_unit_day,
    AskUnit.HOUR to R.string.ask_unit_hour, AskUnit.MINUTE to R.string.ask_unit_minute, AskUnit.KM to R.string.ask_unit_km, AskUnit.MILE to R.string.ask_unit_mile,
    AskUnit.METER to R.string.ask_unit_meter, AskUnit.CM to R.string.ask_unit_cm, AskUnit.FOOT to R.string.ask_unit_foot, AskUnit.INCH to R.string.ask_unit_inch,
    AskUnit.KG to R.string.ask_unit_kg, AskUnit.GRAM to R.string.ask_unit_gram, AskUnit.LB to R.string.ask_unit_lb, AskUnit.OUNCE to R.string.ask_unit_ounce,
    AskUnit.LITER to R.string.ask_unit_liter, AskUnit.GALLON to R.string.ask_unit_gallon, AskUnit.KMH to R.string.ask_unit_kmh, AskUnit.MPH to R.string.ask_unit_mph,
    AskUnit.L100 to R.string.ask_unit_l100, AskUnit.MPG to R.string.ask_unit_mpg, AskUnit.WATT to R.string.ask_unit_watt, AskUnit.KILOWATT to R.string.ask_unit_kilowatt,
    AskUnit.KWH to R.string.ask_unit_kwh
)

fun askWords(text: (Int) -> String) =
    AskWords(UNIT_WORDS.mapValues { wordList(text(it.value)) }, wordMap(text(R.string.ask_numbers)), wordMap(text(R.string.ask_math)), text)
