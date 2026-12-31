package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.ColorRole
import yetzio.yetcalc.component.ColorTheme
import yetzio.yetcalc.component.writeThemes
import yetzio.yetcalc.component.Backup
import yetzio.yetcalc.component.BackupFormat
import yetzio.yetcalc.component.CustomUnit
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.writeCustomUnits
import yetzio.yetcalc.enums.NumberSystem
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.models.HistoryItem

class BackupTest {
    private fun format(dark: String) = BackupFormat(listOf("EUR", "USD", "GBP"), mapOf(SharedPrefs.THEMEKEY to mapOf("light" to "Light", "dark" to dark)))
    private val english = format("Dark")

    private fun settings(json: String) = english.read("""{"app":"yetCalc","format":1,"settings":{$json}}""")!!.settings

    @Test
    fun keepsEverything() {
        val settings = mapOf(
            SharedPrefs.HAPTICKEY to false, SharedPrefs.LENGTH_FIRST to 1, SharedPrefs.TEXTSIZEKEY to "large",
            SharedPrefs.CURRENCY_LIST to "GBP,EUR", SharedPrefs.THEMEKEY to "Dark"
        )
        val history = listOf(HistoryItem("2026-01-02T03:04:05Z", "1<2 \"x\"", "4÷5"))
        val backup = english.read(english.write(Backup(settings, mapOf(UnitType.LENGTH to listOf("10")), history)))!!

        assertEquals(settings, backup.settings)
        assertEquals(listOf("10"), backup.pins[UnitType.LENGTH])
        assertEquals(history, backup.history)
    }

    @Test
    fun keepsProgrammerHistory() {
        val entry = HistoryItem("2026-01-02T03:04:05Z", "FF AND F", "F", NumberSystem.HEX)
        val text = english.write(Backup(mapOf(SharedPrefs.TEXTSIZEPGKEY to "small"), emptyMap(), emptyList(), listOf(entry)))
        val backup = english.read(text)!!
        assertEquals(listOf(entry), backup.programmerHistory)
        assertEquals("small", backup.settings[SharedPrefs.TEXTSIZEPGKEY])

        assertEquals(emptyList<HistoryItem>(), english.read(text.replace("\"base\": 16", "\"base\": 7"))!!.programmerHistory)
        assertNull(english.read(text.replace("programmerHistory", "other"))!!.programmerHistory)
    }

    @Test
    fun themeWorksInAnotherLanguage() {
        val text = english.write(Backup(mapOf(SharedPrefs.THEMEKEY to "Dark"), emptyMap(), null))
        val backup = format("Sombre").read(text)!!
        assertEquals("Sombre", backup.settings[SharedPrefs.THEMEKEY])
        assertNull(backup.history)
    }

    @Test
    fun keepsModesOfExtensions() {
        val format = BackupFormat(emptyList(), mapOf(SharedPrefs.PREFMODEKEY to mapOf("tools" to "Tools")))
        for (mode in listOf("Tools", "fitness/training")) {
            val text = format.write(Backup(mapOf(SharedPrefs.PREFMODEKEY to mode), emptyMap(), null))
            assertEquals(mode, format.read(text)!!.settings[SharedPrefs.PREFMODEKEY])
        }
        val wrong = format.write(Backup(mapOf(SharedPrefs.PREFMODEKEY to "Outils"), emptyMap(), null))
        assertNull(format.read(wrong)!!.settings[SharedPrefs.PREFMODEKEY])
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
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.THEMEKEY}\":{\"a\":1}"))
        assertEquals(emptyMap<String, Any>(), settings("\"${SharedPrefs.KEY_ENABLED_GROUPS}\":\"Length,Length\""))
        assertEquals(mapOf(SharedPrefs.CURRENCY_LIST to "USD"), settings("\"${SharedPrefs.CURRENCY_LIST}\":\"USD,XXX,USD\""))
    }

    @Test
    fun keepsCustomUnitsAndTheirPositions() {
        val units = writeCustomUnits(listOf(CustomUnit(5000, UnitType.LENGTH, "smoot", "1.7018", 7)))
        val settings = mapOf(SharedPrefs.CUSTOM_UNITS to units, SharedPrefs.LENGTH_FIRST to 5000, SharedPrefs.AREA_FIRST to 5000)
        val backup = english.read(english.write(Backup(settings, mapOf(UnitType.LENGTH to listOf("5000", "6000")), null)))!!

        // There is no area unit with this id
        assertEquals(settings - SharedPrefs.AREA_FIRST, backup.settings)
        assertEquals(listOf("5000"), backup.pins[UnitType.LENGTH])
    }

    @Test
    fun rejectsOtherFiles() {
        for (text in listOf("", "hello", "[]", "{}", "null", "{\"app\":\"yetCalc\"", "{\"app\":\"other\",\"format\":1,\"settings\":{}}",
            "{\"app\":\"yetCalc\",\"format\":2,\"settings\":{}}", "{\"app\":\"yetCalc\",\"format\":1}",
            "{\"app\":\"yetCalc\",\"format\":1,\"settings\":{},\"history\":[{\"time\":\"x\"}]}")) {
            assertNull(text, english.read(text))
        }
    }

    @Test
    fun keepsImportedThemes() {
        val themes = writeThemes(listOf(ColorTheme("Sea", ColorRole.entries.associateWith { it.light })))
        val format = BackupFormat(listOf("USD"), mapOf(SharedPrefs.THEMEKEY to mapOf("dark" to "Tmavy", "custom" to "custom")))
        val settings = mapOf(SharedPrefs.THEMEKEY to "custom", SharedPrefs.CUSTOM_CHOICE to "Sea", SharedPrefs.CUSTOM_THEMES to themes)
        assertEquals(settings, format.read(format.write(Backup(settings, emptyMap(), null)))!!.settings)

        val damaged = format.write(Backup(settings + (SharedPrefs.CUSTOM_THEMES to "[{\"text\":\"red\"}]"), emptyMap(), null))
        assertEquals("[]", format.read(damaged)!!.settings[SharedPrefs.CUSTOM_THEMES])
    }

    @Test
    fun keepsPlaces() {
        val format = BackupFormat(listOf("USD"), emptyMap())
        val settings = mapOf(SharedPrefs.TIME_HOME to "Asia/Tokyo|Tokyo", SharedPrefs.TIME_PLACES to "Europe/London|London\nAsia/Kolkata|Kochi")
        assertEquals(settings, format.read(format.write(Backup(settings, emptyMap(), null)))!!.settings)

        val damaged = format.write(Backup(mapOf(SharedPrefs.TIME_PLACES to "Moon/Base|Base\nAsia/Kolkata|Kochi"), emptyMap(), null))
        assertEquals("Asia/Kolkata|Kochi", format.read(damaged)!!.settings[SharedPrefs.TIME_PLACES])
    }
}
