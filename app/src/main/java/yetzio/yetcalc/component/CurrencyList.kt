package yetzio.yetcalc.component

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** The name of a currency in [locale], null for codes that are not in ISO 4217, like most crypto currencies. */
internal fun currencyName(code: String, locale: Locale = Locale.getDefault()): String? {
    return try {
        Currency.getInstance(code.uppercase(Locale.ROOT)).getDisplayName(locale).takeIf { !it.equals(code, true) }
    }
    catch (e: IllegalArgumentException){
        null
    }
}

/** The flag for currencies that belong to a country or the EU: their code starts with the country code. */
internal fun currencyFlag(code: String): String? {
    val country = code.uppercase(Locale.ROOT).take(2)
    if(currencyName(code) == null || country.length < 2 || country[0] == 'X') return null

    return countryFlag(country)
}

/** The flag for a code of two letters. */
internal fun countryFlag(country: String): String? {
    if(country.length != 2 || country.any { it !in 'A'..'Z' }) return null
    return country.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

/** Two decimals, or four digits for amounts below 1 so that they do not become 0. */
internal fun formatAmount(amount: BigDecimal, locale: Locale = Locale.getDefault()): String {
    val decimals = if(amount.signum() == 0 || amount.abs() >= BigDecimal.ONE) 2
        else amount.scale() - amount.precision() + 4

    val format = NumberFormat.getNumberInstance(locale)
    format.minimumFractionDigits = 2
    format.maximumFractionDigits = decimals.coerceIn(2, 12)
    format.roundingMode = RoundingMode.HALF_UP
    return format.format(amount)
}
