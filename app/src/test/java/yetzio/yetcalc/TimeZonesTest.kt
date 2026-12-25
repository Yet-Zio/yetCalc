package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.component.Sun
import yetzio.yetcalc.component.WorldMap
import yetzio.yetcalc.component.cleanPlaces
import yetzio.yetcalc.component.forZone
import yetzio.yetcalc.component.formatOffset
import yetzio.yetcalc.component.minutesAhead
import yetzio.yetcalc.component.parseCities
import yetzio.yetcalc.component.plusRounded
import yetzio.yetcalc.component.withKey
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

class TimeZonesTest {
    private val lines = File("src/main/res/raw/cities.txt").readLines()
    private val cities = parseCities(lines.asSequence())

    private fun city(name: String) = cities.first { it.name == name }

    @Test
    fun everyLineOfTheListIsUsable() {
        assertEquals(lines.size, cities.size)
        assertEquals(cities.size, cities.map { it.key }.distinct().size)
        for (city in cities) {
            assertTrue(city.name, city.name.isNotBlank() && city.countryName(Locale.ENGLISH).length > 2)
            // A wrong zone would be many hours away from the time the sun shows
            val offset = city.zone.rules.getStandardOffset(Instant.parse("2026-01-01T00:00:00Z")).totalSeconds / 3600.0
            val difference = abs(offset - city.longitude!! / 15).let { minOf(it, 24 - it) }
            assertTrue("${city.name} $difference", difference < 3.6)
        }
    }

    @Test
    fun zonesUnknownToTheDeviceAreLeftOut() {
        assertEquals(listOf("A"), parseCities(sequenceOf("A|DE|Europe/Berlin|1|2", "B|XX|Moon/Base|1|2", "broken")).map { it.name })
    }

    @Test
    fun differencesFollowDaylightSavingTime() {
        val newYork = city("New York").zone
        val london = city("London").zone
        // The clocks change on different days
        assertEquals(-300, Instant.parse("2026-01-15T12:00:00Z").minutesAhead(newYork, london))
        assertEquals(-240, Instant.parse("2026-03-15T12:00:00Z").minutesAhead(newYork, london))
        assertEquals(330, Instant.parse("2026-01-15T12:00:00Z").minutesAhead(city("Mumbai").zone, london))
        assertEquals(listOf("+5:30", "−3:30", "+0", "+14", "−0:15"), listOf(330, -210, 0, 840, -15).map(::formatOffset))
    }

    @Test
    fun aZoneFindsItsCity() {
        assertEquals("Kolkata", cities.forZone(ZoneId.of("Asia/Kolkata")).name)
        assertEquals("Kolkata", cities.forZone(ZoneId.of("Asia/Calcutta")).name)
        assertEquals("Los Angeles", cities.forZone(ZoneId.of("America/Los_Angeles")).name)
        assertEquals("Kyiv", cities.forZone(ZoneId.of("Europe/Kyiv")).name)
        val unknown = cities.forZone(ZoneId.of("GMT+3"))
        assertEquals("GMT+03:00", unknown.zoneId)
        assertNull(unknown.latitude)
    }

    @Test
    fun searchIgnoresAccentsAndKnowsOtherNames() {
        assertTrue(city("São Paulo").matches("sao pa"))
        assertTrue(city("Bengaluru").matches("Bangalore"))
        assertTrue(city("Denver").matches("united states"))
        assertFalse(city("Denver").matches("Paris"))
    }

    @Test
    fun savedPlacesAreChecked() {
        val key = city("New York").key
        assertEquals(key, cleanPlaces("$key\nMoon/Base|Base\n\nEurope/Berlin\n$key"))
        assertEquals("New York", cities.withKey(key)!!.name)
    }

    @Test
    fun movingTheTimeEndsOnRoundMinutes() {
        val start = Instant.parse("2026-12-25T14:33:20Z")
        assertEquals(Instant.parse("2026-12-25T14:35:00Z"), start.plusRounded(0.5))
        assertEquals(Instant.parse("2026-12-24T14:35:00Z"), start.plusRounded(-1440.0))
    }

    @Test
    fun theSunIsWhereItShouldBe() {
        val spring = Sun(Instant.parse("2026-03-20T12:07:00Z"))
        assertEquals(0.0, spring.latitude, 1.0)
        assertEquals(0.0, spring.longitude, 1.0)
        assertEquals(23.4, Sun(Instant.parse("2026-06-21T12:00:00Z")).latitude, 0.5)
        // Early November, when the sun is 16 minutes ahead
        assertEquals(-4.1, Sun(Instant.parse("2026-11-03T12:00:00Z")).longitude, 1.0)

        val christmas = Sun(Instant.parse("2026-12-25T12:00:00Z"))
        assertTrue(christmas.height(51.5, 0.0) > 0)
        assertTrue(christmas.height(35.7, 139.7) < 0)
        assertTrue("polar night", christmas.height(78.0, 15.0) < 0)
    }

    @Test
    fun theMapMatchesTheCities() {
        var near = 0
        val large = cities.take(300)
        for (city in large) {
            val row = ((WorldMap.TOP - city.latitude!!) / WorldMap.DEGREES).toInt()
            val column = ((city.longitude!! + 180) / WorldMap.DEGREES).toInt()
            if ((-1..1).any { y -> (-1..1).any { x -> WorldMap.isLand(row + y, (column + x).mod(WorldMap.COLUMNS)) } }) near++
        }
        assertTrue("$near", near > 290)
        assertFalse("the Pacific", WorldMap.isLand(32, 16))
    }
}
