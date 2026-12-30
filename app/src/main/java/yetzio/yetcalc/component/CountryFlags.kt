package yetzio.yetcalc.component

/** Returns the regional-indicator flag for a two-letter ISO country code. */
internal fun countryFlag(country: String): String? {
    if (country.length != 2 || country.any { it !in 'A'..'Z' }) return null
    return country.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}
