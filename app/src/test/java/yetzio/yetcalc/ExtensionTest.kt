package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.extension.ActiveExtensions
import yetzio.yetcalc.extension.CatalogOrder
import yetzio.yetcalc.extension.Extension
import yetzio.yetcalc.extension.ExtensionException
import yetzio.yetcalc.extension.InstalledExtension
import yetzio.yetcalc.extension.calculate
import yetzio.yetcalc.extension.extensionIcon
import yetzio.yetcalc.extension.parseCatalog
import yetzio.yetcalc.extension.parseExtension
import yetzio.yetcalc.extension.parseExtensions
import yetzio.yetcalc.extension.search
import yetzio.yetcalc.extension.webAddress
import yetzio.yetcalc.extension.writeExtensions
import yetzio.yetcalc.graph.Plot
import yetzio.yetcalc.graph.PlotReader

private fun file(more: String) = """{"format": 1, "id": "test-one", "name": "Test", "version": "1.2", "author": "Someone", "license": "MIT", $more}"""

private val FULL = file("""
    "settings": [{"name": "gravity", "label": "Gravity", "default": "9.81", "unit": "m/s²"},
                 {"name": "air", "label": "Air", "type": "switch", "default": "0"},
                 {"name": "planet", "label": "Planet", "type": "choice", "options": [{"label": "Earth", "value": "1"}, {"label": "Mars", "value": "0.38"}]}],
    "constants": [{"name": "Vsound", "value": "343"}, {"name": "Vtwo", "value": "Vsound*2"}],
    "functions": [{"name": "fall", "parameters": ["t"], "expression": "gravity*planet*t^2/2", "description": "Distance"},
                  {"name": "fallTwice", "parameters": ["t"], "expression": "fall(t)+fall(2*t)"}],
    "keys": [{"title": "Physics", "name": "PHY", "keys": [{"label": "fall"}, {"label": "v", "input": "Vsound"}, {"label": "3"}, {"label": "4"}, {"label": "5"}, {"label": "6"}, {"label": "7"}, {"label": "8"}, {"label": "9"}]}],
    "tools": [{"id": "drop", "name": "Drop", "fields": [{"name": "time", "label": "Time", "default": "2"}], "results": [{"label": "Way", "expression": "fall(time)", "decimals": 2, "unit": "m"}]}],
    "modes": [{"id": "lab", "name": "Lab", "tools": ["drop"]}],
    "graphs": [{"name": "Falling", "lines": [{"text": "y=fall(x)", "color": 0}]}],
    "units": [{"group": "length", "name": "Smoot", "size": "1.7018"}]
""")

class ExtensionTest {
    private fun refuses(text: String, reason: ExtensionException.Reason = ExtensionException.Reason.WRONG) = try {
        parseExtension(text)
        fail("Accepted: $text")
    } catch (e: ExtensionException) {
        assertEquals(text, reason, e.reason)
    }

    private fun result(calculator: Calculator, text: String) = (calculator.evaluate(text) as? CalcResult.Value)?.text

    @Test
    fun readsEverything() {
        val extension = parseExtension(FULL)
        assertEquals(listOf("fall(t)", "fallTwice(t)"), extension.functions.map { it.usage })
        assertEquals("fall(", extension.keyModes.single().keys[0].input)
        assertEquals("19.62", extension.tools.single().calculate(emptyMap(), extension.definitions).single().text)
        assertEquals("test-one/lab", extension.modes.single().id)
        assertEquals("Smoot", extension.units.single().name)
        val mars = parseExtension(FULL, mapOf("planet" to "0.38", "gravity" to "10"))
        assertEquals("7.60", mars.tools.single().calculate(emptyMap(), mars.definitions).single().text)
    }

    @Test
    fun readsIcons() {
        assertEquals(R.drawable.ic_bolt_24, extensionIcon("electricity"))
        assertEquals("", parseExtension(FULL).tools.single().icon)
        val extension = parseExtension(FULL.replaceFirst("\"version\"", "\"icon\": \"science\", \"version\"").replace("\"id\": \"lab\"", "\"id\": \"lab\", \"icon\": \"speed\""))
        assertEquals("science", extension.icon)
        // What has no icon of its own gets the one of the extension
        assertEquals("science", extension.tools.single().icon)
        assertEquals("speed", extension.modes.single().icon)
        assertEquals(R.drawable.ic_speed_24, extensionIcon("speed"))
        assertEquals(R.drawable.ic_extension_24, extensionIcon("from-the-future"))
    }

