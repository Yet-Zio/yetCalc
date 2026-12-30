package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.Backup
import yetzio.yetcalc.component.BackupFormat
import yetzio.yetcalc.component.CustomUnit
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.writeCustomUnits
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.models.HistoryItem

class BackupTest {
    private val names = mapOf(SharedPrefs.PREFMODEKEY to mapOf("calculator" to "Calculator", "converter" to "Converter", "date" to "Date & time"))
    private fun format(startMode: String = "Calculator") = BackupFormat(names.mapValues { (_, values) -> values.mapValues { if (it.value == "Calculator") startMode else it.value } })
    private val english = format()

    private fun settings(json: String) = english.read("""{"app":"yetCalc","format":1,"settings":{$json}}""")!!.settings

    @Test
    fun keepsSupportedSettingsPinsAndHistory() {
        val settings = mapOf(
            SharedPrefs.HAPTICKEY to false,
            SharedPrefs.LENGTH_FIRST to 1,
            SharedPrefs.TEXTSIZEKEY to "large"
        )
        val history = listOf(HistoryItem("2026-01-02T03:04:05Z", "1<2 \"x\"", "4÷5"))
        val backup = english.read(english.write(Backup(settings, mapOf(UnitType.LENGTH to listOf("10")), history)))!!
        assertEquals(settings, backup.settings)
        assertEquals(listOf("10"), backup.pins[UnitType.LENGTH])
        assertEquals(history, backup.history)
    }

    @Test
    fun preferredModeUsesStableEnglishKeyInBackups() {
        val text = english.write(Backup(mapOf(SharedPrefs.PREFMODEKEY to "Calculator"), emptyMap(), null))
        val localized = BackupFormat(mapOf(SharedPrefs.PREFMODEKEY to mapOf("calculator" to "Calculatrice")))
        assertEquals("Calculatrice", localized.read(text)!!.settings[SharedPrefs.PREFMODEKEY])
        assertNull(localized.read(text)!!.history)
    }

    @Test
    fun leavesOutPrivateAndUnknownValues() {
        val text = english.write(Backup(mapOf(SharedPrefs.CALCEXPR to "1+1", "other" to 1), emptyMap(), null))
        assertEquals(emptyMap<String, Any>(), english.read(text)!!.settings)
    }

    @Test
    fun ignoresWrongValues() {
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.HAPTICKEY}\":\"yes\""))
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.LENGTH_FIRST}\":21"))
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.LENGTH_FIRST}\":-1"))
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.LENGTH_FIRST}\":0.5"))
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.PRECKEY}\":\"abc\""))
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.KEY_ENABLED_GROUPS}\":\"Length,Length\""))
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.PREFMODEKEY}\":\"unsupported\""))
    }

    @Test
    fun keepsCustomUnitsAndTheirPositions() {
        val units = writeCustomUnits(listOf(CustomUnit(5000, UnitType.LENGTH, "smoot", "1.7018", 7)))
        val settings = mapOf(SharedPrefs.CUSTOM_UNITS to units, SharedPrefs.LENGTH_FIRST to 5000, SharedPrefs.AREA_FIRST to 5000)
        val backup = english.read(english.write(Backup(settings, mapOf(UnitType.LENGTH to listOf("5000", "6000")), null)))!!
        assertEquals(settings - SharedPrefs.AREA_FIRST, backup.settings)
        assertEquals(listOf("5000"), backup.pins[UnitType.LENGTH])
    }

    @Test
    fun rejectsOtherFiles() {
        for (text in listOf(
            "", "hello", "[]", "{}", "null", """{"app":"yetCalc""",
            """{"app":"other","format":1,"settings":{}}""",
            """{"app":"yetCalc","format":2,"settings":{}}""",
            """{"app":"yetCalc","format":1}""",
            """{"app":"yetCalc","format":1,"settings":{},"history":[{"time":"x"}]}"""
        )) {
            assertNull(text, english.read(text))
        }
    }

    @Test
    fun keepsPlaces() {
        val format = BackupFormat(emptyMap())
        val settings = mapOf(SharedPrefs.TIME_HOME to "Asia/Tokyo|Tokyo", SharedPrefs.TIME_PLACES to "Europe/London|London\nAsia/Kolkata|Kochi")
        assertEquals(settings, format.read(format.write(Backup(settings, emptyMap(), null)))!!.settings)
        val damaged = format.write(Backup(mapOf(SharedPrefs.TIME_PLACES to "Moon/Base|Base\nAsia/Kolkata|Kochi"), emptyMap(), null))
        assertEquals("Asia/Kolkata|Kochi", format.read(damaged)!!.settings[SharedPrefs.TIME_PLACES])
    }
}
