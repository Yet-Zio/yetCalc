package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import yetzio.yetcalc.component.ColorRole
import yetzio.yetcalc.component.ColorTheme
import yetzio.yetcalc.component.ThemeFileException
import yetzio.yetcalc.component.ThemeFileException.Reason
import yetzio.yetcalc.component.contrast
import yetzio.yetcalc.component.parseThemeFile
import yetzio.yetcalc.component.parseThemes
import yetzio.yetcalc.component.with
import yetzio.yetcalc.component.writeThemeFile
import yetzio.yetcalc.component.writeThemes
import java.io.File
import kotlin.random.Random

class ColorThemesTest {
    private fun error(text: String): ThemeFileException {
        try {
            parseThemeFile(text)
        } catch (e: ThemeFileException) {
            return e
        }
        fail("Was accepted: $text")
        throw AssertionError()
    }

    private fun assertReadable(theme: ColorTheme) {
        fun color(role: ColorRole) = theme.colors.getValue(role)
        for (surface in listOf(ColorRole.BACKGROUND, ColorRole.KEYPAD, ColorRole.BOX, ColorRole.PRESSED)) {
            for (role in listOf(ColorRole.TEXT, ColorRole.SECONDARY_TEXT, ColorRole.ACCENT, ColorRole.CLEAR)) {
                assertTrue("${theme.name}: $role on $surface", contrast(color(role), color(surface)) >= 4.5)
            }
        }
        for (surface in listOf(ColorRole.BACKGROUND, ColorRole.KEYPAD)) assertTrue(contrast(theme.disabledText, color(surface)) >= 3)
        assertTrue("${theme.name}: =", contrast(color(ColorRole.EQUALS_TEXT), color(ColorRole.EQUALS)) >= 4.5)
    }

    @Test
    fun templateCanBeImportedAgain() {
        val theme = ColorTheme("It's \"mine\" // ö", ColorRole.entries.associateWith { it.light })
        val read = parseThemeFile(writeThemeFile(theme))
        assertEquals(theme.name, read.name)
        assertEquals(theme.colors, read.colors)
        ColorRole.entries.forEach { assertTrue(writeThemeFile(theme).contains("// ${it.description}")) }
    }

    @Test
    fun missingColorsFitTheBackground() {
        // The comma after the last line is a common mistake
        val light = parseThemeFile("{ \"background\": \"#fff\", // white\n }")
        assertFalse(light.isDark)
        assertEquals("My theme", light.name)
        assertEquals(ColorRole.TEXT.light, light.colors[ColorRole.TEXT])
        assertEquals(ColorRole.TEXT.dark, parseThemeFile("{\"accent\":\"#FF8800\"}").colors[ColorRole.TEXT])
    }

    @Test
    fun wrongFilesAreExplained() {
        assertEquals(Reason.NOT_A_THEME, error("{\"app\":\"yetCalc\"}").reason)
        assertEquals(Reason.NOT_A_THEME, error("").reason)
        assertEquals(Reason.NOT_A_THEME, error("[1]").reason)
        assertEquals("accent", error("{\"accent\":\"orange\"}").detail)
        assertEquals(Reason.WRONG_COLOR, error("{\"text\":[1]}").reason)
        assertEquals(Reason.WRONG_COLOR, error("{\"text\":\"#12345678\"}").reason)
        val broken = error("{\n\"text\":\"#FFFFFF\"\n\"accent\":\"#FFFFFF\"}")
        assertEquals(Reason.BROKEN, broken.reason)
        assertEquals("line 3", broken.detail)
    }

    @Test
    fun everyThemeIsReadable() {
        val random = Random(1)
        repeat(3000) {
            assertReadable(ColorTheme("random", ColorRole.entries.associateWith { random.nextInt() or (0xFF shl 24) }).readable())
        }
        val same = ColorTheme("one color", ColorRole.entries.associateWith { 0xFF777777.toInt() })
        assertReadable(same.readable())
    }

    @Test
    fun festiveThemesAreReadable() {
        val colors = File("src/main/res/values/colors.xml").readText()
        for (festive in listOf("christmas")) {
            val theme = ColorTheme(festive, ColorRole.entries.associateWith { role ->
                val name = mapOf(ColorRole.SECONDARY_TEXT to "secondary", ColorRole.EQUALS_TEXT to "equals_text")[role] ?: role.key
                Regex("name=\"${festive}_$name\">#([0-9A-F]{6})<").find(colors)!!.groupValues[1].toInt(16) or (0xFF shl 24)
            })
            assertReadable(theme)
        }
    }

    @Test
    fun goodThemesAreNotChanged() {
        val theme = ColorTheme("good", mapOf(
            ColorRole.BACKGROUND to 0xFF000000.toInt(), ColorRole.KEYPAD to 0xFF101010.toInt(), ColorRole.BOX to 0xFF202020.toInt(),
            ColorRole.PRESSED to 0xFF303030.toInt(), ColorRole.TEXT to 0xFFFFFFFF.toInt(), ColorRole.SECONDARY_TEXT to 0xFFCCCCCC.toInt(),
            ColorRole.ACCENT to 0xFFFFCC00.toInt(), ColorRole.CLEAR to 0xFFFFAAAA.toInt(), ColorRole.EQUALS to 0xFFFFCC00.toInt(),
            ColorRole.EQUALS_TEXT to 0xFF000000.toInt()
        ))
        assertEquals(theme.colors, theme.readable().colors)
    }

    @Test
    fun savedThemes() {
        val first = ColorTheme("a", ColorRole.entries.associateWith { it.dark })
        val second = ColorTheme("b", ColorRole.entries.associateWith { it.light })
        val themes = parseThemes(writeThemes(listOf(first).with(second)))
        assertEquals(listOf("a", "b"), themes.map { it.name })
        assertEquals(second.colors, themes[1].colors)

        val replaced = themes.with(ColorTheme("a", second.colors))
        assertEquals(listOf("a", "b"), replaced.map { it.name })
        assertEquals(second.colors, replaced[0].colors)

        for (wrong in listOf(null, "", "x", "{", "{}", "[1,{\"text\":\"red\"},[]]")) assertEquals(0, parseThemes(wrong).size)
    }
}
