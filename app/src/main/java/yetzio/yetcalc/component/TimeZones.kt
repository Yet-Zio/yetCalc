package yetzio.yetcalc.component

import android.content.Context
import yetzio.yetcalc.R
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

const val MINUTES_PER_DAY = 24 * 60

/** A place with its time zone. The coordinates are null for a zone that is not in the list. */
class City(
    val name: String, val country: String, val zoneId: String,
    val latitude: Double? = null, val longitude: Double? = null, val otherNames: String = ""
) {
    val zone: ZoneId by lazy { ZoneId.of(zoneId) }

    /** Saved in the settings and in backups. */
    val key get() = "$zoneId|$name"

    private val searchName by lazy { plain("$name,$otherNames") }

    /** Accents and upper case do not matter in [query]. */
    fun matches(query: String): Boolean {
        val wanted = plain(query.trim())
        return searchName.contains(wanted) || plain(countryName()).contains(wanted) || plain(zoneId.replace('_', ' ')).contains(wanted)
    }

    fun countryName(locale: Locale = Locale.getDefault()): String = Locale("", country).getDisplayCountry(locale)
}

private val ACCENTS = Regex("\\p{Mn}+")

/** Small letters without accents, to search. */
internal fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase(Locale.ROOT)

/** Reads lines like "Mumbai|IN|Asia/Kolkata|19.0|72.9|Bombay". Zones this device does not know are left out. */
internal fun parseCities(lines: Sequence<String>, zones: Set<String> = ZoneId.getAvailableZoneIds()): List<City> {
    return lines.map { it.split("|") }.filter { it.size >= 5 && it[2] in zones }.map {
        City(it[0], it[1], it[2], it[3].toDouble(), it[4].toDouble(), it.getOrElse(5) { "" })
    }.toList()
}

@Volatile private var loadedCities: List<City>? = null

/**
 * The largest cities first. Names and coordinates are from Natural Earth, the zones from the tz database, both are in the
 * public domain. This takes a moment the first time.
 */
fun Context.cities(): List<City> = loadedCities
    ?: resources.openRawResource(R.raw.cities).bufferedReader().useLines { parseCities(it) }.also { loadedCities = it }

/** The city that gives [zone] its name, or else its largest one. */
internal fun List<City>.forZone(zone: ZoneId): City {
    val name = zone.id.substringAfterLast('/').replace('_', ' ')
    val candidates = filter { it.zoneId == zone.id }.ifEmpty {
        // The device can use an older name of the same zone, like Asia/Calcutta
        val same = map { it.zoneId }.distinct().filter { ZoneId.of(it).rules == zone.rules }.toSet()
        filter { it.zoneId in same }
    }
    return candidates.find { plain(it.name) == plain(name) || plain(name) in plain(it.otherNames).split(",") }
        ?: candidates.firstOrNull() ?: City(name, "", zone.id)
}

internal fun List<City>.withKey(key: String): City? = find { it.key == key }

/** Only the lines that can be a saved place, for backups. */
internal fun cleanPlaces(text: String): String {
    val zones = ZoneId.getAvailableZoneIds()
    return text.lines().filter { it.substringAfter('|', "").isNotBlank() && it.substringBefore('|') in zones }.distinct().joinToString("\n")
}

/** Minutes that [zone] is ahead of [other] at this moment. */
internal fun Instant.minutesAhead(zone: ZoneId, other: ZoneId): Int =
    (zone.rules.getOffset(this).totalSeconds - other.rules.getOffset(this).totalSeconds) / 60

/** "+3", "+5:30" or "−2", and "+0" for no difference. */
internal fun formatOffset(minutes: Int): String {
    val hours = abs(minutes) / 60
    val rest = abs(minutes) % 60
    return (if (minutes < 0) "−" else "+") + hours + if (rest == 0) "" else ":%02d".format(Locale.ROOT, rest)
}

/** Moves the time in steps of [step] minutes that end on a round time, like 14:35. */
internal fun Instant.plusRounded(minutes: Double, step: Int = 5): Instant {
    val moved = plusSeconds((minutes * 60).toLong())
    val seconds = step * 60L
    return Instant.ofEpochSecond(Math.floorDiv(moved.epochSecond + seconds / 2, seconds) * seconds)
}

/** Where the sun is directly overhead. Good to about a degree, which is less than a dot on the map. */
class Sun(time: Instant) {
    val latitude: Double
    val longitude: Double

    init {
        val utc = time.atOffset(ZoneOffset.UTC)
        val year = 2 * PI * (utc.dayOfYear - 81) / 365.0
        // The sun is up to 16 minutes early or late over the year
        val equation = 9.87 * sin(2 * year) - 7.53 * cos(year) - 1.5 * sin(year)
        latitude = Math.toDegrees(asin(sin(Math.toRadians(23.44)) * sin(year)))
        longitude = wrapDegrees((720 - Duration.between(utc.truncatedTo(ChronoUnit.DAYS), utc).toMinutes() - equation) / 4)
    }

    /** How high the sun is, from -1 to 1. It is night below 0. */
    fun height(latitude: Double, longitude: Double): Double {
        val place = Math.toRadians(latitude)
        val sun = Math.toRadians(this.latitude)
        return sin(place) * sin(sun) + cos(place) * cos(sun) * cos(Math.toRadians(longitude - this.longitude))
    }
}

/** The same direction between -180 and 180. */
internal fun wrapDegrees(degrees: Double): Double = (degrees + 180).mod(360.0) - 180