    @Test
    fun addsToTheCalculatorAndGraphs() {
        val active = ActiveExtensions(listOf(InstalledExtension(parseExtension(FULL))))
        val calculator = Calculator().apply { library = active.library }
        assertEquals("686", result(calculator, "Vtwo"))
        assertEquals("4.905", result(calculator, "fall(1)"))
        assertEquals("24.525", result(calculator, "fallTwice(1)"))
        // What was there before still means the same
        assertEquals("2", result(calculator, "sqrt(4)"))
        val plot = PlotReader(false, active.library).read(listOf("y=fall(x)"), emptyMap()).single().plot
        assertEquals(4.905, (plot as Plot.OfX).f(1.0), 1e-9)
        val off = ActiveExtensions(listOf(InstalledExtension(parseExtension(FULL), isOn = false)))
        assertTrue(off.tools.isEmpty() && off.modes.isEmpty() && !off.library.isFunction("fall"))
    }

    @Test
    fun isSavedCompletely() {
        val item = InstalledExtension(parseExtension(FULL), false, mapOf("planet" to "0.38"), listOf(12))
        val copy = parseExtensions(writeExtensions(listOf(item))).single()
        assertEquals(item.extension.json, copy.extension.json)
        assertEquals(listOf(false, item.values, item.unitIds), listOf(copy.isOn, copy.values, copy.unitIds))
        assertTrue(parseExtensions("[{\"extension\": {}}, 3]").isEmpty() && parseExtensions("nonsense").isEmpty())
    }

    @Test
    fun refusesWrongFiles() {
        for (text in listOf("", "[]", "hello", "{}", "{\"format\": 1", "[".repeat(50_000))) refuses(text, ExtensionException.Reason.NOT_AN_EXTENSION)
        refuses("""{"format": 2, "id": "x1", "name": "N"}""", ExtensionException.Reason.TOO_NEW)
        refuses(file("\"tools\": []"))
        fun function(name: String, expression: String, parameters: String = "\"x\"") = file("""  "functions": [{"name": "$name", "parameters": [$parameters], "expression": "$expression"}]""")
        parseExtension(function("twice", "2*x"))
        // Names that exist, functions that call themselves, unknown names and broken formulas
        refuses(function("sin", "2*x"))
        refuses(function("pi", "2*x"))
        refuses(function("again", "again(x)"))
        refuses(function("other", "x*y"))
        refuses(function("broken", "2*)x"))
        refuses(function("many", "x", "\"x\", \"x\""))
        refuses(function("bad name", "x"))
        refuses(file("""  "constants": [{"name": "Aa", "value": "Bb"}, {"name": "Bb", "value": "1"}]"""))
        refuses(file("""  "keys": [{"title": "Few", "keys": [{"label": "1"}]}]"""))
        refuses(file("""  "units": [{"group": "currency", "name": "Coin", "size": "2"}]"""))
        refuses(file("""  "tools": [{"id": "a", "name": "A", "fields": [], "results": [{"label": "R", "expression": "wrong*2"}]}]"""))
        refuses(FULL.replace("\"id\": \"test-one\"", "\"id\": \"../x\""))
    }

    @Test
    fun hidesNothingInTexts() {
        val extension = parseExtension(FULL.replace("\"Test\"", "\"A\\u202Eb\\n\\u200Bc\""))
        assertEquals("A b c", extension.name)
    }

    @Test
    fun readsCatalogs() {
        val hash = "a".repeat(64)
        fun entry(id: String, more: String = "", file: String = "themes/$id/theme.json") = """{"id": "$id", "file": "$file", "sha256": "$hash", "name": "Name $id" $more}"""
        val catalog = parseCatalog("""{"format": 1, "download": "https://example.org/x", "entries": [${entry("one", """, "downloads": 5, "added": "2026-01-02", "colors": {"background": "#000000"}""")},
            ${entry("two", """, "downloads": 9, "added": "2025-01-02"""")}, ${entry("bad", file = "../secret")}, ${entry("Wrong Id")}, 3]}""")
        // Something that is no entry at all makes the list unusable, wrong entries are left out
        assertNull(catalog)
        val good = parseCatalog("""{"format": 1, "entries": [${entry("one", """, "downloads": 5, "added": "2026-01-02", "colors": {"background": "#000000"}""")},
            ${entry("two", """, "downloads": 9, "added": "2025-01-02"""")}, ${entry("bad", file = "../secret")}, ${entry("Wrong Id")}]}""")!!
        assertEquals(listOf("one", "two"), good.entries.map { it.id })
        assertTrue(good.entries[0].theme!!.isDark)
        assertEquals(listOf("two", "one"), good.entries.search("", CatalogOrder.POPULAR).map { it.id })
        assertEquals(listOf("one", "two"), good.entries.search("", CatalogOrder.NEW).map { it.id })
        assertEquals(listOf("two"), good.entries.search("name TWO", CatalogOrder.NAME).map { it.id })
        assertNull(parseCatalog("nonsense"))
        assertNull(parseCatalog("""{"format": 2, "entries": []}"""))
        assertEquals("https://example.org/a/", webAddress(" https://example.org/a "))
        for (wrong in listOf("http://example.org", "file:///sdcard", "https://", "https://me@example.org", "https://a.b/?x=1", "nonsense", "")) assertNull(wrong, webAddress(wrong))
    }
}
